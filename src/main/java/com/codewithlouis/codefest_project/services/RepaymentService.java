package com.codewithlouis.codefest_project.services;

import com.codewithlouis.codefest_project.model.Deal;
import com.codewithlouis.codefest_project.model.NotificationType;
import com.codewithlouis.codefest_project.model.Repayment;
import com.codewithlouis.codefest_project.model.RepaymentStatus;
import com.codewithlouis.codefest_project.model.ReturnType;
import com.codewithlouis.codefest_project.model.User;
import com.codewithlouis.codefest_project.repository.DealRepository;
import com.codewithlouis.codefest_project.repository.RepaymentRepository;
import com.codewithlouis.codefest_project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import com.codewithlouis.codefest_project.model.DealStatus;
import java.util.Comparator;
import org.springframework.transaction.support.TransactionTemplate;
import com.codewithlouis.codefest_project.model.PaymentReference;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class RepaymentService {

    private final RepaymentRepository repaymentRepository;
    private final DealRepository dealRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final PaystackService paystackService;
    private final TransactionTemplate transactions;

    public List<Repayment> generateRepaymentSchedule(Deal deal) {
        List<Repayment> schedule = new ArrayList<>();

        ReturnType returnType = deal.getBid().getReturnType();
        int months = deal.getBid().getTimelineMonths();
        double amount = deal.getBid().getAmount();
        double returnValue = deal.getBid().getReturnValue();
        double monthlyIncome = deal.getPitch().getMonthlyIncome();

        if (returnType == ReturnType.EQUITY) {
            log.info("Deal {} is EQUITY; no repayment schedule generated", deal.getId());
            return schedule;
        }

        // Work in pesewas so the instalments add up exactly.
        long total = returnType == ReturnType.FIXED
                ? Math.round((amount + returnValue) * 100)
                : Math.round(monthlyIncome * returnValue) * months;
        long instalment = total / months;

        for (int i = 1; i <= months; i++) {
            Repayment repayment = new Repayment();
            repayment.setDeal(deal);
            // the last instalment carries whatever the division left over
            repayment.setAmount((i == months ? total - instalment * (months - 1) : instalment) / 100.0);
            repayment.setDueDate(LocalDate.now().plusMonths(i));
            repayment.setStatus(RepaymentStatus.PENDING);
            repayment.setInstallmentNumber(i);
            schedule.add(repayment);
        }

        return repaymentRepository.saveAll(schedule);
    }

    public List<Repayment> getRepaymentSchedule(Integer dealId) {
        return repaymentRepository.findByDealId(dealId);
    }

    /**
     * Starts payment of one scheduled instalment: the one named, or else the oldest unpaid.
     * The amount always comes from the schedule.
     */
    public Map<String, Object> initiateRepayment(Integer dealId, Integer repaymentId) {
        User currentUser = getCurrentUser();
        Deal deal = dealRepository.findById(dealId)
                .orElseThrow(() -> new RuntimeException("Deal not found: " + dealId));

        if (!deal.getOwner().getEmail().equals(currentUser.getEmail())) {
            throw new AccessDeniedException("Only the business owner can make repayments");
        }
        if (deal.getStatus() != DealStatus.ACTIVE) {
            throw new RuntimeException("This deal is not active");
        }

        Repayment repayment = repaymentId != null
                ? getRepaymentForDeal(dealId, repaymentId)
                : repaymentRepository.findByDealId(dealId).stream()
                        .filter(r -> r.getStatus() != RepaymentStatus.COLLECTED)
                        .min(Comparator.comparing(Repayment::getDueDate))
                        .orElseThrow(() -> new RuntimeException("Nothing is due on this deal"));

        Map<String, Object> response = paystackService.initializeRepayment(repayment);
        repayment.setPaystackRef((String) response.get("reference"));
        repaymentRepository.save(repayment);

        return response;
    }

    public Repayment verifyRepaymentPayment(Integer dealId, Integer repaymentId, String reference) {
        Repayment repayment = getRepaymentForDeal(dealId, repaymentId);
        if (repayment.getStatus() == RepaymentStatus.COLLECTED) {
            return repayment;
        }
        PaymentReference paid = paystackService.requirePaid(paystackService.referencesFor(repayment), reference);
        return collect(repaymentId, paid.getReference());
    }

    public void handlePaystackCharge(String reference) {
        if (reference == null || reference.isBlank()) {
            return;
        }
        Repayment repayment = paystackService.findReference(reference)
                .filter(r -> r.getRepaymentId() != null)
                .flatMap(r -> repaymentRepository.findById(r.getRepaymentId()))
                .or(() -> repaymentRepository.findByPaystackRef(reference))
                .orElse(null);
        if (repayment == null || repayment.getStatus() == RepaymentStatus.COLLECTED) {
            return;
        }
        boolean paid = paystackService.referencesFor(repayment).stream()
                .filter(r -> r.getReference().equals(reference))
                .anyMatch(paystackService::isPaid);
        if (paid) {
            collect(repayment.getId(), reference);
        }
    }

    /** Records a confirmed repayment exactly once. */
    private Repayment collect(Integer repaymentId, String reference) {
        return transactions.execute(status -> {
            Repayment repayment = repaymentRepository.findByIdForUpdate(repaymentId)
                    .orElseThrow(() -> new RuntimeException("Repayment not found"));
            if (repayment.getStatus() == RepaymentStatus.COLLECTED) {
                return repayment;
            }
            return markRepaymentCollected(repayment, reference);
        });
    }

    @Scheduled(cron = "0 0 8 * * *")
    public void notifyDueRepayments() {
        List<Repayment> dueRepayments = repaymentRepository
                .findByStatusAndDueDateLessThanEqual(RepaymentStatus.PENDING, LocalDate.now());

        for (Repayment repayment : dueRepayments) {
            notificationService.createNotification(
                    repayment.getDeal().getOwner(),
                    NotificationType.REPAYMENT_DUE,
                    "Repayment Due",
                    "Your repayment of GHS " + repayment.getAmount() + " for deal #" + repayment.getDeal().getId() + " is due. Open Nkoso to pay with Paystack.",
                    repayment.getId()
            );
        }
    }

    private Repayment markRepaymentCollected(Repayment repayment, String reference) {
        repayment.setStatus(RepaymentStatus.COLLECTED);
        repayment.setPaystackRef(reference);
        repayment.setPaidAt(LocalDateTime.now());
        repayment.setCollectedAt(LocalDateTime.now());

        try {
            paystackService.disburseRepaymentToInvestor(repayment);
            repayment.setTransferredAt(LocalDateTime.now());
        } catch (Exception error) {
            log.error("Failed to transfer repayment {} to investor", repayment.getId(), error);
        }

        Repayment saved = repaymentRepository.save(repayment);

        notificationService.createNotification(
                repayment.getDeal().getInvestor(),
                NotificationType.REPAYMENT_COLLECTED,
                "Repayment Received",
                "GHS " + repayment.getAmount() + " repayment for " + repayment.getDeal().getPitch().getBusinessName() + " has been paid.",
                repayment.getId()
        );
        notificationService.createNotification(
                repayment.getDeal().getOwner(),
                NotificationType.REPAYMENT_COLLECTED,
                "Repayment Paid",
                "Your repayment of GHS " + repayment.getAmount() + " for deal #" + repayment.getDeal().getId() + " was confirmed.",
                repayment.getId()
        );

        return saved;
    }

    private Repayment getRepaymentForDeal(Integer dealId, Integer repaymentId) {
        Repayment repayment = repaymentRepository.findById(repaymentId)
                .orElseThrow(() -> new RuntimeException("Repayment not found"));
        if (!repayment.getDeal().getId().equals(dealId)) {
            throw new RuntimeException("Repayment does not belong to this deal");
        }
        return repayment;
    }

    private User getCurrentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }
}

package com.codewithlouis.codefest_project.services;

import com.codewithlouis.codefest_project.exceptions.NotFoundException;
import com.codewithlouis.codefest_project.exceptions.BusinessRuleException;
import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.repository.DealRepository;
import com.codewithlouis.codefest_project.repository.RepaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Money leaving the platform. A transfer is first claimed in a short transaction, then sent
 * to Paystack outside it, and only Paystack's webhook can say that it arrived. A retry reuses
 * the reference, so Paystack can recognise a transfer it has already accepted.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TransferService {

    /** How long a transfer may stay pending before an admin may send it again. */
    private static final Duration STALE_AFTER = Duration.ofMinutes(15);

    private final DealRepository deals;
    private final RepaymentRepository repayments;
    private final PaystackService paystack;
    private final NotificationService notifications;
    private final TransactionTemplate transactions;

    /** Sends the investment to the owner, if that has never been attempted. */
    public void disburseDeal(Integer dealId) {
        Deal claimed = claimDeal(dealId, false);
        if (claimed != null) {
            send(claimed);
        }
    }

    public Deal retryDeal(Integer dealId) {
        send(claimDeal(dealId, true));
        return deals.findById(dealId).orElseThrow();
    }

    /** Passes a collected repayment on to the investor, if that has never been attempted. */
    public void disburseRepayment(Integer repaymentId) {
        Repayment claimed = claimRepayment(repaymentId, false);
        if (claimed != null) {
            send(claimed);
        }
    }

    public Repayment retryRepayment(Integer repaymentId) {
        send(claimRepayment(repaymentId, true));
        return repayments.findById(repaymentId).orElseThrow();
    }

    /** Applies a transfer.success, transfer.failed or transfer.reversed webhook. */
    public void handleTransferEvent(String event, String reference) {
        if (reference == null || reference.isBlank()) {
            return;
        }
        Deal deal = deals.findByTransferReference(reference)
                .or(() -> withoutSuffix(reference, "-DISB").flatMap(deals::findByPaystackRef))
                .orElse(null);
        if (deal != null) {
            transactions.executeWithoutResult(status -> apply(lockDeal(deal.getId()), event));
            return;
        }
        repayments.findByTransferReference(reference)
                .or(() -> withoutSuffix(reference, "-REPAY-TRANSFER").flatMap(repayments::findByPaystackRef))
                .ifPresent(found -> transactions.executeWithoutResult(
                        status -> apply(lockRepayment(found.getId()), event)));
    }

    private static java.util.Optional<String> withoutSuffix(String reference, String suffix) {
        return reference.endsWith(suffix)
                ? java.util.Optional.of(reference.substring(0, reference.length() - suffix.length()))
                : java.util.Optional.empty();
    }

    private Deal claimDeal(Integer dealId, boolean retry) {
        return transactions.execute(status -> {
            Deal deal = lockDeal(dealId);
            boolean owed = deal.getStatus() == DealStatus.ACTIVE || deal.getStatus() == DealStatus.COMPLETED;
            if (!owed || deal.isDisbursed()
                    || !maySend(deal.getTransferStatus(), deal.getTransferAttemptedAt(), retry)) {
                return refuse(retry);
            }
            if (deal.getTransferReference() == null) {
                deal.setTransferReference(reference(deal.getPaystackRef(), "nkoso-deal-" + dealId, "-disb"));
            }
            deal.setTransferStatus(TransferStatus.PENDING);
            deal.setTransferAttemptedAt(LocalDateTime.now());
            return deals.save(deal);
        });
    }

    private Repayment claimRepayment(Integer repaymentId, boolean retry) {
        return transactions.execute(status -> {
            Repayment repayment = lockRepayment(repaymentId);
            if (repayment.getStatus() != RepaymentStatus.COLLECTED || repayment.getTransferredAt() != null
                    || !maySend(repayment.getTransferStatus(), repayment.getTransferAttemptedAt(), retry)) {
                return refuse(retry);
            }
            if (repayment.getTransferReference() == null) {
                repayment.setTransferReference(
                        reference(repayment.getPaystackRef(), "nkoso-repay-" + repaymentId, "-rtx"));
            }
            repayment.setTransferStatus(TransferStatus.PENDING);
            repayment.setTransferAttemptedAt(LocalDateTime.now());
            return repayments.save(repayment);
        });
    }

    private static <T> T refuse(boolean retry) {
        if (retry) {
            throw new BusinessRuleException("This transfer cannot be sent: nothing is owed, it has arrived, or it is in progress");
        }
        return null;
    }

    private static boolean maySend(TransferStatus status, LocalDateTime attemptedAt, boolean retry) {
        if (status == null || status == TransferStatus.NOT_STARTED) {
            return true;
        }
        if (!retry) {
            return false;
        }
        return status == TransferStatus.FAILED || (status == TransferStatus.PENDING
                && attemptedAt != null && attemptedAt.isBefore(LocalDateTime.now().minus(STALE_AFTER)));
    }

    /** Paystack accepts only lowercase letters, digits, - and _, up to 50 characters. */
    private static String reference(String chargeReference, String fallback, String suffix) {
        String full = ((chargeReference != null ? chargeReference : fallback) + suffix)
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "-");
        return full.length() > 50 ? full.substring(full.length() - 50) : full;
    }

    private void send(Deal deal) {
        try {
            paystack.disburseFunds(deal, deal.getTransferReference());
        } catch (Exception error) {
            log.error("Transfer for deal {} failed", deal.getId(), error);
            transactions.executeWithoutResult(status -> apply(lockDeal(deal.getId()), "transfer.failed"));
        }
    }

    private void send(Repayment repayment) {
        try {
            paystack.disburseRepaymentToInvestor(repayment, repayment.getTransferReference());
        } catch (Exception error) {
            log.error("Transfer for repayment {} failed", repayment.getId(), error);
            transactions.executeWithoutResult(status -> apply(lockRepayment(repayment.getId()), "transfer.failed"));
        }
    }

    /** The new state after an event, or null if the event changes nothing. */
    private static TransferStatus next(TransferStatus current, String event) {
        TransferStatus result = switch (event) {
            case "transfer.success" -> TransferStatus.SUCCESS;
            // a failure arriving after success is stale; a reversal is not
            case "transfer.failed" -> current == TransferStatus.SUCCESS ? null : TransferStatus.FAILED;
            case "transfer.reversed" -> TransferStatus.FAILED;
            default -> null;
        };
        return result == current ? null : result;
    }

    private void apply(Deal deal, String event) {
        TransferStatus next = next(deal.getTransferStatus(), event);
        if (next == null) {
            return;
        }
        boolean alreadyDisbursed = deal.isDisbursed();
        deal.setTransferStatus(next);
        deal.setDisbursed(next == TransferStatus.SUCCESS);
        if (next != TransferStatus.SUCCESS) {
            deal.setDisbursedAt(null);
        } else if (!alreadyDisbursed) {
            deal.setDisbursedAt(LocalDateTime.now());
        }
        deals.save(deal);

        if (next == TransferStatus.FAILED) {
            notifications.createNotification(deal.getOwner(), NotificationType.DISBURSEMENT_FAILED,
                    "Disbursement Delayed",
                    "Payment was confirmed for deal #" + deal.getId() + ", but the transfer to your MoMo account did not go through. Nkoso will retry it.",
                    deal.getId());
        } else if (!alreadyDisbursed) {
            double net = deal.getNetDisbursementAmount() != null
                    ? deal.getNetDisbursementAmount()
                    : deal.getBid().getAmount();
            notifications.createNotification(deal.getOwner(), NotificationType.PAYMENT_RECEIVED,
                    "Payment Received",
                    "GHS " + String.format("%.2f", net) + " has been disbursed to your MoMo account for deal #" + deal.getId() + ".",
                    deal.getId());
        }
    }

    private void apply(Repayment repayment, String event) {
        TransferStatus next = next(repayment.getTransferStatus(), event);
        if (next == null) {
            return;
        }
        repayment.setTransferStatus(next);
        if (next != TransferStatus.SUCCESS) {
            repayment.setTransferredAt(null);
        } else if (repayment.getTransferredAt() == null) {
            repayment.setTransferredAt(LocalDateTime.now());
        }
        repayments.save(repayment);

        if (next == TransferStatus.FAILED) {
            notifications.createNotification(repayment.getDeal().getInvestor(), NotificationType.DISBURSEMENT_FAILED,
                    "Transfer Delayed",
                    "A repayment of GHS " + repayment.getAmount() + " was collected, but the transfer to your MoMo account did not go through. Nkoso will retry it.",
                    repayment.getId());
        }
    }

    private Deal lockDeal(Integer id) {
        return deals.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Deal not found"));
    }

    private Repayment lockRepayment(Integer id) {
        return repayments.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Repayment not found"));
    }
}

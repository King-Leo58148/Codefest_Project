package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.repository.RepaymentRepository;
import com.codewithlouis.codefest_project.services.RepaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DisbursementTest extends PaystackTestSupport {

    @Autowired private RepaymentRepository repayments;
    @Autowired private RepaymentService repaymentService;

    private void payForDeal() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        assertEquals(200, webhook("charge.success", ref));
    }

    private Repayment instalment(LocalDate due) {
        deal.setStatus(DealStatus.ACTIVE);
        deals.save(deal);
        Repayment r = new Repayment();
        r.setDeal(deal);
        r.setAmount(110.0);
        r.setDueDate(due);
        r.setInstallmentNumber(1);
        return repayments.save(r);
    }

    private Repayment reload(Repayment r) {
        return repayments.findById(r.getId()).orElseThrow();
    }

    private Repayment payRepayment() throws Exception {
        Repayment r = instalment(LocalDate.now().plusMonths(1));
        String response = postAs(owner, "/api/deals/{d}/repayments/{r}/pay", null, deal.getId(), r.getId())
                .andReturn().getResponse().getContentAsString();
        String ref = json.readTree(response).get("reference").asText();
        charged(ref, 11000, "GHS");
        assertEquals(200, webhook("charge.success", ref));
        return reload(r);
    }

    private long notified(User user, NotificationType type) {
        return notifications.findAll().stream()
                .filter(n -> n.getUser().getId().equals(user.getId()) && n.getType() == type)
                .count();
    }

    private int retry(User user, String path, Integer id) throws Exception {
        return postAs(user, path, null, id).andReturn().getResponse().getStatus();
    }

    private static final String RETRY_DEAL = "/api/admin/deals/{id}/retry-transfer";
    private static final String RETRY_REPAYMENT = "/api/admin/repayments/{id}/retry-transfer";

    @Test
    void anInitiatedTransferIsPendingNotDisbursed() throws Exception {
        payForDeal();
        Deal d = reload(deal);
        assertEquals(TransferStatus.PENDING, d.getTransferStatus());
        assertFalse(d.isDisbursed());
        assertNull(d.getDisbursedAt());
        String sent = (String) transfers.get(0).get("reference");
        assertEquals(d.getTransferReference(), sent);
        // Paystack accepts only lowercase letters, digits, - and _, 16 to 50 long
        assertTrue(sent.matches("[a-z0-9_-]{16,50}"), sent);
    }

    @Test
    void transferSuccessIsRecordedOnce() throws Exception {
        payForDeal();
        String ref = reload(deal).getTransferReference();
        long before = notified(owner, NotificationType.PAYMENT_RECEIVED);
        webhook("transfer.success", ref);
        webhook("transfer.success", ref);
        assertEquals(TransferStatus.SUCCESS, reload(deal).getTransferStatus());
        assertTrue(reload(deal).isDisbursed());
        assertEquals(before + 1, notified(owner, NotificationType.PAYMENT_RECEIVED));
    }

    @Test
    void aFailedTransferIsRecorded() throws Exception {
        payForDeal();
        webhook("transfer.failed", reload(deal).getTransferReference());
        assertEquals(TransferStatus.FAILED, reload(deal).getTransferStatus());
        assertEquals(1, notified(owner, NotificationType.DISBURSEMENT_FAILED));
    }

    @Test
    void aReversalUndoesSuccessButALateFailureDoesNot() throws Exception {
        payForDeal();
        String ref = reload(deal).getTransferReference();
        webhook("transfer.success", ref);
        webhook("transfer.failed", ref);
        assertEquals(TransferStatus.SUCCESS, reload(deal).getTransferStatus());
        webhook("transfer.reversed", ref);
        assertEquals(TransferStatus.FAILED, reload(deal).getTransferStatus());
        assertFalse(reload(deal).isDisbursed());
    }

    @Test
    void aPaystackOutageStillActivatesAndCanBeRetriedWithTheSameReference() throws Exception {
        transfersFail = true;
        payForDeal();
        assertEquals(DealStatus.ACTIVE, reload(deal).getStatus());
        assertEquals(TransferStatus.FAILED, reload(deal).getTransferStatus());
        String ref = reload(deal).getTransferReference();

        transfersFail = false;
        assertEquals(403, retry(investor, RETRY_DEAL, deal.getId()));
        assertEquals(200, retry(admin, RETRY_DEAL, deal.getId()));
        assertEquals(ref, transfers.get(0).get("reference"));
        assertEquals(TransferStatus.PENDING, reload(deal).getTransferStatus());
    }

    @Test
    void aTransferInFlightOrDoneCannotBeSentAgain() throws Exception {
        payForDeal();
        assertEquals(400, retry(admin, RETRY_DEAL, deal.getId()));
        webhook("transfer.success", reload(deal).getTransferReference());
        assertEquals(400, retry(admin, RETRY_DEAL, deal.getId()));
        assertEquals(1, transfers.size());
    }

    @Test
    void aTransferStuckPendingCanBeRetried() throws Exception {
        payForDeal();
        Deal d = reload(deal);
        d.setTransferAttemptedAt(LocalDateTime.now().minusMinutes(16));
        deals.save(d);
        assertEquals(200, retry(admin, RETRY_DEAL, deal.getId()));
        assertEquals(2, transfers.size());
        assertEquals(transfers.get(0).get("reference"), transfers.get(1).get("reference"));
    }

    @Test
    void aDealMarkedDisbursedBeforeTrackingIsNeverResent() throws Exception {
        deal.setStatus(DealStatus.ACTIVE);
        deal.setDisbursed(true);
        deals.save(deal);
        assertEquals(400, retry(admin, RETRY_DEAL, deal.getId()));
        assertTrue(transfers.isEmpty());
    }

    @Test
    void aRepaymentTransferFollowsTheSameStates() throws Exception {
        Repayment r = payRepayment();
        assertEquals(RepaymentStatus.COLLECTED, r.getStatus());
        assertEquals(TransferStatus.PENDING, r.getTransferStatus());
        assertNull(r.getTransferredAt());
        assertTrue(r.getTransferReference().matches("[a-z0-9_-]{16,50}"), r.getTransferReference());
        webhook("transfer.success", r.getTransferReference());
        assertEquals(TransferStatus.SUCCESS, reload(r).getTransferStatus());
        assertNotNull(reload(r).getTransferredAt());
    }

    @Test
    void aFailedRepaymentTransferCanBeRetried() throws Exception {
        transfersFail = true;
        Repayment r = payRepayment();
        assertEquals(RepaymentStatus.COLLECTED, r.getStatus());
        assertEquals(TransferStatus.FAILED, r.getTransferStatus());
        transfersFail = false;
        assertEquals(200, retry(admin, RETRY_REPAYMENT, r.getId()));
        assertEquals(r.getTransferReference(), transfers.get(0).get("reference"));
    }

    @Test
    void anUnpaidRepaymentHasNothingToTransfer() throws Exception {
        Repayment r = instalment(LocalDate.now().plusMonths(1));
        assertEquals(400, retry(admin, RETRY_REPAYMENT, r.getId()));
        assertTrue(transfers.isEmpty());
    }

    @Test
    void repaymentsAreMissedOnlyAfterThreeDaysGrace() {
        Repayment inGrace = instalment(LocalDate.now().minusDays(3));
        Repayment late = instalment(LocalDate.now().minusDays(4));
        repaymentService.markMissedRepayments();
        repaymentService.markMissedRepayments();
        assertEquals(RepaymentStatus.PENDING, reload(inGrace).getStatus());
        assertEquals(RepaymentStatus.MISSED, reload(late).getStatus());
        assertEquals(1, notified(owner, NotificationType.REPAYMENT_MISSED));
        assertEquals(1, notified(investor, NotificationType.REPAYMENT_MISSED));
    }

    @Test
    void suspensionAndRejectionUseTheirOwnNotificationTypes() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put("/api/admin/users/{id}/suspend", stranger.getId()).header("Authorization", bearer(admin)));
        assertEquals(1, notified(stranger, NotificationType.ACCOUNT_SUSPENDED));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put("/api/admin/pitches/{id}/reject", deal.getPitch().getId()).header("Authorization", bearer(admin)));
        assertEquals(1, notified(owner, NotificationType.PITCH_REJECTED));
    }
}

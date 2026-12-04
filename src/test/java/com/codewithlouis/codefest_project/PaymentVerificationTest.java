package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.repository.RepaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentVerificationTest extends PaystackTestSupport {

    @Autowired private RepaymentRepository repayments;

    private int verify(User user, Deal d, String reference) throws Exception {
        Object body = reference == null ? null : Map.of("reference", reference);
        return postAs(user, "/api/deals/{id}/verify-payment", body, d.getId())
                .andReturn().getResponse().getStatus();
    }

    private void assertUnpaid(Deal d) {
        assertEquals(DealStatus.PAYMENT_PENDING, reload(d).getStatus());
        assertEquals(0.0, raised(d));
        assertTrue(transfers.isEmpty());
    }

    @Test
    void aCorrectPaymentActivatesTheDeal() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        assertEquals(200, verify(investor, deal, ref));
        assertEquals(DealStatus.ACTIVE, reload(deal).getStatus());
        assertEquals(500.0, raised(deal));
    }

    @Test
    void aReferenceNotIssuedForThisDealIsRefused() throws Exception {
        startPayment(deal);
        charged("SOMEONE-ELSES-PAYMENT", 50500, "GHS");
        assertEquals(400, verify(investor, deal, "SOMEONE-ELSES-PAYMENT"));
        assertUnpaid(deal);
    }

    @Test
    void oneChargeCannotActivateTwoDeals() throws Exception {
        Deal second = payableDeal();
        String ref = startPayment(deal);
        startPayment(second);
        charged(ref, 50500, "GHS");
        assertEquals(200, verify(investor, deal, ref));
        assertEquals(400, verify(investor, second, ref));
        assertEquals(DealStatus.PAYMENT_PENDING, reload(second).getStatus());
    }

    @Test
    void aShortPaymentIsRefused() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50499, "GHS");
        assertEquals(400, verify(investor, deal, ref));
        assertUnpaid(deal);
    }

    @Test
    void anotherCurrencyIsRefused() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "NGN");
        assertEquals(400, verify(investor, deal, ref));
        assertUnpaid(deal);
    }

    @Test
    void aStrangerCannotVerify() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        assertEquals(403, verify(stranger, deal, ref));
        assertUnpaid(deal);
    }

    @Test
    void anEarlierReferenceStillCountsAfterPayIsTappedTwice() throws Exception {
        String first = startPayment(deal);
        startPayment(deal);
        charged(first, 50500, "GHS");
        assertEquals(200, verify(investor, deal, null));
        assertEquals(DealStatus.ACTIVE, reload(deal).getStatus());
        assertEquals(first, reload(deal).getPaystackRef());
    }

    @Test
    void onlyADealAwaitingPaymentCanBePaid() throws Exception {
        for (DealStatus state : new DealStatus[]{DealStatus.ACTIVE, DealStatus.CANCELLED,
                DealStatus.PENDING_SIGNATURES}) {
            deal.setStatus(state);
            deals.save(deal);
            postAs(investor, "/api/deals/{id}/pay", null, deal.getId()).andExpect(status().isBadRequest());
        }
    }

    @Test
    void anUnsignedOrForgedWebhookChangesNothing() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        assertEquals(401, webhook("charge.success", Map.of("reference", ref), null));
        assertEquals(401, webhook("charge.success", Map.of("reference", ref), "wrong-key"));
        assertUnpaid(deal);
    }

    @Test
    void aRepeatedWebhookMovesMoneyOnce() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        assertEquals(200, webhook("charge.success", ref));
        assertEquals(200, webhook("charge.success", ref));
        assertEquals(500.0, raised(deal));
        assertEquals(1, transfers.size());
    }

    @Test
    void webhookAndVerifyAtTheSameTimeMoveMoneyOnce() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        Future<Integer> hook = pool.submit(() -> { go.await(); return webhook("charge.success", ref); });
        Future<Integer> app = pool.submit(() -> { go.await(); return verify(investor, deal, ref); });
        go.countDown();
        assertEquals(200, hook.get(20, TimeUnit.SECONDS));
        assertEquals(200, app.get(20, TimeUnit.SECONDS));
        pool.shutdown();
        assertEquals(500.0, raised(deal));
        assertEquals(1, transfers.size());
    }

    private void terms(ReturnType type, Double value, Integer months) {
        Bid bid = deal.getBid();
        bid.setReturnType(type);
        bid.setReturnValue(value);
        bid.setTimelineMonths(months);
        bids.save(bid);
    }

    @Test
    void anEquityDealWithoutATimelineActivates() throws Exception {
        terms(ReturnType.EQUITY, 10.0, null);
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        assertEquals(200, verify(investor, deal, ref));
        assertEquals(DealStatus.ACTIVE, reload(deal).getStatus());
        assertEquals(0, repayments.count());
    }

    @Test
    void aRevenueShareThatWouldRepayNothingCannotBePaid() throws Exception {
        Pitch pitch = pitches.findById(deal.getPitch().getId()).orElseThrow();
        pitch.setMonthlyIncome(0.0);
        pitches.save(pitch);
        terms(ReturnType.REVENUE_SHARE, 10.0, 5);
        postAs(investor, "/api/deals/{id}/pay", null, deal.getId()).andExpect(status().isBadRequest());
    }

    private Repayment instalment() {
        deal.setStatus(DealStatus.ACTIVE);
        deals.save(deal);
        Repayment r = new Repayment();
        r.setDeal(deal);
        r.setAmount(110.0);
        r.setDueDate(LocalDate.now().plusMonths(1));
        r.setInstallmentNumber(1);
        return repayments.save(r);
    }

    @Test
    void aRepaymentNeedsItsOwnFullPaymentFromAParty() throws Exception {
        Repayment r = instalment();
        String path = "/api/deals/{d}/repayments/{r}/";
        String response = postAs(owner, path + "pay", null, deal.getId(), r.getId())
                .andReturn().getResponse().getContentAsString();
        String ref = json.readTree(response).get("reference").asText();

        charged("OTHER", 11000, "GHS");
        postAs(owner, path + "verify-payment", Map.of("reference", "OTHER"), deal.getId(), r.getId())
                .andExpect(status().isBadRequest());
        charged(ref, 1, "GHS");
        postAs(owner, path + "verify-payment", Map.of("reference", ref), deal.getId(), r.getId())
                .andExpect(status().isBadRequest());
        charged(ref, 11000, "GHS");
        postAs(stranger, path + "verify-payment", Map.of("reference", ref), deal.getId(), r.getId())
                .andExpect(status().isForbidden());
        assertEquals(RepaymentStatus.PENDING, repayments.findById(r.getId()).orElseThrow().getStatus());

        postAs(owner, path + "verify-payment", Map.of("reference", ref), deal.getId(), r.getId())
                .andExpect(status().isOk());
        assertEquals(200, webhook("charge.success", ref));
        assertEquals(RepaymentStatus.COLLECTED, repayments.findById(r.getId()).orElseThrow().getStatus());
        assertEquals(1, transfers.size());
    }
}

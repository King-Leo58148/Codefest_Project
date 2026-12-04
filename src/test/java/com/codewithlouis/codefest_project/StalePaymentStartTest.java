package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.repository.RepaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Opening a checkout takes a round trip to Paystack. A payment confirmed during that round trip
 * (by the webhook or by verify-payment for an earlier reference) must survive it.
 */
class StalePaymentStartTest extends PaystackTestSupport {

    @Autowired private RepaymentRepository repayments;

    /** The work runs as a separate request on its own thread, and is finished before Paystack answers. */
    private void confirmWhilePaystackIsAsked(Callable<?> work) {
        duringNextInitialize = () -> {
            ExecutorService other = Executors.newSingleThreadExecutor();
            try {
                return other.submit(work).get(20, TimeUnit.SECONDS);
            } finally {
                other.shutdown();
            }
        };
    }

    private int pay(User user, String path, Object... vars) throws Exception {
        return postAs(user, path, null, vars).andReturn().getResponse().getStatus();
    }

    @Test
    void aSecondPayTapCannotUndoAnActivationThatLandsWhilePaystackIsAsked() throws Exception {
        String first = startPayment(deal);
        charged(first, 50500, "GHS");
        confirmWhilePaystackIsAsked(() -> webhook("charge.success", first));

        Thread.sleep(2); // references are time based
        int secondTap = pay(investor, "/api/deals/{id}/pay", deal.getId());

        assertEquals(DealStatus.ACTIVE, reload(deal).getStatus());
        postAs(investor, "/api/deals/{id}/verify-payment", null, deal.getId());
        webhook("charge.success", first);

        assertEquals(DealStatus.ACTIVE, reload(deal).getStatus());
        assertEquals(5, repayments.findByDealId(deal.getId()).size());
        assertEquals(500.0, raised(deal));
        assertEquals(1, transfers.size());
        assertEquals(first, reload(deal).getPaystackRef());
        assertEquals(400, secondTap);
    }

    @Test
    void aSecondPayTapCannotUndoACollectionThatLandsWhilePaystackIsAsked() throws Exception {
        deal.setStatus(DealStatus.ACTIVE);
        deals.save(deal);
        Repayment r = new Repayment();
        r.setDeal(deal);
        r.setAmount(110.0);
        r.setDueDate(LocalDate.now().plusMonths(1));
        r.setInstallmentNumber(1);
        r = repayments.save(r);
        String path = "/api/deals/{d}/repayments/{r}/";

        String response = postAs(owner, path + "pay", null, deal.getId(), r.getId())
                .andReturn().getResponse().getContentAsString();
        String first = json.readTree(response).get("reference").asText();
        charged(first, 11000, "GHS");
        confirmWhilePaystackIsAsked(() -> webhook("charge.success", first));

        Thread.sleep(2); // references are time based
        int secondTap = pay(owner, path + "pay", deal.getId(), r.getId());

        assertEquals(RepaymentStatus.COLLECTED, repayments.findById(r.getId()).orElseThrow().getStatus());
        postAs(owner, path + "verify-payment", null, deal.getId(), r.getId());
        webhook("charge.success", first);

        Repayment after = repayments.findById(r.getId()).orElseThrow();
        assertEquals(RepaymentStatus.COLLECTED, after.getStatus());
        assertEquals(first, after.getPaystackRef());
        assertNotNull(after.getTransferReference());
        assertEquals(1, transfers.size());
        assertEquals(400, secondTap);
    }
}

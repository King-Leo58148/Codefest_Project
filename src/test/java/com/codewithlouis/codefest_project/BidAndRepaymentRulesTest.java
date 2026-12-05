package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.repository.RepaymentRepository;
import com.codewithlouis.codefest_project.services.RepaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class BidAndRepaymentRulesTest extends PaystackTestSupport {

    @Autowired private RepaymentRepository repayments;
    @Autowired private RepaymentService repaymentService;

    private Pitch open;
    private Bid first, second;

    @BeforeEach
    void openPitch() {
        open = pitch(owner);
        first = bid(open, investor);
        second = bid(open, stranger);
    }

    private Map<String, Object> terms(Object amount, String type, Object value, Object months) {
        Map<String, Object> body = new HashMap<>();
        body.put("amount", amount);
        body.put("returnType", type);
        body.put("returnValue", value);
        body.put("timelineMonths", months);
        return body;
    }

    private int placeBid(Map<String, Object> body) throws Exception {
        return postAs(investor, "/api/pitches/{id}/bids", body, open.getId()).andReturn().getResponse().getStatus();
    }

    private int putAs(User user, String path, Object body, Object... vars) throws Exception {
        var request = put(path, vars).header("Authorization", bearer(user));
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private int accept(User user, Bid b) throws Exception {
        return putAs(user, "/api/bids/{id}/accept", null, b.getId());
    }

    private int counter(User user, Bid b, double amount) throws Exception {
        return putAs(user, "/api/bids/{id}/counter", terms(amount, "FIXED", 50, 5), b.getId());
    }

    private Bid reload(Bid b) {
        return bids.findById(b.getId()).orElseThrow();
    }

    private long dealsOnOpenPitch() {
        return deals.findAll().stream().filter(d -> d.getPitch().getId().equals(open.getId())).count();
    }

    @Test
    void unusableTermsAreRejectedWhenTheBidIsMade() throws Exception {
        long before = bids.count();
        assertEquals(400, placeBid(terms(0, "FIXED", 50, 5)));
        assertEquals(400, placeBid(terms(-10, "FIXED", 50, 5)));
        assertEquals(400, placeBid(terms(500, "FIXED", 50, null)));
        assertEquals(400, placeBid(terms(500, "FIXED", 50, 0)));
        assertEquals(400, placeBid(terms(500, "FIXED", null, 5)));
        assertEquals(400, placeBid(terms(500, "REVENUE_SHARE", 101, 5)));
        assertEquals(400, placeBid(terms(500, "EQUITY", null, null)));
        assertEquals(before, bids.count());
        assertEquals(200, placeBid(terms(500, "EQUITY", 10, null)));
        assertEquals(200, placeBid(terms(500, "FIXED", 50, 5)));
    }

    /** A business that declares no income: a share of it would repay nothing. */
    private void noIncome() {
        Pitch p = pitches.findById(open.getId()).orElseThrow();
        p.setMonthlyIncome(0.0);
        pitches.save(p);
    }

    @Test
    void aRevenueShareBidOnAPitchWithNoIncomeIsRefused() throws Exception {
        noIncome();
        long before = bids.count();
        assertEquals(400, placeBid(terms(500, "REVENUE_SHARE", 10, 5)));
        assertEquals(before, bids.count());
        assertEquals(200, placeBid(terms(500, "EQUITY", 10, null)));
        assertEquals(200, placeBid(terms(500, "FIXED", 50, 5)));
    }

    @Test
    void aCounterToARevenueShareOnAPitchWithNoIncomeIsRefused() throws Exception {
        noIncome();
        assertEquals(400, putAs(owner, "/api/bids/{id}/counter", terms(700, "REVENUE_SHARE", 10, 5), first.getId()));
        assertEquals(ReturnType.FIXED, reload(first).getReturnType());
        assertEquals(500.0, reload(first).getAmount());
        assertEquals(200, putAs(owner, "/api/bids/{id}/counter", terms(700, "EQUITY", 10, null), first.getId()));
        assertEquals(200, putAs(investor, "/api/bids/{id}/counter", terms(600, "FIXED", 50, 5), first.getId()));
    }

    @Test
    void aRevenueShareOnAPitchWithNoIncomeCannotBeAccepted() throws Exception {
        second.setReturnType(ReturnType.REVENUE_SHARE);
        second.setReturnValue(10.0);
        bids.save(second); // offered while the business still declared an income
        noIncome();
        assertEquals(400, accept(owner, second));
        assertEquals(0, dealsOnOpenPitch());
        assertEquals(BidStatus.PENDING, reload(first).getStatus());
        assertEquals(200, accept(owner, first));
        assertEquals(1, dealsOnOpenPitch());
    }

    @Test
    void anOldBidWithoutATimelineCannotBePaidFor() throws Exception {
        Bid bad = deal.getBid();
        bad.setTimelineMonths(null);
        bids.save(bad);
        assertEquals(400, postAs(investor, "/api/deals/{id}/pay", null, deal.getId()).andReturn().getResponse().getStatus());
    }

    @Test
    void settledBidsCannotBeCountered() throws Exception {
        for (BidStatus settled : new BidStatus[]{BidStatus.ACCEPTED, BidStatus.REJECTED}) {
            first.setStatus(settled);
            bids.save(first);
            assertEquals(400, counter(owner, first, 900));
            assertEquals(500.0, reload(first).getAmount());
        }
    }

    @Test
    void whoeverMadeTheLastOfferCannotAcceptIt() throws Exception {
        assertEquals(403, accept(investor, first));
        assertEquals(200, counter(owner, first, 700));
        assertEquals(403, accept(owner, first));
        assertEquals(200, accept(investor, first));
        assertEquals(700.0, reload(first).getAmount());
        assertEquals(1, dealsOnOpenPitch());
    }

    @Test
    void acceptingOneBidClosesTheOthersAndLeavesThePitchUnfunded() throws Exception {
        assertEquals(200, accept(owner, first));
        assertEquals(BidStatus.REJECTED, reload(second).getStatus());
        assertEquals(PitchStatus.LIVE, pitches.findById(open.getId()).orElseThrow().getStatus());
        assertEquals(400, accept(owner, first));
        assertEquals(400, placeBid(terms(500, "FIXED", 50, 5)));
        assertEquals(1, dealsOnOpenPitch());
    }

    @Test
    void twoAcceptsAtOnceMakeOneDeal() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (Bid b : new Bid[]{first, second}) {
            results.add(pool.submit(() -> { go.await(); return accept(owner, b); }));
        }
        go.countDown();
        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> result : results) codes.add(result.get(20, TimeUnit.SECONDS));
        pool.shutdown();
        Collections.sort(codes);
        assertEquals(List.of(200, 400), codes);
        assertEquals(1, dealsOnOpenPitch());
    }

    @Test
    void thePitchIsFundedOnceThePaymentIsConfirmed() throws Exception {
        String ref = startPayment(deal);
        charged(ref, 50500, "GHS");
        webhook("charge.success", ref);
        assertEquals(PitchStatus.FUNDED, pitches.findById(deal.getPitch().getId()).orElseThrow().getStatus());
    }

    private Repayment instalment(Deal d, int number) {
        Repayment r = new Repayment();
        r.setDeal(d);
        r.setAmount(110.0);
        r.setDueDate(LocalDate.now().plusMonths(number));
        r.setInstallmentNumber(number);
        return repayments.save(r);
    }

    private Deal activeDeal() {
        deal.setStatus(DealStatus.ACTIVE);
        return deals.save(deal);
    }

    @Test
    void theOwnerCannotChooseTheRepaymentAmount() throws Exception {
        Repayment r = instalment(activeDeal(), 1);
        assertEquals(200, postAs(owner, "/api/deals/{id}/repay", Map.of("amount", 0.01, "repaymentId", r.getId()),
                deal.getId()).andReturn().getResponse().getStatus());
        assertEquals(110.0, repayments.findById(r.getId()).orElseThrow().getAmount());
        postAs(owner, "/api/deals/{id}/repay", Map.of("amount", 0.01), deal.getId());
        assertEquals(110.0, repayments.findById(r.getId()).orElseThrow().getAmount());
    }

    @Test
    void anotherDealsRepaymentIsRefused() throws Exception {
        instalment(activeDeal(), 1);
        Deal other = payableDeal();
        Repayment foreign = instalment(other, 1);
        assertEquals(400, postAs(owner, "/api/deals/{id}/repay", Map.of("repaymentId", foreign.getId()),
                deal.getId()).andReturn().getResponse().getStatus());
    }

    @Test
    void nothingIsInventedWhenNothingIsDue() throws Exception {
        activeDeal();
        assertEquals(400, postAs(owner, "/api/deals/{id}/repay", null, deal.getId()).andReturn().getResponse().getStatus());
        assertEquals(0, repayments.count());
    }

    @Test
    void fixedInstalmentsAddUpToExactlyPrincipalPlusReturn() {
        Bid terms = deal.getBid();
        terms.setAmount(100.0);
        terms.setReturnValue(0.01);
        terms.setTimelineMonths(3);
        bids.save(terms);
        List<Repayment> schedule = repaymentService.generateRepaymentSchedule(reload(deal));
        assertEquals(3, schedule.size());
        assertEquals(10001, schedule.stream().mapToLong(r -> Math.round(r.getAmount() * 100)).sum());
    }
}

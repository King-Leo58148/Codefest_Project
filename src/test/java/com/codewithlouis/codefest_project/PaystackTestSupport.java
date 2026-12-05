package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Stands in for Paystack: the only thing faked is the HTTP call leaving the application. */
public abstract class PaystackTestSupport extends ApiTestSupport {

    @MockitoBean protected RestTemplate paystackHttp;
    @Autowired protected ObjectMapper json;

    /** reference -> what Paystack's verify endpoint reports */
    protected final Map<String, Map<String, Object>> charges = new ConcurrentHashMap<>();
    /** bodies of every transfer request */
    protected final List<Map<String, Object>> transfers = new CopyOnWriteArrayList<>();
    protected volatile boolean transfersFail;
    /** Runs once, while the next checkout is being opened at Paystack (before its answer returns). */
    protected volatile java.util.concurrent.Callable<?> duringNextInitialize;

    protected User owner, investor, stranger, admin;
    protected Deal deal;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void fakePaystack() {
        charges.clear();
        transfers.clear();
        transfersFail = false;
        duringNextInitialize = null;
        when(paystackHttp.exchange(anyString(), any(HttpMethod.class), any(HttpEntity.class), eq(Map.class)))
                .thenAnswer(call -> {
                    String url = call.getArgument(0);
                    Map<String, Object> body = (Map<String, Object>) ((HttpEntity<?>) call.getArgument(2)).getBody();
                    Map<String, Object> data;
                    if (url.endsWith("/transaction/initialize")) {
                        java.util.concurrent.Callable<?> during = duringNextInitialize;
                        duringNextInitialize = null;
                        if (during != null) during.call();
                        data = Map.of("reference", body.get("reference"), "authorization_url", "https://pay.test");
                    } else if (url.contains("/transaction/verify/")) {
                        String reference = url.substring(url.lastIndexOf('/') + 1);
                        data = charges.getOrDefault(reference, Map.of("status", "abandoned", "reference", reference));
                    } else if (url.endsWith("/transferrecipient")) {
                        data = Map.of("recipient_code", "RCP_test");
                    } else {
                        if (transfersFail) throw new org.springframework.web.client.RestClientException("down");
                        transfers.add(body);
                        data = Map.of("status", "pending");
                    }
                    return new ResponseEntity<>(Map.of("status", true, "data", data), HttpStatus.OK);
                });
        owner = user("Owner", Role.OWNER);
        investor = user("Investor", Role.INVESTOR);
        stranger = user("Stranger", Role.INVESTOR);
        admin = user("Admin", Role.ADMIN);
        deal = payableDeal();
    }

    /** A signed deal for GHS 500, so the investor owes 505.00 (1% fee). */
    protected Deal payableDeal() {
        Deal d = deal(bid(pitch(owner), investor));
        d.setStatus(DealStatus.PAYMENT_PENDING);
        d.setOwnerSigned(true);
        d.setInvestorSigned(true);
        d.setMfiApproved(true);
        return deals.save(d);
    }

    protected void charged(String reference, long pesewas, String currency) {
        charges.put(reference, Map.of("status", "success", "reference", reference,
                "amount", pesewas, "currency", currency));
    }

    protected ResultActions postAs(User user, String path, Object body, Object... vars) throws Exception {
        var request = post(path, vars).header("Authorization", bearer(user));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    /** Starts a payment as the investor and returns the issued reference. */
    protected String startPayment(Deal d) throws Exception {
        Thread.sleep(2); // references are time based
        String response = postAs(investor, "/api/deals/{id}/pay", null, d.getId())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("reference").asText();
    }

    protected int webhook(String event, Map<String, Object> data, String signingKey) throws Exception {
        byte[] body = json.writeValueAsBytes(Map.of("event", event, "data", data));
        var request = post("/api/deals/webhook/paystack").contentType(MediaType.APPLICATION_JSON).content(body);
        if (signingKey != null) {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(signingKey.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            request.header("x-paystack-signature", HexFormat.of().formatHex(mac.doFinal(body)));
        }
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    protected int webhook(String event, String reference) throws Exception {
        return webhook(event, Map.of("reference", reference), "sk_test_dummy");
    }

    protected Deal reload(Deal d) {
        return deals.findById(d.getId()).orElseThrow();
    }

    protected double raised(Deal d) {
        return pitches.findById(d.getPitch().getId()).orElseThrow().getAmountRaised();
    }
}

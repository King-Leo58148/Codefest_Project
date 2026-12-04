package com.codewithlouis.codefest_project.services;

import com.codewithlouis.codefest_project.exceptions.BusinessRuleException;
import com.codewithlouis.codefest_project.model.Deal;
import com.codewithlouis.codefest_project.model.DealStatus;
import com.codewithlouis.codefest_project.model.Repayment;
import com.codewithlouis.codefest_project.model.RepaymentStatus;
import com.codewithlouis.codefest_project.repository.DealRepository;
import lombok.RequiredArgsConstructor;
import com.codewithlouis.codefest_project.model.PaymentReference;
import com.codewithlouis.codefest_project.model.Bid;
import com.codewithlouis.codefest_project.model.ReturnType;
import com.codewithlouis.codefest_project.repository.PaymentReferenceRepository;
import org.springframework.web.client.HttpClientErrorException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.*;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PaystackService {

    @Value("${paystack.secret-key}")
    private String secretKey;

    @Value("${paystack.base-url}")
    private String baseUrl;

    private final RestTemplate restTemplate;
    private final DealRepository dealRepository;
    private final PaymentReferenceRepository paymentReferences;

    // Step 1 - initialize payment, returns authorization URL.
    public Map<String, Object> initializePayment(Deal deal) {
        if (deal.getStatus() != DealStatus.PAYMENT_PENDING) {
            throw new BusinessRuleException("Deal is not ready for payment");
        }

        // refuse unusable terms before any money moves
        Bid bid = deal.getBid();
        if (bid.getReturnType() != ReturnType.EQUITY && (bid.getReturnValue() == null
                || bid.getTimelineMonths() == null || bid.getTimelineMonths() < 1)) {
            throw new BusinessRuleException("This deal has no repayment terms. Please negotiate a new bid.");
        }

        // kept for deals agreed before bidding applied the same rule
        RevenueShare.requireRepaysSomething(bid.getReturnType(), bid.getReturnValue(),
                deal.getPitch().getMonthlyIncome());

        double dealAmount = deal.getBid().getAmount();
        double platformFee = calculatePlatformFee(dealAmount);
        double totalAmount = dealAmount + platformFee;

        long amountInPesewas = toPesewas(totalAmount);

        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + secretKey);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = new HashMap<>();
        body.put("email", deal.getInvestor().getEmail());
        body.put("amount", amountInPesewas);
        body.put("currency", "GHS");
        body.put("reference", "NKOSO-DEAL-" + deal.getId() + "-" + System.currentTimeMillis());
        body.put("metadata", Map.of(
                "deal_id", deal.getId(),
                "investor", deal.getInvestor().getName(),
                "business", deal.getPitch().getBusinessName(),
                "platform_fee", platformFee
        ));

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        ResponseEntity<Map> response = restTemplate.exchange(
                baseUrl + "/transaction/initialize",
                HttpMethod.POST,
                request,
                Map.class
        );

        Map<String, Object> responseData = (Map<String, Object>) response.getBody().get("data");

        String reference = (String) responseData.get("reference");
        paymentReferences.save(new PaymentReference(reference, deal.getId(), null, amountInPesewas));
        // `deal` was read before the round trip to Paystack and may be stale by now (the webhook or
        // verify-payment can have activated it meanwhile), so it is never saved back whole.
        if (dealRepository.recordCheckoutWhileAwaitingPayment(deal.getId(), reference, platformFee, dealAmount) == 0) {
            throw new BusinessRuleException("This deal is no longer awaiting payment. Please refresh.");
        }

        return responseData;
    }

    public Map<String, Object> initializeRepayment(Repayment repayment) {
        if (repayment.getStatus() == RepaymentStatus.COLLECTED) {
            throw new BusinessRuleException("This repayment has already been paid");
        }

        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + secretKey);
        headers.setContentType(MediaType.APPLICATION_JSON);

        String reference = "NKOSO-REPAY-" + repayment.getId() + "-" + System.currentTimeMillis();
        Map<String, Object> body = new HashMap<>();
        body.put("email", repayment.getDeal().getOwner().getEmail());
        body.put("amount", toPesewas(repayment.getAmount()));
        body.put("currency", "GHS");
        body.put("reference", reference);
        body.put("metadata", Map.of(
                "deal_id", repayment.getDeal().getId(),
                "repayment_id", repayment.getId(),
                "business", repayment.getDeal().getPitch().getBusinessName(),
                "investor", repayment.getDeal().getInvestor().getName()
        ));

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        ResponseEntity<Map> response = restTemplate.exchange(
                baseUrl + "/transaction/initialize",
                HttpMethod.POST,
                request,
                Map.class
        );

        Map<String, Object> responseData = (Map<String, Object>) response.getBody().get("data");
        paymentReferences.save(new PaymentReference((String) responseData.get("reference"),
                repayment.getDeal().getId(), repayment.getId(), toPesewas(repayment.getAmount())));
        return responseData;
    }

    /** What Paystack reports about one charge. */
    public record ChargeResult(boolean success, long amountPesewas, String currency, String reference) {
    }

    // Step 2 - verify payment after investor pays.
    public ChargeResult fetchCharge(String reference) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + secretKey);

        ResponseEntity<Map> response = restTemplate.exchange(
                baseUrl + "/transaction/verify/" + reference,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                Map.class
        );

        Map<String, Object> data = (Map<String, Object>) response.getBody().get("data");
        Object amount = data.get("amount");
        return new ChargeResult(
                "success".equals(data.get("status")),
                amount instanceof Number number ? number.longValue() : 0,
                (String) data.get("currency"),
                (String) data.get("reference"));
    }

    /** True only if this exact charge succeeded, in cedis, for at least what was asked. */
    public boolean isPaid(PaymentReference expected) {
        ChargeResult charge;
        try {
            charge = fetchCharge(expected.getReference());
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.BadRequest e) {
            return false; // Paystack does not know the reference: checkout never started
        }
        return charge.success()
                && expected.getReference().equals(charge.reference())
                && "GHS".equals(charge.currency())
                && charge.amountPesewas() >= expected.getAmountPesewas();
    }

    /** Every charge issued for the investment, including ones made before references were recorded. */
    public List<PaymentReference> referencesFor(Deal deal) {
        List<PaymentReference> issued = new ArrayList<>(
                paymentReferences.findByDealIdAndRepaymentIdIsNullOrderByIdDesc(deal.getId()));
        String legacy = deal.getPaystackRef();
        if (legacy != null && issued.stream().noneMatch(r -> r.getReference().equals(legacy))) {
            double amount = deal.getBid().getAmount();
            issued.add(new PaymentReference(legacy, deal.getId(), null,
                    toPesewas(amount + calculatePlatformFee(amount))));
        }
        return issued;
    }

    public List<PaymentReference> referencesFor(Repayment repayment) {
        List<PaymentReference> issued = new ArrayList<>(
                paymentReferences.findByRepaymentIdOrderByIdDesc(repayment.getId()));
        String legacy = repayment.getPaystackRef();
        if (legacy != null && issued.stream().noneMatch(r -> r.getReference().equals(legacy))) {
            issued.add(new PaymentReference(legacy, repayment.getDeal().getId(), repayment.getId(),
                    toPesewas(repayment.getAmount())));
        }
        return issued;
    }

    public Optional<PaymentReference> findReference(String reference) {
        return paymentReferences.findByReference(reference);
    }

    /**
     * The issued charge that has actually been paid. A reference supplied by a client
     * only narrows the choice: one that was not issued here is refused.
     */
    public PaymentReference requirePaid(List<PaymentReference> issued, String suppliedByClient) {
        List<PaymentReference> candidates = issued;
        if (suppliedByClient != null && !suppliedByClient.isBlank()) {
            candidates = issued.stream().filter(r -> r.getReference().equals(suppliedByClient)).toList();
            if (candidates.isEmpty()) {
                throw new BusinessRuleException("This payment reference was not issued for this payment");
            }
        }
        if (candidates.isEmpty()) {
            throw new BusinessRuleException("No payment reference found. Please initiate payment first.");
        }
        return candidates.stream().filter(this::isPaid).findFirst().orElseThrow(() -> new BusinessRuleException("Payment not confirmed by Paystack yet. If you completed checkout, please try again in a moment."));
    }

    /** Paystack signs the raw webhook body with HMAC-SHA512 of the secret key. */
    public boolean isValidSignature(byte[] rawBody, String signature) {
        if (rawBody == null || signature == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            String expected = HexFormat.of().formatHex(mac.doFinal(rawBody));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    signature.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public void disburseFunds(Deal deal, String transferReference) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + secretKey);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> recipientBody = new HashMap<>();
        recipientBody.put("type", "mobile_money");
        recipientBody.put("name", deal.getOwner().getName());
        recipientBody.put("account_number", deal.getOwner().getMomoNumber());
        recipientBody.put("bank_code", "MTN");
        recipientBody.put("currency", "GHS");

        HttpEntity<Map<String, Object>> recipientRequest = new HttpEntity<>(recipientBody, headers);

        ResponseEntity<Map> recipientResponse = restTemplate.exchange(
                baseUrl + "/transferrecipient",
                HttpMethod.POST,
                recipientRequest,
                Map.class
        );

        Map<String, Object> recipientData = (Map<String, Object>) recipientResponse.getBody().get("data");
        String recipientCode = (String) recipientData.get("recipient_code");

        double disburseAmount = deal.getNetDisbursementAmount() != null
                ? deal.getNetDisbursementAmount()
                : deal.getBid().getAmount();
        long amountInPesewas = toPesewas(disburseAmount);
        Map<String, Object> transferBody = new HashMap<>();
        transferBody.put("source", "balance");
        transferBody.put("amount", amountInPesewas);
        transferBody.put("recipient", recipientCode);
        transferBody.put("reason", "Nkoso deal disbursement - Deal #" + deal.getId());
        transferBody.put("reference", transferReference);

        HttpEntity<Map<String, Object>> transferRequest = new HttpEntity<>(transferBody, headers);

        restTemplate.exchange(
                baseUrl + "/transfer",
                HttpMethod.POST,
                transferRequest,
                Map.class
        );
    }

    public void disburseRepaymentToInvestor(Repayment repayment, String transferReference) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + secretKey);
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> recipientBody = new HashMap<>();
        recipientBody.put("type", "mobile_money");
        recipientBody.put("name", repayment.getDeal().getInvestor().getName());
        recipientBody.put("account_number", repayment.getDeal().getInvestor().getMomoNumber());
        recipientBody.put("bank_code", "MTN");
        recipientBody.put("currency", "GHS");

        ResponseEntity<Map> recipientResponse = restTemplate.exchange(
                baseUrl + "/transferrecipient",
                HttpMethod.POST,
                new HttpEntity<>(recipientBody, headers),
                Map.class
        );

        Map<String, Object> recipientData = (Map<String, Object>) recipientResponse.getBody().get("data");
        String recipientCode = (String) recipientData.get("recipient_code");

        Map<String, Object> transferBody = new HashMap<>();
        transferBody.put("source", "balance");
        transferBody.put("amount", toPesewas(repayment.getAmount()));
        transferBody.put("recipient", recipientCode);
        transferBody.put("reason", "Nkoso repayment - Deal #" + repayment.getDeal().getId());
        transferBody.put("reference", transferReference);

        restTemplate.exchange(
                baseUrl + "/transfer",
                HttpMethod.POST,
                new HttpEntity<>(transferBody, headers),
                Map.class
        );
    }

    public double calculatePlatformFee(double amount) {
        return Math.min(amount * 0.01, 100.0);
    }

    private long toPesewas(double amount) {
        return Math.round(amount * 100);
    }
}

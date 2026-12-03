package com.codewithlouis.codefest_project.controllers;

import com.codewithlouis.codefest_project.model.Deal;
import com.codewithlouis.codefest_project.model.Message;
import com.codewithlouis.codefest_project.model.Repayment;
import com.codewithlouis.codefest_project.services.DealService;
import com.codewithlouis.codefest_project.services.RepaymentService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import com.codewithlouis.codefest_project.services.PaystackService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/deals")
@RequiredArgsConstructor
public class DealController {

    private final DealService dealService;
    private final RepaymentService repaymentService;
    private final PaystackService paystackService;
    private final ObjectMapper objectMapper;

    @GetMapping("/{dealId}")
    public ResponseEntity<Deal> getDeal(@PathVariable Integer dealId) {
        return ResponseEntity.ok(dealService.getDeal(dealId));
    }

    @GetMapping("/mine")
    public ResponseEntity<List<Deal>> getMyDeals() {
        return ResponseEntity.ok(dealService.getMyDeals());
    }

    @PostMapping("/{dealId}/sign")
    public ResponseEntity<Deal> signDeal(@PathVariable Integer dealId) {
        return ResponseEntity.ok(dealService.signDeal(dealId));
    }

    @PostMapping("/{dealId}/messages")
    public ResponseEntity<Message> sendMessage(
            @PathVariable Integer dealId,
            @RequestBody MessageRequest request) {
        return ResponseEntity.ok(dealService.sendMessage(dealId, request.getContent()));
    }

    @GetMapping("/{dealId}/messages")
    public ResponseEntity<List<Message>> getMessages(@PathVariable Integer dealId) {
        return ResponseEntity.ok(dealService.getMessages(dealId));
    }

    @GetMapping("/{dealId}/chat-status")
    public ResponseEntity<Map<String, Object>> getChatStatus(@PathVariable Integer dealId) {
        dealService.requireParty(dealId);
        return ResponseEntity.ok(dealService.getChatStatus(dealId));
    }

    @Data
    static class MessageRequest {
        private String content;
    }

    @PostMapping("/{dealId}/pay")
    public ResponseEntity<Map<String, Object>> initiatePayment(@PathVariable Integer dealId) {
        return ResponseEntity.ok(dealService.initiatePayment(dealId));
    }

    @Data
    static class VerifyPaymentRequest {
        private String reference;
    }

    @PostMapping("/{dealId}/verify-payment")
    public ResponseEntity<Deal> verifyPayment(
            @PathVariable Integer dealId,
            @RequestBody(required = false) VerifyPaymentRequest body) {
        String reference = (body != null) ? body.getReference() : null;
        return ResponseEntity.ok(dealService.verifyPayment(dealId, reference));
    }

    @PostMapping("/{dealId}/repay")
    public ResponseEntity<Map<String, Object>> initiateDirectRepayment(
            @PathVariable Integer dealId,
            @RequestBody(required = false) Map<String, Object> body) {
        Double amount = null;
        Integer repaymentId = null;
        if (body != null) {
            if (body.containsKey("amount") && body.get("amount") != null) {
                try {
                    amount = Double.valueOf(body.get("amount").toString());
                } catch (Exception ignored) {}
            }
            if (body.containsKey("repaymentId") && body.get("repaymentId") != null) {
                try {
                    repaymentId = Integer.valueOf(body.get("repaymentId").toString());
                } catch (Exception ignored) {}
            }
        }
        return ResponseEntity.ok(repaymentService.initiateDirectRepayment(dealId, amount, repaymentId));
    }

    @PostMapping("/{dealId}/repayments/{repaymentId}/pay")
    public ResponseEntity<Map<String, Object>> initiateRepaymentPayment(
            @PathVariable Integer dealId,
            @PathVariable Integer repaymentId) {
        return ResponseEntity.ok(repaymentService.initiateRepaymentPayment(dealId, repaymentId));
    }

    @PostMapping("/{dealId}/repayments/{repaymentId}/verify-payment")
    public ResponseEntity<Repayment> verifyRepaymentPayment(
            @PathVariable Integer dealId,
            @PathVariable Integer repaymentId,
            @RequestBody(required = false) VerifyPaymentRequest body) {
        dealService.requireParty(dealId);
        String reference = (body != null) ? body.getReference() : null;
        return ResponseEntity.ok(repaymentService.verifyRepaymentPayment(dealId, repaymentId, reference));
    }

    // Paystack calls this directly; it must be permitAll() in SecurityConfiguration.
    @PostMapping("/webhook/paystack")
    public ResponseEntity<Void> paystackWebhook(
            @RequestBody byte[] body,
            @RequestHeader(value = "x-paystack-signature", required = false) String signature) throws IOException {
        if (!paystackService.isValidSignature(body, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        dealService.handlePaystackWebhook(objectMapper.readValue(body, Map.class));
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{dealId}/repayments")
    public ResponseEntity<List<Repayment>> getRepayments(@PathVariable Integer dealId) {
        dealService.requireParty(dealId);
        return ResponseEntity.ok(repaymentService.getRepaymentSchedule(dealId));
    }
}

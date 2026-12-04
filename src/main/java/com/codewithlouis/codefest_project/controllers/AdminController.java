package com.codewithlouis.codefest_project.controllers;

import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.services.AdminService;
import com.codewithlouis.codefest_project.services.PitchService;
import com.codewithlouis.codefest_project.services.DealService;
import com.codewithlouis.codefest_project.services.TransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final PitchService pitchService;
    private final DealService dealService;
    private final TransferService transferService;
    private final com.codewithlouis.codefest_project.services.VerificationService verificationService;

    // USERS
    @GetMapping("/users")
    public ResponseEntity<List<User>> getAllUsers() {
        return ResponseEntity.ok(adminService.getAllUsers());
    }

    @PutMapping("/users/{userId}/suspend")
    public ResponseEntity<User> suspendUser(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminService.suspendUser(userId));
    }

    @PutMapping("/users/{userId}/unsuspend")
    public ResponseEntity<User> unsuspendUser(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminService.unsuspendUser(userId));
    }

    // PITCHES
    @GetMapping("/pitches")
    public ResponseEntity<List<Pitch>> getAllPitches() {
        return ResponseEntity.ok(adminService.getAllPitches());
    }

    @GetMapping("/pitches/pending")
    public ResponseEntity<List<Pitch>> getPendingPitches() {
        return ResponseEntity.ok(adminService.getPendingPitches());
    }

    @PutMapping("/pitches/{id}/approve")
    public ResponseEntity<Pitch> approvePitch(@PathVariable Integer id) {
        return ResponseEntity.ok(pitchService.approvePitch(id));
    }

    @PutMapping("/pitches/{id}/reject")
    public ResponseEntity<Pitch> rejectPitch(@PathVariable Integer id) {
        return ResponseEntity.ok(adminService.rejectPitch(id));
    }

    // DEALS
    @GetMapping("/deals")
    public ResponseEntity<List<Deal>> getAllDeals() {
        return ResponseEntity.ok(adminService.getAllDeals());
    }

    @GetMapping("/deals/pending-mfi")
    public ResponseEntity<List<Deal>> getPendingMfiDeals() {
        return ResponseEntity.ok(adminService.getDealsByStatus(DealStatus.PENDING_MFI));
    }

    @GetMapping("/deals/active")
    public ResponseEntity<List<Deal>> getActiveDeals() {
        return ResponseEntity.ok(adminService.getDealsByStatus(DealStatus.ACTIVE));
    }

    @PutMapping("/deals/{dealId}/approve-mfi")
    public ResponseEntity<Deal> approveMfi(@PathVariable Integer dealId) {
        return ResponseEntity.ok(dealService.approveMfi(dealId));
    }

    @PutMapping("/deals/{dealId}/reject-mfi")
    public ResponseEntity<Deal> rejectMfi(@PathVariable Integer dealId) {
        return ResponseEntity.ok(dealService.rejectMfi(dealId));
    }

    // TRANSFERS that failed or have been pending too long
    @PostMapping("/deals/{dealId}/retry-transfer")
    public ResponseEntity<Deal> retryDealTransfer(@PathVariable Integer dealId) {
        return ResponseEntity.ok(transferService.retryDeal(dealId));
    }

    @PostMapping("/repayments/{repaymentId}/retry-transfer")
    public ResponseEntity<Repayment> retryRepaymentTransfer(@PathVariable Integer repaymentId) {
        return ResponseEntity.ok(transferService.retryRepayment(repaymentId));
    }

    // GHANA CARD REVIEW
    @GetMapping("/verifications/ghana-card/pending")
    public ResponseEntity<List<com.codewithlouis.codefest_project.dto.PendingVerification>> pendingGhanaCards() {
        return ResponseEntity.ok(verificationService.pendingGhanaCards());
    }

    @PutMapping("/verifications/ghana-card/{userId}/approve")
    public ResponseEntity<Void> approveGhanaCard(@PathVariable Integer userId) {
        verificationService.reviewGhanaCard(userId, true);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/verifications/ghana-card/{userId}/reject")
    public ResponseEntity<Void> rejectGhanaCard(@PathVariable Integer userId) {
        verificationService.reviewGhanaCard(userId, false);
        return ResponseEntity.ok().build();
    }

    // REPAYMENTS
    @GetMapping("/repayments")
    public ResponseEntity<List<Repayment>> getAllRepayments() {
        return ResponseEntity.ok(adminService.getAllRepayments());
    }

    @GetMapping("/repayments/missed")
    public ResponseEntity<List<Repayment>> getMissedRepayments() {
        return ResponseEntity.ok(adminService.getMissedRepayments());
    }
}
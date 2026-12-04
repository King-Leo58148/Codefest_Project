package com.codewithlouis.codefest_project.services;

import com.codewithlouis.codefest_project.dto.PendingVerification;
import com.codewithlouis.codefest_project.dto.VerificationResponse;
import com.codewithlouis.codefest_project.exceptions.BusinessRuleException;
import com.codewithlouis.codefest_project.exceptions.NotFoundException;
import com.codewithlouis.codefest_project.model.GhanaCardStatus;
import com.codewithlouis.codefest_project.model.User;
import com.codewithlouis.codefest_project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** No identity provider is connected, so a person reviews every Ghana Card. */
@Service
@RequiredArgsConstructor
public class VerificationService {

    private final CloudinaryService cloudinaryService;
    private final UserRepository userRepository;

    public VerificationResponse verifyGhanaCard(String cardNumber, MultipartFile cardImage) {
        if (cardNumber == null || !cardNumber.matches("GHA-\\d{9}-\\d")) {
            return response(false, null, cardNumber, null, "Enter the card number as GHA-XXXXXXXXX-X");
        }

        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (user.isGhanaCardVerified() && cardNumber.equals(user.getGhanaCardNumber())) {
            return response(true, user.getGhanaCardStatus(), cardNumber, user.getGhanaCardImageUrl(),
                    "Ghana Card already verified");
        }

        String imageUrl = cloudinaryService.uploadImage(cardImage, "nkoso/ghana-cards");
        user.setGhanaCardNumber(cardNumber);
        user.setGhanaCardImageUrl(imageUrl);
        user.setGhanaCardVerified(false);
        user.setGhanaCardStatus(GhanaCardStatus.PENDING);
        userRepository.save(user);

        return response(false, GhanaCardStatus.PENDING, cardNumber, imageUrl,
                "Ghana Card submitted and pending review");
    }

    public List<PendingVerification> pendingGhanaCards() {
        return userRepository.findByGhanaCardStatus(GhanaCardStatus.PENDING).stream()
                .map(PendingVerification::of)
                .toList();
    }

    public void reviewGhanaCard(Integer userId, boolean approve) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
        if (user.getGhanaCardStatus() != GhanaCardStatus.PENDING) {
            throw new BusinessRuleException("This user has no Ghana Card awaiting review");
        }
        user.setGhanaCardStatus(approve ? GhanaCardStatus.APPROVED : GhanaCardStatus.REJECTED);
        user.setGhanaCardVerified(approve);
        userRepository.save(user);
    }

    private static VerificationResponse response(boolean verified, GhanaCardStatus status, String cardNumber,
                                                 String imageUrl, String message) {
        return VerificationResponse.builder()
                .verified(verified)
                .status(status)
                .cardNumber(cardNumber)
                .imageUrl(imageUrl)
                .message(message)
                .build();
    }
}

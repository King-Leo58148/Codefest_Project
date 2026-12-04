package com.codewithlouis.codefest_project.dto;

import com.codewithlouis.codefest_project.model.User;

/** What an admin needs in order to review a Ghana Card. */
public record PendingVerification(Integer userId, String name, String email, String cardNumber, String imageUrl) {
    public static PendingVerification of(User user) {
        return new PendingVerification(user.getId(), user.getName(), user.getEmail(),
                user.getGhanaCardNumber(), user.getGhanaCardImageUrl());
    }
}

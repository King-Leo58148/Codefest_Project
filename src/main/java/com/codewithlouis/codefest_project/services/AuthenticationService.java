package com.codewithlouis.codefest_project.services;

import com.codewithlouis.codefest_project.exceptions.NotFoundException;
import com.codewithlouis.codefest_project.exceptions.BusinessRuleException;
import com.codewithlouis.codefest_project.dto.LoginResponseDto;
import com.codewithlouis.codefest_project.dto.LoginUserDto;
import com.codewithlouis.codefest_project.dto.RegisterUserDto;
import com.codewithlouis.codefest_project.model.RefreshToken;
import com.codewithlouis.codefest_project.model.Role;
import com.codewithlouis.codefest_project.model.User;
import com.codewithlouis.codefest_project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private static final int MIN_PASSWORD_LENGTH = 8;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuthenticationManager authenticationManager;

    public User signup(RegisterUserDto input) {
        validate(input);
        if (!input.getPassword().equals(input.getConfirmPassword())) {
            throw new BusinessRuleException("Passwords do not match");
        }

        String normalizedEmail = normalizeEmail(input.getEmail());
        User existingUser = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (existingUser != null) {
            throw new BusinessRuleException("Email already in use");
        }

        User user = new User();
        user.setName(input.getName());
        user.setEmail(normalizedEmail);
        user.setRole(input.getRole());
        user.setPassword(passwordEncoder.encode(input.getPassword()));
        user.setEmailVerified(true);

        return userRepository.save(user);
    }

    public LoginResponseDto login(LoginUserDto input) {
        String normalizedEmail = normalizeEmail(input.getEmail());
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        normalizedEmail,
                        input.getPassword()
                )
        );

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new NotFoundException("User not found"));

        RefreshToken refreshToken = refreshTokenService.createRefreshToken(user.getEmail());

        return new LoginResponseDto(
                jwtService.generateToken(user),
                refreshToken.getToken(),
                jwtService.getExpirationTime()
        );
    }

    public void logout(String email) {
        User user = userRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new NotFoundException("User not found"));
        refreshTokenService.deleteByUser(user);
    }

    private void validate(RegisterUserDto input) {
        // Admins are created directly in the database, never through the public API.
        if (input.getRole() == null || input.getRole() == Role.ADMIN) {
            throw new IllegalArgumentException("Role must be OWNER, INVESTOR or BOTH");
        }
        if (input.getName() == null || input.getName().isBlank()) {
            throw new IllegalArgumentException("Name is required");
        }
        if (input.getPassword() == null || input.getPassword().length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}

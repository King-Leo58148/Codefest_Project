package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.Role;
import com.codewithlouis.codefest_project.model.User;
import com.codewithlouis.codefest_project.services.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthSecurityTest extends ApiTestSupport {

    @Autowired private RefreshTokenService refreshTokens;

    private static String signupBody(String name, String password, String role) {
        return """
                {"name":"%s","email":"new@example.com","password":"%s","confirmPassword":"%s","role":%s}
                """.formatted(name, password, password, role);
    }

    private void assertSignupRefused(String body) throws Exception {
        mvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertEquals(0, users.count());
    }

    @Test
    void signupRejectsAdminRole() throws Exception {
        assertSignupRefused(signupBody("Eve", "Password1!", "\"ADMIN\""));
    }

    @Test
    void signupRejectsNullRole() throws Exception {
        assertSignupRefused(signupBody("Eve", "Password1!", "null"));
    }

    @Test
    void signupRejectsBlankName() throws Exception {
        assertSignupRefused(signupBody("  ", "Password1!", "\"OWNER\""));
    }

    @Test
    void signupRejectsPasswordShorterThanEight() throws Exception {
        assertSignupRefused(signupBody("Eve", "short1!", "\"OWNER\""));
    }

    @Test
    void signupStillAcceptsAnInvestor() throws Exception {
        mvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("Ama", "Password1!", "\"INVESTOR\"")))
                .andExpect(status().isOk());
    }

    @Test
    void loggedOutTokenIsRejected() throws Exception {
        String token = bearer(user("Ama", Role.INVESTOR));
        mvc.perform(get("/api/pitches").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/auth/logout").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(get("/api/pitches").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    void suspendedUserTokenIsRejected() throws Exception {
        User ama = user("Ama", Role.INVESTOR);
        String token = bearer(ama);
        ama.setSuspended(true);
        users.save(ama);
        mvc.perform(get("/api/pitches").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    void suspendedUserCannotRefresh() throws Exception {
        User ama = user("Ama", Role.INVESTOR);
        String refresh = refreshTokens.createRefreshToken(ama.getEmail()).getToken();
        ama.setSuspended(true);
        users.save(ama);
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void activeUserCanRefresh() throws Exception {
        String refresh = refreshTokens.createRefreshToken(user("Ama", Role.INVESTOR).getEmail()).getToken();
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void tokensIssuedBackToBackAreDistinct() {
        User ama = user("Ama", Role.INVESTOR);
        // identical tokens would mean logging out also kills the next login
        org.junit.jupiter.api.Assertions.assertNotEquals(jwt.generateToken(ama), jwt.generateToken(ama));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/auth/me", "/api/pitches"})
    void anonymousReadIsUnauthorized(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousCannotReachVerification() throws Exception {
        mvc.perform(post("/api/verify/momo").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"momoNumber\":\"0241234567\"}"))
                .andExpect(status().isUnauthorized());
    }
}

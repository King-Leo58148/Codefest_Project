package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.configs.MomoConfig;
import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.services.CloudinaryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VerificationReviewTest extends ApiTestSupport {

    @MockitoBean private CloudinaryService cloudinary;
    @MockitoBean private RestTemplate momoHttp;
    @Autowired private MomoConfig momo;

    private User applicant, admin;

    @BeforeEach
    void seed() {
        when(cloudinary.uploadImage(any(), anyString())).thenReturn("https://img.test/card.jpg");
        applicant = user("Applicant", Role.INVESTOR);
        applicant.setGhanaCardNumber(null);
        applicant.setGhanaCardVerified(false);
        applicant.setMomoNumber(null);
        applicant.setMomoVerified(false);
        applicant = users.save(applicant);
        admin = user("Admin", Role.ADMIN);
    }

    @AfterEach
    void restoreMockMode() {
        momo.mockMode = true;
    }

    private ResultActions submit(String number) throws Exception {
        return mvc.perform(multipart("/api/verify/ghana-card")
                .file(new MockMultipartFile("cardNumber", "", "text/plain", number.getBytes()))
                .file(new MockMultipartFile("cardImage", "card.jpg", "image/jpeg", new byte[]{1}))
                .header("Authorization", bearer(applicant)));
    }

    private ResultActions decide(User by, String decision) throws Exception {
        return mvc.perform(put("/api/admin/verifications/ghana-card/{id}/" + decision, applicant.getId())
                .header("Authorization", bearer(by)));
    }

    private ResultActions pending(User by) throws Exception {
        return mvc.perform(get("/api/admin/verifications/ghana-card/pending").header("Authorization", bearer(by)));
    }

    private User reloaded() {
        return users.findById(applicant.getId()).orElseThrow();
    }

    @Test
    void aWellFormedCardWaitsForAnAdmin() throws Exception {
        submit("GHA-111111111-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(false))
                .andExpect(jsonPath("$.status").value("PENDING"));
        assertFalse(reloaded().isGhanaCardVerified());
        pending(admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(applicant.getId()))
                .andExpect(jsonPath("$[0].cardNumber").value("GHA-111111111-1"))
                .andExpect(jsonPath("$[0].imageUrl").value("https://img.test/card.jpg"));
    }

    @Test
    void approvalVerifiesTheUser() throws Exception {
        submit("GHA-111111111-1");
        decide(applicant, "approve").andExpect(status().isForbidden());
        pending(applicant).andExpect(status().isForbidden());
        decide(admin, "approve").andExpect(status().isOk());
        assertTrue(reloaded().isGhanaCardVerified());
        pending(admin).andExpect(jsonPath("$.length()").value(0));
        decide(admin, "approve").andExpect(status().isBadRequest());
    }

    @Test
    void rejectionLeavesTheUserUnverified() throws Exception {
        submit("GHA-111111111-1");
        decide(admin, "reject").andExpect(status().isOk());
        assertFalse(reloaded().isGhanaCardVerified());
        pending(admin).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void nothingSubmittedCannotBeApproved() throws Exception {
        decide(admin, "approve").andExpect(status().isBadRequest());
        assertFalse(reloaded().isGhanaCardVerified());
    }

    @Test
    void aDifferentCardMustBeReviewedAgainButTheSameOneNeedNot() throws Exception {
        submit("GHA-111111111-1");
        decide(admin, "approve");
        submit("GHA-111111111-1").andExpect(jsonPath("$.verified").value(true));
        submit("GHA-222222222-2").andExpect(jsonPath("$.verified").value(false));
        assertFalse(reloaded().isGhanaCardVerified());
    }

    @Test
    void aMalformedCardIsNotQueued() throws Exception {
        submit("GHA-1").andExpect(jsonPath("$.verified").value(false));
        pending(admin).andExpect(jsonPath("$.length()").value(0));
        assertNull(reloaded().getGhanaCardNumber());
    }

    private ResultActions verifyMomo() throws Exception {
        momo.mockMode = false;
        return mvc.perform(post("/api/verify/momo").header("Authorization", bearer(applicant))
                .contentType(MediaType.APPLICATION_JSON).content("{\"momoNumber\":\"0241234567\"}"));
    }

    private void momoFails(RuntimeException failure) {
        when(momoHttp.exchange(anyString(), any(HttpMethod.class), any(HttpEntity.class), any(Class.class)))
                .thenThrow(failure);
    }

    @Test
    void anMtnServerErrorAsksToTryAgainAndVerifiesNothing() throws Exception {
        momoFails(new HttpServerErrorException(HttpStatus.BAD_GATEWAY));
        verifyMomo().andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("try again")));
        assertFalse(reloaded().isMomoVerified());
    }

    @Test
    void anMtnTimeoutAsksToTryAgain() throws Exception {
        momoFails(new ResourceAccessException("timed out"));
        verifyMomo().andExpect(status().isServiceUnavailable());
        assertFalse(reloaded().isMomoVerified());
    }

    @Test
    void mockModeAcceptsEveryMtnPrefix() throws Exception {
        // MTN Ghana numbers start 024, 025, 053, 054, 055 or 059.
        for (String number : new String[]{"0241234567", "0251234567", "0531234567",
                "0541234567", "0551234567", "0591234567", "233551234567"}) {
            mvc.perform(post("/api/verify/momo").header("Authorization", bearer(applicant))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"momoNumber\":\"" + number + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.verified").value(true));
        }
        mvc.perform(post("/api/verify/momo").header("Authorization", bearer(applicant))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"momoNumber\":\"0201234567\"}"))
                .andExpect(jsonPath("$.verified").value(false));
    }
}

package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.services.CloudinaryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Every failure answers with a fitting status and the {"error": ...} body both apps read. */
class ErrorResponseTest extends ApiTestSupport {

    @MockitoBean private CloudinaryService cloudinary;

    private User owner, stranger;
    private Deal deal;

    @BeforeEach
    void seed() {
        owner = user("Owner", Role.OWNER);
        stranger = user("Stranger", Role.INVESTOR);
        deal = deal(bid(pitch(owner), user("Investor", Role.INVESTOR)));
    }

    private void expect(MockHttpServletRequestBuilder request, int code) throws Exception {
        mvc.perform(request).andExpect(status().is(code)).andExpect(jsonPath("$.error", not(emptyOrNullString())));
    }

    private MockHttpServletRequestBuilder as(User user, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", bearer(user));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void missingThingsAreNotFound() throws Exception {
        expect(as(owner, get("/api/deals/{id}", 999999)), 404);
        expect(as(owner, get("/api/pitches/{id}", 999999)), 404);
        expect(as(owner, get("/api/no-such-route")), 404);
    }

    @Test
    void actingOnSomeoneElsesDealIsForbidden() throws Exception {
        expect(as(stranger, post("/api/deals/{id}/sign", deal.getId())), 403);
    }

    @Test
    void badCredentialsAreUnauthorized() throws Exception {
        for (String email : new String[]{"owner@example.com", "nobody@example.com"}) {
            expect(json(post("/auth/login"), "{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}"), 401);
        }
        expect(json(post("/auth/refresh"), "{\"refreshToken\":\"nope\"}"), 401);
    }

    @Test
    void badInputIsABadRequest() throws Exception {
        expect(as(owner, get("/api/deals/{id}", "abc")), 400);
        expect(json(post("/auth/login"), "{not json"), 400);
        expect(as(stranger, json(post("/api/pitches/{id}/bids", deal.getPitch().getId()), "{\"amount\":-1}")), 400);
    }

    @Test
    void aWrongMethodKeepsItsStatus() throws Exception {
        expect(as(owner, delete("/api/deals/{id}", deal.getId())), 405);
    }

    @Test
    void surprisesDoNotLeakTheirDetails() throws Exception {
        when(cloudinary.uploadImage(any(), anyString()))
                .thenThrow(new IllegalStateException("cloud_secret=hunter2"));
        ResultActions result = mvc.perform(multipart("/api/verify/ghana-card")
                .file(new MockMultipartFile("cardNumber", "", "text/plain", "GHA-111111111-1".getBytes()))
                .file(new MockMultipartFile("cardImage", "card.jpg", "image/jpeg", new byte[]{1}))
                .header("Authorization", bearer(owner)));
        result.andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error", not(containsString("hunter2"))));
    }
}

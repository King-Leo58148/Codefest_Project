package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthorizationTest extends ApiTestSupport {

    private User owner, investor, stranger, otherOwner, admin;
    private Pitch pitch;
    private Bid bid;
    private Deal deal;

    @BeforeEach
    void seed() {
        owner = user("Owner", Role.OWNER);
        investor = user("Investor", Role.INVESTOR);
        stranger = user("Stranger", Role.INVESTOR);
        otherOwner = user("Rival", Role.OWNER);
        admin = user("Admin", Role.ADMIN);
        pitch = pitch(owner);
        bid = bid(pitch, investor);
        deal = deal(bid);
    }

    private int getAs(User user, String path, Object... vars) throws Exception {
        return mvc.perform(get(path, vars).header("Authorization", bearer(user)))
                .andReturn().getResponse().getStatus();
    }

    private String bodyAs(User user, String path, Object... vars) throws Exception {
        return mvc.perform(get(path, vars).header("Authorization", bearer(user)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void onlyAdminsSendNotifications() throws Exception {
        String body = "{\"target\":\"all\",\"message\":\"hello\"}";
        mvc.perform(post("/api/notifications/send").header("Authorization", bearer(stranger))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        assertEquals(0, notifications.count());
        mvc.perform(post("/api/notifications/send").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    @Test
    void adminRoutesAreForbiddenToOthers() throws Exception {
        assertEquals(403, getAs(owner, "/api/admin/users"));
        assertEquals(200, getAs(admin, "/api/admin/users"));
    }

    @Test
    void dealDataIsOnlyForItsPartiesAndAdmins() throws Exception {
        for (String path : new String[]{"/api/deals/{id}", "/api/deals/{id}/repayments",
                "/api/deals/{id}/chat-status", "/api/deals/{id}/messages"}) {
            assertEquals(403, getAs(stranger, path, deal.getId()), path);
            assertEquals(200, getAs(owner, path, deal.getId()), path);
            assertEquals(200, getAs(investor, path, deal.getId()), path);
            assertEquals(200, getAs(admin, path, deal.getId()), path);
        }
    }

    @Test
    void bidsOnAPitchAreHiddenFromRivals() throws Exception {
        String path = "/api/pitches/{id}/bids";
        assertEquals(403, getAs(otherOwner, path, pitch.getId()));
        mvc.perform(get(path, pitch.getId()).header("Authorization", bearer(stranger)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        for (User allowed : new User[]{owner, investor, admin}) {
            mvc.perform(get(path, pitch.getId()).header("Authorization", bearer(allowed)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        }
    }

    @Test
    void onlyTheRecipientCanMarkANotificationRead() throws Exception {
        Notification note = new Notification();
        note.setUser(owner);
        note.setTitle("t");
        note.setMessage("m");
        note = notifications.save(note);
        mvc.perform(put("/api/notifications/{id}/read", note.getId()).header("Authorization", bearer(stranger)))
                .andExpect(status().isForbidden());
        assertFalse(notifications.findById(note.getId()).orElseThrow().isRead());
        mvc.perform(put("/api/notifications/{id}/read", note.getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isOk());
    }

    @Test
    void pitchListDoesNotExposeIdNumbers() throws Exception {
        String body = bodyAs(stranger, "/api/pitches");
        assertTrue(body.contains("Owner"));
        for (String field : new String[]{"ghanaCardNumber", "momoNumber", "email\"", "owner@example.com"}) {
            assertFalse(body.contains(field), field + " leaked: " + body);
        }
    }

    @Test
    void dealPartiesSeeEachOthersEmailButNoIdNumbers() throws Exception {
        for (String path : new String[]{"/api/deals/{id}", "/api/pitches/{pitch}/bids"}) {
            String body = bodyAs(owner, path, path.contains("pitch") ? pitch.getId() : deal.getId());
            assertTrue(body.contains("investor@example.com"), "chat needs the email: " + body);
            assertFalse(body.contains("GHA-123456789-0"), body);
            assertFalse(body.contains("0241234567"), body);
        }
    }

    @Test
    void ownProfileAndAdminListKeepIdNumbers() throws Exception {
        assertTrue(bodyAs(owner, "/auth/me").contains("GHA-123456789-0"));
        assertTrue(bodyAs(admin, "/api/admin/users").contains("GHA-123456789-0"));
    }
}

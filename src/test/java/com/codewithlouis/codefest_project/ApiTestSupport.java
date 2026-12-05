package com.codewithlouis.codefest_project;

import com.codewithlouis.codefest_project.model.*;
import com.codewithlouis.codefest_project.repository.*;
import com.codewithlouis.codefest_project.services.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

/** Real application context on an in-memory database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestSupport {

    @Autowired protected MockMvc mvc;
    @Autowired protected UserRepository users;
    @Autowired protected PitchRepository pitches;
    @Autowired protected BidRepository bids;
    @Autowired protected DealRepository deals;
    @Autowired protected NotificationRepository notifications;
    @Autowired protected JwtService jwt;
    @Autowired protected PasswordEncoder passwords;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void emptyDatabase() {
        for (String table : List.of("payment_references", "messages", "repayments", "deals", "bids", "pitches",
                "notifications", "refresh_tokens", "users")) {
            jdbc.update("delete from " + table);
        }
    }

    protected User user(String name, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(name.toLowerCase() + "@example.com");
        user.setPassword(passwords.encode("Password1!"));
        user.setRole(role);
        user.setGhanaCardNumber("GHA-123456789-0");
        user.setMomoNumber("0241234567");
        user.setGhanaCardVerified(true);
        user.setMomoVerified(true);
        return users.save(user);
    }

    protected String bearer(User user) {
        return "Bearer " + jwt.generateToken(user);
    }

    protected Pitch pitch(User owner) {
        Pitch pitch = new Pitch();
        pitch.setOwner(owner);
        pitch.setBusinessName("Kente Co");
        pitch.setDescription("Weaving");
        pitch.setMonthlyIncome(1000.0);
        pitch.setAmountNeeded(5000.0);
        pitch.setStatus(PitchStatus.LIVE);
        return pitches.save(pitch);
    }

    protected Bid bid(Pitch pitch, User investor) {
        Bid bid = new Bid();
        bid.setPitch(pitch);
        bid.setInvestor(investor);
        bid.setAmount(500.0);
        bid.setReturnType(ReturnType.FIXED);
        bid.setReturnValue(50.0);
        bid.setTimelineMonths(5);
        return bids.save(bid);
    }

    protected Deal deal(Bid bid) {
        Deal deal = new Deal();
        deal.setBid(bid);
        deal.setPitch(bid.getPitch());
        deal.setOwner(bid.getPitch().getOwner());
        deal.setInvestor(bid.getInvestor());
        return deals.save(deal);
    }
}

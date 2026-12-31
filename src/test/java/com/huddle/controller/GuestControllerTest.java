package com.huddle.controller;

import com.huddle.repository.AuthSessionRepository;
import com.huddle.security.SessionTokens;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class GuestControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private AuthSessionRepository sessions;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void createsAGuestWithATrimmedName() throws Exception {
        create("  Asha  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.id").isNotEmpty())
                .andExpect(jsonPath("$.user.displayName").value("Asha"))
                .andExpect(jsonPath("$.user.userType").value("GUEST"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void storesOnlyTheTokenHashAndExpiresInFiveHours() throws Exception {
        String body = create("Asha").andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");
        Instant expiresAt = Instant.parse(JsonPath.read(body, "$.expiresAt"));

        assertTrue(sessions.findByTokenHash(token).isEmpty());
        assertTrue(sessions.findByTokenHash(SessionTokens.hash(token)).isPresent());

        Duration remaining = Duration.between(Instant.now(), expiresAt);
        assertTrue(remaining.compareTo(Duration.ofMinutes(299)) > 0);
        assertTrue(remaining.compareTo(Duration.ofHours(5)) <= 0);
    }

    @Test
    void acceptsThirtyCharacters() throws Exception {
        create("a".repeat(30)).andExpect(status().isCreated());
    }

    @Test
    void rejectsInvalidNames() throws Exception {
        // The last value is a JSON escape for a null character
        for (String name : new String[]{"", "   ", "a".repeat(31), "a\\u0000b"}) {
            create(name)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value("displayName"));
        }
    }

    private ResultActions create(String displayName) throws Exception {
        return mvc.perform(post("/api/guests")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"" + displayName + "\"}"));
    }
}
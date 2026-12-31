package com.huddle.security;

import com.huddle.entity.AuthSession;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.repository.AuthSessionRepository;
import com.huddle.repository.UserRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AuthenticationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository users;

    @Autowired
    private AuthSessionRepository sessions;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void validTokenIdentifiesTheUser() throws Exception {
        String token = SessionTokens.generate();
        AuthSession session = saveSession(token, Duration.ofHours(5));

        me(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(session.getUser().getId().toString()))
                .andExpect(jsonPath("$.displayName").value("Asha"));
    }

    @Test
    void missingUnknownAndExpiredTokensAreRejected() throws Exception {
        String expired = SessionTokens.generate();
        saveSession(expired, Duration.ofSeconds(-1));

        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        me(SessionTokens.generate()).andExpect(status().isUnauthorized());
        me(expired).andExpect(status().isUnauthorized());
    }

    @Test
    void usingASessionExtendsIt() throws Exception {
        String token = SessionTokens.generate();
        AuthSession session = saveSession(token, Duration.ofHours(1));

        me(token).andExpect(status().isOk());

        assertTrue(session.getExpiresAt().isAfter(Instant.now().plus(Duration.ofMinutes(299))));
    }

    @Test
    void creatingAGuestWithAValidTokenReturnsTheSameUser() throws Exception {
        String token = SessionTokens.generate();
        AuthSession session = saveSession(token, Duration.ofHours(5));
        long before = users.count();

        createGuest(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.id").value(session.getUser().getId().toString()))
                .andExpect(jsonPath("$.token").doesNotExist());

        assertEquals(before, users.count());
    }

    @Test
    void creatingAGuestWithAnExpiredTokenMakesANewOne() throws Exception {
        String token = SessionTokens.generate();
        saveSession(token, Duration.ofSeconds(-1));

        createGuest(token)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    private AuthSession saveSession(String token, Duration lifetime) {
        Instant now = Instant.now();
        User user = users.save(new User("Asha", UserType.GUEST, now));
        return sessions.save(new AuthSession(user, SessionTokens.hash(token), now, now.plus(lifetime)));
    }

    private ResultActions me(String token) throws Exception {
        return mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token));
    }

    private ResultActions createGuest(String token) throws Exception {
        return mvc.perform(post("/api/guests")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Ravi\"}"));
    }
}
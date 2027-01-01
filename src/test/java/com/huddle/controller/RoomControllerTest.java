package com.huddle.controller;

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

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RoomControllerTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void creatorBecomesHostAndOnlyMember() throws Exception {
        String guest = createGuest("Asha");
        String token = JsonPath.read(guest, "$.token");
        String userId = JsonPath.read(guest, "$.user.id");

        createRoom(token, "{}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Asha's room"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.roomCode").isNotEmpty())
                .andExpect(jsonPath("$.maxQueueCapacity").value(20))
                .andExpect(jsonPath("$.hostUserId").value(userId))
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.members[0].userId").value(userId))
                .andExpect(jsonPath("$.members[0].displayName").value("Asha"));
    }

    @Test
    void usesTheGivenNames() throws Exception {
        String token = JsonPath.read(createGuest("Asha"), "$.token");

        createRoom(token, "{\"displayName\":\" DJ Asha \",\"name\":\" Friday Night \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Friday Night"))
                .andExpect(jsonPath("$.members[0].displayName").value("DJ Asha"));
    }

    @Test
    void rejectsNamesThatAreTooLong() throws Exception {
        String token = JsonPath.read(createGuest("Asha"), "$.token");

        createRoom(token, "{\"name\":\"" + "a".repeat(51) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        createRoom(token, "{\"displayName\":\"" + "a".repeat(31) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("displayName"));
    }

    @Test
    void requiresASession() throws Exception {
        mvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private String createGuest(String name) throws Exception {
        return mvc.perform(post("/api/guests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"" + name + "\"}"))
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions createRoom(String token, String body) throws Exception {
        return mvc.perform(post("/api/rooms")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
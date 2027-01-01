package com.huddle.controller;

import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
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

import java.time.Instant;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RoomJoinTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private RoomMemberRepository members;

    private MockMvc mvc;
    private Guest host;
    private Guest ravi;
    private String code;

    record Guest(UUID id, String token) {
    }

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        host = createGuest("Asha");
        ravi = createGuest("Ravi");
        String room = mvc.perform(post("/api/rooms")
                        .header("Authorization", "Bearer " + host.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn().getResponse().getContentAsString();
        code = JsonPath.read(room, "$.roomCode");
    }

    @Test
    void joinsWithARoomNameInAnyCase() throws Exception {
        join(ravi, code.toLowerCase(), "{\"displayName\":\"DJ Ravi\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[1].displayName").value("DJ Ravi"));
    }

    @Test
    void joiningTwiceChangesNothing() throws Exception {
        join(ravi, code, "{}").andExpect(status().isOk());

        join(ravi, code, "{\"displayName\":\"Other\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[1].displayName").value("Ravi"));
    }

    @Test
    void rejoiningAfterLeavingUsesTheNewName() throws Exception {
        join(ravi, code, "{}");
        member(ravi).leave(Instant.now());

        join(ravi, code, "{\"displayName\":\"Back\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[1].displayName").value("Back"));
    }

    @Test
    void removedMembersCannotReturn() throws Exception {
        join(ravi, code, "{}");
        member(ravi).remove(Instant.now());

        join(ravi, code, "{}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REMOVED_FROM_ROOM"));
        retrieve(ravi, code)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REMOVED_FROM_ROOM"));
    }

    @Test
    void closedAndUnknownRoomsAreRejected() throws Exception {
        // '0' is never used in real codes
        join(ravi, "000000", "{}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));

        room().close(Instant.now());

        join(ravi, code, "{}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_CLOSED"));
        retrieve(host, code).andExpect(status().isConflict());
    }

    @Test
    void onlyMembersCanRetrieveTheRoom() throws Exception {
        retrieve(ravi, code)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ROOM_MEMBER"));

        retrieve(host, code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hostUserId").value(host.id().toString()));

        mvc.perform(get("/api/rooms/" + code)).andExpect(status().isUnauthorized());
    }

    private Room room() {
        return rooms.findByRoomCode(code).orElseThrow();
    }

    private RoomMember member(Guest guest) {
        return members.findByRoomIdAndUserId(room().getId(), guest.id()).orElseThrow();
    }

    private Guest createGuest(String name) throws Exception {
        String body = mvc.perform(post("/api/guests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"" + name + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return new Guest(UUID.fromString(JsonPath.read(body, "$.user.id")), JsonPath.read(body, "$.token"));
    }

    private ResultActions join(Guest guest, String roomCode, String body) throws Exception {
        return mvc.perform(post("/api/rooms/" + roomCode + "/join")
                .header("Authorization", "Bearer " + guest.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions retrieve(Guest guest, String roomCode) throws Exception {
        return mvc.perform(get("/api/rooms/" + roomCode)
                .header("Authorization", "Bearer " + guest.token()));
    }
}
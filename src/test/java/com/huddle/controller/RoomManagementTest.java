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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RoomManagementTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;
    private Guest host;
    private Guest ravi;
    private String roomId;
    private String code;

    record Guest(String id, String token) {
    }

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        host = createGuest("Asha");
        ravi = createGuest("Ravi");
        String room = send(host, "/api/rooms", "{}").andReturn().getResponse().getContentAsString();
        roomId = JsonPath.read(room, "$.id");
        code = JsonPath.read(room, "$.roomCode");
        send(ravi, "/api/rooms/" + code + "/join", "{}").andExpect(status().isOk());
    }

    @Test
    void aMemberCanLeave() throws Exception {
        send(ravi, path("/leave"), "{}").andExpect(status().isNoContent());

        retrieve(ravi).andExpect(status().isForbidden());
        retrieve(host).andExpect(jsonPath("$.members.length()").value(1));
    }

    @Test
    void theHostCannotLeaveOrBeRemoved() throws Exception {
        send(host, path("/leave"), "{}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HOST_CANNOT_LEAVE"));
        remove(host, host)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANNOT_REMOVE_HOST"));
    }

    @Test
    void onlyTheHostCanManageTheRoom() throws Exception {
        remove(ravi, host)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ROOM_HOST"));
        transfer(ravi, ravi).andExpect(status().isForbidden());
        send(ravi, path("/close"), "{}").andExpect(status().isForbidden());
    }

    @Test
    void aRemovedMemberCannotRejoin() throws Exception {
        remove(host, ravi).andExpect(status().isNoContent());

        send(ravi, "/api/rooms/" + code + "/join", "{}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REMOVED_FROM_ROOM"));
        remove(host, ravi)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
    }

    @Test
    void afterATransferTheOldHostIsAnOrdinaryMember() throws Exception {
        transfer(host, ravi)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hostUserId").value(ravi.id()));

        send(host, path("/close"), "{}").andExpect(status().isForbidden());
        send(host, path("/leave"), "{}").andExpect(status().isNoContent());
    }

    @Test
    void hostCannotBeGivenToSomeoneOutsideTheRoom() throws Exception {
        transfer(host, createGuest("Meena"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
    }

    @Test
    void aClosedRoomRejectsEverything() throws Exception {
        send(host, path("/close"), "{}").andExpect(status().isNoContent());

        retrieve(ravi)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_CLOSED"));
        send(ravi, "/api/rooms/" + code + "/join", "{}").andExpect(status().isConflict());
        send(ravi, path("/leave"), "{}").andExpect(status().isConflict());
        send(host, path("/close"), "{}").andExpect(status().isConflict());
    }

    private String path(String suffix) {
        return "/api/rooms/" + roomId + suffix;
    }

    private Guest createGuest(String name) throws Exception {
        String body = mvc.perform(post("/api/guests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"" + name + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return new Guest(JsonPath.read(body, "$.user.id"), JsonPath.read(body, "$.token"));
    }

    private ResultActions send(Guest guest, String url, String body) throws Exception {
        return mvc.perform(post(url)
                .header("Authorization", "Bearer " + guest.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions retrieve(Guest guest) throws Exception {
        return mvc.perform(get("/api/rooms/" + code)
                .header("Authorization", "Bearer " + guest.token()));
    }

    private ResultActions remove(Guest caller, Guest target) throws Exception {
        return mvc.perform(delete(path("/members/" + target.id()))
                .header("Authorization", "Bearer " + caller.token()));
    }

    private ResultActions transfer(Guest caller, Guest target) throws Exception {
        return send(caller, path("/transfer-host"), "{\"userId\":\"" + target.id() + "\"}");
    }
}
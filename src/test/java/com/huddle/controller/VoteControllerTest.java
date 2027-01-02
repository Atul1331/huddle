package com.huddle.controller;

import com.huddle.entity.Song;
import com.huddle.repository.SongRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "huddle.room.max-votes-per-user=2")
@ActiveProfiles("test")
@Transactional
class VoteControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private SongRepository songs;

    private MockMvc mvc;
    private String host;
    private String ravi;
    private String roomId;
    private String code;
    private String first;
    private String second;
    private String third;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        host = createGuest("Asha");
        ravi = createGuest("Ravi");
        String room = send(host, "/api/rooms", "{}").andReturn().getResponse().getContentAsString();
        roomId = JsonPath.read(room, "$.id");
        code = JsonPath.read(room, "$.roomCode");
        send(ravi, "/api/rooms/" + code + "/join", "{}").andExpect(status().isOk());
        // Starts playing, so the three songs below wait in the queue
        UUID opening = songs.saveAndFlush(new Song("Opening", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
        send(host, queuePath(), "{\"songId\":\"" + opening + "\"}").andExpect(status().isCreated());
        first = addSong("First", 0);
        second = addSong("Second", 1);
        third = addSong("Third", 2);
    }

    @Test
    void votesReorderTheQueueAndVotedByMeIsPerUser() throws Exception {
        vote(ravi, second)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].entryId").value(second))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[0].voteCount").value(1))
                .andExpect(jsonPath("$[0].votedByMe").value(true));

        view(host)
                .andExpect(jsonPath("$[0].voteCount").value(1))
                .andExpect(jsonPath("$[0].votedByMe").value(false));

        vote(host, third);
        vote(ravi, third)
                .andExpect(jsonPath("$[0].entryId").value(third))
                .andExpect(jsonPath("$[0].voteCount").value(2))
                .andExpect(jsonPath("$[1].entryId").value(second))
                .andExpect(jsonPath("$[2].entryId").value(first));
    }

    @Test
    void repeatingAVoteOrARemovalChangesNothing() throws Exception {
        vote(ravi, first);
        vote(ravi, first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].voteCount").value(1));

        unvote(ravi, first).andExpect(jsonPath("$[0].voteCount").value(0));
        unvote(ravi, first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].voteCount").value(0));
    }

    @Test
    void aUserHasTwoVotesUntilOneIsRemoved() throws Exception {
        vote(ravi, first);
        vote(ravi, second);

        vote(ravi, third)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VOTE_LIMIT_REACHED"));
        vote(ravi, first).andExpect(status().isOk());
        vote(host, third).andExpect(status().isOk());

        unvote(ravi, first).andExpect(status().isOk());
        vote(ravi, third).andExpect(status().isOk());
    }

    @Test
    void removingAVotedSongFreesTheVote() throws Exception {
        vote(ravi, first);
        vote(ravi, second);

        mvc.perform(delete(queuePath() + "/" + first).header(HttpHeaders.AUTHORIZATION, "Bearer " + host))
                .andExpect(status().isNoContent());

        vote(ravi, third).andExpect(status().isOk());
        vote(ravi, first)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_FOUND"));
    }

    @Test
    void leavingReleasesVotes() throws Exception {
        vote(ravi, second);

        send(ravi, "/api/rooms/" + roomId + "/leave", "{}").andExpect(status().isNoContent());

        view(host).andExpect(jsonPath("$[0].entryId").value(first))
                .andExpect(jsonPath("$[1].voteCount").value(0));
        vote(ravi, second).andExpect(status().isForbidden());

        send(ravi, "/api/rooms/" + code + "/join", "{}")
                .andExpect(jsonPath("$.queue[1].votedByMe").value(false));
    }

    @Test
    void removingAMemberReleasesTheirVotesOnly() throws Exception {
        vote(ravi, second);
        vote(host, second);
        String me = mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + ravi))
                .andReturn().getResponse().getContentAsString();
        String raviId = JsonPath.read(me, "$.id");

        mvc.perform(delete("/api/rooms/" + roomId + "/members/" + raviId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + host))
                .andExpect(status().isNoContent());

        view(host)
                .andExpect(jsonPath("$[0].entryId").value(second))
                .andExpect(jsonPath("$[0].voteCount").value(1))
                .andExpect(jsonPath("$[0].votedByMe").value(true));

        vote(ravi, first)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REMOVED_FROM_ROOM"));
    }

    @Test
    void onlyMembersCanVote() throws Exception {
        String stranger = createGuest("Meena");

        vote(stranger, first)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ROOM_MEMBER"));
        unvote(stranger, first).andExpect(status().isForbidden());
        mvc.perform(post(votePath(first))).andExpect(status().isUnauthorized());
    }

    @Test
    void anEntryCannotBeVotedThroughAnotherRoom() throws Exception {
        String other = send(ravi, "/api/rooms", "{}").andReturn().getResponse().getContentAsString();
        String otherId = JsonPath.read(other, "$.id");

        send(ravi, "/api/rooms/" + otherId + "/queue/" + first + "/vote", "{}")
                .andExpect(status().isNotFound());
        vote(ravi, UUID.randomUUID().toString()).andExpect(status().isNotFound());
    }

    @Test
    void aClosedRoomTakesNoVotes() throws Exception {
        send(host, "/api/rooms/" + roomId + "/close", "{}").andExpect(status().isNoContent());

        vote(host, first)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_CLOSED"));
    }

    @Test
    void theRoomShowsTheLimitAndMyVotes() throws Exception {
        vote(ravi, third);

        mvc.perform(get("/api/rooms/" + code).header(HttpHeaders.AUTHORIZATION, "Bearer " + ravi))
                .andExpect(jsonPath("$.maxVotesPerUser").value(2))
                .andExpect(jsonPath("$.queue[0].entryId").value(third))
                .andExpect(jsonPath("$.queue[0].votedByMe").value(true));
    }

    /** Adds a song as the host and returns the ID of its entry. */
    private String addSong(String title, int index) throws Exception {
        UUID songId = songs.saveAndFlush(new Song(title, "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
        String body = send(host, queuePath(), "{\"songId\":\"" + songId + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[" + index + "].entryId");
    }

    private String queuePath() {
        return "/api/rooms/" + roomId + "/queue";
    }

    private String votePath(String entryId) {
        return queuePath() + "/" + entryId + "/vote";
    }

    private ResultActions vote(String token, String entryId) throws Exception {
        return mvc.perform(post(votePath(entryId)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions unvote(String token, String entryId) throws Exception {
        return mvc.perform(delete(votePath(entryId)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions view(String token) throws Exception {
        return mvc.perform(get(queuePath()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String createGuest(String name) throws Exception {
        String body = mvc.perform(post("/api/guests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"" + name + "\"}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions send(String token, String url, String body) throws Exception {
        return mvc.perform(post(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
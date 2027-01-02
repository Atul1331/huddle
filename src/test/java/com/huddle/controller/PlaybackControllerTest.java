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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PlaybackControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private SongRepository songs;

    private MockMvc mvc;
    private String host;
    private String ravi;
    private String roomId;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        host = createGuest("Asha");
        ravi = createGuest("Ravi");
        String room = send(host, "/api/rooms", "{}").andReturn().getResponse().getContentAsString();
        roomId = JsonPath.read(room, "$.id");
        String code = JsonPath.read(room, "$.roomCode");
        send(ravi, "/api/rooms/" + code + "/join", "{}").andExpect(status().isOk());
    }

    @Test
    void aNewRoomIsIdle() throws Exception {
        view(ravi)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IDLE"))
                .andExpect(jsonPath("$.current").value(nullValue()));
    }

    @Test
    void membersSeeTheCurrentSong() throws Exception {
        add(ravi, "First");

        view(host)
                .andExpect(jsonPath("$.status").value("PLAYING"))
                .andExpect(jsonPath("$.current.song.title").value("First"))
                .andExpect(jsonPath("$.current.addedBy.displayName").value("Ravi"))
                .andExpect(jsonPath("$.current.positionSeconds").value(0));
    }

    @Test
    void theHostCanPauseSeekAndResume() throws Exception {
        add(host, "First");
        String session = sessionId();

        at("pause", session, 30)
                .andExpect(jsonPath("$.status").value("PAUSED"))
                .andExpect(jsonPath("$.current.positionSeconds").value(30));
        at("pause", session, 50).andExpect(jsonPath("$.current.positionSeconds").value(30));
        at("position", session, 500)
                .andExpect(jsonPath("$.status").value("PAUSED"))
                .andExpect(jsonPath("$.current.positionSeconds").value(100));
        command(host, "resume", session)
                .andExpect(jsonPath("$.status").value("PLAYING"))
                .andExpect(jsonPath("$.current.positionSeconds").value(100));
    }

    @Test
    void nextPlaysTheMostVotedSong() throws Exception {
        add(host, "First");
        add(host, "Second");
        String queue = add(host, "Third");
        String third = JsonPath.read(queue, "$[1].entryId");
        send(ravi, "/api/rooms/" + roomId + "/queue/" + third + "/vote", "{}").andExpect(status().isOk());

        command(host, "next", sessionId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLAYING"))
                .andExpect(jsonPath("$.current.song.title").value("Third"));
    }

    @Test
    void aRepeatedCompletionAdvancesOnlyOnce() throws Exception {
        add(host, "First");
        add(host, "Second");
        add(host, "Third");
        String first = sessionId();

        command(host, "completed", first).andExpect(jsonPath("$.current.song.title").value("Second"));

        command(host, "completed", first)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_PLAYBACK"));
        view(host).andExpect(jsonPath("$.current.song.title").value("Second"));
    }

    @Test
    void theRoomGoesIdleAfterTheLastSongAndStartsAgainOnAdd() throws Exception {
        add(host, "First");
        command(host, "completed", sessionId()).andExpect(jsonPath("$.status").value("IDLE"));

        add(ravi, "Second");

        view(host).andExpect(jsonPath("$.current.song.title").value("Second"));
    }

    @Test
    void onlyTheHostControlsPlayback() throws Exception {
        add(host, "First");
        String session = sessionId();

        command(ravi, "next", session)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ROOM_HOST"));
        view(createGuest("Meena")).andExpect(status().isForbidden());
        mvc.perform(get(playbackPath())).andExpect(status().isUnauthorized());
    }

    @Test
    void controlMovesWithTheHost() throws Exception {
        add(host, "First");
        String session = sessionId();
        String me = mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + ravi))
                .andReturn().getResponse().getContentAsString();
        String raviId = JsonPath.read(me, "$.id");
        send(host, "/api/rooms/" + roomId + "/transfer-host", "{\"userId\":\"" + raviId + "\"}")
                .andExpect(status().isOk());

        command(host, "next", session).andExpect(status().isForbidden());
        command(ravi, "next", session).andExpect(status().isOk());
    }

    @Test
    void rejectsInvalidRequests() throws Exception {
        send(host, playbackPath() + "/resume", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("sessionId"));
        at("position", UUID.randomUUID().toString(), -1).andExpect(status().isBadRequest());
        command(host, "next", UUID.randomUUID().toString())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_PLAYBACK"));
    }

    @Test
    void thePlayingSongCannotBeVotedForOrRemoved() throws Exception {
        add(ravi, "First");
        String playing = JsonPath.read(view(host).andReturn().getResponse().getContentAsString(),
                "$.current.entryId");
        String entryPath = "/api/rooms/" + roomId + "/queue/" + playing;

        send(ravi, entryPath + "/vote", "{}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_FOUND"));
        mvc.perform(delete(entryPath).header(HttpHeaders.AUTHORIZATION, "Bearer " + host))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_FOUND"));
    }

    @Test
    void startingASongFreesItsVotes() throws Exception {
        add(host, "Playing");
        add(host, "Second");
        add(host, "Third");
        String queue = add(host, "Fourth");
        String path = "/api/rooms/" + roomId + "/queue/";
        String second = JsonPath.read(queue, "$[0].entryId");
        String third = JsonPath.read(queue, "$[1].entryId");
        String fourth = JsonPath.read(queue, "$[2].entryId");
        send(ravi, path + second + "/vote", "{}").andExpect(status().isOk());
        send(ravi, path + third + "/vote", "{}").andExpect(status().isOk());
        send(ravi, path + fourth + "/vote", "{}").andExpect(status().isConflict());

        command(host, "next", sessionId()).andExpect(jsonPath("$.current.song.title").value("Second"));

        send(ravi, path + fourth + "/vote", "{}").andExpect(status().isOk());
    }

    /** Adds a new song and returns the waiting queue. */
    private String add(String token, String title) throws Exception {
        UUID songId = songs.saveAndFlush(new Song(title, "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
        return send(token, "/api/rooms/" + roomId + "/queue", "{\"songId\":\"" + songId + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String sessionId() throws Exception {
        return JsonPath.read(view(host).andReturn().getResponse().getContentAsString(),
                "$.current.sessionId");
    }

    private ResultActions view(String token) throws Exception {
        return mvc.perform(get(playbackPath()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions command(String token, String action, String session) throws Exception {
        return send(token, playbackPath() + "/" + action, "{\"sessionId\":\"" + session + "\"}");
    }

    /** A host command that carries a position. */
    private ResultActions at(String action, String session, int position) throws Exception {
        return send(host, playbackPath() + "/" + action,
                "{\"sessionId\":\"" + session + "\",\"positionSeconds\":" + position + "}");
    }

    private String playbackPath() {
        return "/api/rooms/" + roomId + "/playback";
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
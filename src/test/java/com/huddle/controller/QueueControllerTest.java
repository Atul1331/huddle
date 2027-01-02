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

import com.huddle.enums.QueueStatus;
import com.huddle.repository.QueueEntryRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// A small capacity, so the limit is quick to reach
@SpringBootTest(properties = "huddle.room.max-queue-capacity=3")
@ActiveProfiles("test")
@Transactional
class QueueControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private SongRepository songs;

    @Autowired
    private QueueEntryRepository entries;

    private String code;

    private MockMvc mvc;
    private String host;
    private String ravi;
    private String roomId;
    private UUID firstSong;
    private UUID secondSong;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        host = createGuest("Asha");
        ravi = createGuest("Ravi");
        String room = send(host, "/api/rooms", "{}").andReturn().getResponse().getContentAsString();
        roomId = JsonPath.read(room, "$.id");
        code = JsonPath.read(room, "$.roomCode");
        send(ravi, "/api/rooms/" + code + "/join", "{}").andExpect(status().isOk());
        firstSong = saveSong("First", true);
        secondSong = saveSong("Second", true);
        // Starts playing, so the songs added by the tests wait in the queue
        add(host, saveSong("Opening", true)).andExpect(status().isCreated());
    }

    @Test
    void aMemberCanAddASongAndEveryoneSeesIt() throws Exception {
        add(ravi, firstSong)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].position").value(1))
                .andExpect(jsonPath("$[0].voteCount").value(0))
                .andExpect(jsonPath("$[0].addedBy.displayName").value("Ravi"))
                .andExpect(jsonPath("$[0].song.title").value("First"));

        view(host)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].song.id").value(firstSong.toString()));
    }

    @Test
    void songsAreListedInTheOrderAddedAndMayRepeat() throws Exception {
        add(host, secondSong);
        add(ravi, firstSong);
        add(host, secondSong);

        view(host)
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].song.title").value("Second"))
                .andExpect(jsonPath("$[1].song.title").value("First"))
                .andExpect(jsonPath("$[2].song.title").value("Second"))
                .andExpect(jsonPath("$[2].position").value(3));
    }

    @Test
    void rejectsASongWhenTheQueueIsFull() throws Exception {
        for (int i = 0; i < 3; i++) {
            add(host, firstSong).andExpect(status().isCreated());
        }

        add(ravi, secondSong)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("QUEUE_FULL"));
    }

    @Test
    void rejectsAnUnknownOrInactiveSong() throws Exception {
        add(host, UUID.randomUUID())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SONG_NOT_FOUND"));
        add(host, saveSong("Retired", false)).andExpect(status().isNotFound());
    }

    @Test
    void requiresASongId() throws Exception {
        send(host, queuePath(), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("songId"));
    }

    @Test
    void onlyMembersCanAddOrView() throws Exception {
        String stranger = createGuest("Meena");

        add(stranger, firstSong)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ROOM_MEMBER"));
        view(stranger).andExpect(status().isForbidden());
        mvc.perform(get(queuePath())).andExpect(status().isUnauthorized());
    }

    @Test
    void aClosedRoomHasNoQueue() throws Exception {
        send(host, "/api/rooms/" + roomId + "/close", "{}").andExpect(status().isNoContent());

        add(host, firstSong)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_CLOSED"));
        view(host).andExpect(status().isConflict());
    }

    @Test
    void aMemberCanRemoveOnlyTheirOwnSong() throws Exception {
        String hosts = addedEntryId(host, firstSong, 0);
        String ravis = addedEntryId(ravi, secondSong, 1);

        remove(ravi, hosts)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_QUEUE_ENTRY_OWNER"));
        remove(ravi, ravis).andExpect(status().isNoContent());

        view(host)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].entryId").value(hosts));
    }

    @Test
    void theHostCanRemoveAnySongOnlyOnce() throws Exception {
        String ravis = addedEntryId(ravi, firstSong, 0);

        remove(host, ravis).andExpect(status().isNoContent());

        remove(host, ravis)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUEUE_ENTRY_NOT_FOUND"));
    }

    @Test
    void removingASongFreesSpaceInAFullQueue() throws Exception {
        String first = addedEntryId(host, firstSong, 0);
        add(host, firstSong);
        add(host, firstSong);

        remove(host, first).andExpect(status().isNoContent());

        add(ravi, secondSong).andExpect(status().isCreated());
    }

    @Test
    void someoneWhoLeftCannotRemoveTheirSong() throws Exception {
        String ravis = addedEntryId(ravi, firstSong, 0);
        send(ravi, "/api/rooms/" + roomId + "/leave", "{}").andExpect(status().isNoContent());

        remove(ravi, ravis).andExpect(status().isForbidden());
        view(host).andExpect(jsonPath("$[0].addedBy.displayName").value("Ravi"));
    }

    @Test
    void anEntryCannotBeRemovedThroughAnotherRoom() throws Exception {
        String entry = addedEntryId(host, firstSong, 0);
        String other = send(host, "/api/rooms", "{}").andReturn().getResponse().getContentAsString();
        String otherId = JsonPath.read(other, "$.id");

        mvc.perform(delete("/api/rooms/" + otherId + "/queue/" + entry)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + host))
                .andExpect(status().isNotFound());
    }

    @Test
    void theRoomIncludesItsQueue() throws Exception {
        add(host, firstSong);

        mvc.perform(get("/api/rooms/" + code).header(HttpHeaders.AUTHORIZATION, "Bearer " + ravi))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queue.length()").value(1))
                .andExpect(jsonPath("$.queue[0].song.title").value("First"));
    }

    @Test
    void closingTheRoomRemovesWaitingSongs() throws Exception {
        add(ravi, firstSong);

        send(host, "/api/rooms/" + roomId + "/close", "{}").andExpect(status().isNoContent());

        assertEquals(0, entries.countByRoomIdAndStatus(UUID.fromString(roomId), QueueStatus.QUEUED));
    }

    /** Adds a song and returns the ID of the entry at the given place in the queue. */
    private String addedEntryId(String token, UUID songId, int index) throws Exception {
        String body = add(token, songId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[" + index + "].entryId");
    }

    private ResultActions remove(String token, String entryId) throws Exception {
        return mvc.perform(delete(queuePath() + "/" + entryId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String queuePath() {
        return "/api/rooms/" + roomId + "/queue";
    }

    private UUID saveSong(String title, boolean active) {
        return songs.saveAndFlush(new Song(title, "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, active)).getId();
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

    private ResultActions add(String token, UUID songId) throws Exception {
        return send(token, queuePath(), "{\"songId\":\"" + songId + "\"}");
    }

    private ResultActions view(String token) throws Exception {
        return mvc.perform(get(queuePath()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
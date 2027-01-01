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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SongControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private SongRepository songs;

    private MockMvc mvc;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String body = mvc.perform(post("/api/guests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Asha\"}"))
                .andReturn().getResponse().getContentAsString();
        token = JsonPath.read(body, "$.token");
        songs.saveAndFlush(new Song("Zzqx Song", "Mira Vale", null, 120,
                "songs/Zzqx Song.mp3", null, true));
    }

    @Test
    void requiresASession() throws Exception {
        mvc.perform(get("/api/songs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void returnsMetadataWithAnEncodedAudioUrl() throws Exception {
        search("  ZZQX ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Zzqx Song"))
                .andExpect(jsonPath("$[0].artist").value("Mira Vale"))
                .andExpect(jsonPath("$[0].durationSeconds").value(120))
                .andExpect(jsonPath("$[0].audioUrl").value("https://media.test/songs/Zzqx%20Song.mp3"))
                .andExpect(jsonPath("$[0].artworkUrl").value(nullValue()));
    }

    @Test
    void anEmptyQueryListsTheCatalogue() throws Exception {
        search("")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", hasItem("Zzqx Song")));
    }

    @Test
    void wildcardsAreTreatedAsText() throws Exception {
        search("zzqx%song")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsATooLongQuery() throws Exception {
        search("a".repeat(101))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("query"));
    }

    private ResultActions search(String query) throws Exception {
        return mvc.perform(get("/api/songs")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .param("query", query));
    }
}
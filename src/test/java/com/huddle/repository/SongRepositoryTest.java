package com.huddle.repository;

import com.huddle.entity.Song;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class SongRepositoryTest {

    // "zzqx" keeps these apart from seeded songs
    @Autowired
    private SongRepository songs;

    @Test
    void matchesTitleOrArtistIgnoringCaseInTitleOrder() {
        save("Zzqx Beta", "Someone", "t/1.mp3", true);
        save("Alpha", "The ZZQX Band", "t/2.mp3", true);
        save("Other", "Nobody", "t/3.mp3", true);

        assertEquals(List.of("Alpha", "Zzqx Beta"), titles("%zzqx%", 50));
    }

    @Test
    void hidesInactiveSongs() {
        save("Zzqx Hidden", "Someone", "t/4.mp3", false);

        assertTrue(titles("%zzqx%", 50).isEmpty());
    }

    @Test
    void appliesTheLimit() {
        save("Zzqx A", "Someone", "t/5.mp3", true);
        save("Zzqx B", "Someone", "t/6.mp3", true);

        assertEquals(List.of("Zzqx A"), titles("%zzqx%", 1));
    }

    @Test
    void treatsAnEscapedWildcardAsText() {
        save("Zzqx 100% Pure", "Someone", "t/7.mp3", true);
        save("Zzqx 1000 Nights", "Someone", "t/8.mp3", true);

        assertEquals(List.of("Zzqx 100% Pure"), titles("%zzqx 100!%%", 50));
    }

    @Test
    void rejectsADuplicateAudioKey() {
        save("Zzqx One", "Someone", "t/9.mp3", true);

        assertThrows(DataIntegrityViolationException.class,
                () -> save("Zzqx Two", "Someone", "t/9.mp3", true));
    }

    private void save(String title, String artist, String audioKey, boolean active) {
        songs.saveAndFlush(new Song(title, artist, null, 120, audioKey, null, active));
    }

    private List<String> titles(String pattern, int limit) {
        return songs.search(pattern, Limit.of(limit)).stream().map(Song::getTitle).toList();
    }
}
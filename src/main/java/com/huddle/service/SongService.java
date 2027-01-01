package com.huddle.service;

import com.huddle.dto.SongResponse;
import com.huddle.entity.Song;
import com.huddle.repository.SongRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@Service
public class SongService {

    private static final int MAX_RESULTS = 50;

    private final SongRepository songs;
    private final String mediaBaseUrl;

    public SongService(SongRepository songs, @Value("${huddle.media.base-url}") String mediaBaseUrl) {
        this.songs = songs;
        this.mediaBaseUrl = mediaBaseUrl.replaceAll("/+$", "");
    }

    public List<SongResponse> search(String query) {
        String text = query.strip().toLowerCase(Locale.ROOT)
                // '!' first, so the escapes added next are not escaped again
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return songs.search("%" + text + "%", Limit.of(MAX_RESULTS)).stream()
                .map(this::toResponse)
                .toList();
    }

    private SongResponse toResponse(Song song) {
        return new SongResponse(song.getId(), song.getTitle(), song.getArtist(), song.getAlbum(),
                song.getDurationSeconds(), url(song.getArtworkKey()), url(song.getAudioKey()));
    }

    private String url(String key) {
        return key == null ? null : mediaBaseUrl + "/" + UriUtils.encodePath(key, StandardCharsets.UTF_8);
    }
}
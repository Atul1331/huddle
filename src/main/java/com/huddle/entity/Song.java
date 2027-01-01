package com.huddle.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "songs")
public class Song {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "artist", nullable = false, length = 100)
    private String artist;

    @Column(name = "album", length = 150)
    private String album;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;

    @Column(name = "audio_key", nullable = false, unique = true)
    private String audioKey;

    @Column(name = "artwork_key")
    private String artworkKey;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    protected Song() {
        // Required by JPA
    }

    public Song(String title, String artist, String album, int durationSeconds,
                String audioKey, String artworkKey, boolean active) {
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.durationSeconds = durationSeconds;
        this.audioKey = audioKey;
        this.artworkKey = artworkKey;
        this.active = active;
    }

    public UUID getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getArtist() {
        return artist;
    }

    public String getAlbum() {
        return album;
    }

    public int getDurationSeconds() {
        return durationSeconds;
    }

    public String getAudioKey() {
        return audioKey;
    }

    public String getArtworkKey() {
        return artworkKey;
    }

    public boolean isActive() {
        return active;
    }
}
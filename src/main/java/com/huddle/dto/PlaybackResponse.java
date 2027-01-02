package com.huddle.dto;

/** Status is IDLE, PLAYING or PAUSED. current is null when idle. */
public record PlaybackResponse(String status, CurrentSongResponse current) {

    public static PlaybackResponse idle() {
        return new PlaybackResponse("IDLE", null);
    }
}
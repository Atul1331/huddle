package com.huddle.controller;

import com.huddle.dto.PlaybackCommandRequest;
import com.huddle.dto.PlaybackPositionRequest;
import com.huddle.dto.PlaybackResponse;
import com.huddle.security.AuthenticatedUser;
import com.huddle.service.PlaybackService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/rooms/{roomId}/playback")
public class PlaybackController {

    private final PlaybackService playback;

    public PlaybackController(PlaybackService playback) {
        this.playback = playback;
    }

    @GetMapping
    public PlaybackResponse get(@PathVariable UUID roomId,
                                @AuthenticationPrincipal AuthenticatedUser current) {
        return playback.get(current.userId(), roomId);
    }

    @PostMapping("/pause")
    public PlaybackResponse pause(@PathVariable UUID roomId,
                                  @Valid @RequestBody PlaybackPositionRequest request,
                                  @AuthenticationPrincipal AuthenticatedUser current) {
        return playback.pause(current.userId(), roomId, request.sessionId(), request.positionSeconds());
    }

    @PostMapping("/resume")
    public PlaybackResponse resume(@PathVariable UUID roomId,
                                   @Valid @RequestBody PlaybackCommandRequest request,
                                   @AuthenticationPrincipal AuthenticatedUser current) {
        return playback.resume(current.userId(), roomId, request.sessionId());
    }

    @PostMapping("/position")
    public PlaybackResponse position(@PathVariable UUID roomId,
                                     @Valid @RequestBody PlaybackPositionRequest request,
                                     @AuthenticationPrincipal AuthenticatedUser current) {
        return playback.updatePosition(current.userId(), roomId, request.sessionId(), request.positionSeconds());
    }

    @PostMapping("/next")
    public PlaybackResponse next(@PathVariable UUID roomId,
                                 @Valid @RequestBody PlaybackCommandRequest request,
                                 @AuthenticationPrincipal AuthenticatedUser current) {
        return playback.next(current.userId(), roomId, request.sessionId());
    }

    @PostMapping("/completed")
    public PlaybackResponse completed(@PathVariable UUID roomId,
                                      @Valid @RequestBody PlaybackCommandRequest request,
                                      @AuthenticationPrincipal AuthenticatedUser current) {
        return playback.complete(current.userId(), roomId, request.sessionId());
    }
}
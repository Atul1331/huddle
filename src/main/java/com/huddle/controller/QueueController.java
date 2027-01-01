package com.huddle.controller;

import com.huddle.dto.AddSongRequest;
import com.huddle.dto.QueueItemResponse;
import com.huddle.security.AuthenticatedUser;
import com.huddle.service.QueueService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/rooms/{roomId}/queue")
public class QueueController {

    private final QueueService queueService;

    public QueueController(QueueService queueService) {
        this.queueService = queueService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<QueueItemResponse> add(@PathVariable UUID roomId,
                                       @Valid @RequestBody AddSongRequest request,
                                       @AuthenticationPrincipal AuthenticatedUser current) {
        return queueService.add(current.userId(), roomId, request.songId());
    }

    @GetMapping
    public List<QueueItemResponse> get(@PathVariable UUID roomId,
                                       @AuthenticationPrincipal AuthenticatedUser current) {
        return queueService.get(current.userId(), roomId);
    }

    @DeleteMapping("/{entryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID roomId, @PathVariable UUID entryId,
                       @AuthenticationPrincipal AuthenticatedUser current) {
        queueService.remove(current.userId(), roomId, entryId);
    }
}
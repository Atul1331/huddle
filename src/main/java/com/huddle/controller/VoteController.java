package com.huddle.controller;

import com.huddle.dto.QueueItemResponse;
import com.huddle.security.AuthenticatedUser;
import com.huddle.service.VoteService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/rooms/{roomId}/queue/{entryId}/vote")
public class VoteController {

    private final VoteService voteService;

    public VoteController(VoteService voteService) {
        this.voteService = voteService;
    }

    @PostMapping
    public List<QueueItemResponse> vote(@PathVariable UUID roomId, @PathVariable UUID entryId,
                                        @AuthenticationPrincipal AuthenticatedUser current) {
        return voteService.vote(current.userId(), roomId, entryId);
    }

    @DeleteMapping
    public List<QueueItemResponse> unvote(@PathVariable UUID roomId, @PathVariable UUID entryId,
                                          @AuthenticationPrincipal AuthenticatedUser current) {
        return voteService.unvote(current.userId(), roomId, entryId);
    }
}
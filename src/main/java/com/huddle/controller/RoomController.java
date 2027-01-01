package com.huddle.controller;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.JoinRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.TransferHostRequest;
import com.huddle.security.AuthenticatedUser;
import com.huddle.service.RoomService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoomResponse create(@Valid @RequestBody CreateRoomRequest request,
                               @AuthenticationPrincipal AuthenticatedUser current) {
        return roomService.create(current.user(), request);
    }

    @PostMapping("/{roomCode}/join")
    public RoomResponse join(@PathVariable String roomCode,
                             @Valid @RequestBody JoinRoomRequest request,
                             @AuthenticationPrincipal AuthenticatedUser current) {
        return roomService.join(current.user(), roomCode, request);
    }

    @GetMapping("/{roomCode}")
    public RoomResponse get(@PathVariable String roomCode,
                            @AuthenticationPrincipal AuthenticatedUser current) {
        return roomService.get(current.userId(), roomCode);
    }

    @PostMapping("/{roomId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@PathVariable UUID roomId,
                      @AuthenticationPrincipal AuthenticatedUser current) {
        roomService.leave(current.userId(), roomId);
    }

    @DeleteMapping("/{roomId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable UUID roomId, @PathVariable UUID userId,
                             @AuthenticationPrincipal AuthenticatedUser current) {
        roomService.removeMember(current.userId(), roomId, userId);
    }

    @PostMapping("/{roomId}/transfer-host")
    public RoomResponse transferHost(@PathVariable UUID roomId,
                                     @Valid @RequestBody TransferHostRequest request,
                                     @AuthenticationPrincipal AuthenticatedUser current) {
        return roomService.transferHost(current.userId(), roomId, request.userId());
    }

    @PostMapping("/{roomId}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@PathVariable UUID roomId,
                      @AuthenticationPrincipal AuthenticatedUser current) {
        roomService.close(current.userId(), roomId);
    }
}
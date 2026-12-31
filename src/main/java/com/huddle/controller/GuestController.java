package com.huddle.controller;

import com.huddle.dto.CreateGuestRequest;
import com.huddle.dto.GuestResponse;
import com.huddle.security.AuthenticatedUser;
import com.huddle.service.GuestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/guests")
public class GuestController {

    private final GuestService guestService;

    public GuestController(GuestService guestService) {
        this.guestService = guestService;
    }

    @PostMapping
    public ResponseEntity<GuestResponse> create(@Valid @RequestBody CreateGuestRequest request,
                                                @AuthenticationPrincipal AuthenticatedUser current) {
        // Already identified: return the same user instead of creating another
        if (current != null) {
            return ResponseEntity.ok(new GuestResponse(current.user(), null, current.sessionExpiresAt()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(guestService.create(request.displayName()));
    }
}
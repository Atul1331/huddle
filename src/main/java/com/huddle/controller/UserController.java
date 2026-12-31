package com.huddle.controller;

import com.huddle.dto.UserResponse;
import com.huddle.security.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    // The filter already loaded the user, so no second query is needed
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser current) {
        return current.user();
    }
}
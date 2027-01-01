package com.huddle.controller;

import com.huddle.dto.SongResponse;
import com.huddle.service.SongService;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/songs")
public class SongController {

    private final SongService songService;

    public SongController(SongService songService) {
        this.songService = songService;
    }

    @GetMapping
    public List<SongResponse> search(
            @RequestParam(defaultValue = "")
            @Size(max = 100, message = "Search text must be at most 100 characters.")
            @Pattern(regexp = "\\P{Cc}*", message = "Search text contains invalid characters.")
            String query) {
        return songService.search(query);
    }
}
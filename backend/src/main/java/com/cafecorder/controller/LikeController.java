package com.cafecorder.controller;

import com.cafecorder.service.LikeService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Signed in only. The counts themselves are public and come with the feed.
@RestController
@RequestMapping("/api/likes")
public class LikeController {

    private final LikeService likes;

    public LikeController(LikeService likes) {
        this.likes = likes;
    }

    // ids of the visits you've liked
    @GetMapping
    public List<Long> mine(@AuthenticationPrincipal Jwt jwt) {
        return likes.mine(CurrentUser.id(jwt));
    }

    @PutMapping("/{visitId}")
    public ResponseEntity<Void> like(@AuthenticationPrincipal Jwt jwt, @PathVariable Long visitId) {
        likes.like(CurrentUser.id(jwt), visitId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{visitId}")
    public ResponseEntity<Void> unlike(@AuthenticationPrincipal Jwt jwt, @PathVariable Long visitId) {
        likes.unlike(CurrentUser.id(jwt), visitId);
        return ResponseEntity.noContent().build();
    }
}

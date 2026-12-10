package com.cafecorder.controller;

import com.cafecorder.dto.SavedCafeDtos.SaveRequest;
import com.cafecorder.dto.SavedCafeDtos.SavedCafeResponse;
import com.cafecorder.service.SavedCafeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Your "want to go" list. Signed in only.
@RestController
@RequestMapping("/api/saved")
public class SavedCafeController {

    private final SavedCafeService service;

    public SavedCafeController(SavedCafeService service) {
        this.service = service;
    }

    @GetMapping
    public List<SavedCafeResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(CurrentUser.id(jwt));
    }

    // POST {"visitId": 23}: save the cafe from that shared post
    @PostMapping
    public SavedCafeResponse save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SaveRequest request) {
        return service.save(CurrentUser.id(jwt), request.visitId());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.remove(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}

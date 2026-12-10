package com.cafecorder.controller;

import com.cafecorder.service.PhotoStore;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

// Public, like the feed that links to them. A key always means the same image, so browsers may keep it for good.
@RestController
@RequestMapping("/api/photos")
public class PhotoController {

    private static final CacheControl FOREVER = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    private final PhotoStore photos;

    public PhotoController(PhotoStore photos) {
        this.photos = photos;
    }

    @GetMapping("/{key}")
    public ResponseEntity<byte[]> photo(@PathVariable String key) {
        return serve(key, false);
    }

    // smaller version for lists, tiles and map pins
    @GetMapping("/{key}/thumb")
    public ResponseEntity<byte[]> thumb(@PathVariable String key) {
        return serve(key, true);
    }

    private ResponseEntity<byte[]> serve(String key, boolean thumb) {
        return photos.load(key, thumb)
                .map(image -> ResponseEntity.ok()
                        .cacheControl(FOREVER)
                        .contentType(MediaType.parseMediaType(image.contentType()))
                        .body(image.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}

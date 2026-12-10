package com.cafecorder.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

// Photos used to be saved as data: URLs inside cafe_visits.photo_url. On startup, moves any that are
// left into visit_photos, one at a time so memory stays low. Nothing to do once they've all moved.
@Component
class PhotoMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PhotoMigration.class);

    private final JdbcTemplate jdbc;
    private final PhotoStore photos;

    PhotoMigration(JdbcTemplate jdbc, PhotoStore photos) {
        this.jdbc = jdbc;
        this.photos = photos;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<Long> ids = jdbc.queryForList("select id from cafe_visits where photo_url like 'data:%'", Long.class);
        int moved = 0;
        for (Long id : ids) {
            try {
                String data = jdbc.queryForObject("select photo_url from cafe_visits where id = ?", String.class, id);
                if (data == null || !data.startsWith("data:")) {
                    continue;
                }
                String key = photos.save(data);
                int updated = jdbc.update(
                        "update cafe_visits set photo_key = ?, photo_url = null where id = ? and photo_url like 'data:%'",
                        key, id);
                if (updated == 1) {
                    moved++;
                } else {
                    photos.delete(key); // edited in the meantime
                }
            } catch (RuntimeException e) {
                log.warn("Couldn't move the photo for visit {}: {}", id, e.getMessage());
            }
        }
        if (moved > 0) {
            log.info("Moved {} photos into visit_photos", moved);
        }
    }
}

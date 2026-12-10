package com.cafecorder.service;

import com.cafecorder.exception.OwnPostException;
import com.cafecorder.exception.VisitNotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Likes on shared visits. Liking twice or unliking something you never liked is a no-op.
@Service
public class LikeService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public LikeService(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    // the visits you've liked, so the feed can show a filled heart
    public List<Long> mine(Long userId) {
        return jdbc.queryForList("select visit_id from visit_likes where user_id = ?", Long.class, userId);
    }

    // only other people's shared visits can be liked; a private one looks missing, same as in the logbook
    public void like(Long userId, Long visitId) {
        int added = jdbc.update("""
                insert into visit_likes (user_id, visit_id)
                select ?, id from cafe_visits where id = ? and shared = true and user_id <> ?
                on conflict do nothing""", userId, visitId, userId);
        if (added > 0) {
            return;
        }
        if (!isShared(visitId)) {
            throw new VisitNotFoundException(visitId);
        }
        if (userId.equals(ownerOf(visitId))) {
            throw new OwnPostException("You can't like your own post");
        }
    }

    public void unlike(Long userId, Long visitId) {
        jdbc.update("delete from visit_likes where user_id = ? and visit_id = ?", userId, visitId);
    }

    // likes on a visit, leaving out the owner's own
    public long fromOthers(Long visitId, Long ownerId) {
        Long n = jdbc.queryForObject("select count(*) from visit_likes where visit_id = ? and user_id <> ?",
                Long.class, visitId, ownerId);
        return n == null ? 0 : n;
    }

    // likes per visit in one query; visits nobody liked are left out
    public Map<Long, Long> counts(Collection<Long> visitIds) {
        Map<Long, Long> counts = new HashMap<>();
        if (visitIds.isEmpty()) {
            return counts;
        }
        named.query("select visit_id, count(*) from visit_likes where visit_id in (:ids) group by visit_id",
                Map.of("ids", visitIds), rs -> {
                    counts.put(rs.getLong(1), rs.getLong(2));
                });
        return counts;
    }

    private boolean isShared(Long visitId) {
        Boolean shared = jdbc.query("select shared from cafe_visits where id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : null, visitId);
        return Boolean.TRUE.equals(shared);
    }

    private Long ownerOf(Long visitId) {
        return jdbc.query("select user_id from cafe_visits where id = ?",
                rs -> rs.next() ? rs.getLong(1) : null, visitId);
    }
}

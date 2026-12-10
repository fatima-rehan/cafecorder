package com.cafecorder.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// For the uptime pinger that keeps the free Render instance awake. The tiny query also counts as
// activity on the free Supabase project, which is paused after a week without any.
@RestController
public class HealthController {

    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/health")
    public String health() {
        jdbc.queryForObject("select 1", Integer.class);
        return "ok";
    }
}

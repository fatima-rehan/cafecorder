package com.cafecorder.model;

import jakarta.persistence.*;

import java.time.Instant;

// A cafe on someone's "want to go" list. The details are a copy, so the post it was saved from can be deleted.
@Entity
@Table(name = "saved_cafes")
public class SavedCafe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 120)
    private String neighbourhood;

    @Column(length = 120)
    private String city;

    @Column(length = 200)
    private String address;

    private Double latitude;
    private Double longitude;

    // the post it was saved from, for its photo; null once that post is deleted
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_visit_id")
    private Cafe source;

    @Column(name = "saved_at", nullable = false)
    private Instant savedAt = Instant.now();

    protected SavedCafe() {
        // JPA needs a no-arg constructor
    }

    public SavedCafe(Long userId, Cafe from) {
        this.userId = userId;
        this.name = from.getName();
        this.neighbourhood = from.getNeighbourhood();
        this.city = from.getCity();
        this.address = from.getAddress();
        this.latitude = from.getLatitude();
        this.longitude = from.getLongitude();
        this.source = from;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getName() { return name; }
    public String getNeighbourhood() { return neighbourhood; }
    public String getCity() { return city; }
    public String getAddress() { return address; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public Cafe getSource() { return source; }
    public Instant getSavedAt() { return savedAt; }
}

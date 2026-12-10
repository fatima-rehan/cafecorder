package com.cafecorder.service;

import com.cafecorder.dto.Reactions;
import com.cafecorder.dto.SortOption;
import com.cafecorder.dto.VisitRequest;
import com.cafecorder.dto.VisitResponse;
import com.cafecorder.dto.VisitStats;
import com.cafecorder.exception.VisitNotFoundException;
import com.cafecorder.model.Cafe;
import com.cafecorder.model.CafeKind;
import com.cafecorder.model.Extra;
import com.cafecorder.model.StudyCafe;
import com.cafecorder.repository.CafeRepository;
import com.cafecorder.repository.UserRepository;
import com.cafecorder.service.Geocoder.Coordinates;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

// What CafeTracker used to do, with Postgres instead of an ArrayList. Every method works on one user's visits.
@Service
@Transactional(readOnly = true)
public class CafeService {

    private final CafeRepository repository;
    private final UserRepository users;
    private final Geocoder geocoder;
    private final PhotoStore photos;
    private final LikeService likes;
    private final SavedCafeService saves;

    // constructor injection: Spring passes in the dependencies, and tests can pass in mocks
    public CafeService(CafeRepository repository, UserRepository users, Geocoder geocoder, PhotoStore photos,
                       LikeService likes, SavedCafeService saves) {
        this.repository = repository;
        this.users = users;
        this.geocoder = geocoder;
        this.photos = photos;
        this.likes = likes;
        this.saves = saves;
    }

    // neighbourhood and kind are both optional
    public List<VisitResponse> list(Long userId, String neighbourhood, CafeKind kind, SortOption sort) {
        String area = trimToNull(neighbourhood);
        Sort order = sort.toSort();
        List<Cafe> cafes;
        if (kind == null) {
            cafes = area == null
                    ? repository.findByUserId(userId, order)
                    : repository.findByUserIdAndNeighbourhoodIgnoreCase(userId, area, order);
        } else {
            cafes = area == null
                    ? repository.findByUserIdAndKindsContaining(userId, kind, order)
                    : repository.findByUserIdAndNeighbourhoodIgnoreCaseAndKindsContaining(userId, area, kind, order);
        }
        return cafes.stream().map(VisitResponse::from).toList();
    }

    public VisitResponse get(Long userId, Long id) {
        return VisitResponse.from(find(userId, id));
    }

    // so Explore can tell which public posts are yours (view only) without the feed exposing owners
    public List<Long> ids(Long userId) {
        return repository.findIdsByUserId(userId);
    }

    // your own like or save doesn't count
    public Reactions reactions(Long userId, Long id) {
        Cafe visit = find(userId, id);
        return new Reactions(likes.fromOthers(id, userId),
                saves.fromOthers(visit.getName(), visit.getNeighbourhood(), userId));
    }

    public List<String> neighbourhoods(Long userId) {
        return repository.findNeighbourhoods(userId);
    }

    public VisitStats stats(Long userId) {
        BigDecimal total = Objects.requireNonNullElse(repository.totalSpent(userId), BigDecimal.ZERO)
                .add(Objects.requireNonNullElse(repository.extrasSpent(userId), BigDecimal.ZERO));
        return new VisitStats(repository.countByUserId(userId), repository.countUniqueCafes(userId), total,
                repository.averageRating(userId));
    }

    @Transactional
    public VisitResponse create(Long userId, VisitRequest request) {
        Cafe cafe = toEntity(userId, request);
        applyPhoto(cafe, request, null);
        applyAddress(cafe, request, null);
        return VisitResponse.from(repository.save(cafe));
    }

    @Transactional
    public VisitResponse update(Long userId, Long id, VisitRequest request) {
        Cafe existing = find(userId, id);

        // A row can't change its visit_type (or Java class) in place, so switching
        // regular <-> study deletes the old row and saves a new one with a new id.
        if (existing.isStudySpot() != request.study()) {
            Cafe replacement = toEntity(userId, request);
            applyPhoto(replacement, request, existing.getPhotoKey());
            applyAddress(replacement, request, existing);
            repository.delete(existing);
            return VisitResponse.from(repository.save(replacement));
        }

        // Same type: just change the fields. The transaction saves them on commit (dirty checking).
        applyBaseFields(existing, request);
        applyPhoto(existing, request, existing.getPhotoKey());
        applyAddress(existing, request, existing);
        if (existing instanceof StudyCafe study) {
            applyStudyFields(study, request);
        }
        return VisitResponse.from(existing);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Cafe cafe = find(userId, id);
        repository.delete(cafe);
        if (cafe.getPhotoKey() != null) {
            photos.delete(cafe.getPhotoKey());
        }
    }

    // owner check lives in the query, so someone else's visit looks exactly like a missing one
    private Cafe find(Long userId, Long id) {
        return repository.findByIdAndUserId(id, userId).orElseThrow(() -> new VisitNotFoundException(id));
    }

    private Cafe toEntity(Long userId, VisitRequest r) {
        Cafe cafe = newCafe(r);
        // a reference (just the id), so no extra SELECT for the user
        cafe.setUser(users.getReferenceById(userId));
        cafe.setShared(r.isShareable());
        cafe.setShowName(r.nameShown());
        cafe.setNotes(r.notesOrNull(), r.notesShared());
        cafe.setExtras(toExtras(r));
        cafe.setKinds(r.kindsOrEmpty());
        return cafe;
    }

    private static List<Extra> toExtras(VisitRequest r) {
        return r.extrasOrEmpty().stream().map(e -> new Extra(e.name().trim(), e.price())).toList();
    }

    private Cafe newCafe(VisitRequest r) {
        if (r.study()) {
            return new StudyCafe(r.name().trim(), r.neighbourhood().trim(), r.visitDate(), r.order().trim(),
                    r.price(), r.rating(), Boolean.TRUE.equals(r.hasWifi()), Boolean.TRUE.equals(r.hasOutlets()),
                    r.seating(), r.laptopPolicy(), r.noiseLevel());
        }
        return new Cafe(r.name().trim(), r.neighbourhood().trim(), r.visitDate(), r.order().trim(),
                r.price(), r.rating());
    }

    private void applyBaseFields(Cafe cafe, VisitRequest r) {
        cafe.setName(r.name().trim());
        cafe.setNeighbourhood(r.neighbourhood().trim());
        cafe.setVisitDate(r.visitDate());
        cafe.setOrder(r.order().trim());
        cafe.setPrice(r.price());
        cafe.setRating(r.rating());
        cafe.setShared(r.isShareable());
        cafe.setShowName(r.nameShown());
        cafe.setNotes(r.notesOrNull(), r.notesShared());
        cafe.setExtras(toExtras(r));
        cafe.setKinds(r.kindsOrEmpty());
    }

    // An upload is stored and gets a new key; the visit's own photo link sent back unchanged keeps it.
    // Someone else's photo link is ignored, so deleting this visit can never remove their photo.
    // The old upload goes once nothing points at it.
    private void applyPhoto(Cafe target, VisitRequest r, String oldKey) {
        String sent = blankToNull(r.photoUrl());
        String key = null;
        String url = null;
        if (sent != null && sent.startsWith("data:")) {
            key = photos.save(sent);
        } else if (sent != null && sent.startsWith(PhotoStore.URL_PREFIX)) {
            key = Objects.equals(PhotoStore.keyOf(sent), oldKey) ? oldKey : null;
        } else {
            url = sent;
        }
        target.setPhoto(key, url);
        if (oldKey != null && !oldKey.equals(key)) {
            photos.delete(oldKey);
        }
    }

    // Coordinates picked in the app win. Otherwise only a new or changed address is geocoded;
    // an unchanged one keeps the coordinates it already has.
    private void applyAddress(Cafe target, VisitRequest r, Cafe before) {
        String address = trimToNull(r.address());
        String city = trimToNull(r.city());
        if (address == null) {
            target.setLocation(null, city, null, null);
            return;
        }
        if (r.latitude() != null) {
            target.setLocation(address, city, r.latitude(), r.longitude());
            return;
        }
        if (before != null && Objects.equals(address, before.getAddress()) && Objects.equals(city, before.getCity())) {
            target.setLocation(address, city, before.getLatitude(), before.getLongitude());
            return;
        }
        Optional<Coordinates> found = geocoder.locate(city == null ? address : address + ", " + city);
        target.setLocation(address, city,
                found.map(Coordinates::latitude).orElse(null),
                found.map(Coordinates::longitude).orElse(null));
    }

    private static String trimToNull(String s) {
        return s == null ? null : blankToNull(s.trim());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private void applyStudyFields(StudyCafe study, VisitRequest r) {
        study.setHasWifi(Boolean.TRUE.equals(r.hasWifi()));
        study.setHasOutlets(Boolean.TRUE.equals(r.hasOutlets()));
        study.setSeating(r.seating());
        study.setLaptopPolicy(r.laptopPolicy());
        study.setNoiseLevel(r.noiseLevel());
    }
}

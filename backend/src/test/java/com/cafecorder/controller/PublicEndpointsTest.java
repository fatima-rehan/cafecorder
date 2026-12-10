package com.cafecorder.controller;

import com.cafecorder.config.SecurityConfig;
import com.cafecorder.dto.AuthDtos.AuthResponse;
import com.cafecorder.dto.AuthDtos.UserResponse;
import com.cafecorder.dto.FeedDtos.FeedItem;
import com.cafecorder.dto.FeedDtos.MapCafe;
import com.cafecorder.dto.FeedDtos.TopCafe;
import com.cafecorder.exception.EmailTakenException;
import com.cafecorder.exception.VisitNotFoundException;
import com.cafecorder.service.AuthService;
import com.cafecorder.model.CafeKind;
import com.cafecorder.model.NoiseLevel;
import com.cafecorder.model.Seating;
import com.cafecorder.service.FeedService;
import com.cafecorder.service.FeedService.FeedSort;
import com.cafecorder.service.PhotoStore;
import com.cafecorder.service.PhotoStore.Image;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Sign up, log in and the public feed work without a token; /me doesn't
@WebMvcTest({AuthController.class, FeedController.class, HealthController.class, PhotoController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = "app.jwt.secret=test-secret-that-is-definitely-32-bytes-long")
class PublicEndpointsTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthService auth;

    @MockitoBean
    private FeedService feed;

    @MockitoBean
    private PhotoStore photos;

    @MockitoBean
    private JdbcTemplate jdbc;

    @Test
    void feedPhotosAreOpenToEveryoneAndShowPriceButNoEmail() throws Exception {
        when(feed.photos(FeedSort.TOP, null, null, 0)).thenReturn(List.of(new FeedItem(3L, "18Feet", "Queen West",
                LocalDate.of(2026, 9, 26), "Dalgona matcha", new BigDecimal("6.50"), List.of(),
                new BigDecimal("6.50"), 5, "/api/photos/abc", true, "Fatima", null, null, List.of(CafeKind.MATCHA),
                "/api/photos/abc/thumb", 4, null, null, null, null, null, null)));

        mvc.perform(get("/api/feed/photos").param("sort", "TOP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].author").value("Fatima"))
                .andExpect(jsonPath("$[0].price").value(6.50))
                .andExpect(jsonPath("$[0].thumbUrl").value("/api/photos/abc/thumb"))
                .andExpect(jsonPath("$[0].likes").value(4))
                .andExpect(jsonPath("$[0].email").doesNotExist());
    }

    @Test
    void guestsCanOpenOneSharedPostWithItsLikes() throws Exception {
        when(feed.post(3L)).thenReturn(new FeedItem(3L, "18Feet", "Queen West",
                LocalDate.of(2026, 9, 26), "Dalgona matcha", new BigDecimal("6.50"), List.of(),
                new BigDecimal("6.50"), 5, null, true, "Fatima", null, null, List.of(CafeKind.MATCHA), null, 2, "yumm!",
                true, true, Seating.GOOD, null, NoiseLevel.QUIET));
        when(feed.post(4L)).thenThrow(new VisitNotFoundException(4L));

        mvc.perform(get("/api/feed/visits/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likes").value(2))
                .andExpect(jsonPath("$.notes").value("yumm!"))
                .andExpect(jsonPath("$.seating").value("GOOD"));
        mvc.perform(get("/api/feed/visits/4")).andExpect(status().isNotFound());
    }

    @Test
    void healthCheckIsOpenAndPingsTheDatabase() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk());

        verify(jdbc).queryForObject("select 1", Integer.class);
        verifyNoInteractions(feed, auth);
    }

    // a key always means the same image, so browsers (and an expired token) can't get in the way
    @Test
    void photosAreOpenAndCachedForGood() throws Exception {
        when(photos.load("abc", true)).thenReturn(Optional.of(new Image("image/jpeg", new byte[] {1, 2, 3})));

        mvc.perform(get("/api/photos/abc/thumb").header("Authorization", "Bearer expired.or.garbage"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"))
                .andExpect(content().bytes(new byte[] {1, 2, 3}));
    }

    @Test
    void anUnknownPhotoIs404() throws Exception {
        when(photos.load("gone", false)).thenReturn(Optional.empty());

        mvc.perform(get("/api/photos/gone")).andExpect(status().isNotFound());
    }

    @Test
    void guestsCanPageThroughOlderPosts() throws Exception {
        when(feed.photos(FeedSort.RECENT, null, null, 1)).thenReturn(List.of());

        mvc.perform(get("/api/feed/photos").param("page", "1"))
                .andExpect(status().isOk());

        verify(feed).photos(FeedSort.RECENT, null, null, 1);
    }

    @Test
    void guestsCanFilterEveryTabByKindAndCity() throws Exception {
        when(feed.photos(FeedSort.RECENT, CafeKind.YEMENI, "Dubai", 0)).thenReturn(List.of());
        when(feed.topCafes(FeedSort.TOP, CafeKind.YEMENI, "Dubai")).thenReturn(List.of());
        when(feed.mapCafes(CafeKind.YEMENI, "Dubai")).thenReturn(List.of());

        for (String tab : List.of("photos", "top-cafes", "map")) {
            mvc.perform(get("/api/feed/" + tab).param("kind", "YEMENI").param("city", "Dubai"))
                    .andExpect(status().isOk());
        }

        verify(feed).photos(FeedSort.RECENT, CafeKind.YEMENI, "Dubai", 0);
        verify(feed).topCafes(FeedSort.TOP, CafeKind.YEMENI, "Dubai");
        verify(feed).mapCafes(CafeKind.YEMENI, "Dubai");
    }

    @Test
    void guestsCanListTheCitiesForTheFilter() throws Exception {
        when(feed.cities()).thenReturn(List.of("Dubai", "Toronto"));

        mvc.perform(get("/api/feed/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1]").value("Toronto"));
    }

    @Test
    void topCafesAreOpenToEveryone() throws Exception {
        when(feed.topCafes(FeedSort.RECENT, null, null))
                .thenReturn(List.of(new TopCafe("18Feet", "Queen West", "Toronto", 4.8, 5, null, 3L, 2, 1, List.of(3L))));

        mvc.perform(get("/api/feed/top-cafes").param("sort", "RECENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].city").value("Toronto"))
                .andExpect(jsonPath("$[0].averageRating").value(4.8))
                .andExpect(jsonPath("$[0].visits").value(5));
    }

    @Test
    void anExpiredTokenLeftInTheBrowserDoesNotBreakTheFeed() throws Exception {
        when(feed.mapCafes(null, null)).thenReturn(List.of());

        mvc.perform(get("/api/feed/map").header("Authorization", "Bearer expired.or.garbage"))
                .andExpect(status().isOk());
        // but it's still rejected anywhere that needs a login
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer expired.or.garbage"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void mapPinsAreOpenToEveryone() throws Exception {
        when(feed.mapCafes(null, null)).thenReturn(List.of(
                new MapCafe("18Feet", "1 Queen St W, Toronto", "Toronto", 43.65, -79.38, 3, 4.7, null, List.of(3L, 26L, 40L))));

        mvc.perform(get("/api/feed/map"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].latitude").value(43.65))
                .andExpect(jsonPath("$[0].longitude").value(-79.38))
                .andExpect(jsonPath("$[0].address").value("1 Queen St W, Toronto"));
    }

    @Test
    void registerReturns201WithAToken() throws Exception {
        when(auth.register(any())).thenReturn(new AuthResponse("token-123", new UserResponse(1L, "f@x.com", "Fatima")));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"f@x.com","password":"coffee123","displayName":"Fatima"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("token-123"))
                .andExpect(jsonPath("$.user.displayName").value("Fatima"));
    }

    @Test
    void registerRejectsShortPasswordAndBadEmail() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"not-an-email","password":"short","displayName":"Fatima"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());

        verifyNoInteractions(auth);
    }

    @Test
    void duplicateEmailIs409() throws Exception {
        when(auth.register(any())).thenThrow(new EmailTakenException());

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"f@x.com","password":"coffee123","displayName":"Fatima"}
                        """))
                .andExpect(status().isConflict());
    }

    @Test
    void wrongPasswordIs401() throws Exception {
        when(auth.login(any())).thenThrow(new BadCredentialsException("Email or password is incorrect"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"f@x.com","password":"wrong-password"}
                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));
    }

    @Test
    void meNeedsAToken() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    // like counts are public with the feed, but liking and the want-to-go list need an account
    @Test
    void likingAndSavingNeedAToken() throws Exception {
        mvc.perform(put("/api/likes/3")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/likes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/saved")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/saved").contentType(MediaType.APPLICATION_JSON).content("{\"visitId\":3}"))
                .andExpect(status().isUnauthorized());
    }

    // the browser asks first (preflight) before sending a cross-origin request with a token
    @Test
    void reactDevServerPassesCors() throws Exception {
        mvc.perform(options("/api/visits")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mvc.perform(options("/api/visits")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}

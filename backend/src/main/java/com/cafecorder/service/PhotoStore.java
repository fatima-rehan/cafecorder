package com.cafecorder.service;

import com.cafecorder.model.Cafe;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * Uploaded photos live in their own table, not in cafe_visits, so listing visits never pulls the
 * images out of the database (Supabase's free plan counts every byte that leaves it).
 * Each photo gets a random key that never changes; a new photo gets a new key. That's what lets
 * browsers cache /api/photos/{key} forever, so each image is downloaded about once per visitor.
 */
@Service
public class PhotoStore {

    public static final String URL_PREFIX = "/api/photos/";
    static final int THUMB_WIDTH = 600;
    private static final int CACHED_IMAGES = 150;
    private static final Pattern DATA_URL = Pattern.compile("^data:(image/(?:jpeg|png|webp));base64,(.+)$", Pattern.DOTALL);
    private static final Pattern PHOTO_LINK = Pattern.compile("^" + URL_PREFIX + "([A-Za-z0-9_-]{1,32})$");

    public record Image(String contentType, byte[] bytes) {
    }

    private final JdbcTemplate jdbc;
    private final SecureRandom random = new SecureRandom();
    // keys never change meaning, so a cached image can't go stale; this saves a database read per view
    private final Map<String, Image> cache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > CACHED_IMAGES;
        }
    });

    public PhotoStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // what the API hands out for a visit's photo: our own link for an upload, or the https link it was given
    public static String urlOf(Cafe cafe) {
        return cafe.getPhotoKey() != null ? URL_PREFIX + cafe.getPhotoKey() : cafe.getPhotoUrl();
    }

    public static String thumbUrlOf(Cafe cafe) {
        return cafe.getPhotoKey() != null ? URL_PREFIX + cafe.getPhotoKey() + "/thumb" : cafe.getPhotoUrl();
    }

    // the key in a link from urlOf, or null if it isn't one of ours
    public static String keyOf(String url) {
        Matcher m = PHOTO_LINK.matcher(url);
        return m.matches() ? m.group(1) : null;
    }

    // stores a data:image/...;base64 upload and returns its new key
    public String save(String dataUrl) {
        Matcher m = DATA_URL.matcher(dataUrl);
        if (!m.matches()) {
            throw new IllegalArgumentException("not an image upload");
        }
        String type = m.group(1);
        byte[] image = Base64.getMimeDecoder().decode(m.group(2));
        byte[] thumb = thumbnail(image);
        String key = newKey();
        jdbc.update("insert into visit_photos (photo_key, content_type, image, thumb_type, thumb) values (?, ?, ?, ?, ?)",
                key, type, image, thumb == null ? type : "image/jpeg", thumb == null ? image : thumb);
        return key;
    }

    public Optional<Image> load(String key, boolean thumb) {
        String cacheKey = thumb ? key + "/thumb" : key;
        Image hit = cache.get(cacheKey);
        if (hit != null) {
            return Optional.of(hit);
        }
        String sql = thumb
                ? "select thumb_type, thumb from visit_photos where photo_key = ?"
                : "select content_type, image from visit_photos where photo_key = ?";
        Image found = jdbc.query(sql, rs -> rs.next() ? new Image(rs.getString(1), rs.getBytes(2)) : null, key);
        if (found != null) {
            cache.put(cacheKey, found);
        }
        return Optional.ofNullable(found);
    }

    public void delete(String key) {
        jdbc.update("delete from visit_photos where photo_key = ?", key);
        cache.remove(key);
        cache.remove(key + "/thumb");
    }

    private String newKey() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // A smaller JPEG for lists and pins. null when the original is already small enough,
    // or in a format ImageIO can't read (WebP), in which case lists just use the original.
    static byte[] thumbnail(byte[] original) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(original));
            if (source == null || source.getWidth() <= THUMB_WIDTH) {
                return null;
            }
            int height = Math.max(1, Math.round(source.getHeight() * (float) THUMB_WIDTH / source.getWidth()));
            BufferedImage small = new BufferedImage(THUMB_WIDTH, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = small.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            // JPEG has no transparency; without this a transparent PNG turns black
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, THUMB_WIDTH, height);
            g.drawImage(source, 0, 0, THUMB_WIDTH, height, null);
            g.dispose();
            return jpeg(small, 0.8f);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static byte[] jpeg(BufferedImage image, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam params = writer.getDefaultWriteParam();
        params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        params.setCompressionQuality(quality);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), params);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}

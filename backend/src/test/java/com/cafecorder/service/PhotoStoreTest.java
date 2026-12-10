package com.cafecorder.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class PhotoStoreTest {

    private static byte[] jpeg(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpeg", out);
        return out.toByteArray();
    }

    @Test
    void aBigPhotoGetsASmallerThumbnailWithTheSameShape() throws IOException {
        byte[] thumb = PhotoStore.thumbnail(jpeg(1200, 900));

        BufferedImage small = ImageIO.read(new ByteArrayInputStream(thumb));
        assertThat(small.getWidth()).isEqualTo(PhotoStore.THUMB_WIDTH);
        assertThat(small.getHeight()).isEqualTo(450);
    }

    @Test
    void aSmallPhotoOrOneThatIsNotAnImageKeepsTheOriginal() throws IOException {
        assertThat(PhotoStore.thumbnail(jpeg(400, 300))).isNull();
        assertThat(PhotoStore.thumbnail(new byte[] {1, 2, 3})).isNull();
    }

    @Test
    void onlyOurOwnPhotoLinksHaveAKey() {
        assertThat(PhotoStore.keyOf("/api/photos/abc_D-9")).isEqualTo("abc_D-9");
        assertThat(PhotoStore.keyOf("/api/photos/abc/thumb")).isNull();
        assertThat(PhotoStore.keyOf("https://example.com/api/photos/abc")).isNull();
    }
}

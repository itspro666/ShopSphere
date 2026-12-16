package com.shopsphere.product.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetAddress;

import static org.junit.jupiter.api.Assertions.*;

class RemoteProductImageFetcherTest {
    private final RemoteProductImageFetcher fetcher = new RemoteProductImageFetcher(
            "cdn.dummyjson.com,covers.openlibrary.org", 5 * 1024 * 1024);

    @AfterEach
    void closeFetcher() throws java.io.IOException {
        fetcher.closeHttpClient();
    }

    @Test
    void acceptsOnlyAllowlistedHttpsImageHosts() {
        assertEquals("cdn.dummyjson.com", fetcher.validateUri(
                "https://cdn.dummyjson.com/product-images/a/1.webp").getHost());
        assertThrows(ProductImageImportException.class,
                () -> fetcher.validateUri("http://cdn.dummyjson.com/a.png"));
        assertThrows(ProductImageImportException.class,
                () -> fetcher.validateUri("https://untrusted.example/a.png"));
        assertThrows(ProductImageImportException.class,
                () -> fetcher.validateUri("https://cdn.dummyjson.com:8443/a.png"));
        assertThrows(ProductImageImportException.class,
                () -> fetcher.validateUri("https://user:pass@cdn.dummyjson.com/a.png"));
    }

    @Test
    void rejectsPrivateAndNonPublicAddressRanges() throws Exception {
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("127.0.0.1")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("10.0.0.5")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("192.168.1.2")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("192.0.0.1")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("192.0.0.8")));
        assertTrue(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("192.0.0.9")));
        assertTrue(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("192.0.0.10")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("169.254.169.254")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("2001:db8::1")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("2001:2::1")));
        assertFalse(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("2002::1")));
        assertTrue(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("2001:4860:4860::8888")));
        assertTrue(RemoteProductImageFetcher.isPublicUnicast(InetAddress.getByName("8.8.8.8")));
    }

    @Test
    void decodesPngAndNormalizesItToJpeg() throws Exception {
        BufferedImage source = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = source.createGraphics();
        try {
            graphics.setColor(Color.BLUE);
            graphics.fillRect(0, 0, 64, 64);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(source, "png", png));

        DownloadedProductImage result = fetcher.decodeAndNormalize(png.toByteArray(), "image/png");

        assertNotNull(result.sha256());
        assertEquals(64, ImageIO.read(new java.io.ByteArrayInputStream(result.jpegBytes())).getWidth());
        assertTrue(result.jpegBytes().length > 0);
    }

    @Test
    void rejectsHtmlAndContentTypeMismatch() {
        byte[] html = "<html><body>not an image</body></html>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertThrows(ProductImageImportException.class,
                () -> fetcher.decodeAndNormalize(html, "image/jpeg"));

        byte[] png = new byte[32];
        assertThrows(ProductImageImportException.class,
                () -> fetcher.decodeAndNormalize(png, "image/jpeg"));
    }
}

package com.shopsphere.product.api;

import com.shopsphere.product.service.ProductMediaStorageService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.Duration;

@RestController
public class ProductMediaController {
    private final ProductMediaStorageService storage;

    public ProductMediaController(ProductMediaStorageService storage) {
        this.storage = storage;
    }

    @GetMapping("/media/{filename}")
    public ResponseEntity<byte[]> getProductImage(@PathVariable String filename) throws IOException {
        byte[] image = storage.read(filename);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"product.jpg\"")
                .body(image);
    }
}

package com.shopsphere.product.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.UUID;
import java.util.regex.Pattern;

/** Persistent local product-media store. A Docker named volume keeps images across rebuilds. */
@Service
public class ProductMediaStorageService {
    private static final Pattern SAFE_FILENAME = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg");
    private final Path root;

    public ProductMediaStorageService(
            @Value("${app.product-media.location:./data/product-media}") String location
    ) {
        this.root = Path.of(location).toAbsolutePath().normalize();
    }

    public String store(DownloadedProductImage image) throws IOException {
        Files.createDirectories(root);
        String filename = UUID.randomUUID() + ".jpg";
        Path destination = root.resolve(filename).normalize();
        if (!destination.getParent().equals(root)) throw new IOException("Invalid generated media path.");
        Files.write(destination, image.jpegBytes(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return "/media/" + filename;
    }

    public void deleteAll(Collection<String> mediaUrls) {
        for (String mediaUrl : mediaUrls) delete(mediaUrl);
    }

    public void delete(String mediaUrl) {
        String filename = safeFilenameFromUrl(mediaUrl);
        if (filename == null) return;
        try { Files.deleteIfExists(root.resolve(filename).normalize()); }
        catch (IOException ignored) { /* Orphan cleanup is preferable to hiding the original import failure. */ }
    }

    public byte[] read(String filename) throws IOException {
        if (!SAFE_FILENAME.matcher(filename == null ? "" : filename).matches()) {
            throw new IllegalArgumentException("Invalid product media filename.");
        }
        Path file = root.resolve(filename).normalize();
        if (!file.getParent().equals(root) || !Files.isRegularFile(file)) {
            throw new java.util.NoSuchElementException("Product image not found.");
        }
        return Files.readAllBytes(file);
    }

    private String safeFilenameFromUrl(String mediaUrl) {
        if (mediaUrl == null || !mediaUrl.startsWith("/media/")) return null;
        String filename = mediaUrl.substring("/media/".length());
        return SAFE_FILENAME.matcher(filename).matches() ? filename : null;
    }
}

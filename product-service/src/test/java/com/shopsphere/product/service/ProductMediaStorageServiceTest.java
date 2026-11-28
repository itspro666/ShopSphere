package com.shopsphere.product.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProductMediaStorageServiceTest {
    @TempDir Path temporaryDirectory;

    @Test
    void storesAndReadsOnlyGeneratedMediaNames() throws Exception {
        ProductMediaStorageService storage = new ProductMediaStorageService(temporaryDirectory.toString());
        byte[] bytes = new byte[] { 1, 2, 3, 4 };
        String url = storage.store(new DownloadedProductImage(bytes, "hash"));

        assertTrue(url.matches("/media/[0-9a-f-]{36}\\.jpg"));
        String filename = url.substring("/media/".length());
        assertArrayEquals(bytes, storage.read(filename));
        assertThrows(IllegalArgumentException.class, () -> storage.read("../secret.jpg"));
        storage.deleteAll(List.of(url));
        assertFalse(Files.exists(temporaryDirectory.resolve(filename)));
        assertThrows(java.util.NoSuchElementException.class, () -> storage.read(filename));
    }
}

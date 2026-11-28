package com.shopsphere.product.service;

/** Sanitized, decoded and re-encoded product image ready for local storage. */
public record DownloadedProductImage(byte[] jpegBytes, String sha256) {
    public DownloadedProductImage {
        if (jpegBytes == null || jpegBytes.length == 0 || sha256 == null || sha256.isBlank()) {
            throw new IllegalArgumentException("A validated image payload is required.");
        }
    }
}

package com.shopsphere.product.service;

public class ProductImageImportException extends RuntimeException {
    public ProductImageImportException(String message) { super(message); }
    public ProductImageImportException(String message, Throwable cause) { super(message, cause); }
}

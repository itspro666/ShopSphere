package com.shopsphere.product.service;

public class AdminOperationConflictException extends RuntimeException {
    public AdminOperationConflictException(String message) {
        super(message);
    }
}

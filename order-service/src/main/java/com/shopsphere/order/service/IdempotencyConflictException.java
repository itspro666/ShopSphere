package com.shopsphere.order.service;

public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException() {
        super("This Idempotency-Key was already used with a different order request. Generate a new key for a new checkout.");
    }
}

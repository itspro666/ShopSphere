package com.shopsphere.order.service;

public class OrderOperationConflictException extends RuntimeException {
    public OrderOperationConflictException(String message) {
        super(message);
    }
}

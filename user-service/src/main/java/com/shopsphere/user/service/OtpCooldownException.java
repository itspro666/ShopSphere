package com.shopsphere.user.service;

public class OtpCooldownException extends IllegalStateException {

    public OtpCooldownException(String message) {
        super(message);
    }
}

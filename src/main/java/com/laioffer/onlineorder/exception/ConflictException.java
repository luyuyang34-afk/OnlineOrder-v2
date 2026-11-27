package com.laioffer.onlineorder.exception;


/** The request is valid but conflicts with the current state (empty cart, not enough stock...). Mapped to 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}

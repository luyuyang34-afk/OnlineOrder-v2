package com.laioffer.onlineorder.exception;


public class EmptyCartException extends ConflictException {
    public EmptyCartException() {
        super("Your cart is empty.");
    }
}

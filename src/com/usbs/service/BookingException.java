package com.usbs.service;

/** A request that cannot be honoured. The message is safe to show to the user. */
public class BookingException extends RuntimeException {
    public BookingException(String message) { super(message); }
}

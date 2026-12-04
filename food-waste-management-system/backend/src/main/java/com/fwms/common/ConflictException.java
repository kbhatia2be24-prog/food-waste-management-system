package com.fwms.common;

/** Thrown when a record would duplicate one that already exists. Mapped to HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}

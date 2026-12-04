package com.fwms.common;

/** A failed login, or a request carrying no usable token. Always surfaces as a 401. */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}

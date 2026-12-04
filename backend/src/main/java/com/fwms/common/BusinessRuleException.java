package com.fwms.common;

/**
 * Thrown when a request is well formed but breaks a domain rule, for example booking after the
 * cutoff or reporting more waste than was prepared. Mapped to HTTP 422.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}

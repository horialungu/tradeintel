package com.gti.user.service;

/** Failures the API maps to HTTP status codes. */
public class AuthException extends RuntimeException {

    public enum Kind { BAD_REQUEST, CONFLICT, UNAUTHORIZED, TOO_MANY_ATTEMPTS }

    private final Kind kind;

    public AuthException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
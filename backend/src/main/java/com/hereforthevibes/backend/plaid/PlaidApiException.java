package com.hereforthevibes.backend.plaid;

import org.springframework.http.HttpStatus;

/** A Plaid call failed. The message is safe to show the user; details go to the log only. */
public class PlaidApiException extends RuntimeException {
    private final HttpStatus status;

    public PlaidApiException(HttpStatus status, String userMessage) {
        super(userMessage);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}

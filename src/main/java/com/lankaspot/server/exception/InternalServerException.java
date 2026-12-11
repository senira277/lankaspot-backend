package com.lankaspot.server.exception;

import org.springframework.http.HttpStatus;

public class InternalServerException extends LankaspotException {
    public InternalServerException(String message) {
        super(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", message);
    }
}


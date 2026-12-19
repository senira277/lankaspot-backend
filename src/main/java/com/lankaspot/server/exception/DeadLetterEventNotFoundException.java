package com.lankaspot.server.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

public class DeadLetterEventNotFoundException extends LankaspotException {
    public DeadLetterEventNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "DEAD_LETTER_EVENT_NOT_FOUND", "Dead-letter event not found (id=" + id + ")");
    }
}

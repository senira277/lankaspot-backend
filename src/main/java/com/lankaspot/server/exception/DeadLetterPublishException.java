package com.lankaspot.server.exception;

import org.springframework.http.HttpStatus;

public class DeadLetterPublishException extends LankaspotException {
    public DeadLetterPublishException(String message, Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, "DEAD_LETTER_REPUBLISH_FAILED", message);
        initCause(cause);
    }
}

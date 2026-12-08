package com.lankaspot.server.exception;

import org.springframework.http.HttpStatus;

public class PaymentRegistryEntryNotFoundException extends LankaspotException {
    public static final String CODE = "PAYMENT_REGISTRY_ENTRY_NOT_FOUND";

    public PaymentRegistryEntryNotFoundException(String orderId) {
        super(HttpStatus.NOT_FOUND, CODE, "Payment was not registered. Not found (orderId=" + orderId + ")");
    }
}

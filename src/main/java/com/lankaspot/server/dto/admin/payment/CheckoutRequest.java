package com.lankaspot.server.dto.admin.payment;

public record CheckoutRequest(
        Long quoteRef,
        String discountCode
) {
}

package com.lankaspot.server.dto.admin.payment;

import java.math.BigDecimal;

public record AdminBankTransferPaymentResponseData(
        String orderId,
        String status,
        String invoiceNumber,
        BigDecimal amount
) {
}

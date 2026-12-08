package com.lankaspot.server.dto.common;

import java.util.List;

public record CustomerDetails(
        String customerName,
        String customerEmail,
        List<String> customerPhoneNumber
) {
}

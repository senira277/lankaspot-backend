package com.lankaspot.server.dto.admin;

import java.util.List;

public record GetCustomerByEmailResponseData(
        List<CustomerInfo> customerInfoList
) {
    public record CustomerInfo(
            String customerName,
            String customerEmail,
            List<String> customerPhoneNumber
    ) {
    }
}
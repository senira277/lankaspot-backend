package com.lankaspot.server.dto.admin.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;

@Getter
@Setter
public class AdminPaymentReceiptUploadRequest {
    @NotNull
    @DecimalMin(value = "0.01")
    private BigDecimal paidAmount;

    @NotNull
    private MultipartFile receipt;
}

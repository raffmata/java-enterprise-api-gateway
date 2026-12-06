package com.rmata.gateway.model;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record TransactionRequest(
        @NotBlank(message = "externalReference is required")
        @Size(max = 64, message = "externalReference must be <= 64 characters")
        String externalReference,

        @NotBlank(message = "sourceAccount is required")
        @Size(max = 40, message = "sourceAccount must be <= 40 characters")
        String sourceAccount,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be >= 0.01")
        BigDecimal amount,

        @NotBlank(message = "currency is required")
        @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code")
        String currency
) {}

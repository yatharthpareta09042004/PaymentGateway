package com.example.paymentaggregator.model;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentRequest {

    @NotNull(message = "must not be null")
    @DecimalMin(value = "0.0", inclusive = false, message = "must be greater than 0")
    private BigDecimal amount;

    @NotBlank(message = "must not be blank")
    @Pattern(regexp = "INR|USD|EUR", message = "must be one of INR, USD, EUR")
    private String currency;

    private String gateway;

    @NotBlank(message = "must not be blank")
    @Email(message = "must be a valid email address")
    private String customerEmail;
}

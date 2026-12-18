package com.example.paymentaggregator.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {

    private String status;
    private String transactionId;
    private String gateway;
    private String fallbackFrom;
    private String message;
}

package com.example.paymentaggregator.gateway;

import com.example.paymentaggregator.model.PaymentRequest;
import com.example.paymentaggregator.model.PaymentResponse;

public interface PaymentGateway {

    String name();

    PaymentResponse pay(PaymentRequest request);
}

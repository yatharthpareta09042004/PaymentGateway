package com.example.paymentaggregator.gateway;

import com.example.paymentaggregator.exception.GatewayException;
import com.example.paymentaggregator.model.PaymentRequest;
import com.example.paymentaggregator.model.PaymentResponse;
import com.example.paymentaggregator.model.TransactionStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Component
@Order(3)
public class PaypalAdapter implements PaymentGateway {

    private final double failureRate;

    public PaypalAdapter(@Value("${gateway.failure-rate:0.2}") double failureRate) {
        this.failureRate = failureRate;
    }

    @Override
    public String name() {
        return "PAYPAL";
    }

    @Override
    public PaymentResponse pay(PaymentRequest request) {
        // Translate unified request into PayPal's nested purchase_units format
        Map<String, Object> amountBlock = new LinkedHashMap<>();
        amountBlock.put("value", request.getAmount().setScale(2, RoundingMode.HALF_UP).toPlainString());
        amountBlock.put("currency_code", request.getCurrency().toUpperCase());

        Map<String, Object> purchaseUnit = new LinkedHashMap<>();
        purchaseUnit.put("amount", amountBlock);

        Map<String, Object> paypalPayload = new LinkedHashMap<>();
        paypalPayload.put("purchase_units", List.of(purchaseUnit));
        log.debug("[PAYPAL] Outgoing payload: {}", paypalPayload);

        simulateLatency();

        if (shouldFail()) {
            log.warn("[PAYPAL] Simulated failure (failure-rate={})", failureRate);
            throw new GatewayException("PayPal is temporarily unavailable");
        }

        String transactionId = "PAYID-" + shortId(6);
        return PaymentResponse.builder()
                .status(TransactionStatus.SUCCESS.name())
                .transactionId(transactionId)
                .gateway(name())
                .message("Payment processed successfully")
                .build();
    }

    private void simulateLatency() {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(100, 401));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GatewayException("PayPal request was interrupted", e);
        }
    }

    private boolean shouldFail() {
        return ThreadLocalRandom.current().nextDouble() < failureRate;
    }

    private String shortId(int length) {
        return UUID.randomUUID().toString().replace("-", "").substring(0, length).toUpperCase();
    }
}

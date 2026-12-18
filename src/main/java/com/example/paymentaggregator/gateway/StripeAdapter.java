package com.example.paymentaggregator.gateway;

import com.example.paymentaggregator.exception.GatewayException;
import com.example.paymentaggregator.model.PaymentRequest;
import com.example.paymentaggregator.model.PaymentResponse;
import com.example.paymentaggregator.model.TransactionStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Component
@Order(2)
public class StripeAdapter implements PaymentGateway {

    private final double failureRate;

    public StripeAdapter(@Value("${gateway.failure-rate:0.2}") double failureRate) {
        this.failureRate = failureRate;
    }

    @Override
    public String name() {
        return "STRIPE";
    }

    @Override
    public PaymentResponse pay(PaymentRequest request) {
        // Translate unified request into Stripe's payload format (amount in cents, lowercase currency, card payment method)
        Map<String, Object> stripePayload = new LinkedHashMap<>();
        stripePayload.put("amount", request.getAmount().multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValue());
        stripePayload.put("currency", request.getCurrency().toLowerCase());
        stripePayload.put("payment_method_types", List.of("card"));
        log.debug("[STRIPE] Outgoing payload: {}", stripePayload);

        simulateLatency();

        if (shouldFail()) {
            log.warn("[STRIPE] Simulated failure (failure-rate={})", failureRate);
            throw new GatewayException("Stripe is temporarily unavailable");
        }

        String transactionId = "ch_" + shortId(6);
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
            throw new GatewayException("Stripe request was interrupted", e);
        }
    }

    private boolean shouldFail() {
        return ThreadLocalRandom.current().nextDouble() < failureRate;
    }

    private String shortId(int length) {
        return UUID.randomUUID().toString().replace("-", "").substring(0, length).toUpperCase();
    }
}

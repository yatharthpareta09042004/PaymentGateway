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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Component
@Order(1)
public class RazorpayAdapter implements PaymentGateway {

    private final double failureRate;

    public RazorpayAdapter(@Value("${gateway.failure-rate:0.2}") double failureRate) {
        this.failureRate = failureRate;
    }

    @Override
    public String name() {
        return "RAZORPAY";
    }

    @Override
    public PaymentResponse pay(PaymentRequest request) {
        // Translate unified request into Razorpay's payload format (amount in paise, uppercase currency, receipt)
        Map<String, Object> razorpayPayload = new LinkedHashMap<>();
        razorpayPayload.put("amount", request.getAmount().multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).intValue());
        razorpayPayload.put("currency", request.getCurrency().toUpperCase());
        razorpayPayload.put("receipt", "rcpt_" + shortId(8));
        log.debug("[RAZORPAY] Outgoing payload: {}", razorpayPayload);

        simulateLatency();

        if (shouldFail()) {
            log.warn("[RAZORPAY] Simulated failure (failure-rate={})", failureRate);
            throw new GatewayException("Razorpay is temporarily unavailable");
        }

        String transactionId = "pay_" + shortId(6);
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
            throw new GatewayException("Razorpay request was interrupted", e);
        }
    }

    private boolean shouldFail() {
        return ThreadLocalRandom.current().nextDouble() < failureRate;
    }

    private String shortId(int length) {
        return UUID.randomUUID().toString().replace("-", "").substring(0, length).toUpperCase();
    }
}

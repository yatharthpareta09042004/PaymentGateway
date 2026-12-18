package com.example.paymentaggregator.service;

import com.example.paymentaggregator.exception.GatewayException;
import com.example.paymentaggregator.exception.TransactionNotFoundException;
import com.example.paymentaggregator.exception.UnknownGatewayException;
import com.example.paymentaggregator.gateway.PaymentGateway;
import com.example.paymentaggregator.model.PaymentRequest;
import com.example.paymentaggregator.model.PaymentResponse;
import com.example.paymentaggregator.model.StatsResponse;
import com.example.paymentaggregator.model.Transaction;
import com.example.paymentaggregator.model.TransactionStatus;
import com.example.paymentaggregator.repository.TransactionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
public class PaymentService {

    private final Map<String, PaymentGateway> gatewayMap;
    private final TransactionRepository transactionRepository;

    public PaymentService(List<PaymentGateway> gateways, TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
        this.gatewayMap = new LinkedHashMap<>();
        for (PaymentGateway gateway : gateways) {
            this.gatewayMap.put(gateway.name().toUpperCase(Locale.ROOT), gateway);
        }
    }

    public List<String> getGatewayNames() {
        return List.copyOf(gatewayMap.keySet());
    }

    public PaymentResponse processPayment(PaymentRequest request) {
        List<PaymentGateway> attemptOrder = buildAttemptOrder(request.getGateway());

        String firstFailedGateway = null;
        String firstFailureReason = null;
        String lastGateway = null;

        for (PaymentGateway gateway : attemptOrder) {
            lastGateway = gateway.name();
            try {
                PaymentResponse response = gateway.pay(request);

                String message;
                if (firstFailedGateway != null) {
                    response.setFallbackFrom(firstFailedGateway);
                    message = formatGatewayName(firstFailedGateway) + " failed, processed via " + formatGatewayName(gateway.name());
                } else {
                    message = "Payment processed successfully";
                }
                response.setMessage(message);

                Transaction tx = Transaction.builder()
                        .amount(request.getAmount())
                        .currency(request.getCurrency().toUpperCase(Locale.ROOT))
                        .customerEmail(request.getCustomerEmail())
                        .gateway(gateway.name())
                        .status(TransactionStatus.SUCCESS)
                        .transactionId(response.getTransactionId())
                        .fallbackFrom(firstFailedGateway)
                        .failureReason(firstFailureReason)
                        .build();
                transactionRepository.save(tx);

                log.info("Payment SUCCESS via {} (txId={}, fallbackFrom={})",
                        gateway.name(), response.getTransactionId(), firstFailedGateway);
                return response;
            } catch (GatewayException ex) {
                if (firstFailedGateway == null) {
                    firstFailedGateway = gateway.name();
                    firstFailureReason = ex.getMessage();
                }
                log.warn("Gateway {} failed: {}. Trying next fallback if available.", gateway.name(), ex.getMessage());
            }
        }

        Transaction failedTx = Transaction.builder()
                .amount(request.getAmount())
                .currency(request.getCurrency().toUpperCase(Locale.ROOT))
                .customerEmail(request.getCustomerEmail())
                .gateway(lastGateway != null ? lastGateway : "NONE")
                .status(TransactionStatus.FAILED)
                .transactionId(null)
                .fallbackFrom(null)
                .failureReason("All gateways failed")
                .build();
        transactionRepository.save(failedTx);

        log.error("Payment FAILED for {}: all gateways failed.", request.getCustomerEmail());
        return PaymentResponse.builder()
                .status(TransactionStatus.FAILED.name())
                .transactionId(null)
                .gateway(lastGateway)
                .fallbackFrom(null)
                .message("All gateways failed. Please try again later.")
                .build();
    }

    public List<Transaction> getAllTransactions() {
        return transactionRepository.findAllByOrderByCreatedAtDescIdDesc();
    }

    public List<Transaction> getAllTransactions(String gateway, String status) {
        String normalizedGateway = (gateway != null && !gateway.isBlank())
                ? gateway.trim().toUpperCase(Locale.ROOT)
                : null;
        TransactionStatus parsedStatus = (status != null && !status.isBlank())
                ? TransactionStatus.valueOf(status.trim().toUpperCase(Locale.ROOT))
                : null;

        if (normalizedGateway != null && parsedStatus != null) {
            return transactionRepository.findByGatewayAndStatusOrderByCreatedAtDescIdDesc(normalizedGateway, parsedStatus);
        } else if (normalizedGateway != null) {
            return transactionRepository.findByGatewayOrderByCreatedAtDescIdDesc(normalizedGateway);
        } else if (parsedStatus != null) {
            return transactionRepository.findByStatusOrderByCreatedAtDescIdDesc(parsedStatus);
        }
        return getAllTransactions();
    }

    public Transaction getTransactionById(Long id) {
        return transactionRepository.findById(id)
                .orElseThrow(() -> new TransactionNotFoundException(id));
    }

    public StatsResponse getStats() {
        List<Transaction> all = transactionRepository.findAll();
        long total = all.size();
        long successCount = 0;
        long failedCount = 0;

        Map<String, Long> perGateway = new LinkedHashMap<>();
        for (String name : gatewayMap.keySet()) {
            perGateway.put(name, 0L);
        }

        for (Transaction tx : all) {
            if (tx.getStatus() == TransactionStatus.SUCCESS) {
                successCount++;
                perGateway.merge(tx.getGateway(), 1L, Long::sum);
            } else {
                failedCount++;
            }
        }

        double successRate = total == 0
                ? 0.0
                : BigDecimal.valueOf(successCount * 100.0 / total)
                        .setScale(1, RoundingMode.HALF_UP)
                        .doubleValue();

        return StatsResponse.builder()
                .total(total)
                .successCount(successCount)
                .failedCount(failedCount)
                .successRate(successRate)
                .perGateway(perGateway)
                .build();
    }

    private List<PaymentGateway> buildAttemptOrder(String requestedGateway) {
        if (requestedGateway != null && !requestedGateway.isBlank()) {
            String normalized = requestedGateway.trim().toUpperCase(Locale.ROOT);
            PaymentGateway primary = gatewayMap.get(normalized);
            if (primary == null) {
                throw new UnknownGatewayException(requestedGateway, gatewayMap.keySet());
            }
            List<PaymentGateway> order = new ArrayList<>();
            order.add(primary);
            for (Map.Entry<String, PaymentGateway> entry : gatewayMap.entrySet()) {
                if (!entry.getKey().equals(normalized)) {
                    order.add(entry.getValue());
                }
            }
            return order;
        }

        List<PaymentGateway> shuffled = new ArrayList<>(gatewayMap.values());
        Collections.shuffle(shuffled);
        return shuffled;
    }

    private String formatGatewayName(String name) {
        if ("PAYPAL".equalsIgnoreCase(name)) {
            return "PayPal";
        }
        if (name == null || name.isEmpty()) {
            return "";
        }
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}

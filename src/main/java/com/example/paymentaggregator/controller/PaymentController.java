package com.example.paymentaggregator.controller;

import com.example.paymentaggregator.model.PaymentRequest;
import com.example.paymentaggregator.model.PaymentResponse;
import com.example.paymentaggregator.model.StatsResponse;
import com.example.paymentaggregator.model.Transaction;
import com.example.paymentaggregator.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Unified payment processing, history, stats, and gateway discovery")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/pay")
    @Operation(summary = "Process a payment through the selected or auto-selected gateway with automatic fallback")
    public ResponseEntity<PaymentResponse> pay(@Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.ok(paymentService.processPayment(request));
    }

    @GetMapping("/transactions")
    @Operation(summary = "List all transactions (newest first), optionally filtered by gateway and status")
    public ResponseEntity<List<Transaction>> getTransactions(
            @RequestParam(required = false) String gateway,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(paymentService.getAllTransactions(gateway, status));
    }

    @GetMapping("/transactions/{id}")
    @Operation(summary = "Get a single transaction by ID")
    public ResponseEntity<Transaction> getTransactionById(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.getTransactionById(id));
    }

    @GetMapping("/stats")
    @Operation(summary = "Get aggregated payment statistics")
    public ResponseEntity<StatsResponse> getStats() {
        return ResponseEntity.ok(paymentService.getStats());
    }

    @GetMapping("/gateways")
    @Operation(summary = "List available payment gateway names")
    public ResponseEntity<List<String>> getGateways() {
        return ResponseEntity.ok(paymentService.getGatewayNames());
    }
}

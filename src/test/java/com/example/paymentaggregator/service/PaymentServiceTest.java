package com.example.paymentaggregator.service;

import com.example.paymentaggregator.exception.GatewayException;
import com.example.paymentaggregator.exception.UnknownGatewayException;
import com.example.paymentaggregator.gateway.PaymentGateway;
import com.example.paymentaggregator.model.PaymentRequest;
import com.example.paymentaggregator.model.PaymentResponse;
import com.example.paymentaggregator.model.Transaction;
import com.example.paymentaggregator.model.TransactionStatus;
import com.example.paymentaggregator.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentGateway razorpay;

    @Mock
    private PaymentGateway stripe;

    @Mock
    private PaymentGateway paypal;

    @Mock
    private TransactionRepository transactionRepository;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        lenient().when(razorpay.name()).thenReturn("RAZORPAY");
        lenient().when(stripe.name()).thenReturn("STRIPE");
        lenient().when(paypal.name()).thenReturn("PAYPAL");
        paymentService = new PaymentService(List.of(razorpay, stripe, paypal), transactionRepository);
    }

    @Test
    void routesToRequestedGateway() {
        PaymentRequest request = PaymentRequest.builder()
                .amount(BigDecimal.valueOf(500))
                .currency("INR")
                .gateway("STRIPE")
                .customerEmail("alice@example.com")
                .build();

        PaymentResponse stripeSuccess = PaymentResponse.builder()
                .status("SUCCESS")
                .transactionId("ch_ABC123")
                .gateway("STRIPE")
                .message("Payment processed successfully")
                .build();
        when(stripe.pay(request)).thenReturn(stripeSuccess);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.processPayment(request);

        assertEquals("SUCCESS", response.getStatus());
        assertEquals("STRIPE", response.getGateway());
        assertEquals("ch_ABC123", response.getTransactionId());
        assertNull(response.getFallbackFrom());

        verify(stripe, times(1)).pay(request);
        verify(razorpay, never()).pay(any());
        verify(paypal, never()).pay(any());

        ArgumentCaptor<Transaction> txCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(1)).save(txCaptor.capture());
        assertEquals(TransactionStatus.SUCCESS, txCaptor.getValue().getStatus());
        assertEquals("STRIPE", txCaptor.getValue().getGateway());
        assertNull(txCaptor.getValue().getFallbackFrom());
    }

    @Test
    void fallsBackWhenFirstGatewayFails() {
        PaymentRequest request = PaymentRequest.builder()
                .amount(BigDecimal.valueOf(750))
                .currency("USD")
                .gateway("STRIPE")
                .customerEmail("bob@example.com")
                .build();

        PaymentResponse razorpaySuccess = PaymentResponse.builder()
                .status("SUCCESS")
                .transactionId("pay_XYZ789")
                .gateway("RAZORPAY")
                .message("Payment processed successfully")
                .build();
        when(stripe.pay(request)).thenThrow(new GatewayException("Stripe is temporarily unavailable"));
        when(razorpay.pay(request)).thenReturn(razorpaySuccess);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.processPayment(request);

        assertEquals("SUCCESS", response.getStatus());
        assertEquals("RAZORPAY", response.getGateway());
        assertEquals("STRIPE", response.getFallbackFrom());
        assertEquals("pay_XYZ789", response.getTransactionId());

        verify(stripe, times(1)).pay(request);
        verify(razorpay, times(1)).pay(request);
        verify(paypal, never()).pay(any());

        ArgumentCaptor<Transaction> txCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(1)).save(txCaptor.capture());
        Transaction saved = txCaptor.getValue();
        assertEquals(TransactionStatus.SUCCESS, saved.getStatus());
        assertEquals("RAZORPAY", saved.getGateway());
        assertEquals("STRIPE", saved.getFallbackFrom());
    }

    @Test
    void returnsFailedWhenAllGatewaysFail() {
        PaymentRequest request = PaymentRequest.builder()
                .amount(BigDecimal.valueOf(200))
                .currency("EUR")
                .gateway("STRIPE")
                .customerEmail("charlie@example.com")
                .build();

        when(stripe.pay(request)).thenThrow(new GatewayException("Stripe is temporarily unavailable"));
        when(razorpay.pay(request)).thenThrow(new GatewayException("Razorpay is temporarily unavailable"));
        when(paypal.pay(request)).thenThrow(new GatewayException("PayPal is temporarily unavailable"));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.processPayment(request);

        assertEquals("FAILED", response.getStatus());
        assertNull(response.getTransactionId());

        verify(stripe, times(1)).pay(request);
        verify(razorpay, times(1)).pay(request);
        verify(paypal, times(1)).pay(request);

        ArgumentCaptor<Transaction> txCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(1)).save(txCaptor.capture());
        Transaction saved = txCaptor.getValue();
        assertEquals(TransactionStatus.FAILED, saved.getStatus());
        assertEquals("All gateways failed", saved.getFailureReason());
        assertNull(saved.getTransactionId());
    }

    @Test
    void unknownGatewayThrows() {
        PaymentRequest request = PaymentRequest.builder()
                .amount(BigDecimal.valueOf(100))
                .currency("USD")
                .gateway("BITCOIN")
                .customerEmail("dave@example.com")
                .build();

        assertThrows(UnknownGatewayException.class, () -> paymentService.processPayment(request));
        verify(transactionRepository, never()).save(any());
    }
}

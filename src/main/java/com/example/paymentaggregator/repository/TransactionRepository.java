package com.example.paymentaggregator.repository;

import com.example.paymentaggregator.model.Transaction;
import com.example.paymentaggregator.model.TransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findAllByOrderByCreatedAtDescIdDesc();

    List<Transaction> findByGatewayOrderByCreatedAtDescIdDesc(String gateway);

    List<Transaction> findByStatusOrderByCreatedAtDescIdDesc(TransactionStatus status);

    List<Transaction> findByGatewayAndStatusOrderByCreatedAtDescIdDesc(String gateway, TransactionStatus status);
}

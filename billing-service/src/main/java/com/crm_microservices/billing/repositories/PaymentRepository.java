package com.crm_microservices.billing.repositories;

import com.crm_microservices.billing.entities.Payment;
import com.crm_microservices.billing.entities.PaymentMethod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    // 1. Tek Ödeme Varsa (OneToOne ilişki)
    Optional<Payment> findFirstByBillIdOrderByPaymentDateDescIdDesc(UUID billId);

    boolean existsByBillId(UUID billId);
    List<Payment> findBySuccess(Boolean success);

    List<Payment> findByPaymentMethod(PaymentMethod method);
}

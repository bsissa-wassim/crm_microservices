package com.crm_microservices.billing.services;

import com.crm_microservices.billing.dtos.PaymentRequest;
import com.crm_microservices.billing.dtos.PaymentResponseDTO;
import com.crm_microservices.billing.entities.Bill;
import com.crm_microservices.billing.entities.PaymentMethod;

import java.util.List;
import java.util.UUID;

public interface PaymentService {
    PaymentResponseDTO processPayment(UUID billId, PaymentRequest paymentRequest);
    PaymentResponseDTO getPaymentById(UUID paymentId);
    List<PaymentResponseDTO> getAllPayments();
    PaymentResponseDTO getPaymentByBillId(UUID billId);
    List<PaymentResponseDTO> getPaymentsByStatus(boolean isSuccess);
    List<PaymentResponseDTO> getPaymentsByMethod(PaymentMethod method);
}

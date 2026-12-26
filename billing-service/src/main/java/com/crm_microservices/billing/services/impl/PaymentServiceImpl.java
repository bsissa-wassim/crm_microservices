package com.crm_microservices.billing.services.impl;

import com.crm_microservices.billing.clients.CustomerClient;
import com.crm_microservices.billing.dtos.PaymentRequest;
import com.crm_microservices.billing.dtos.PaymentResponseDTO;
import com.crm_microservices.billing.entities.Bill;
import com.crm_microservices.billing.entities.BillStatus;
import com.crm_microservices.billing.entities.Payment;
import com.crm_microservices.billing.entities.PaymentMethod;
import com.crm_microservices.billing.exceptions.BusinessException;
import com.crm_microservices.billing.exceptions.ResourceNotFoundException;
import com.crm_microservices.billing.repositories.BillRepository;
import com.crm_microservices.billing.repositories.PaymentRepository;
import com.crm_microservices.billing.services.PaymentService;
import com.crm_microservices.common.dtos.customer.CustomerResponseDTO;
import com.crm_microservices.common.event.notification.EmailNotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private final PaymentRepository paymentRepository;
    private final BillRepository billRepository;
    private final CustomerClient customerClient;
    private final BillingEventPublisher eventPublisher;

    @Override
    @Transactional
    public PaymentResponseDTO processPayment(UUID billId, PaymentRequest request) {
        if (request == null || request.getPaymentMethod() == null || !request.isPaymentDetailsValid()) {
            throw new BusinessException("Invalid payment details for the selected method");
        }
        Bill bill = billRepository.findByIdForUpdate(billId)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found with id: " + billId));
        if (bill.isPaid() || bill.getBillStatus() == BillStatus.PAID) {
            throw new BusinessException("Bill is already paid");
        }
        if (bill.getBillStatus() == BillStatus.CANCELLED) {
            throw new BusinessException("Cancelled bills cannot be paid");
        }

        // Demonstration only: no real payment provider is integrated.
        boolean success = Math.random() < 0.75;
        LocalDateTime paymentDate = LocalDateTime.now();
        Payment payment = new Payment();
        payment.setBillId(billId);
        payment.setAmount(bill.getAmount());
        payment.setPaymentMethod(request.getPaymentMethod());
        payment.setTransactionId("SIM-PAY-" + UUID.randomUUID());
        payment.setSuccess(success);
        payment.setPaymentDate(paymentDate);
        if (request.getCardNumber() != null) {
            String number = request.getCardNumber();
            payment.setCardLastFour(number.substring(number.length() - 4));
        }

        bill.setPaid(success);
        bill.setBillStatus(success ? BillStatus.PAID : BillStatus.FAILED);
        bill.setPaymentDate(success ? paymentDate : null);
        billRepository.save(bill);
        Payment saved = paymentRepository.saveAndFlush(payment);

        if (success) {
            CustomerResponseDTO customer = customerClient.getCustomer(UUID.fromString(bill.getCustomerId()));
            EmailNotificationEvent event = new EmailNotificationEvent();
            event.setEmail(customer.getEmail());
            event.setSubject("Payment confirmed");
            event.setMessage(String.format("Payment received for bill %s. Amount: %s", billId, bill.getAmount()));
            eventPublisher.publish("emailNotification-out-0", event);
        }
        return convertToDTO(saved);
    }

    @Override
    public PaymentResponseDTO getPaymentById(UUID id) {
        return convertToDTO(paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id)));
    }

    @Override
    public List<PaymentResponseDTO> getAllPayments() {
        return paymentRepository.findAll().stream().map(this::convertToDTO).collect(Collectors.toList());
    }

    @Override
    public PaymentResponseDTO getPaymentByBillId(UUID billId) {
        return convertToDTO(paymentRepository.findFirstByBillIdOrderByPaymentDateDescIdDesc(billId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for bill: " + billId)));
    }

    @Override
    public List<PaymentResponseDTO> getPaymentsByStatus(boolean success) {
        return paymentRepository.findBySuccess(success).stream().map(this::convertToDTO).collect(Collectors.toList());
    }

    @Override
    public List<PaymentResponseDTO> getPaymentsByMethod(PaymentMethod method) {
        return paymentRepository.findByPaymentMethod(method).stream().map(this::convertToDTO).collect(Collectors.toList());
    }

    private PaymentResponseDTO convertToDTO(Payment payment) {
        return PaymentResponseDTO.builder()
                .id(payment.getId()).billId(payment.getBillId()).amount(payment.getAmount())
                .paymentMethod(payment.getPaymentMethod().name()).transactionId(payment.getTransactionId())
                .success(payment.isSuccess()).paymentDate(payment.getPaymentDate()).createdAt(payment.getCreatedAt())
                .build();
    }
}

package com.crm_microservices.billing.services.impl;

import com.crm_microservices.billing.clients.ContractClient;
import com.crm_microservices.billing.clients.CustomerClient;
import com.crm_microservices.billing.dtos.*;
import com.crm_microservices.billing.entities.Bill;
import com.crm_microservices.billing.entities.BillStatus;
import com.crm_microservices.billing.exceptions.BusinessException;
import com.crm_microservices.billing.repositories.BillRepository;
import com.crm_microservices.billing.repositories.PaymentRepository;
import com.crm_microservices.billing.exceptions.ResourceNotFoundException;
import com.crm_microservices.billing.rules.BillingBusinessRules;
import com.crm_microservices.billing.services.BilingService;
import com.crm_microservices.common.dtos.contract.ContractDetailedResponseDTO;
import com.crm_microservices.common.dtos.customer.CustomerResponseDTO;
import com.crm_microservices.common.event.analytics.BillAnalyticsEvent;
import com.crm_microservices.common.event.notification.EmailNotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BillingServiceImpl implements BilingService {

    private final BillRepository billRepository;
    private final BillingBusinessRules billingBusinessRules;
    private final CustomerClient customerClient;
    private final ContractClient contractClient;
    private final BillingEventPublisher eventPublisher;
    private final PaymentRepository paymentRepository;
    @Transactional
    public BillResponseDTO createBill(String customerId,String contractId){

        CustomerResponseDTO customer = customerClient.getCustomer(UUID.fromString(customerId));
        billingBusinessRules.checkIfCustomerExists(customer);

        ContractDetailedResponseDTO contractDetailedResponseDTO = contractClient.getContractDetailed(UUID.fromString(contractId));
        billingBusinessRules.checkIfContractIsActive(contractDetailedResponseDTO);
        if (contractDetailedResponseDTO.getCustomer() == null
                || !customer.getId().equals(contractDetailedResponseDTO.getCustomer().getId())) {
            throw new BusinessException("Contract does not belong to the specified customer");
        }

        Bill bill = new Bill();
        bill.setContractId(contractDetailedResponseDTO.getId());
        bill.setCustomerId(customer.getId().toString());
        bill.setAmount(BigDecimal.valueOf(contractDetailedResponseDTO.getPlan().getPrice()));
        bill.setDueDate(LocalDateTime.now().plusDays(30));
        bill.setPaid(false);
        bill.setCreatedAt(LocalDateTime.now());
        bill.setBillStatus(BillStatus.PENDING);//bill starter mode
        billRepository.save(bill);

        // Fatura oluşturuldu bildirimi gönder
        EmailNotificationEvent emailNotificationEvent = new EmailNotificationEvent();
        emailNotificationEvent.setEmail(customer.getEmail());
        emailNotificationEvent.setSubject("new bill created");
        emailNotificationEvent.setMessage(String.format("A new bill has been created for you. Amount: %s, Due Date: %s",
                bill.getAmount(), bill.getDueDate()));
        eventPublisher.publish("emailNotification-out-0", emailNotificationEvent);


        BillAnalyticsEvent billAnalyticsEvent = new BillAnalyticsEvent();
        billAnalyticsEvent.setCustomerId(bill.getCustomerId());
        billAnalyticsEvent.setAmount(bill.getAmount());
        billAnalyticsEvent.setDueDate(bill.getDueDate());
        billAnalyticsEvent.setCreatedAt(bill.getCreatedAt());

        eventPublisher.publish("BillAnalytics-out-0", billAnalyticsEvent);

        return getBillResponseDTO(bill);
    }
    public BillResponseDTO getBillById(UUID billId){
        Bill bill = billRepository.findById(billId)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found with id: " + billId));
        return getBillResponseDTO(bill);
    }
    public List<BillResponseDTO> getBillsByCustomerId(String customerId) {
        // Müşteri var mı kontrolü
        CustomerResponseDTO customer = customerClient.getCustomer(UUID.fromString(customerId));
        if (customer == null) {
            throw new BusinessException("Customer not found with id: " + customerId);
        }
        List<Bill> bills = billRepository.findByCustomerId(customerId);
        return bills.stream()
                .map(this::getBillResponseDTO)
                .collect(Collectors.toList());
    }
    @Transactional
    @Override
    public BillResponseDTO updateBill(UUID billId, BillUpdateDTO billUpdateDTO) {
        // 1. Fatura var mı kontrol et
        Bill existingBill = billRepository.findByIdForUpdate(billId)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found with id: " + billId));
        if (existingBill.isPaid() || existingBill.getBillStatus() == BillStatus.PAID) {
            throw new BusinessException("Paid bills cannot be updated");
        }
        if (existingBill.getBillStatus() == BillStatus.CANCELLED) {
            throw new BusinessException("Cancelled bills cannot be updated");
        }

        // 2. Kontrat validasyonu
        ContractDetailedResponseDTO contract = contractClient.getContractDetailed(existingBill.getContractId());
        if (!contract.isActive()) {
            throw new BusinessException("Cannot update bill for inactive contract");
        }

        // 3. Güncellenebilir alanları kontrol et ve güncelle
        if (billUpdateDTO.getAmount() != null && billUpdateDTO.getAmount().compareTo(BigDecimal.ZERO) > 0) {
            existingBill.setAmount(billUpdateDTO.getAmount());
        }

        if (billUpdateDTO.getDueDate() != null && billUpdateDTO.getDueDate().isAfter(LocalDateTime.now())) {
            existingBill.setDueDate(billUpdateDTO.getDueDate());
        }

        // 5. Kaydet ve dönüştür
        Bill updatedBill = billRepository.save(existingBill);
        return getBillResponseDTO(updatedBill);
    }

    @Override
    @Transactional
    public void deleteBill(UUID billId) {
        Bill bill = billRepository.findByIdForUpdate(billId)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found with id: " + billId));
        // 2. Ödenmiş faturaları silme
        if (bill.isPaid()) {
            throw new BusinessException("Cannot delete paid bills");

        }
        if (paymentRepository.existsByBillId(billId)) {
            throw new BusinessException("Cannot delete bills with payment history");
        }
        billRepository.delete(bill);
    }

    @Override
    public void saveBill(Bill bill) {
        billRepository.save(bill);
    }

    @Override
    public List<BillResponseDTO> getAllBills() {
        List<Bill> bills = billRepository.findAll();
        return bills.stream()
                .map(this::getBillResponseDTO)
                .collect(Collectors.toList());
    }

    private BillResponseDTO getBillResponseDTO(Bill bill) {
        BillResponseDTO dto = new BillResponseDTO();
        dto.setId(bill.getId());
        dto.setContractId(bill.getContractId());
        dto.setCustomerId(bill.getCustomerId());
        dto.setAmount(bill.getAmount());
        dto.setDueDate(bill.getDueDate());
        dto.setBillStatus(bill.getBillStatus().name());
        dto.setCreatedAt(bill.getCreatedAt());
        dto.setPaymentDate(bill.getPaymentDate());
        dto.setPaid(bill.isPaid());
        return dto;
    }


}

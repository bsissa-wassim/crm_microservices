package com.crm_microservices.billing.services;

import com.crm_microservices.billing.dtos.BillResponseDTO;
import com.crm_microservices.billing.dtos.BillUpdateDTO;
import com.crm_microservices.billing.entities.Bill;

import java.util.List;
import java.util.UUID;

public interface BilingService {
    BillResponseDTO createBill(String customerId, String contractId);

    List<BillResponseDTO> getBillsByCustomerId(String customerId);

    BillResponseDTO getBillById(UUID billId);

    BillResponseDTO updateBill(UUID billId, BillUpdateDTO billUpdateDTO);

    void deleteBill(UUID billId);

    void saveBill(Bill bill);

    List<BillResponseDTO> getAllBills();
}

package com.crm_microservices.customer.service;

import com.crm_microservices.common.dtos.customer.CustomerCreateDTO;
import com.crm_microservices.common.dtos.customer.CustomerResponseDTO;

import java.util.List;
import java.util.UUID;

public interface CustomerService {
    CustomerResponseDTO createCustomer(CustomerCreateDTO request);

    CustomerResponseDTO getCustomer(UUID id);

    List<CustomerResponseDTO> getAllCustomers();

    CustomerResponseDTO updateCustomer(UUID id, CustomerCreateDTO request);

    void deleteCustomer(UUID id);

    List<Object> getCustomerBills(UUID customerId);

    List<Object> getCustomerContracts(UUID customerId);
}

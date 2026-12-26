package com.crm_microservices.billing.clients;

import com.crm_microservices.common.dtos.customer.CustomerResponseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

@FeignClient(name = "customerservice",path = "/api/customers")
public interface CustomerClient {
    @GetMapping("/{id}")
    CustomerResponseDTO getCustomer(@PathVariable UUID id);
}

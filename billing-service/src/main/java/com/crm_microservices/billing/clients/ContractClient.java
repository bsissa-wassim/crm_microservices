package com.crm_microservices.billing.clients;

import com.crm_microservices.common.dtos.contract.ContractDetailedResponseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

@FeignClient(name = "contractservice",path = "/api/contracts")
public interface ContractClient {
    @GetMapping("/{id}/detailed")
    ContractDetailedResponseDTO getContractDetailed(@PathVariable("id") UUID id);
}

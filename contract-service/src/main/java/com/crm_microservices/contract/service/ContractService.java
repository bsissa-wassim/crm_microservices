package com.crm_microservices.contract.service;

import com.crm_microservices.common.dtos.contract.ContractCreateDTO;
import com.crm_microservices.common.dtos.contract.ContractDetailedResponseDTO;
import com.crm_microservices.common.dtos.contract.ContractResponseDTO;

import java.util.List;
import java.util.UUID;

public interface ContractService {
    ContractResponseDTO createContract(ContractCreateDTO request);

    ContractResponseDTO getContract(UUID id);

    ContractDetailedResponseDTO getContractDetailed(UUID id);

    ContractResponseDTO updateContract(UUID id, ContractCreateDTO request);

    void deleteContract(UUID id);

    List<ContractResponseDTO> getContractsByCustomerId(UUID customerId);

    List<ContractDetailedResponseDTO> getDetailedContractsByCustomerId(UUID customerId);
}

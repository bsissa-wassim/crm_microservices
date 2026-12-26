package com.crm_microservices.common.dtos.contract;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContractResponseDTO {
    private UUID id;
    private UUID customerId;
    private UUID planId;
    private String startDate;
    private String endDate;
    private boolean isActive;
}

package com.crm_microservices.common.dtos.billing;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BillResponseDTO {
    private UUID id;
    private UUID customerId;
    private double amount;
    private String dueDate;
    private boolean isPaid;
}

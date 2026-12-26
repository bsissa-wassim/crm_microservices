package com.crm_microservices.contract.client;

import com.crm_microservices.common.dtos.plan.PlanResponseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

@FeignClient(name = "planservice", path = "/api/plans")
public interface PlanServiceClient {

    @GetMapping("/{id}")
    PlanResponseDTO getPlanById(@PathVariable UUID id);
}

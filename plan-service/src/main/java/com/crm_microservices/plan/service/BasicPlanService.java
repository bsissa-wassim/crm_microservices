package com.crm_microservices.plan.service;

import com.crm_microservices.common.dtos.plan.BasicPlanCreateDTO;
import com.crm_microservices.common.dtos.plan.BasicPlanResponseDTO;

import java.util.List;
import java.util.UUID;

public interface BasicPlanService {
    BasicPlanResponseDTO createBasicPlan(BasicPlanCreateDTO basicPlanCreateDTO);

    BasicPlanResponseDTO getBasicPlanById(UUID id);

    List<BasicPlanResponseDTO> getAllBasicPlans();

    BasicPlanResponseDTO updateBasicPlan(UUID id, BasicPlanCreateDTO basicPlanCreateDTO);

    void deleteBasicPlan(UUID id);
}

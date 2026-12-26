package com.crm_microservices.plan.service;

import com.crm_microservices.common.dtos.plan.PlanCreateDTO;
import com.crm_microservices.common.dtos.plan.PlanResponseDTO;

import java.util.List;
import java.util.UUID;

public interface PlanService {
    PlanResponseDTO createPlan(PlanCreateDTO planCreateDTO);

    PlanResponseDTO getPlanById(UUID id);

    PlanResponseDTO updatePlan(UUID id, PlanCreateDTO planCreateDTO);

    PlanResponseDTO getPlanByName(String name);

    PlanResponseDTO getPlanWithDurationMonth(String name, int month);

    void deletePlan(UUID id);

    List<PlanResponseDTO> getAllPlans();
}

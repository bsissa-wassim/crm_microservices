package com.crm_microservices.plan.rules;

import com.crm_microservices.plan.entity.Plan;
import com.crm_microservices.plan.exception.type.BusinessException;
import com.crm_microservices.plan.repository.PlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlanBusinessRules {
    private final PlanRepository planRepository;

    public void checkIfPlanExists(UUID planId) {
        Plan plan = planRepository.findById(planId)
                .orElseThrow(() -> new BusinessException("Plan not found"));
    }
}

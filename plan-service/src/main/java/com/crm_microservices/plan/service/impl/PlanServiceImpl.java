package com.crm_microservices.plan.service.impl;

import com.crm_microservices.plan.entity.BasicPlan;
import com.crm_microservices.plan.entity.Plan;
import com.crm_microservices.plan.repository.BasicPlanRepository;
import com.crm_microservices.plan.repository.PlanRepository;
import com.crm_microservices.plan.service.PlanService;
import com.crm_microservices.common.dtos.plan.BasicPlanResponseDTO;
import com.crm_microservices.common.dtos.plan.PlanCreateDTO;
import com.crm_microservices.common.dtos.plan.PlanResponseDTO;
import com.crm_microservices.plan.rules.PlanBusinessRules;
import com.crm_microservices.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PlanServiceImpl implements PlanService {

    private final PlanRepository planRepository;
    private final BasicPlanRepository basicPlanRepository;
    private final PlanBusinessRules planBusinessRules;

    @Override
    public PlanResponseDTO createPlan(PlanCreateDTO planCreateDTO) {
        Plan plan = new Plan();
        updatePlanFromRequest(plan, planCreateDTO);

        return convertToResponseDTO(planRepository.save(plan));
    }

    @Override
    public PlanResponseDTO getPlanById(UUID id) {
        planBusinessRules.checkIfPlanExists(id);

        return convertToResponseDTO(planRepository.findById(id).get());
    }

    @Override
    public PlanResponseDTO updatePlan(UUID id, PlanCreateDTO planCreateDTO) {
        planBusinessRules.checkIfPlanExists(id);

        Plan plan = planRepository.findById(id).get();
        updatePlanFromRequest(plan, planCreateDTO);

        return convertToResponseDTO(planRepository.save(plan));
    }

    @Override
    public PlanResponseDTO getPlanByName(String name) {
        Plan plan = planRepository.findByBasicPlanName(name);
        if (plan == null) {
            throw new BusinessException("Plan not found with name: " + name);
        }
        return convertToResponseDTO(plan);
    }

    @Override
    public PlanResponseDTO getPlanWithDurationMonth(String name, int month) {
        Plan plan = planRepository.findByBasicPlanNameAndDurationInMonths(name, month);
        if (plan == null) {
            throw new BusinessException("Plan not found with name: " + name + " and duration: " + month + " months");
        }
        return convertToResponseDTO(plan);
    }

    @Override
    public void deletePlan(UUID id) {
        planBusinessRules.checkIfPlanExists(id);

        planRepository.deleteById(id);
    }

    @Override
    public List<PlanResponseDTO> getAllPlans() {
        return planRepository.findAll()
                .stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    private void updatePlanFromRequest(Plan plan, PlanCreateDTO planCreateDTO) {
        BasicPlan basicPlan = basicPlanRepository.findById(planCreateDTO.getBasicPlanId())
                .orElseThrow(() -> new RuntimeException("Basic plan not found"));

        plan.setBasicPlan(basicPlan);
        plan.setPrice(planCreateDTO.getPrice());
        plan.setDurationInMonths(planCreateDTO.getDurationInMonths());
    }

    private PlanResponseDTO convertToResponseDTO(Plan plan) {
        PlanResponseDTO planResponseDTO = new PlanResponseDTO();
        planResponseDTO.setId(plan.getId());
        planResponseDTO.setPrice(plan.getPrice());
        planResponseDTO.setDurationInMonths(plan.getDurationInMonths());

        BasicPlanResponseDTO basicPlanResponseDTO = new BasicPlanResponseDTO();
        basicPlanResponseDTO.setId(plan.getBasicPlan().getId());
        basicPlanResponseDTO.setName(plan.getBasicPlan().getName());
        basicPlanResponseDTO.setDescription(plan.getBasicPlan().getDescription());
        basicPlanResponseDTO.setPlanType(plan.getBasicPlan().getPlanType());

        planResponseDTO.setBasicPlan(basicPlanResponseDTO);

        return planResponseDTO;
    }
}

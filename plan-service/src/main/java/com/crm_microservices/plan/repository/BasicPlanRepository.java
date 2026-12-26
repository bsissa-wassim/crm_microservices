package com.crm_microservices.plan.repository;

import com.crm_microservices.plan.entity.BasicPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BasicPlanRepository extends JpaRepository<BasicPlan, UUID> {
}

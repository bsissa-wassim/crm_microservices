package com.crm_microservices.plan.entity;

import com.crm_microservices.common.enums.PlanType;
import com.crm_microservices.common.security.encryption.AttributeEncryptor;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity(name = "basic_plans")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class BasicPlan {
    @Id
    @UuidGenerator
    private UUID id;

    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    private PlanType planType;
}

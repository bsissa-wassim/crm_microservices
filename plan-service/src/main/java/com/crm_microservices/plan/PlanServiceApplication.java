package com.crm_microservices.plan;

import com.crm_microservices.common.security.encryption.EncryptionConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@EnableFeignClients
@Import(EncryptionConfig.class)
@ComponentScan(basePackages = {
        "com.crm_microservices.plan",
        "com.crm_microservices.common.security"
})
public class PlanServiceApplication {
    public static void main(String[] args) {
        // CI/CD test
        SpringApplication.run(PlanServiceApplication.class, args);
    }
}

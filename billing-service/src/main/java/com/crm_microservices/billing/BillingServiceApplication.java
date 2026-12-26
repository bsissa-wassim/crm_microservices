package com.crm_microservices.billing;

import com.crm_microservices.common.security.encryption.EncryptionConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@EnableFeignClients
@EnableDiscoveryClient
@Import(EncryptionConfig.class)
@ComponentScan(basePackages = {
        "com.crm_microservices.billing",
        "com.crm_microservices.common.security"
})
public class BillingServiceApplication {
    public static void main(String[] args) {
        // CI/CD test
        SpringApplication.run(BillingServiceApplication.class, args);
    }
}

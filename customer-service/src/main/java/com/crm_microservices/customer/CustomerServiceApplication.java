package com.crm_microservices.customer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.ComponentScan;

@SpringBootApplication
@EnableFeignClients
@ComponentScan(basePackages = {
		"com.crm_microservices.customer",
		"com.crm_microservices.common.security"
})
public class CustomerServiceApplication {
	public static void main(String[] args) {
		// CI/CD test
		SpringApplication.run(CustomerServiceApplication.class, args);
	}
}

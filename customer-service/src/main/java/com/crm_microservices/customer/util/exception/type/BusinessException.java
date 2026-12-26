package com.crm_microservices.customer.util.exception.type;

public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}

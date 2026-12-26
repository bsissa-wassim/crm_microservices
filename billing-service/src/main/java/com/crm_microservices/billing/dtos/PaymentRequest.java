package com.crm_microservices.billing.dtos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.crm_microservices.billing.entities.PaymentMethod;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class PaymentRequest {
    @NotNull(message = "Payment method is required")
    private PaymentMethod paymentMethod;
    private String cardNumber;
    private String cardHolderName;
    private String expiryDate;
    private String cvv;

    @JsonIgnore
    @AssertTrue(message = "Card payments require valid, unexpired card details; cash and bank transfer must omit card details")
    public boolean isPaymentDetailsValid() {
        if (paymentMethod == null) {
            return true; // Handled by @NotNull.
        }
        if (paymentMethod == PaymentMethod.BANK_TRANSFER || paymentMethod == PaymentMethod.CASH) {
            return cardNumber == null && cardHolderName == null && expiryDate == null && cvv == null;
        }
        if (cardNumber == null || !cardNumber.matches("[0-9]{16}")
                || cardHolderName == null || cardHolderName.isBlank()
                || expiryDate == null || !expiryDate.matches("(0[1-9]|1[0-2])/[0-9]{2}")
                || cvv == null || !cvv.matches("[0-9]{3,4}")) {
            return false;
        }
        try {
            return !YearMonth.parse(expiryDate, DateTimeFormatter.ofPattern("MM/uu")).isBefore(YearMonth.now());
        } catch (DateTimeParseException ex) {
            return false;
        }
    }
}

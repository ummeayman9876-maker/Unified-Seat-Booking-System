package com.usbs.service;

import java.math.BigDecimal;
import java.util.UUID;

/** Boundary to a payment provider. Only a simulated implementation is included. */
public interface PaymentGateway {

    /** @return a payment reference; throws BookingException if the charge is declined */
    String charge(BigDecimal amount);

    /** Approves every charge. No money moves. */
    static PaymentGateway simulated() {
        return amount -> "SIM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}

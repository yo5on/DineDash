package com.dinedash.order;

public enum PaymentMethod {
    CASH,
    UPI,
    CARD,
    /** Demo only: the student "pays" in the app and no money is taken. Allowed only when dinedash.payments.simulated-enabled is true. */
    SIMULATED
}

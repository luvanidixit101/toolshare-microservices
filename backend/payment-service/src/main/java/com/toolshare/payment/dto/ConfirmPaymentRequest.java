package com.toolshare.payment.dto;

public record ConfirmPaymentRequest(
        String transactionRef,
        String razorpayPaymentId,
        String razorpayOrderId,
        String razorpaySignature
) {
    public String resolveTransactionRef() {
        if (transactionRef != null && !transactionRef.isBlank()) return transactionRef;
        if (razorpayPaymentId != null && !razorpayPaymentId.isBlank()) return razorpayPaymentId;
        return null;
    }
}

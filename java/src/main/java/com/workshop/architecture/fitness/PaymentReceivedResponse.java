package com.workshop.architecture.fitness;

import java.time.Instant;

public record PaymentReceivedResponse(
        Instant paidAt,
        String membershipId,
        String billingReferenceId,
        String previousMembershipStatus,
        String newMembershipStatus,
        boolean reactivated,
        String message
) {
    static PaymentReceivedResponse from(RecordMembershipPayment.Result payment) {
        var membershipId = payment.membershipId();
        var membershipIdText = membershipId.toString();
        var billingReferenceId = payment.billingReferenceId();
        var billingReferenceIdText = billingReferenceId.toString();
        var outcome = payment.outcome();
        var reactivated = outcome == RecordMembershipPayment.Outcome.REACTIVATED;
        var message = messageFor(outcome);
        return new PaymentReceivedResponse(
                payment.paidAt(),
                membershipIdText,
                billingReferenceIdText,
                payment.previousMembershipStatus(),
                payment.newMembershipStatus(),
                reactivated,
                message
        );
    }

    private static String messageFor(RecordMembershipPayment.Outcome outcome) {
        return switch (outcome) {
            case RECORDED -> "Payment recorded; membership status unchanged";
            case ALREADY_RECORDED -> "Payment was already recorded; membership status unchanged";
            case CANCELLED_MEMBERSHIP -> "Payment recorded; membership is cancelled and remains unchanged";
            case REACTIVATED -> "Payment recorded; membership reactivated";
        };
    }
}


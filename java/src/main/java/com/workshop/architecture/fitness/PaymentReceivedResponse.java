package com.workshop.architecture.fitness;

import java.time.Instant;
import java.util.UUID;

public record PaymentReceivedResponse(
        Instant paidAt,
        String membershipId,
        String billingReferenceId,
        String previousMembershipStatus,
        String newMembershipStatus,
        boolean reactivated,
        String message
) {
    static PaymentReceivedResponse from(RecordMembershipPayment.Result result) {
        UUID membershipId = result.membershipId();
        UUID billingReferenceId = result.billingReferenceId();
        String membershipIdText = membershipId.toString();
        String billingReferenceIdText = billingReferenceId.toString();
        var outcome = result.outcome();
        String message = messageFor(outcome);
        return new PaymentReceivedResponse(
                result.paidAt(),
                membershipIdText,
                billingReferenceIdText,
                result.previousMembershipStatus(),
                result.newMembershipStatus(),
                outcome.reactivatesMembership(),
                message
        );
    }

    private static String messageFor(RecordMembershipPayment.Outcome outcome) {
        return switch (outcome) {
            case RECORDED -> "Payment recorded; membership status unchanged";
            case ALREADY_RECORDED -> "Payment was already recorded; membership status unchanged";
            case MEMBERSHIP_REMAINS_CANCELLED -> "Payment recorded; membership is cancelled and remains unchanged";
            case MEMBERSHIP_REACTIVATED -> "Payment recorded; membership reactivated";
        };
    }
}


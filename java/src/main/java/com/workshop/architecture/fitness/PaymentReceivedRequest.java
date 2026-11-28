package com.workshop.architecture.fitness;

import java.time.Instant;
import java.util.Optional;

public record PaymentReceivedRequest(
        String externalInvoiceId,
        String externalInvoiceReference,
        String membershipId,
        Instant paidAt
) {
    boolean hasNoIdentifiers() {
        return suppliedExternalInvoiceId()
                .or(this::suppliedExternalInvoiceReference)
                .or(this::suppliedMembershipId)
                .isEmpty();
    }

    Optional<String> suppliedExternalInvoiceId() {
        return suppliedIdentifier(externalInvoiceId);
    }

    Optional<String> suppliedExternalInvoiceReference() {
        return suppliedIdentifier(externalInvoiceReference);
    }

    Optional<String> suppliedMembershipId() {
        return suppliedIdentifier(membershipId);
    }

    private static Optional<String> suppliedIdentifier(String identifier) {
        return Optional.ofNullable(identifier)
                .filter(value -> !value.isBlank());
    }
}


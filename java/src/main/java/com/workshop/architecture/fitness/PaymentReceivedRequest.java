package com.workshop.architecture.fitness;

import static java.util.function.Predicate.not;

import java.time.Instant;
import java.util.Optional;

public record PaymentReceivedRequest(
        String externalInvoiceId,
        String externalInvoiceReference,
        String membershipId,
        Instant paidAt
) {
    boolean hasBillingIdentifier() {
        return invoiceId().isPresent() || invoiceReference().isPresent() || membershipIdentifier().isPresent();
    }

    Optional<String> invoiceId() {
        return billingIdentifier(externalInvoiceId);
    }

    Optional<String> invoiceReference() {
        return billingIdentifier(externalInvoiceReference);
    }

    Optional<String> membershipIdentifier() {
        return billingIdentifier(membershipId);
    }

    private static Optional<String> billingIdentifier(String identifier) {
        return Optional.ofNullable(identifier)
                .filter(not(String::isBlank));
    }
}


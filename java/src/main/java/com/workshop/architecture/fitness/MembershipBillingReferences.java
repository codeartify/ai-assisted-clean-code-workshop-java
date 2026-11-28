package com.workshop.architecture.fitness;

import java.util.List;
import java.util.Optional;

final class MembershipBillingReferences {

    private final List<MembershipBillingReferenceEntity> references;

    MembershipBillingReferences(List<MembershipBillingReferenceEntity> references) {
        this.references = references;
    }

    Optional<MembershipBillingReferenceEntity> firstForPayment() {
        return references.stream()
                .findFirst();
    }

    boolean areAllPaid() {
        return references.stream()
                .allMatch(MembershipBillingReferenceEntity::isPaid);
    }
}

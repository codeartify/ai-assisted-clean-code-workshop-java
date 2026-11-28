package com.workshop.architecture.fitness;

import java.util.List;
import java.util.Optional;

final class BillingReferences {

    private final List<MembershipBillingReferenceEntity> values;

    BillingReferences(List<MembershipBillingReferenceEntity> values) {
        this.values = values;
    }

    Optional<MembershipBillingReferenceEntity> firstForPayment() {
        return values.stream()
                .findFirst();
    }

    boolean areAllPaid() {
        return values.stream()
                .allMatch(MembershipBillingReferenceEntity::isPaid);
    }
}

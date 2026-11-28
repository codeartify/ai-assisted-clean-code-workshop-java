package com.workshop.architecture.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MembershipReactivationPolicyTest {

    private final MembershipReactivationPolicy policy = new MembershipReactivationPolicy();

    @Test
    void allowsReactivationWhenEveryRelevantInvoiceIsPaidWithinTheMembershipPeriod() {
        MembershipEntity membership = suspendedMembership(
                "NON_PAYMENT",
                LocalDate.parse("2027-01-01")
        );

        var invoices = billingReferencesFor(membership, "PAID");

        boolean allowed = policy.allowsReactivation(
                membership,
                LocalDate.parse("2026-02-10"),
                invoices
        );

        assertThat(allowed).isTrue();
    }

    @Test
    void rejectsReactivationWhileARelevantInvoiceRemainsOpen() {
        MembershipEntity membership = suspendedMembership(
                "NON_PAYMENT",
                LocalDate.parse("2027-01-01")
        );

        var invoices = billingReferencesFor(membership, "OPEN");

        boolean allowed = policy.allowsReactivation(
                membership,
                LocalDate.parse("2026-02-10"),
                invoices
        );

        assertThat(allowed).isFalse();
    }

    @Test
    void rejectsReactivationAfterTheMembershipPeriod() {
        MembershipEntity membership = suspendedMembership(
                "NON_PAYMENT",
                LocalDate.parse("2025-12-31")
        );

        var invoices = billingReferencesFor(membership, "PAID");

        boolean allowed = policy.allowsReactivation(
                membership,
                LocalDate.parse("2026-02-10"),
                invoices
        );

        assertThat(allowed).isFalse();
    }

    @Test
    void rejectsReactivationForAnotherSuspensionReason() {
        MembershipEntity membership = suspendedMembership(
                "MANUAL_REVIEW",
                LocalDate.parse("2027-01-01")
        );

        var invoices = billingReferencesFor(membership, "PAID");

        boolean allowed = policy.allowsReactivation(
                membership,
                LocalDate.parse("2026-02-10"),
                invoices
        );

        assertThat(allowed).isFalse();
    }

    @Test
    void emptyBillingReferencesDoNotBlockAnOtherwiseEligibleReactivation() {
        MembershipEntity membership = suspendedMembership("NON_PAYMENT", LocalDate.parse("2027-01-01"));
        var invoices = new BillingReferences(List.of());

        boolean allowed = policy.allowsReactivation(membership, LocalDate.parse("2026-02-10"), invoices);

        assertThat(allowed).isTrue();
    }

    private BillingReferences billingReferencesFor(MembershipEntity membership, String invoiceStatus) {
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        var invoice = new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membership.getId(),
                "external-invoice",
                "invoice-reference",
                LocalDate.parse("2026-02-01"),
                invoiceStatus,
                createdAt,
                createdAt
        );
        var invoices = List.of(invoice);
        return new BillingReferences(invoices);
    }

    private MembershipEntity suspendedMembership(String reason, LocalDate endDate) {
        return new MembershipEntity(
                UUID.randomUUID(),
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "SUSPENDED",
                reason,
                LocalDate.parse("2026-01-01"),
                endDate
        );
    }
}

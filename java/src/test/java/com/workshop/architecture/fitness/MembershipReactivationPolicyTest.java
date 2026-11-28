package com.workshop.architecture.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MembershipReactivationPolicyTest {

    private static final UUID MEMBERSHIP_ID = UUID.fromString("99999999-9999-9999-9999-999999999999");

    @Test
    void allowsReactivationWhenEveryRelevantInvoiceIsPaidWithinTheMembershipPeriod() {
        MembershipEntity membership = suspendedMembership(
                "NON_PAYMENT",
                LocalDate.parse("2027-01-01")
        );

        var invoices = new MembershipBillingReferences(List.of(invoice(1, "PAID")));

        boolean allowed = membership.canReactivateAfterPayment(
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

        var invoices = new MembershipBillingReferences(List.of(invoice(1, "PAID"), invoice(2, "OPEN")));

        boolean allowed = membership.canReactivateAfterPayment(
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

        var invoices = new MembershipBillingReferences(List.of(invoice(1, "PAID")));

        boolean allowed = membership.canReactivateAfterPayment(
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

        var invoices = new MembershipBillingReferences(List.of(invoice(1, "PAID")));

        boolean allowed = membership.canReactivateAfterPayment(
                LocalDate.parse("2026-02-10"),
                invoices
        );

        assertThat(allowed).isFalse();
    }

    @Test
    void allowsReactivationWhenThereAreNoRelevantInvoices() {
        MembershipEntity membership = suspendedMembership("NON_PAYMENT", LocalDate.parse("2027-01-01"));
        var invoices = new MembershipBillingReferences(List.of());

        boolean allowed = membership.canReactivateAfterPayment(LocalDate.parse("2026-02-10"), invoices);

        assertThat(allowed).isTrue();
    }

    private MembershipBillingReferenceEntity invoice(long invoiceNumber, String status) {
        return new MembershipBillingReferenceEntity(
                new UUID(0, invoiceNumber),
                MEMBERSHIP_ID,
                "external-" + invoiceNumber,
                "reference-" + invoiceNumber,
                LocalDate.parse("2026-02-01"),
                status,
                Instant.parse("2026-01-01T10:00:00Z"),
                Instant.parse("2026-01-01T10:00:00Z")
        );
    }

    private MembershipEntity suspendedMembership(String reason, LocalDate endDate) {
        return new MembershipEntity(
                MEMBERSHIP_ID,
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

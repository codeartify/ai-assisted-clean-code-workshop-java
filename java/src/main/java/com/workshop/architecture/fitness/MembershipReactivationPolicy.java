package com.workshop.architecture.fitness;

import java.time.LocalDate;

/**
 * The business decision for lifting a non-payment suspension.
 *
 * <p>This class is deliberately free of Spring, persistence, HTTP, and time
 * sources so that the rule gives a coding agent fast, deterministic feedback.</p>
 */
final class MembershipReactivationPolicy {

    boolean allowsReactivation(
            MembershipEntity membership,
            LocalDate paymentDate,
            BillingReferences invoices
    ) {
        return invoices.areAllPaid()
                && membership.isSuspendedForNonPayment()
                && membership.hasNotEndedOn(paymentDate);
    }
}

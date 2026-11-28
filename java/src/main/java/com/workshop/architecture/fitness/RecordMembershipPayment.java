package com.workshop.architecture.fitness;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecordMembershipPayment {

    private final MembershipBillingReferenceRepository billingReferenceRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipReactivationPolicy reactivationPolicy = new MembershipReactivationPolicy();

    public RecordMembershipPayment(
            MembershipBillingReferenceRepository billingReferenceRepository,
            MembershipRepository membershipRepository
    ) {
        this.billingReferenceRepository = billingReferenceRepository;
        this.membershipRepository = membershipRepository;
    }

    @Transactional
    public Result handle(PaymentReceivedRequest request) {
        ensurePaymentIdentifierProvidedOrThrow(request);
        var invoice = resolveInvoice(request);
        var paidAt = paymentTimestamp(request);
        var payment = recordInvoicePayment(invoice, paidAt);

        var membershipId = payment.membershipId();
        var membership = loadMembership(membershipId);
        var previousMembershipStatus = membership.getStatus();
        // Even for cancelled memberships, the callback has always read the billing references.
        var invoices = loadBillingReferences(membershipId);
        var outcome = outcomeOfPayment(membership, invoices, payment);

        if (outcome.reactivatesMembership()) {
            membership.reactivateAfterPayment();
            membership = membershipRepository.save(membership);
        }

        return new Result(
                payment.paidAt(),
                membership.getId(),
                payment.billingReferenceId(),
                previousMembershipStatus,
                membership.getStatus(),
                outcome
        );
    }

    private void ensurePaymentIdentifierProvidedOrThrow(PaymentReceivedRequest request) {
        if (request.hasNoIdentifiers()) {
            throw new PaymentRejected(
                    PaymentRejected.Reason.MISSING_IDENTIFIER,
                    "At least one invoice or membership identifier must be provided"
            );
        }
    }

    private MembershipBillingReferenceEntity resolveInvoice(PaymentReceivedRequest request) {
        return request.suppliedExternalInvoiceId()
                .flatMap(billingReferenceRepository::findByExternalInvoiceId)
                .or(() -> findByInvoiceReference(request))
                .or(() -> findFirstInvoiceForMembership(request))
                .orElseThrow(() -> PaymentRejected.targetNotFound("No billing reference was found"));
    }

    private Optional<MembershipBillingReferenceEntity> findByInvoiceReference(PaymentReceivedRequest request) {
        return request.suppliedExternalInvoiceReference()
                .flatMap(billingReferenceRepository::findByExternalInvoiceReference);
    }

    private Optional<MembershipBillingReferenceEntity> findFirstInvoiceForMembership(PaymentReceivedRequest request) {
        return request.suppliedMembershipId()
                .map(UUID::fromString)
                .map(this::loadBillingReferences)
                .flatMap(BillingReferences::firstForPayment);
    }

    private BillingReferences loadBillingReferences(UUID membershipId) {
        var references = billingReferenceRepository.findByMembershipId(membershipId);
        return new BillingReferences(references);
    }

    private Instant paymentTimestamp(PaymentReceivedRequest request) {
        return Optional.ofNullable(request.paidAt())
                .orElseGet(Instant::now);
    }

    private InvoicePayment recordInvoicePayment(MembershipBillingReferenceEntity invoice, Instant paidAt) {
        var outcome = Outcome.ALREADY_RECORDED;
        if (invoice.isUnpaid()) {
            invoice.markPaid(paidAt);
            invoice = billingReferenceRepository.save(invoice);
            outcome = Outcome.RECORDED;
        }
        return new InvoicePayment(invoice.getMembershipId(), invoice.getId(), paidAt, outcome);
    }

    private MembershipEntity loadMembership(UUID membershipId) {
        return membershipRepository.findById(membershipId)
                .orElseThrow(() -> PaymentRejected.membershipNotFound(membershipId));
    }

    private Outcome outcomeOfPayment(MembershipEntity membership, BillingReferences invoices, InvoicePayment payment) {
        if (membership.isCancelled()) {
            return Outcome.MEMBERSHIP_REMAINS_CANCELLED;
        }

        var paymentDate = payment.paymentDate();
        if (reactivationPolicy.allowsReactivation(membership, paymentDate, invoices)) {
            return Outcome.MEMBERSHIP_REACTIVATED;
        }
        return payment.invoiceOutcome();
    }

    private record InvoicePayment(UUID membershipId, UUID billingReferenceId, Instant paidAt, Outcome invoiceOutcome) {
        LocalDate paymentDate() {
            return LocalDate.ofInstant(paidAt, ZoneOffset.UTC);
        }
    }

    record Result(
            Instant paidAt,
            UUID membershipId,
            UUID billingReferenceId,
            String previousMembershipStatus,
            String newMembershipStatus,
            Outcome outcome
    ) {
    }

    enum Outcome {
        RECORDED,
        ALREADY_RECORDED,
        MEMBERSHIP_REMAINS_CANCELLED,
        MEMBERSHIP_REACTIVATED;

        boolean reactivatesMembership() {
            return this == MEMBERSHIP_REACTIVATED;
        }
    }

    static final class PaymentRejected extends RuntimeException {
        enum Reason {
            MISSING_IDENTIFIER,
            TARGET_NOT_FOUND
        }

        private final Reason reason;

        PaymentRejected(Reason reason, String message) {
            super(message);
            this.reason = reason;
        }

        Reason reason() {
            return reason;
        }

        static PaymentRejected targetNotFound(String message) {
            return new PaymentRejected(Reason.TARGET_NOT_FOUND, message);
        }

        static PaymentRejected membershipNotFound(UUID membershipId) {
            String message = "Membership %s was not found".formatted(membershipId);
            return targetNotFound(message);
        }
    }
}

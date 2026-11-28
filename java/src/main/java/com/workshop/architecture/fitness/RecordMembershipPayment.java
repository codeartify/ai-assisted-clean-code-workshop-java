package com.workshop.architecture.fitness;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class RecordMembershipPayment {

    private final MembershipBillingReferenceRepository billingReferenceRepository;
    private final MembershipRepository membershipRepository;

    RecordMembershipPayment(
            MembershipBillingReferenceRepository billingReferenceRepository,
            MembershipRepository membershipRepository
    ) {
        this.billingReferenceRepository = billingReferenceRepository;
        this.membershipRepository = membershipRepository;
    }

    @Transactional
    public Result handle(PaymentReceivedRequest request) {
        var billingReference = resolveBillingReference(request);
        var paidAt = paymentTime(request);

        var payment = recordInvoicePayment(billingReference, paidAt);

        return applyPaymentToMembership(payment);
    }

    private MembershipBillingReferenceEntity resolveBillingReference(PaymentReceivedRequest request) {
        ensureBillingIdentifierOrThrow(request);

        return request.invoiceId()
                .flatMap(billingReferenceRepository::findByExternalInvoiceId)
                .or(() -> findByInvoiceReference(request))
                .or(() -> findByMembershipIdentifier(request))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No billing reference was found"));
    }

    private static void ensureBillingIdentifierOrThrow(PaymentReceivedRequest request) {
        if (request.hasBillingIdentifier()) {
            return;
        }
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "At least one invoice or membership identifier must be provided"
        );
    }

    private Optional<MembershipBillingReferenceEntity> findByInvoiceReference(PaymentReceivedRequest request) {
        return request.invoiceReference()
                .flatMap(billingReferenceRepository::findByExternalInvoiceReference);
    }

    private Optional<MembershipBillingReferenceEntity> findByMembershipIdentifier(PaymentReceivedRequest request) {
        return request.membershipIdentifier()
                .map(UUID::fromString)
                .map(this::billingReferencesFor)
                .flatMap(MembershipBillingReferences::firstForPayment);
    }

    private static Instant paymentTime(PaymentReceivedRequest request) {
        var suppliedTime = request.paidAt();
        if (suppliedTime == null) {
            return Instant.now();
        }
        return suppliedTime;
    }

    private InvoicePayment recordInvoicePayment(MembershipBillingReferenceEntity billingReference, Instant paidAt) {
        var outcome = billingReference.isPaid() ? Outcome.ALREADY_RECORDED : Outcome.RECORDED;
        if (outcome == Outcome.RECORDED) {
            billingReference.markPaid(paidAt);
            billingReference = billingReferenceRepository.save(billingReference);
        }
        return new InvoicePayment(billingReference, paidAt, outcome);
    }

    private Result applyPaymentToMembership(InvoicePayment payment) {
        var membershipId = payment.membershipId();
        var membership = findMembership(membershipId);
        var previousStatus = membership.getStatus();

        // Preserve the read and any failure even when the membership cannot be reactivated (M7).
        var billingReferences = billingReferencesFor(membershipId);
        var outcome = payment.outcomeFor(membership, billingReferences);

        if (outcome == Outcome.REACTIVATED) {
            membership = reactivateMembership(membership);
        }

        return Result.from(payment, membership, previousStatus, outcome);
    }

    private MembershipEntity reactivateMembership(MembershipEntity membership) {
        membership.reactivateAfterPayment();
        return membershipRepository.save(membership);
    }

    private MembershipEntity findMembership(UUID membershipId) {
        return membershipRepository.findById(membershipId)
                .orElseThrow(() -> membershipNotFound(membershipId));
    }

    private static ResponseStatusException membershipNotFound(UUID membershipId) {
        var message = "Membership %s was not found".formatted(membershipId);
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private MembershipBillingReferences billingReferencesFor(UUID membershipId) {
        var references = billingReferenceRepository.findByMembershipId(membershipId);
        return new MembershipBillingReferences(references);
    }

    private record InvoicePayment(MembershipBillingReferenceEntity reference, Instant paidAt, Outcome invoiceOutcome) {

        UUID membershipId() {
            return reference.getMembershipId();
        }

        UUID billingReferenceId() {
            return reference.getId();
        }

        Outcome outcomeFor(MembershipEntity membership, MembershipBillingReferences billingReferences) {
            if (membership.isCancelled()) {
                return Outcome.CANCELLED_MEMBERSHIP;
            }
            var paymentDate = paymentDate();
            if (membership.canReactivateAfterPayment(paymentDate, billingReferences)) {
                return Outcome.REACTIVATED;
            }
            return invoiceOutcome;
        }

        private LocalDate paymentDate() {
            var utcPaymentTime = paidAt.atZone(ZoneOffset.UTC);
            return utcPaymentTime.toLocalDate();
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
        private static Result from(
                InvoicePayment payment, MembershipEntity membership, String previousStatus, Outcome outcome
        ) {
            return new Result(
                    payment.paidAt(),
                    membership.getId(),
                    payment.billingReferenceId(),
                    previousStatus,
                    membership.getStatus(),
                    outcome
            );
        }
    }

    enum Outcome {
        RECORDED,
        ALREADY_RECORDED,
        CANCELLED_MEMBERSHIP,
        REACTIVATED
    }
}

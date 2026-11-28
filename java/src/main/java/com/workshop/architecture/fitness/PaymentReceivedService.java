package com.workshop.architecture.fitness;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentReceivedService {

    private final MembershipRepository membershipRepository;
    private final MembershipBillingReferenceRepository billingReferenceRepository;
    private final MembershipReactivationPolicy reactivationPolicy = new MembershipReactivationPolicy();

    public PaymentReceivedService(
            MembershipRepository membershipRepository,
            MembershipBillingReferenceRepository billingReferenceRepository
    ) {
        this.membershipRepository = membershipRepository;
        this.billingReferenceRepository = billingReferenceRepository;
    }

    @Transactional
    public PaymentReceivedResponse recordPayment(PaymentReceivedRequest request) {
        MembershipBillingReferenceEntity billingReference = resolveBillingReference(request);
        Instant paidAt = request.paidAt() == null ? Instant.now() : request.paidAt();
        boolean paymentRecorded = recordInvoicePayment(billingReference, paidAt);

        MembershipEntity membership = findMembership(billingReference.getMembershipId());
        String previousMembershipStatus = membership.getStatus();
        boolean reactivated = reactivateIfEligible(membership, paidAt);

        return new PaymentReceivedResponse(
                paidAt,
                membership.getId().toString(),
                billingReference.getId().toString(),
                previousMembershipStatus,
                membership.getStatus(),
                reactivated,
                paymentMessage(membership, paymentRecorded, reactivated)
        );
    }

    private MembershipBillingReferenceEntity resolveBillingReference(PaymentReceivedRequest request) {
        var externalInvoiceId = providedIdentifier(request.externalInvoiceId());
        var externalInvoiceReference = providedIdentifier(request.externalInvoiceReference());
        var membershipId = providedIdentifier(request.membershipId());
        if (externalInvoiceId.isEmpty() && externalInvoiceReference.isEmpty() && membershipId.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least one invoice or membership identifier must be provided"
            );
        }

        return externalInvoiceId.flatMap(billingReferenceRepository::findByExternalInvoiceId)
                .or(() -> externalInvoiceReference.flatMap(billingReferenceRepository::findByExternalInvoiceReference))
                .or(() -> membershipId.map(UUID::fromString)
                        .flatMap(id -> billingReferenceRepository.findByMembershipId(id).stream().findFirst()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No billing reference was found"));
    }

    private static Optional<String> providedIdentifier(String identifier) {
        return Optional.ofNullable(identifier).filter(value -> !value.isBlank());
    }

    private boolean recordInvoicePayment(MembershipBillingReferenceEntity billingReference, Instant paidAt) {
        if (billingReference.isPaid()) {
            return false;
        }
        billingReference.markPaid(paidAt);
        billingReferenceRepository.save(billingReference);
        return true;
    }

    private MembershipEntity findMembership(UUID membershipId) {
        return membershipRepository.findById(membershipId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Membership %s was not found".formatted(membershipId)
                ));
    }

    private boolean reactivateIfEligible(MembershipEntity membership, Instant paidAt) {
        boolean allRelevantInvoicesArePaid = billingReferenceRepository.findByMembershipId(membership.getId())
                .stream()
                .allMatch(MembershipBillingReferenceEntity::isPaid);
        if (membership.isCancelled() || !reactivationPolicy.allowsReactivation(
                membership,
                paidAt.atZone(ZoneOffset.UTC).toLocalDate(),
                allRelevantInvoicesArePaid
        )) {
            return false;
        }
        membership.reactivateAfterPayment();
        membershipRepository.save(membership);
        return true;
    }

    private static String paymentMessage(MembershipEntity membership, boolean paymentRecorded, boolean reactivated) {
        if (membership.isCancelled()) {
            return "Payment recorded; membership is cancelled and remains unchanged";
        }
        if (reactivated) {
            return "Payment recorded; membership reactivated";
        }
        return paymentRecorded
                ? "Payment recorded; membership status unchanged"
                : "Payment was already recorded; membership status unchanged";
    }
}

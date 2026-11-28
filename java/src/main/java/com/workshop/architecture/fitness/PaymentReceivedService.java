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

    private final MembershipBillingReferenceRepository billingReferenceRepository;
    private final MembershipRepository membershipRepository;
    private final MembershipReactivationPolicy reactivationPolicy = new MembershipReactivationPolicy();

    public PaymentReceivedService(
            MembershipBillingReferenceRepository billingReferenceRepository,
            MembershipRepository membershipRepository
    ) {
        this.billingReferenceRepository = billingReferenceRepository;
        this.membershipRepository = membershipRepository;
    }

    @Transactional
    public PaymentReceivedResponse recordPayment(PaymentReceivedRequest request) {
        MembershipBillingReferenceEntity billingReference = resolveBillingReference(request);
        Instant paidAt = request.paidAt() == null ? Instant.now() : request.paidAt();
        boolean paymentRecorded = billingReference.recordPaymentIfUnpaid(paidAt);
        if (paymentRecorded) {
            billingReference = billingReferenceRepository.save(billingReference);
        }

        UUID membershipId = billingReference.getMembershipId();
        MembershipEntity membership = findMembership(membershipId);
        String previousMembershipStatus = membership.getStatus();
        boolean allRelevantInvoicesArePaid = allRelevantInvoicesArePaid(membershipId);
        boolean reactivated = !membership.isCancelled() && reactivationPolicy.allowsReactivation(
                membership,
                paidAt.atZone(ZoneOffset.UTC).toLocalDate(),
                allRelevantInvoicesArePaid
        );
        if (reactivated) {
            membership.reactivateAfterPayment();
            membership = membershipRepository.save(membership);
        }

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
        Optional<String> externalInvoiceId = providedIdentifier(request.externalInvoiceId());
        Optional<String> externalInvoiceReference = providedIdentifier(request.externalInvoiceReference());
        Optional<String> membershipId = providedIdentifier(request.membershipId());

        if (externalInvoiceId.isEmpty() && externalInvoiceReference.isEmpty() && membershipId.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least one invoice or membership identifier must be provided"
            );
        }

        return externalInvoiceId.flatMap(billingReferenceRepository::findByExternalInvoiceId)
                .or(() -> externalInvoiceReference.flatMap(
                        billingReferenceRepository::findByExternalInvoiceReference))
                .or(() -> membershipId.map(UUID::fromString).flatMap(this::firstBillingReferenceFor))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No billing reference was found"));
    }

    private static Optional<String> providedIdentifier(String identifier) {
        return Optional.ofNullable(identifier).filter(value -> !value.isBlank());
    }

    private Optional<MembershipBillingReferenceEntity> firstBillingReferenceFor(UUID membershipId) {
        return billingReferenceRepository.findByMembershipId(membershipId).stream().findFirst();
    }

    private MembershipEntity findMembership(UUID membershipId) {
        return membershipRepository.findById(membershipId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Membership %s was not found".formatted(membershipId)
                ));
    }

    private boolean allRelevantInvoicesArePaid(UUID membershipId) {
        return billingReferenceRepository.findByMembershipId(membershipId)
                .stream()
                .allMatch(MembershipBillingReferenceEntity::isPaid);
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

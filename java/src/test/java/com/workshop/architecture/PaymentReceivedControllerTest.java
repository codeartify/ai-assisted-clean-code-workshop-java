package com.workshop.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.workshop.architecture.fitness.MembershipBillingReferenceEntity;
import com.workshop.architecture.fitness.MembershipBillingReferenceRepository;
import com.workshop.architecture.fitness.MembershipEntity;
import com.workshop.architecture.fitness.MembershipRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class PaymentReceivedControllerTest {

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:membership-payment-received-test;DB_CLOSE_DELAY=-1");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private MembershipBillingReferenceRepository billingReferenceRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        billingReferenceRepository.deleteAll();
        membershipRepository.deleteAll();
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void paidCallbackForActiveMembershipMarksBillingReferencePaidWithoutChangingMembership() throws Exception {
        UUID membershipId = UUID.randomUUID();
        MembershipEntity membership = membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "ACTIVE",
                null,
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2027-01-01")
        ));
        MembershipBillingReferenceEntity billingReference = billingReferenceRepository.save(
                new MembershipBillingReferenceEntity(
                        UUID.randomUUID(),
                        membershipId,
                        "external-001",
                        "local-001",
                        LocalDate.parse("2026-02-01"),
                        "OPEN",
                        Instant.parse("2026-01-01T10:00:00Z"),
                        Instant.parse("2026-01-01T10:00:00Z")
                )
        );

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-001",
                                  "paidAt": "2026-01-15T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(membership.getId().toString()))
                .andExpect(jsonPath("$.billingReferenceId").value(billingReference.getId().toString()))
                .andExpect(jsonPath("$.previousMembershipStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.newMembershipStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.reactivated").value(false))
                .andExpect(jsonPath("$.message").value("Payment recorded; membership status unchanged"));

        MembershipBillingReferenceEntity updatedBillingReference = billingReferenceRepository.findById(
                billingReference.getId()
        ).orElseThrow();
        MembershipEntity updatedMembership = membershipRepository.findById(membership.getId()).orElseThrow();

        org.assertj.core.api.Assertions.assertThat(updatedBillingReference.getStatus()).isEqualTo("PAID");
        org.assertj.core.api.Assertions.assertThat(updatedMembership.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void paidCallbackReactivatesMembershipSuspendedForNonPaymentWithinMembershipPeriod() throws Exception {
        UUID membershipId = UUID.randomUUID();
        MembershipEntity membership = membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "SUSPENDED",
                "NON_PAYMENT",
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2027-01-01")
        ));
        billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membershipId,
                "external-002",
                "local-002",
                LocalDate.parse("2026-02-01"),
                "OPEN",
                Instant.parse("2026-01-01T10:00:00Z"),
                Instant.parse("2026-01-01T10:00:00Z")
        ));

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceReference": "local-002",
                                  "paidAt": "2026-02-15T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousMembershipStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.newMembershipStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.reactivated").value(true))
                .andExpect(jsonPath("$.message").value("Payment recorded; membership reactivated"));

        MembershipEntity updatedMembership = membershipRepository.findById(membership.getId()).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(updatedMembership.getStatus()).isEqualTo("ACTIVE");
        org.assertj.core.api.Assertions.assertThat(updatedMembership.getReason()).isNull();
    }

    @Test
    void paidCallbackKeepsMembershipSuspendedWhenMembershipPeriodAlreadyEnded() throws Exception {
        UUID membershipId = UUID.randomUUID();
        membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "SUSPENDED",
                "NON_PAYMENT",
                LocalDate.parse("2025-01-01"),
                LocalDate.parse("2025-12-31")
        ));
        billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membershipId,
                "external-003",
                "local-003",
                LocalDate.parse("2025-02-01"),
                "OPEN",
                Instant.parse("2025-01-01T10:00:00Z"),
                Instant.parse("2025-01-01T10:00:00Z")
        ));

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-003",
                                  "paidAt": "2026-01-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactivated").value(false))
                .andExpect(jsonPath("$.newMembershipStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.message").value("Payment recorded; membership status unchanged"));
    }

    @Test
    void paidCallbackKeepsMembershipSuspendedWhenSuspendedForAnotherReason() throws Exception {
        UUID membershipId = UUID.randomUUID();
        membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "SUSPENDED",
                "MANUAL_REVIEW",
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2027-01-01")
        ));
        billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membershipId,
                "external-004",
                "local-004",
                LocalDate.parse("2026-02-01"),
                "OPEN",
                Instant.parse("2026-01-01T10:00:00Z"),
                Instant.parse("2026-01-01T10:00:00Z")
        ));

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-004",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactivated").value(false))
                .andExpect(jsonPath("$.newMembershipStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.message").value("Payment recorded; membership status unchanged"));
    }

    @Test
    void paidCallbackKeepsCancelledMembershipCancelled() throws Exception {
        UUID membershipId = UUID.randomUUID();
        membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "CANCELLED",
                null,
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2027-01-01")
        ));
        billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membershipId,
                "external-005",
                "local-005",
                LocalDate.parse("2026-02-01"),
                "OPEN",
                Instant.parse("2026-01-01T10:00:00Z"),
                Instant.parse("2026-01-01T10:00:00Z")
        ));

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-005",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newMembershipStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.message")
                        .value("Payment recorded; membership is cancelled and remains unchanged"));
    }

    @Test
    void repeatedPaidCallbackDoesNotDuplicateStateChanges() throws Exception {
        UUID membershipId = UUID.randomUUID();
        MembershipEntity membership = membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "ACTIVE",
                null,
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2027-01-01")
        ));
        MembershipBillingReferenceEntity billingReference = billingReferenceRepository.save(
                new MembershipBillingReferenceEntity(
                        UUID.randomUUID(),
                        membershipId,
                        "external-006",
                        "local-006",
                        LocalDate.parse("2026-02-01"),
                        "OPEN",
                        Instant.parse("2026-01-01T10:00:00Z"),
                        Instant.parse("2026-01-01T10:00:00Z")
                )
        );

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-006",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactivated").value(false))
                .andExpect(jsonPath("$.message").value("Payment recorded; membership status unchanged"));

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-006",
                                  "paidAt": "2026-02-11T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(membership.getId().toString()))
                .andExpect(jsonPath("$.billingReferenceId").value(billingReference.getId().toString()))
                .andExpect(jsonPath("$.newMembershipStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.reactivated").value(false))
                .andExpect(jsonPath("$.paidAt").value("2026-02-11T10:00:00Z"))
                .andExpect(jsonPath("$.message").value("Payment was already recorded; membership status unchanged"));

        MembershipBillingReferenceEntity updatedBillingReference = billingReferenceRepository.findById(
                billingReference.getId()
        ).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(updatedBillingReference.getStatus()).isEqualTo("PAID");
        assertThat(updatedBillingReference.getUpdatedAt()).isEqualTo(Instant.parse("2026-02-10T10:00:00Z"));
    }

    @Test
    void paymentOfOneInvoiceKeepsMembershipSuspendedUntilEveryInvoiceIsPaid() throws Exception {
        UUID membershipId = UUID.randomUUID();
        membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                "SUSPENDED",
                "NON_PAYMENT",
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2027-01-01")
        ));
        billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membershipId,
                "external-007",
                "local-007",
                LocalDate.parse("2026-02-01"),
                "OPEN",
                Instant.parse("2026-01-01T10:00:00Z"),
                Instant.parse("2026-01-01T10:00:00Z")
        ));
        billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membershipId,
                "external-008",
                "local-008",
                LocalDate.parse("2026-03-01"),
                "OPEN",
                Instant.parse("2026-01-01T10:00:00Z"),
                Instant.parse("2026-01-01T10:00:00Z")
        ));

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-007",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newMembershipStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.reactivated").value(false));

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-008",
                                  "paidAt": "2026-02-11T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousMembershipStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.newMembershipStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.reactivated").value(true));
    }

    @Test
    void callbackWithoutAnIdentifierIsRejected() throws Exception {
        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void callbackForUnknownInvoiceIsReportedAsNotFound() throws Exception {
        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "external-unknown",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({
            "by-id, local-by-reference, by-id",
            "unknown, local-by-reference, by-reference",
            "unknown, unknown, by-membership"
    })
    void callbackUsesTheFirstMatchingIdentifier(
            String externalInvoiceId,
            String externalInvoiceReference,
            String expectedInvoiceId
    ) throws Exception {
        UUID invoiceMembershipId = UUID.randomUUID();
        UUID fallbackMembershipId = UUID.randomUUID();
        saveMembership(invoiceMembershipId, "ACTIVE", null);
        saveMembership(fallbackMembershipId, "ACTIVE", null);
        saveOpenInvoice(invoiceMembershipId, "by-id");
        saveOpenInvoice(invoiceMembershipId, "by-reference");
        saveOpenInvoice(fallbackMembershipId, "by-membership");
        var expectedInvoice = billingReferenceRepository.findByExternalInvoiceId(expectedInvoiceId).orElseThrow();

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "%s",
                                  "externalInvoiceReference": "%s",
                                  "membershipId": "%s",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """.formatted(externalInvoiceId, externalInvoiceReference, fallbackMembershipId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.billingReferenceId").value(expectedInvoice.getId().toString()));

        assertThat(billingReferenceRepository.findByStatus("PAID"))
                .extracting(MembershipBillingReferenceEntity::getId)
                .containsExactly(expectedInvoice.getId());
    }

    @Test
    void paymentOnTheLastUtcDayReactivatesMembership() throws Exception {
        UUID membershipId = UUID.randomUUID();
        saveMembership(membershipId, "SUSPENDED", "NON_PAYMENT");
        saveOpenInvoice(membershipId, "end-date");

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "end-date",
                                  "paidAt": "2027-01-02T00:30:00+01:00"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidAt").value("2027-01-01T23:30:00Z"))
                .andExpect(jsonPath("$.reactivated").value(true))
                .andExpect(jsonPath("$.newMembershipStatus").value("ACTIVE"));
    }

    @Test
    void missingMembershipRollsBackTheInvoicePayment() throws Exception {
        UUID missingMembershipId = UUID.randomUUID();
        var invoice = saveOpenInvoice(missingMembershipId, "orphaned");

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "orphaned",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Membership %s was not found".formatted(missingMembershipId)));

        var storedInvoice = billingReferenceRepository.findById(invoice.getId()).orElseThrow();
        assertThat(storedInvoice.getStatus()).isEqualTo("OPEN");
        assertThat(storedInvoice.getUpdatedAt()).isEqualTo(invoice.getUpdatedAt());
    }

    private void saveMembership(UUID membershipId, String status, String reason) {
        membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                status,
                reason,
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2027-01-01")
        ));
    }

    private MembershipBillingReferenceEntity saveOpenInvoice(UUID membershipId, String invoiceId) {
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        return billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                UUID.randomUUID(),
                membershipId,
                invoiceId,
                "local-" + invoiceId,
                LocalDate.parse("2026-02-01"),
                "OPEN",
                createdAt,
                createdAt
        ));
    }
}

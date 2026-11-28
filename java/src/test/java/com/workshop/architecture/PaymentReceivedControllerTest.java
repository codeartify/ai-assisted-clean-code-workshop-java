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

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "Invoice ID wins, invoice-by-id, reference-match, invoice-by-id",
            "Reference wins after ID miss, unknown-id, reference-match, invoice-by-reference",
            "Membership is used after both invoice lookups miss, unknown-id, unknown-reference, invoice-by-membership"
    })
    void callbackRecordsPaymentForFirstMatchingIdentifier(
            String scenario,
            String invoiceId,
            String invoiceReference,
            String expectedInvoiceId
    ) throws Exception {
        UUID idMatchMembership = saveMembership("ACTIVE", null, LocalDate.parse("2027-01-01"));
        UUID referenceMatchMembership = saveMembership("ACTIVE", null, LocalDate.parse("2027-01-01"));
        UUID fallbackMembership = saveMembership("ACTIVE", null, LocalDate.parse("2027-01-01"));
        saveOpenInvoice(idMatchMembership, "invoice-by-id", "id-match");
        saveOpenInvoice(referenceMatchMembership, "invoice-by-reference", "reference-match");
        saveOpenInvoice(fallbackMembership, "invoice-by-membership", "membership-match");
        MembershipBillingReferenceEntity expectedInvoice = billingReferenceRepository
                .findByExternalInvoiceId(expectedInvoiceId).orElseThrow();

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "%s",
                                  "externalInvoiceReference": "%s",
                                  "membershipId": "%s",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """.formatted(invoiceId, invoiceReference, fallbackMembership)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.billingReferenceId").value(expectedInvoice.getId().toString()));
    }

    @Test
    void matchedInvoiceIdTakesPrecedenceOverMalformedMembershipId() throws Exception {
        UUID membershipId = saveMembership("ACTIVE", null, LocalDate.parse("2027-01-01"));
        saveOpenInvoice(membershipId, "invoice-by-id", "id-match");

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "invoice-by-id",
                                  "membershipId": "not-a-uuid",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void callbackRollsBackInvoicePaymentWhenMembershipIsMissing() throws Exception {
        UUID missingMembership = UUID.randomUUID();
        UUID billingReferenceId = saveOpenInvoice(missingMembership, "orphan-invoice", "orphan-reference");

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "orphan-invoice",
                                  "paidAt": "2026-02-10T10:00:00Z"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Membership %s was not found".formatted(missingMembership)));

        MembershipBillingReferenceEntity invoice = billingReferenceRepository.findById(billingReferenceId).orElseThrow();
        assertThat(invoice.getStatus()).isEqualTo("OPEN");
    }

    @Test
    void callbackReactivatesMembershipOnItsEndDateInUtc() throws Exception {
        UUID membershipId = saveMembership("SUSPENDED", "NON_PAYMENT", LocalDate.parse("2027-01-01"));
        saveOpenInvoice(membershipId, "end-date-invoice", "end-date-reference");

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "end-date-invoice",
                                  "paidAt": "2027-01-02T00:30:00+01:00"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactivated").value(true));
    }

    @Test
    void callbackWithoutPaidAtSuppliesAPaymentTimestamp() throws Exception {
        UUID membershipId = saveMembership("ACTIVE", null, LocalDate.parse("2027-01-01"));
        saveOpenInvoice(membershipId, "untimed-invoice", "untimed-reference");

        mockMvc.perform(post("/api/memberships/payment-received")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalInvoiceId": "untimed-invoice"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidAt").isString());
    }

    private UUID saveMembership(String status, String reason, LocalDate endDate) {
        UUID membershipId = UUID.randomUUID();
        membershipRepository.save(new MembershipEntity(
                membershipId,
                "11111111-1111-1111-1111-111111111111",
                "aaaaaa12-aaaa-aaaa-aaaa-aaaaaaaaaa12",
                999,
                12,
                status,
                reason,
                LocalDate.parse("2026-01-01"),
                endDate
        ));
        return membershipId;
    }

    private UUID saveOpenInvoice(UUID membershipId, String invoiceId, String invoiceReference) {
        UUID billingReferenceId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        billingReferenceRepository.save(new MembershipBillingReferenceEntity(
                billingReferenceId,
                membershipId,
                invoiceId,
                invoiceReference,
                LocalDate.parse("2026-02-01"),
                "OPEN",
                createdAt,
                createdAt
        ));
        return billingReferenceId;
    }
}

# Fitness Management System: optional design examples

Use these as reasons to consider a design, not as a patch to copy blindly. Read the current code and tests first. The proposed domain types below are not yet implemented in branch 04, 05 or 06.

## Use-case ownership — actual branch 05

Before: the payment controller validates identifiers, loads and saves JPA entities, evaluates eligibility, and builds the HTTP response.

After: the controller delegates to `RecordMembershipPayment.handle(request)`. Its public `@Transactional` method owns orchestration. The HTTP endpoint stays the same. Moving the annotation to a private/self-invoked helper would not preserve Spring interception.

## Collection ownership — proposed

Avoid calculating the same business fact in callers:

```java
boolean allRelevantInvoicesArePaid = billingReferences.stream()
    .allMatch(MembershipBillingReferenceEntity::isPaid);
```

Prefer a first-class collection when the query is a meaningful shared concept:

```java
final class BillingReferences {
    private final List<MembershipBillingReferenceEntity> values;

    BillingReferences(List<MembershipBillingReferenceEntity> values) {
        this.values = List.copyOf(values);
    }

    boolean areAllPaid() {
        return values.stream()
            .allMatch(MembershipBillingReferenceEntity::isPaid);
    }
}
```

Keep the existing repository selection; do not invent a new definition of relevant invoices. Keep existing empty-collection semantics unless the product contract explicitly changes. Pass data into this object, not repositories. Package visibility must match its eventual callers.

## Date ownership — proposed

Avoid: `!paymentDate.isAfter(membership.getEndDate())` in a caller.

Prefer a query on the membership:

```java
boolean hasNotEndedOn(LocalDate date) {
    return !date.isAfter(endDate);
}
```

The boundary is inclusive. Do not introduce a start-date rule or rename this to `isActiveOn`, which would promise more than it checks. Keep `MembershipEntity`'s existing JPA mapping; this proposal does not claim a framework-independent domain model.

The policy can then accept `BillingReferences invoices` instead of a boolean and compose the three predicates. Update affected policy callers/tests if that signature changes; keep the HTTP contract tests stable. Separate any behavior change from the refactoring.

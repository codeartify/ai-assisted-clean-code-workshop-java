# Membership payment callback refactoring

The current checkout has no `.recording/TASK.md`. The supplied prompt matches run C, whose [source task](../../../presentation/aha-extended/TASK.md) applies. The Java tree matched the pinned test-design baseline before edits.

| Method in the original callback | Composed | Moved | Concepts | Tests |
| --- | --- | --- | --- | --- |
| `MembershipController.paymentReceived` | Reviewed | Workflow moved to `RecordMembershipPayment` | Request identifiers and response mapping | HTTP and persisted state |
| `MembershipReactivationPolicy.allowsReactivation` | Reviewed | Eligibility moved to `MembershipEntity` | Billing references and inclusive end date | Policy and HTTP |
| `MembershipBillingReferenceEntity.isPaid` | Reviewed | Entity owns the predicate | Collection owns the all-paid query | Policy and HTTP |
| `MembershipBillingReferenceEntity.markPaid` | Reviewed | Entity owns the state change | Service guards repeat writes | HTTP and persisted timestamp |
| `MembershipEntity.isCancelled` | Reviewed | Entity owns the predicate | Payment outcome preserves the cancellation message | HTTP |
| `MembershipEntity.isSuspendedForNonPayment` | Reviewed | Entity owns the predicate | Part of reactivation eligibility | Policy and HTTP |
| `MembershipEntity.reactivateAfterPayment` | Reviewed | Entity owns the state change | Service saves inside the transaction | HTTP and persisted state |

## Searches before moving code

- Searched the Java module for collections of `MembershipBillingReferenceEntity` and uses of `findByMembershipId`. No existing collection type wraps the entities. The callback is the sole caller of this query and uses its result for first-match selection and the all-paid decision. The separate status query serves the overdue endpoint outside this exercise.
- Searched for `MembershipReactivationPolicy` and `reactivateAfterPayment`. Only the callback and its tests depend on this policy.
- Searched for UTC date conversion, `new PaymentReceivedResponse`, identifier normalization and entity-ID string conversion. The UTC date conversion in the overdue endpoint and ID formatting in other endpoints stay scoped to their callers. The callback has the sole response construction. The three callback identifiers share the same null-or-blank conversion.

## Passes and checks

- Java 21 baseline. `mvn -q -Dtest=PaymentReceivedControllerTest,MembershipReactivationPolicyTest test` passed 13 tests.
- Characterization on original production code. The same command passed 18 tests after adding HTTP cases for lookup order and fallback, the inclusive UTC end date, rollback on missing membership and assertions for the persisted payment timestamp.
- Pass 1. Extracted the transactional workflow, moved reactivation eligibility and collection queries, and adapted the policy tests to pass real invoice data, including an empty collection. The focused command passed 19 tests.
- Pass 2. Gave reactivation persistence and result creation named steps and made invoice fixtures deterministic. The focused command passed 19 tests.
- Final M/C/S/T review left production and tests unchanged. The focused command passed 19 tests and `mvn -q test` passed 44.

## Preserved constraints

- M7 exception. The service reads billing references after recording the invoice and loading the membership, including on paths where the membership cannot be reactivated. Moving the read into a later eligibility branch would skip existing I/O and its potential failures.
- Invoice ID and invoice reference take priority over the membership fallback. That fallback still takes the first repository result, with no repository order specified.
- The service uses the existing HTTP exception convention. The response mapper owns message selection and string formatting.
- Sequential repeat delivery preserves the persisted timestamp. A callback still uses its own effective timestamp for the response and for the eligibility check.
- Callback authentication remains an ownership decision. The H2-backed tests establish sequential behavior and transaction rollback.

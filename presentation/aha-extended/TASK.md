# Payment refactoring — common task for A, B and C

Refactor `MembershipController.paymentReceived()` and the payment logic it directly uses in `java/src/main/java/com/workshop/architecture/fitness/`. Improve readability, responsibility ownership and locality of future changes. Keep this a behavior-preserving refactoring; leave other endpoints and the Python application alone.

## Contract

- Keep `POST /api/memberships/payment-received`, request/response fields and existing error behavior.
- Record an invoice payment idempotently. A repeated callback must not produce a duplicate state change.
- Reactivate only a membership suspended for `NON_PAYMENT`, with all relevant billing references paid and payment date on/before the membership end date.
- Keep cancelled memberships terminal. Keep other suspension reasons and expired memberships unchanged.
- Preserve identifier lookup priority and fallback behavior. Missing identifiers return 400; an unknown invoice returns 404.
- Preserve UTC date conversion, timestamp behavior and the transactional write boundary.
- Use the existing meaning of relevant billing references and the existing empty-collection semantics. Do not invent authentication, a start-date restriction, or concurrent-delivery guarantees.

## Verification

Use Java 21 and Maven 3.9+ from `java/`:

```sh
mvn -q -Dtest=PaymentReceivedControllerTest,MembershipReactivationPolicyTest test
mvn -q test
```

Run the focused checks before changes and after each meaningful pass; run the full suite before completion. Add tests only for a real coverage gap. Keep existing HTTP assertions stable. Internal policy signatures/tests may change if the chosen design requires it; explain why without weakening behavior coverage.

## Evidence to return

Report problem, changes, remaining problem and lesson. Include changed files, command results, tests edited and why, unresolved decisions, and any failed attempts. Do not report a command as passing unless it ran. Do not inspect branches 05/06/07 or presenter comparison notes during the run. Do not commit, push, or create a PR unless the presenter asks.

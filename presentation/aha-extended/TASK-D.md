# Test stability — follow-up recording D

Start from branch 05's pinned application state. Move `RecordMembershipPayment` and `MembershipReactivationPolicy` into `com.workshop.architecture.fitness.payment.record`, and update the necessary production references. Keep the HTTP endpoint, payloads, lookup order, date rules, idempotency and public transaction boundary unchanged.

Use `non-brittle-tests` to choose test scope. Keep `PaymentReceivedControllerTest` and its assertions unchanged. Move/adjust policy tests only as required by package visibility; explain those edits rather than claiming every test is unchanged. Do not add interaction mocks or expose private methods solely for tests.

Run from `java/`, with Java 21 and Maven 3.9+:

```sh
mvn -q -Dtest=PaymentReceivedControllerTest,MembershipReactivationPolicyTest test
mvn -q test
```

Report before/after test results, test-source diff, changed production files, remaining coupling and the lesson. Do not inspect branch 06 or presenter comparison notes during the run. Do not commit or push unless asked. This follow-up has a different baseline and task; do not put its token count into the A/B/C comparison.

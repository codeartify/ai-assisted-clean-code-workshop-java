# Refactoring review

- Preserve the HTTP contract, invoice selection, payment idempotency and transaction boundary.
- Keep business decisions near their data; repositories and clocks stay in orchestration.
- Review composed methods, nesting, boolean parameters, duplicated branches and collection queries.
- Preserve the inclusive membership end-date comparison and UTC conversion.
- Review touched code only; avoid speculative interfaces and unrelated cleanup.
- Run the focused payment tests after each pass, then the full Java suite.
- Classify a failing test before changing it; never weaken coverage to accept a refactoring.
- Report remaining violations and trade-offs. This is a manual checklist, not a static-analysis gate.

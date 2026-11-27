# Presenter comparisons and learning sequence

Keep this file outside the agent worktree during recordings. The setup script does not copy it.

| Stage | Problem | Solution to try/show | Next problem | Lesson |
| --- | --- | --- | --- | --- |
| A | Payment controller mixes HTTP, persistence and workflow | Ask for a refactoring without extra skills | Did it move responsibility, or only shorten methods? | Review responsibility ownership, not only method length. Actual A result pending. |
| B | Design expectations are implicit | Add the full broad architecture and Clean Code workshop skills | General advice still needs concrete decisions about data ownership | Theory provides vocabulary; examples make expectations reviewable. Actual B result pending. |
| C | A use case may still calculate facts from other objects' data | Add refactoring passes, Software Design instructions and Prefer/Avoid examples | More types and changed internal APIs may make tests brittle | Evaluate the new abstractions against behavior and future change. Actual C result pending. |
| D | Internal package movement could cause unnecessary test repairs | Protect the HTTP contract with real integration coverage and focused policy tests | Passing tests still leave uncovered rules and infrastructure risks | Keep stable-contract assertions; distinguish necessary import/API changes from brittle assertions. Actual D result pending. |

## Existing reference designs — source evidence, not agent run results

- Start: `ai-day1-04-test-design` at `f63205276b6e2fb0cbbb9029610ed14e6d7f4c4c`. Policy tests and HTTP/database tests exist; controller still coordinates payment.
- Extracted use case: `ai-day1-05-safe-refactoring` at `2edf5d97f7e0cb8bd0ea6522046490fef99cb921`. Controller delegates to `RecordMembershipPayment`; transaction belongs to public `handle`.
- Feature grouping: `ai-day1-06-vsa-blast-radius` at `24681b8c9a329c2df25185745e1758b3f5ecf390`. Use case and policy move to `payment.record`. Shared DTOs, JPA entities and repositories remain; this is not full infrastructure isolation.
- `PaymentReceivedControllerTest.java` has identical Git blob SHA `1419328b97b99ac074fc4161123ff4b33f214e54` in 04, 05 and 06.
- Policy test source is identical in 04 and 05; 06 moves it and adjusts its package/imports.
- Source identity does not establish a passing test run. Execute the checks when recording.
- Proposed `BillingReferences.areAllPaid()` and `MembershipEntity.hasNotEndedOn(date)` are illustrative targets, not existing branch code. See the refactoring skill's fitness examples.

## Capture the comparison immediately after each video

1. Show the relevant diff and test output.
2. Point to one concrete improvement and one remaining issue.
3. State only the lesson the evidence supports.
4. Paste the evidence into a copy of `results/TEMPLATE.md` and update the corresponding slide notes.
5. Keep A/B/C on the same baseline and common task. D is a separate follow-up.

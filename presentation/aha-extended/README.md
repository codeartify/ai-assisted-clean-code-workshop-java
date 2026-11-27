# AHA Extended — Teaching AI Agents Software Design

Recording pack for Alina Liburkina and Oliver Zihler, 2 December 2026. Running example: **Fitness Management System**, Java 21 / Spring Boot / JPA.

## Where are the supplied materials?

- [Software Design instructions](../../.github/instructions/software-design.instructions.md): supplied text (4).
- [Custom refactoring skill](../../.agents/skills/refactoring/SKILL.md): supplied text (3).
- [Full Avoid/Prefer examples](../../.agents/skills/refactoring/references/examples.md): supplied text (2).

These are now also present in the normal instruction/skill folders on this
branch. `clean-code-refactoring` is the broad workshop reference;
`refactoring` is the separate custom workflow using the supplied examples.
The copies under `guidance/` are the templates used by `prepare_run.py`.
Use the prepared worktrees for recordings so A/B/C get only their selected guidance.

## Start here

Use this pack from branch `presentation/aha-extended-java`. Keep the pack checkout outside the agent workspace. Python 3 and Git prepare the worktrees; Java 21 and Maven 3.9+ run the application tests.

```sh
git fetch origin presentation/aha-extended-java:refs/remotes/origin/presentation/aha-extended-java
git switch presentation/aha-extended-java
python3 presentation/aha-extended/prepare_run.py A ../aha-run-a
python3 presentation/aha-extended/prepare_run.py B ../aha-run-b
python3 presentation/aha-extended/prepare_run.py C ../aha-run-c
python3 presentation/aha-extended/prepare_run.py D ../aha-run-d
```

Each command creates a new Git worktree at a pinned application commit, removes the baseline's auto-discovered skills in that new worktree, and copies only that run's guidance. It refuses existing destination paths and never resets an existing checkout. `AGENTS.md` remains in force; its existing workshop rule explicitly permits exercise-specific skill restrictions.

Open only the selected worktree in a fresh agent session. Paste `.recording/prompt.txt`. The same prompt text appears on the demo slides. If the agent cannot resolve `$skill-name`, tell it to read `.agents/skills/<skill-name>/SKILL.md` explicitly. Keep user-level/global guidance the same across A/B/C and record it; disable unrelated automatic skill use for the recording. This is a controlled demonstration, not a guarantee of complete context isolation or a statistical benchmark.

| Run / video | Baseline | Activated guidance | Prompt |
| --- | --- | --- | --- |
| A / V01 | 04 test-design | No additional skills | [A](prompts/A.txt) |
| B / V02 | 04 test-design | SK01 `modern-application-architecture`; SK02 `clean-code-smells-refactoring` | [B](prompts/B.txt) |
| C / V03 | 04 test-design | SK03 `refactoring`; IN01 `software-design.instructions.md`; SK04 `non-brittle-tests` | [C](prompts/C.txt) |
| D / V04 | 05 safe-refactoring | SK04 `non-brittle-tests` | [D](prompts/D.txt) |

A/B/C share [TASK.md](TASK.md) and the exact same application source. D uses [TASK-D.md](TASK-D.md), a different follow-up that tests stability during package movement. Do not compare D's cost with A/B/C.

## Record

1. Run baseline tests, then start the recording and paste the prompt.
2. Show the actual diff, focused/full test results and corrections.
3. After each video, compare one improvement and one remaining problem; use [COMPARISONS.md](COMPARISONS.md) as presenter preparation.
4. Save a result sheet from [results/TEMPLATE.md](results/TEMPLATE.md), the video link and a patch or commit SHA. Do not replace pending entries with assumed outcomes.
5. To repeat a run, prepare a fresh destination (for example `../aha-run-b-02`) and a fresh session. Existing recordings and worktrees remain untouched.

The setup creates local branches `recording/aha-<run>-<timestamp>` so you can commit a result when ready. It does not push them. Review before committing and keep setup/guidance changes separate from the production diff; `.recording/setup.json` records the application baseline and guidance; the command prints the setup commit for later `git diff <setup-commit>` comparisons.

See [PROVENANCE.md](PROVENANCE.md) for exact slide labels, file names and sources. Existing branch comparisons are reference designs, not results of the newly prepared prompts. The setup was exercised for all four runs; application-source identity and selected skill sets were checked. The existing-directory guard was also checked. Java tests were not run here because Maven was unavailable; Java tests and agent outcomes must be captured during rehearsal.

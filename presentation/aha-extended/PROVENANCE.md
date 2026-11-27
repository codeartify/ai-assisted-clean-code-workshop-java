# Guidance provenance

| Slide label | Exact name / file | Source and changes |
| --- | --- | --- |
| SK01 | `modern-application-architecture` | Copied unchanged from Codeartify devopsdays2026, commit `7cba9ea949cf837ae7131ef46c6d102010beb2ef`, `.agents/skills/modern-application-architecture/SKILL.md`. Full broad architecture reference; no Fitness adaptation. |
| SK02 | `clean-code-smells-refactoring` | Copied from the same commit; normalized frontmatter to the matching name `clean-code-smells-refactoring` (removed namespace/version metadata), `.agents/skills/clean-code-smells-refactoring/SKILL.md`. Full general workshop catalogue, not repository-specific guidance. |
| SK03 | `refactoring` | User-supplied refactoring workflow and Prefer/Avoid examples. Adapted unavailable helper-skill/gate references, test commands and naming convention for this Java workshop; added explicitly proposed Fitness examples. |
| IN01 | `software-design.instructions.md` | User-supplied Software Design rules. Updated skill/checklist paths and permitted feature-internal signature changes while preserving public contracts. |
| SK04 | `non-brittle-tests` | User-supplied behavior-focused testing skill, copied from the prepared source. |

Generic examples in SK01/SK02 and the full Prefer/Avoid catalogue retain their original vocabulary; the presentation's running example is Fitness Management System.

These are repository recording resources. They are not installed as personal ChatGPT skills. `prepare_run.py` activates only the selected guidance in each isolated worktree.


## Supplied-file mapping and active locations

| Supplied material | Normal repository location | Recording template |
| --- | --- | --- |
| Pasted text (2): full examples | [examples.md](../../.agents/skills/refactoring/references/examples.md) | [examples.md](guidance/skills/refactoring/references/examples.md) |
| Pasted text (3): refactoring workflow | [SKILL.md](../../.agents/skills/refactoring/SKILL.md) | [SKILL.md](guidance/skills/refactoring/SKILL.md) |
| Pasted text (4): Software Design | [instructions](../../.github/instructions/software-design.instructions.md) | [instructions](guidance/instructions/software-design.instructions.md) |

All three supplied files were compared with the preserved originals. The full
Avoid/Prefer examples retain the supplied content. The workflow and instruction
files retain the design rules with the workshop integration adaptations listed
above. The custom workflow also falls back to `AGENTS.md` and the current task
when used directly without a `.recording/` directory.

Keep normal-location copies and recording templates synchronized when editing
the custom guidance. `prepare_run.py` deliberately starts from the pinned
application baseline, not from every active skill on this presentation branch.

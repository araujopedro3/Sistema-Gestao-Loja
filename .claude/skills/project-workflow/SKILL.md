---
name: project-workflow
description: Orchestrates this repository's autonomous staged delivery, task tracking, safe agent delegation, acceptance checks, and user reporting. Use when planning work, choosing the next task, or completing a project phase.
---

# Project workflow

1. Read `CLAUDE.md`, `SPEC.md`, `docs/ROADMAP.md`, `docs/TASKS.md`, and `docs/STATUS.md`.
2. Select the highest-priority unblocked task. Split large work into reviewable slices.
3. Identify the applicable technical skill and read its `SKILL.md`.
4. Delegate isolated work to one specialist agent. Avoid parallel writes to the same files, schema, or contracts.
5. Define expected behavior and acceptance checks before implementation.
6. Implement real end-to-end behavior, not placeholder screens or empty classes.
7. Run targeted tests, then broader tests/builds as the module stabilizes.
8. Have the main agent review delegated output and resolve integration issues.
9. Update task status, project status, changelog, architecture/decision records as needed.
10. Move to the next unblocked task without waiting for user input unless approval is required by `CLAUDE.md`.
11. Report only verified progress and explicit blockers to the user.

---
name: automated-testing
description: Project-specific testing playbook for JUnit, Mockito, Spring integration tests, frontend tests, and Playwright end-to-end validation of store workflows. Use when creating tests or validating a release.
---

# Automated testing playbook

1. Derive test cases from `SPEC.md` acceptance criteria and user journeys.
2. Test business behavior, not private implementation details.
3. Cover normal, boundary, invalid, duplicate, and concurrent cases where relevant.
4. Backend: use JUnit and Mockito for isolated service rules; use Spring integration tests for persistence, transactions, and security.
5. Frontend: test forms, validation feedback, API errors, loading/empty states, and key navigation.
6. Use Playwright for end-to-end critical journeys when configured.
7. Prioritize sale, stock, fiado, partial receipt, cancellation, and dashboard consistency.
8. Use isolated test data and test databases; never run destructive tests against real data.
9. Run tests and builds after changes. Capture command and result accurately.
10. A skipped or unavailable test is not a passing test; record the limitation and risk.

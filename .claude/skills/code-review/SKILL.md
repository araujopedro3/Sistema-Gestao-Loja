---
name: code-review
description: Project-specific review checklist for correctness, security, maintainability, transaction integrity, financial accuracy, stock consistency, and scope compliance. Use before merging or declaring a module complete.
---

# Code review playbook

Review every change against:

## Scope and design
- Does it implement a requirement in `SPEC.md`?
- Is the modular-monolith structure preserved?
- Are responsibilities clear and duplication justified?

## Business and data integrity
- Are monetary calculations based on `BigDecimal` and database decimals?
- Are stock and financial operations transactional?
- Can concurrent requests create overselling or duplicate receipts?
- Are confirmed records preserved with traceable reversals?
- Are historical sale prices/costs immutable snapshots?

## Security
- Is authorization enforced on the backend?
- Are inputs validated and errors safe?
- Are secrets and personal data kept out of source/logs?
- Are dependencies and configuration reasonable?

## Frontend
- Are loading, empty, error, and success states present?
- Is the interface responsive and accessible?
- Is displayed data from real APIs rather than accidental fixtures?

## Evidence
- Were relevant tests and builds actually run?
- Are failures and limitations documented?
- Are README, changelog, task and status documents updated?

Return findings by severity. Do not approve a change with unresolved critical/high-severity correctness or security issues.

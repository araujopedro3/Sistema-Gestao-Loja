---
name: mysql-database
description: Project-specific MySQL 8 and Flyway playbook for schema design, JPA persistence, financial precision, stock consistency, indexes, constraints, and safe migrations. Use when designing or changing database structures.
---

# MySQL and persistence playbook

1. Read `SPEC.md`; inspect current entities and migrations before schema changes.
2. Use MySQL 8-compatible SQL and Flyway versioned migrations.
3. Use `DECIMAL(15,2)` for monetary columns; never use floating-point columns for money.
4. Define foreign keys, uniqueness, nullability, check constraints where supported, and indexes based on access patterns.
5. Model each sellable product variation with independent SKU and stock.
6. Preserve sale item price/cost snapshots and append-only financial history.
7. Protect stock updates from concurrent overselling with transactions plus row locking or atomic conditional updates.
8. Define deletion behavior explicitly; financial and confirmed operational history must not cascade-delete accidentally.
9. Never edit an already-applied migration in a shared/production environment; add a new migration.
10. Test migrations from an empty database and document upgrade/restore implications.
11. Never reset volumes, drop tables, or delete data without explicit approval.

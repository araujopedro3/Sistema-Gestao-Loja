---
name: spring-boot
description: Project-specific backend playbook for Java 21 and Spring Boot 3 REST APIs, service-layer business rules, validation, security, transactions, JPA, and Maven. Use when implementing or reviewing backend code.
---

# Spring Boot project playbook

1. Read `SPEC.md` and inspect existing backend conventions before coding.
2. Use Java 21 and the Spring Boot 3 version already selected unless a compatibility issue requires a documented change.
3. Keep controllers focused on HTTP mapping; put business rules in services/domain.
4. Use request/response DTOs; do not expose JPA entities directly.
5. Validate input with Bean Validation and enforce critical rules again in services.
6. Use `BigDecimal` for money. Never use `double` or `float` for financial values.
7. Use `@Transactional` around complete business operations, not isolated repository calls.
8. For sales, validate and reserve/deduct stock atomically; address concurrent updates using suitable locking or conditional updates.
9. Store unit price and unit cost snapshots in sale items.
10. Confirmed sales and financial events must be reversed with traceable compensating records, not silently deleted.
11. Use consistent exception mapping and avoid leaking stack traces or sensitive details to clients.
12. Add unit tests for service rules and integration tests for persistence/security boundaries.
13. Run Maven tests and package/build; report the exact commands and outcomes.

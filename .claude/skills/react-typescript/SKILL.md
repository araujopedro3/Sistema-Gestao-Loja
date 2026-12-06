---
name: react-typescript
description: Project-specific frontend playbook for React, TypeScript, Vite, Tailwind CSS, accessible responsive screens, API integration, and UI state. Use when implementing or reviewing frontend code.
---

# React and TypeScript project playbook

1. Read `SPEC.md` and inspect the existing frontend before coding.
2. Use strict TypeScript types for API requests/responses and domain values.
3. Keep API access in a service/client layer; do not scatter raw fetch calls across screens.
4. Never treat frontend validation as a security or business-rule boundary.
5. Implement loading, empty, success, validation, and failure states.
6. Use consistent formatting for currency, dates, quantities, and statuses.
7. Make tables usable on smaller screens and forms accessible by keyboard.
8. Avoid unnecessary state duplication; derive values where possible.
9. Do not use hardcoded fake business data in production screens. Clearly isolate any development fixtures.
10. Build reusable components only when they improve consistency or reduce meaningful duplication.
11. Add tests for critical interactions and Playwright journeys for primary flows when available.
12. Run type-check and production build; report actual results.

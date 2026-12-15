# Changelogs
2026-12-15 — original development baseline source and domain tests, upstream audit initiated; no versioned release or deployment.

2026-12-15 — CI remediation: initial run 49495727476 passed install, audit and domain tests, but TypeScript 7 rejected the CSS side-effect import (TS2882); build was skipped. Added the official Vite client ambient declarations so TypeScript can resolve CSS imports. Re-run typecheck and build in PR; rollback is a revert of this small change. Browser-runtime testing remains separate.

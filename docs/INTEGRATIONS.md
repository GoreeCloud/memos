# Integrations

Internal revision rev.2 · External edition unassigned · Last edited 2026-12-30T21:45:25+00:00

The [proposed Memos sync API](sync.openapi.json) has a [client tested in memory](SYNC.md#one-round-of-sync). It also runs against the [Codi core and SQLite](../service/README.md) through a test process. Identity, the network adapter and hosted storage are pending.

| Platform system | For Memos | Status |
| --- | --- | --- |
| GoreeCloud UI | Tokens and glyphs from release 1.3.0, pinned by hash. Memos adds its own colors and sixteen glyphs on the same grid | In use |
| GoreeCloud Identity | Sign-in for the future service | Applies later. No accounts exist |
| Open Sync | App settings between devices. The Memos service will sync the memos themselves | Applies later. No network code exists |
| GoreeCloud Mesh | Memos for assistants and other apps through API and MCP | Applies later |
| Wardveil | Security checks for the service and its releases | Applies later |
| GoreeShield | Consent and data controls for sharing, AI and sync | Applies later. Analytics are off by default and stay on the device, so nothing is shared |

| Other | Role | License |
| --- | --- | --- |
| React and React DOM 19.3.1 | Interface | MIT |
| Vite, TypeScript, Playwright, axe-core, fake-indexeddb | Building and testing. Not shipped | See each package |
| Google Keep files | One-way import from files on the device. No Google account or API | Not applicable |

GoreeCloud AI, Notify, Tasks, Work, Drive, Paperless and Notebook are planned connections. None exists. Nothing points to a GoreeCloud server by default.

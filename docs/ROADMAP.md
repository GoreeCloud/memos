# Roadmap

A stage ends when its gate passes, not on a date. Only stage 1 exists.

| Stage | Outcome | Status |
| --- | --- | --- |
| 1. Web board | A finished local app: capture, masonry, search, backup, import | Built, version 0.1.0, in development. Screens approved |
| 2. Ready for every day | Offline opening, links by name, find in a memo, label changes, open exports, setup, tips and optional analytics (done), Firefox and WebKit (done), measured speed and real devices | In progress |
| 3. Service and sync | Self-hosted service, GoreeCloud Identity sign-in, sync with visible conflicts, API | Planned |
| 4. Android | Native Kotlin and Compose app with one to five widgets and share sheet | Planned |
| 5. Richer memos | Attachments, reminders, nested checklists, arranging, more views | Planned |
| 6. Family | Shared spaces and locked memos | Planned |
| 7. More platforms | iPhone, Linux with Qt Quick, Windows, macOS, browser extension | Planned |
| 8. Suggestions, AI and automation | On-device suggestions, optional AI, webhooks, assistants through Mesh | Planned |

The service comes before Android because the self-hosted service and its web app are the first delivery priority of every GoreeCloud product.

**Gate for stage 3:** two devices edit without a connection, reconnect and lose nothing. A stranger cannot make an account, nobody can reach another person's memos, and a backup restores on an empty server.

**Before a Candidate:** the gates of stages 2 and 3, all six platform systems integrated or shown not to apply, and no known security problem left open without a reason. No waiting time applies.

**Before Stable:** the same evidence on the released build, a restore rehearsal, a security review, and the Codi requirement in [Architecture](../ARCHITECTURE.md) if Codi has reached Candidate by then.

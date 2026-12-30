# Roadmap

Internal revision rev.1 · External edition unassigned · Last edited 2026-12-30T21:45:25+00:00

A stage ends when its gate passes, not on a date. Stages 2 through 4 are in progress.

| Stage | Outcome | Status |
| --- | --- | --- |
| 1. Web board | A finished local app: capture, masonry, search, backup, import | Built, version 0.1.0, in development. Screens approved |
| 2. Ready for every day | Offline opening, links by name, find in a memo, label changes, open exports, setup, tips and optional analytics (done), Firefox and WebKit (done), measured speed and real devices | In progress |
| 3. Android | Native Kotlin and Compose app with one to five widgets and share sheet. It works on its own, before there is a server | In progress. The drawings are approved. Board, editor, storage, widgets, sharing, its own animations, setup and tips are built and tested on emulators. A signed version for a real phone follows |
| 4. Service and sync | Self-hosted service, GoreeCloud Identity sign-in, sync with visible conflicts, API | [Codi storage tests](../service/README.md) pass locally. No connected app or network service yet. |
| 5. Linux | Native app with Qt Quick | Planned |
| 6. Richer memos | Attachments, reminders, nested checklists, arranging, more views | Planned |
| 7. Family | Shared spaces and locked memos | Planned |
| 8. More platforms | iPhone, Windows, macOS, browser extension | Planned |
| 9. Suggestions, AI and automation | On-device suggestions, optional AI, webhooks, assistants through Mesh | Planned |

GoreeCloud products usually deliver the self-hosted service and its web app first. Memos departs from that, because the web app already exists, the Android app is the one its founder uses most, and it is useful without a server. Until sync exists, a backup file moves memos between devices.

**Gate for stage 3:** the app passes on a real phone, with TalkBack, without a connection, and after an update that keeps all memos. Sharing from another app works from a cold start.

**Gate for stage 4:** two devices edit without a connection, reconnect and lose nothing. A stranger cannot make an account, nobody can reach another person's memos, and a backup restores on an empty server.

**Before a Candidate:** the gates of stages 2 and 4, all six platform systems integrated or shown not to apply, and no known security problem left open without a reason. No waiting time applies.

**Before Stable:** the same evidence on the released build, a restore rehearsal, a security review, and the Codi requirement in [Architecture](../ARCHITECTURE.md) if Codi has reached Candidate by then.

# Official product capability inventory

Required scope (implementation status below): quick text/Markdown/rich text, checklists including nesting, multimedia and file attachments, reminders (scheduled/recurring/location), labels and nested labels, colors, collections, favorites, pinning, filters/saved search, private family collaboration, local/offline storage and queued sync, conflict recovery, revisions, trash and restoration, backup/restore, portable Markdown/JSON/HTML exports with attachments, native widgets/share sheets, shortcuts, templates, themes, gestures, API/CLI/MCP/webhooks.

## Signature capabilities
MemoCanvas: responsive variable-height masonry, collapsible pinned section, drag ordering, density, stable placement, interactive checklists, bulk actions, expansion and accessible reading order, list/timeline/calendar views.
InstantCapture: quick capture and autosave, native widgets, clipboard, voice and sketches.
MemoLinks: relationships/backlinks, documents/tasks/events.
MemoTimeline: version history and recovery.
MemoContinuity: durable local writes, visible offline sync, conflict recovery and verified backup.
Private Memos: protected notes, restricted previews, granular access and additional authentication.

## Advanced, intelligent and AI
Nested checklists, label merging, attachment versions, export previews, rules/smart collections, duplicate and type detection, stale-note rediscovery, related memo discovery, suggested reminders. Optional local-first AI: semantic retrieval, OCR, transcription, summarization, action extraction, automatic labels; essentials remain functional without AI.

## Status
Initial original code covers local text and simple checklist notes, title/body, labels, color, pin, archive, trash/restore, filter/search and JSON export. Domain tests are separate from browser-runtime verification; all other capabilities remain outstanding. No synchronization, encryption, accounts, sharing, AI, native apps, upstream import or release established.

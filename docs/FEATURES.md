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

## Local recovery development checkpoint

MemoTimeline and MemoContinuity local candidate: atomic note/history writes, schema v2 migration, revision restoration as a new write, current-note and history export, validation and add-only import. Twenty-two local tests passed, including simulated IndexedDB storage; browser-runtime, build and publication remain outstanding.

## MemoLinks development checkpoint

MemoLinks: reference another local memo from the editor, open a connections view, follow outgoing references and incoming backlinks, and discover unlinked active memos by shared labels. Missing or trashed targets are reported as unavailable; trashed memos are excluded from the connection index. This is a local development candidate, not multi-account or cross-product integration.

## Bulk organization development checkpoint

MemoCanvas advanced bulk actions: select individual visible memos or up to 200 visible memos; add/remove labels, change color, pin/unpin, archive, restore, or move to trash. No permanent deletion. No-op changes create no revision. Stale selection or invalid target aborts the whole batch. UI source exists; actual browser verification outstanding.

## InstantCapture development checkpoint

InstantCapture local candidate: save unfinished editor content without requiring a complete note; list and reopen up to 50 saved checkpoints; preserve exact base revision for edit checkpoints; open a conflicting edit as a new memo; clear editor only with confirmation; prevent switching to another memo while editor is occupied. Source includes keyboard save and in-flight form disabling. Automatic draft capture remains outstanding.

## Automatic draft preservation checkpoint

Automatic draft preservation updates one checkpoint per editor session; generation checks prevent stale or competing writes. The latest successful checkpoint remains available after saving or clearing the editor; manual checkpoints are separate. The 50-record cap applies to both types, with no automatic eviction. The interface shows pending, saved and failed states. Browser behavior and actual crash recovery remain outstanding.

## Draft-inclusive recovery checkpoint

MemoContinuity supports draft-inclusive recovery, including raw draft content, original memo revision, and automatic generation metadata. Import previews show note, revision and draft counts. Duplicate IDs or a combined checkpoint count above 50 reject the whole import. This supersedes earlier draft-exclusion statements.

## Import compatibility assessment checkpoint

Use Memos interoperability foundation: local compatibility assessment reports unsupported or review-required metadata without opening archives, converting notes or writing storage. Engine qualification and actual portable import remain outstanding.

## Selective recovery checkpoint

MemoContinuity supports selected-note recovery including all available revisions, plus separate saved-draft export. The existing selection limit is 200 notes and each file must fit the 32 MiB budget. The UI source exposes both exports; actual browser behavior remains unqualified.

## Automatic multipart recovery checkpoint

MemoContinuity automatic multipart backup partitions one stored snapshot into individually restorable parts, keeping complete memo histories together and including saved drafts. The interface presents numbered downloadable parts with counts and sizes; actual browser qualification is outstanding.

## Verified recovery-set checkpoint

MemoContinuity supports recovery-set manifests, checksum and completeness verification, and atomic restoration across all selected recovery parts. Existing individual part recovery is preserved. Browser interface source implemented; actual runtime and build qualification outstanding.

## Authenticated recovery encryption checkpoint

MemoContinuity encrypted recovery: opt-in encrypted single full recovery bundle, passphrase confirmation, authenticated decryption, validated preview and existing transactional add-only restore. Six new domain and simulated storage tests pass. Encrypted multipart sets, at-rest database encryption and actual-browser qualification remain outstanding.

## Encrypted multipart recovery checkpoint

MemoContinuity supports encrypted multipart recovery, encrypted manifests, exact content verification, cross-set substitution rejection and atomic restoration. Source-level interface offers passphrase confirmation, explicit file downloads and complete set restore. Browser-runtime and build qualification remain outstanding.

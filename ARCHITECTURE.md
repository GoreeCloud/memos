# Architecture
Original React/TypeScript web preview uses a typed domain and an IndexedDB adapter with per-record revision checks and transaction-completion acknowledgement. No backend calls. Plain text is rendered as text. User data remains in browser origin storage; encryption, secure sharing, sync, backups and recovery qualification are outstanding. Production design: first-party Go API with explicit ownership and authorization, adapters to independently maintainable imported engines, qualified local SQLite and server PostgreSQL/SQLite, isolated attachments, events and six MIPS adapters. External deployments configure their own infrastructure and fail closed. Masonry is discrete memo content on a continuous canvas, not a generic card dashboard. GC UI token and official icon adoption outstanding; preview styles not certified. See roadmap and security.

## Local recovery development checkpoint

Recovery reads memos and history in one read-only transaction. Restore validates both collections before an atomic add-only transaction; collisions abort the entire operation. The current record must match the highest available history revision. Earlier v1 migrations may contain only the current revision. Versioned recovery format supports 32 MiB, 50,000 notes and 100,000 revision records; attachment bytes are excluded.

## MemoLinks development checkpoint

MemoLinks derives a graph from current local memo bodies using stable memo IDs and explicit reference markers. The derived index is rebuilt on changes; no schema migration or separate persistent relationship store is required. Suggestions use exact shared labels, exclude already connected and trashed records, and are limited to five by default. Links travel with the existing JSON recovery format because they are part of memo content.

## Bulk organization development checkpoint

Bulk operations use immutable ID/revision selections and one IndexedDB transaction across memos and history. A batch is limited to 200 notes; all targets are checked against their current revisions. Changed notes receive one revision and unchanged notes retain their history. Filter changes and pinned-section collapse clear the interface selection.

## InstantCapture development checkpoint

IndexedDB schema v3 introduces a drafts store keyed by generated checkpoint ID. Explicit checkpoint writes are add-only and acknowledge transaction completion. Cap 50 checked inside a write transaction; no automatic eviction. Drafts preserve raw bounded editor content and optional original memo ID/revision. Restore checks the current target, and the existing memo revision check still applies at final save. A saved draft is not automatically removed upon memo save. Note/history export excludes drafts.

## Automatic draft preservation checkpoint

Automatic checkpoint metadata extends existing v3 draft records without a new schema version. Each editor session uses a fresh random ID and a serialized write queue. Transactional compare-and-set increments the generation and rejects missing expected records, collisions and target changes. A new record counts against the 50-record cap; an update does not. The interface debounces writes 700 ms and retains successfully committed checkpoints after reset.

## Draft-inclusive recovery checkpoint

Recovery format v2 reads memos, history and drafts in one read transaction and imports all three via one add-only write transaction. Legacy v1 remains readable. Draft metadata is validated before storage, and existing draft count is checked inside the transaction. The 32 MiB and 50-checkpoint limits remain. No database schema change is required.

## Qualification and benchmark checkpoint

Shared domain identity and UTC timestamp validators now control creation, revision, draft checkpoints, reference generation and recovery parsing. The core benchmark measures synthetic in-memory search and relationships; it does not measure disk, rendering, synchronization or actual browser crash behavior.

## Import compatibility assessment checkpoint

Import boundary: qualified archive decoding is separate from original GoreeCloud compatibility assessment, explicit field mapping, preview and future transactional persistence. The current assessment operates on typed synthetic metadata only. It cannot authorize imports; no account ownership or access is inherited from an archive.

## Issue remediation checkpoint

Explicit UI mutations share a synchronous in-flight guard. The runMutation helper returns distinct write-failure, committed/refresh-success and committed/refresh-failure outcomes. Failed memo refresh disables further changes until reload; committed draft list changes are reflected locally if refresh fails. Recovery previews are generation-checked.

## Storage and dependency qualification checkpoint

A blocked IndexedDB upgrade rejects the active request and aborts any later upgrade transaction from that rejected request. Connection cleanup is scoped to its own open attempt. A deliberate new open can migrate after the blocking connection closes. Simulated storage regression verifies schema v2 remains unchanged after rejection and an explicit retry succeeds.

## Concurrent storage and chronological ordering checkpoint

Draft deletion now compares the reviewed checkpoint snapshot with the current stored record inside the same transaction. Stale or missing records reject the operation. Memo updates capture their target ID, base revision and a structured clone of the patch before asynchronous storage access. Chronological comparison uses equivalent millisecond UTC values, with an equal-length fast path; memo rows and labels are memoized in the React source.

## Bounded recovery export checkpoint

Recovery export uses IndexedDB cursors within one readonly transaction spanning memos, history and drafts. A bounded writer accounts for exact UTF-8 JSON bytes including separators and framing, and enforces existing per-collection record limits before retaining further serialized records. It aborts the read transaction on overflow; completed v2 output is revalidated for cross-record consistency. The final serialized bundle and validation still require memory; this is not a fully streaming export.

## Selective recovery checkpoint

The shared bounded export transaction supports full, selected-note and draft-only scopes. Selected scopes copy and validate ID/revision selections, verify current records and use the history memo index to enumerate only the selected records. Every bundle is independently validated before return. Draft-only bundles retain original edit targets, even if the referenced memo is not included. No schema change; no atomic multi-file snapshot or restore.

## Automatic multipart recovery checkpoint

core/partition.ts combines complete memo/history groups with the bounded v2 writer. A single readonly IndexedDB transaction enumerates memos, their indexed revision histories and saved drafts, and compares visited history rows to the total history count to reject orphans. Output is returned only after all parts validate. Per-part 32 MiB, aggregate 128 MiB and 16-part limits bound serialized output, not peak heap. The interface prepares numbered files with a shared random batch filename identifier and explicit downloads; no persistent batch manifest or atomic multi-part restoration.

## Verified recovery-set checkpoint

core/recovery-set.ts generates and validates canonical part filenames, SHA-256 digests of UTF-8 JSON content, exact byte counts and record counts. Bounded verification rejects missing, extra or duplicate files and duplicate memo/draft identities before persistence. The storage layer reuses one strict three-store add-only transaction for ordinary and multipart restoration. Existing draft capacity is checked inside the transaction. The browser source provides manifest download and explicit multi-file restore confirmation. No schema migration or new package dependency. Hashes establish consistency with the supplied manifest, not cryptographic authenticity.

## Authenticated recovery encryption checkpoint

core/encrypted-recovery.ts wraps one validated recovery bundle in the binary GCMEMO01 envelope: 8-byte magic/version, 16-byte random salt, 12-byte random nonce and AES-256-GCM ciphertext with a 16-byte tag. Web Crypto PBKDF2-HMAC-SHA256 uses 600,000 iterations and a nonextractable derived key. The header is authenticated as additional data. The single-bundle 32 MiB plaintext limit is retained; binary framing adds 52 bytes. UI uses masked uncontrolled passphrase inputs cleared when read, confirmation for export, and the existing validated import preview. Strict UTF-8 decoding now also applies to ordinary JSON and multipart file ingestion. No new dependency or schema migration.

## Encrypted multipart recovery checkpoint

core/encrypted-set.ts reuses the version-1 AES-GCM/PBKDF2 envelope and the existing recovery-set validation. Distinct GCMSET01 manifest and GCMEMO01 part headers are authenticated; each file has fresh random salt and nonce and independent key derivation. The encrypted manifest binds plaintext part names, byte counts, record counts and SHA-256 hashes. All files are authenticated and the complete decrypted set verified before the shared strict add-only database transaction begins. Existing limits apply: 32 MiB plaintext per part, 128 MiB aggregate plaintext parts, 16 parts, 64 KiB plaintext manifest; each encrypted file adds 52 bytes. No database schema change or external dependency. This is bounded in-memory preparation and restoration, not a streaming format.

## Atomic capture commit checkpoint

Editor commits now use one strict readwrite transaction across memos, history and drafts. The editor snapshot and target revision are captured before asynchronous work. Explicit save pauses new autosave writes and waits for any in-flight session operation. Only the exact previously observed automatic checkpoint of that editor target is retired in the same commit; newer, missing or manual checkpoints are not deleted. A failed memo write leaves checkpoints and history unchanged.

## Recovery interface refactoring checkpoint

Recovery-specific state, file handling and operations are isolated in apps/web/recovery-panel.tsx (useRecovery, RecoverySetPanel and RecoveryPanel). App retains the shared operation lock, editor state and refresh callbacks. core/recovery-preview.ts derives validated preview counts from the exact recovery source. Single and multipart imports invalidate earlier pending previews; single restore distinguishes successful persistence from failure to refresh notes or drafts. App source now 141 physical lines; recovery module 166 physical lines. These counts include compact JSX and are not a complexity metric.

## Memo board modularity checkpoint

MemoCard presentation resides in apps/web/memo-card.tsx and receives typed application callbacks rather than directly owning persistence. core/board.ts centralizes pinned/regular grouping, visible selection, bounded toggling and revision-aware selection resolution. The App uses one memoized group calculation and a selected-ID set. Bulk mutations and selected exports both preflight exact visible revisions; storage independently checks revisions. History request generations prevent an earlier asynchronous response from replacing a later requested history view.

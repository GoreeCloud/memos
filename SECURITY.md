# Security
Development source only: synthetic notes, no network service or authentication. Browser IndexedDB is not encrypted application storage and browser deletion can erase data. No sensitive use until privacy, recovery and isolation acceptance. No production defaults, no third-party telemetry. React text rendering; no raw HTML. Validate input bounds and reject stale revisions. Future backend must authenticate every protected request, enforce resource-level authorization, scoped credentials, revocation, upload bounds, safe archive handling, no public exposure by default, secure standard protocols and tested recovery. Upstream security and dependency advisory screening, exact version build, and negative authorization tests remain outstanding. Report issues without secrets or personal note contents.

## Local recovery development checkpoint

The local recovery bundle is unencrypted and contains note content and available revision histories. Use synthetic data only until privacy and actual-browser qualification. Malformed records, inconsistent history, duplicate revisions and existing note IDs are rejected. Retention, secure deletion, quotas and actual crash recovery remain outstanding.

## MemoLinks development checkpoint

MemoLinks is local-only and renders reference targets as text in the original interface. Trashed memos are omitted from the connection graph and related suggestions. This is a visibility rule, not an authorization boundary. Cross-account sharing and MIPS controls remain unimplemented.

## Bulk organization development checkpoint

Bulk editing rejects missing or stale selected records and invalid state changes. Failed batches roll back both memo and history writes. Trashed records must be restored before editing; no permanent deletion operation is exposed. These local rules are not account-level authorization.

## InstantCapture development checkpoint

Drafts are unencrypted local browser data; use synthetic content only until privacy qualification. Explicit user-confirmed checkpoint removal is not secure erasure. Conflict handling cannot authorize access across accounts; browser quota, crash recovery, automatic save, retention and draft backup remain unqualified.

## Automatic draft preservation checkpoint

Automatic checkpoints are local unencrypted draft records, not an account-level authorization mechanism or a complete backup. No automatic eviction or silent recreation of removed established checkpoints. Pending edits may be lost before transaction completion; explicit checkpoint and final note save remain available. Browser persistence, crash recovery, quota and retention qualification are outstanding.

## Draft-inclusive recovery checkpoint

Recovery exports include committed unfinished drafts and remain unencrypted. Pending changes and attachments are not included. Invalid dates, malformed generation metadata, duplicate draft IDs and capacity violations reject import. Browser storage, secure deletion, encryption and crash qualification remain outstanding.

## Qualification and benchmark checkpoint

Reject inconsistent identifiers, calendar-invalid UTC timestamps and empty or oversized checklist item identifiers before new memo persistence. Local tests do not establish authorization or production release security. Existing malformed legacy data requires explicit review rather than silent rewriting.

## Import compatibility assessment checkpoint

Future archive adapter must not silently discard unsupported fields or resolve references against unrelated local records. Current metadata assessment blocks known incompatible fields; it is not an archive parser, security boundary or complete validation gate.

## Issue remediation checkpoint

Recovery rejects note records requiring silent title or label normalization. Explicit writes distinguish post-commit refresh failures and prevent duplicate operations while in flight; source-level UI changes are not browser-qualified. VPS upstream tests and go vet are not a complete security or advisory audit.

## Storage and dependency qualification checkpoint

Blocked storage upgrades cannot later perform a rejected migration; stale connection callbacks no longer clear a newer open attempt. Corrected Go candidate external-module OSV queries returned no known matching advisories on 2026-12-15. Full application security review and actual-browser testing remain incomplete.

## Candidate provenance verification checkpoint

Exact source and license/notice hash verification strengthens upstream provenance. It does not establish complete legal or security approval, artifact signing, actual integration, or browser runtime qualification. Prior access and publication restrictions preserved.

## Concurrent storage and chronological ordering checkpoint

Cross-tab draft deletion cannot silently remove a changed checkpoint. Snapshot equality is conservative and may reject reordered representations; reload and deliberate retry are appropriate. This is a local data-integrity control, not an account authorization boundary. Browser runtime and typecheck remain unqualified.

## Bounded recovery export checkpoint

Recovery export stops at the 32 MiB serialized byte budget or collection-count limit rather than first materializing all database rows. Oversized collections remain unchanged. Synthetic regression verifies a 170-note oversized export rejects and stored content/history survive. Browser heap, actual storage and large-collection backup usability remain unqualified; recovery remains unencrypted.

## Selective recovery checkpoint

Scoped exports reject stale or missing selected revisions and include no unselected memo content or saved drafts. References to excluded memos can remain in selected note text; draft-only exports retain original target IDs. Files are unencrypted. Separate bundles are independently consistent, not a synchronized or atomic multi-file backup.

## Automatic multipart recovery checkpoint

Multipart preparation rejects orphan history, invalid records and aggregate limit overflow rather than returning an incomplete set. All parts remain unencrypted and in memory until cleared or reloaded. Filename batch identifiers are organizational only, not authentication or proof of completeness. No atomic set import, signed manifest, browser heap measurement or crash recovery qualification.

## Verified recovery-set checkpoint

Unsigned recovery manifests detect accidental content corruption and incomplete or mixed file sets relative to the supplied manifest; they do not authenticate an author or resist replacement of both manifest and files. Recovery remains unencrypted. Current serialized limits are 32 MiB per part, 128 MiB total, 16 parts, and a 64 KiB manifest. Actual heap use, runtime compatibility, crash durability and authenticating/encrypting recovery sets remain outstanding.

## Authenticated recovery encryption checkpoint

Encrypted recovery uses AES-256-GCM, random 128-bit salts and 96-bit nonces, fixed version-1 PBKDF2-HMAC-SHA256 parameters (600,000 iterations), authenticated header and 128-bit tag. Refer to https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html and https://developer.mozilla.org/en-US/docs/Web/API/AesGcmParams for parameter guidance; this does not claim standards certification. Minimum 16 code-point passphrase and maximum 1024 UTF-8 bytes; strength depends on entropy. Explicit masked inputs are cleared when read, and temporary byte buffers are cleared where practicable, not guaranteed erased from JS memory. Plaintext exists during export, import preview and browser storage. No password escrow, filesystem encryption, encrypted multipart set, full independent cryptographic review, browser performance measurement or runtime qualification. Reject authentication failure before persistence. Existing JSON formats remain unencrypted.

## Encrypted multipart recovery checkpoint

Encrypted multipart files use separate random salts/nonces and authenticated format headers. The authenticated manifest binds exact plaintext parts; unrelated valid encrypted content is rejected when it differs from the declared hashes. All files must authenticate and the complete set validate before persistence. Passphrase possession establishes decryption capability, not author identity. Filenames and encrypted sizes remain visible; ordinary exports and browser storage remain plaintext. No guaranteed JS memory erasure, independent cryptographic assessment, peak-memory measurement or browser qualification. Multiple file derivations add processing cost; measure on supported platforms before release.

## Atomic capture commit checkpoint

Automatic checkpoint retirement is limited to an explicit editor commit with an exact observed checkpoint and matching target. This preserves concurrent or manually saved drafts. The behavior is verified in simulated storage, not actual browser crash or multi-tab runtime tests.

## Recovery interface refactoring checkpoint

Recovery file reads are guarded against active editor and conflicting operation states. Multipart restore invalidates earlier pending previews; canceled previews cannot be reintroduced by older asynchronous reads. Single restore refresh failure after commit is reported as such, and disables further mutation until reload. Source and pure preview tests are verified, not actual browser interaction.

## Memo board modularity checkpoint

Selection resolution rejects stale revisions, hidden targets and duplicate IDs before bulk mutation or selective export. Storage transaction checks remain authoritative. Memo-card mutation controls honor application readiness. No change to authorization or storage schema; source-level UI behavior has not been verified in a browser.

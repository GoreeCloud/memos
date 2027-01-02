# Memos sync storage

Internal revision rev.4 · External edition unassigned · Last edited 2027-01-02T03:01:51+00:00

The [Codi core](sync.codi) handles the three [draft protocol operations](../docs/SYNC.md#one-round-of-sync) in a transaction. The caller supplies the authenticated subject separately. The [test adapter](fixture.codi) accepts two synthetic names instead of authenticating anyone. It has no listener. Never expose it or give it real data.

## Local test

Run from this folder with Node 24, SQLite and [Codi 0.0.35](https://github.com/GoreeCloud/codi/tree/eb1b6fed647d3bf516e88cdc8a5241828b5206eb) on the path. On Linux choose a private temporary filesystem for test databases.

```sh
codi check fixture.codi
codi format --check sync.codi fixture.codi
mkdir -p ../node_modules/.cache
codi build fixture.codi -o ../node_modules/.cache/memos-fixture
TMPDIR=/dev/shm MEMOS_FIXTURE="$PWD/../node_modules/.cache/memos-fixture" node --test sync.test.ts
```

For the Kotlin integration check, rebuild the fixture above from this same revision. From the repository root, run `TMPDIR=/dev/shm gradle -p android :app:checkLocalSync` with the Android SDK and the project's Gradle version. It runs the debug unit tests and starts a synthetic collection in a new temporary directory. It checks two offline libraries, recovery after losing an acknowledgement, a new reader and conflicting words.

Each request starts a fresh process in a temporary test directory. A call receives its synthetic subject and route as arguments and its JSON body on standard input. A state read uses an empty object. The result is JSON or a numeric failure status. The test runner removes its temporary directory on completion.

GitHub runs the same checks on every pull request and on `main`, in the job `service`, with the Codi version named above. Change both places together.

## Data guarantees under test

- The database keys each item and each increasing position by owner. An accepted change gets the next position while the transaction holds the writer lock. A stale base receives a changed result. Malformed input rolls back the batch.
- Restore the test snapshot with all callers stopped and change its epoch before reconnecting. Every read and write checks the epoch inside the transaction. A deletion retains a marker and trail without text in the current row. Older copies may still contain text.
- Two devices can upload separate offline collections. Distinct identifiers remain distinct even for equal text. If one identifier has different words, the client retains a conflict copy. Reconnecting does not recreate accepted items.

## Limits

The fixture reads all of standard input before checking size. A future transport must bound input before allocation. The 900,000-byte limit of a record is counted in UTF-8, as the client counts it. Codi stores characters outside ASCII as escapes, so a stored record can take up to three times as much. Draft and label payloads currently have structural checks only. SQLite storage is unencrypted. These tests do not qualify physical erasure, production backup recovery, real authentication, HTTP, rate limiting, mobile migration or a hosted database. No service is deployed.

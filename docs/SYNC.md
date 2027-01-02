# The same memos on every device

Internal revision rev.5 · External edition unassigned · Last edited 2027-01-02T01:25:18+00:00

This is the agreement between a device and the Memos service. A person writes on any device, with or without a connection, and finds the same memos, labels and settings on all of them.

**State: the rules are written and tested, for the web app and for the Android app. A local storage core exists. No app is connected.** `core/merge.ts` and `core/sync.ts` hold the rules, and `Merge.kt` and `Sync.kt` are the same rules in the Android app. Nothing in them needs a network, a clock or a disk.

## What travels

| Key | Content |
| --- | --- |
| `memo:ID` | A memo without its revision, which counts on one device only |
| `clash:ID` | The version that lost its place when two devices changed the same words. `memo` names the memo, `words` holds the version |
| `draft:ID` | Something unfinished |
| `labels` | The colors of labels, one entry for each label |
| `settings` | Choices that are the same everywhere. Open Sync carries them separately |

Widgets and the number of columns stay on each device. Earlier versions of memos and the numbers of Analytics are not in this first agreement. They follow once the memos themselves work.

Every content has a **trail**: random names of the last changes that led to it, newest first, at most 24. A trail shows who knew what. It holds no time, no device and no person.

## Rules

1. **The copy on the device is complete.** Writing never waits for a connection.
2. **Every change names the version that it was based on,** as the number of that version on the server. The service accepts it only when that is still the newest one.
3. **The service gives every accepted change of a person the next number.** A device asks for everything after the last number that it saw, and sends its own changes after that, up to 200 in one list.
4. **When the server went on in the meantime,** the device combines both on its own and then sends the result. The service never reads or combines memos.
5. **Sending something twice has the effect of sending it once.** The trail tells a device that its change arrived although the answer got lost.
6. **Deleting for good leaves the key and the trail, without content.** So an old device cannot bring a memo back, and everybody can see which words were deleted.
7. **What cannot be read is neither shown nor sent back.** A newer app may know more than an older one.

## Combining

| Part | When both sides changed it |
| --- | --- |
| Text | Different lines are combined. New lines in the same place both stay. The same line is a clash |
| Checklist | Each item by itself: words, tick, place. The same item with different words is a clash |
| Labels | What was added is added, what was taken away goes |
| Color, pin | The server stays |
| Archive, trash | Who wrote in a memo keeps it where they wrote. Otherwise the board comes first |
| Title | The same title changed twice is a clash |
| Settings, label colors | Each entry by itself. The server stays when both changed the same one |

**A color that a device does not know** comes from a newer app. The device keeps it, shows the memo plain and sends the color back unchanged, until the person picks another one. A color is a lowercase name of up to 20 letters, digits and hyphens that begins with a letter, or `#` and six lowercase hexadecimal digits. Anything else is refused. New colors therefore need no change in the service and no update on every device at once.

**A clash is never decided by a clock.** The memo keeps the words of the server, and the other version is kept beside it as `clash:ID` on every device, until the person chooses one or keeps both.

**Deleted on one device and written in on another:** the words stay, as a memo of their own when the deletion arrived first. When only its color or its place changed, it stays deleted.

## After a restore

The service has an **epoch**, a random value that changes after every restore from a backup. A device that sees a new one reads everything again and offers everything it has. The trails show which side is newer. So the devices bring back what the backup did not have, and a deleted memo stays deleted.

A device that first sees a deletion keeps the key, position and trail without any memo text. It sends nothing on receipt. After a restore it reapplies the deletion only if the restored change is in that trail. An unfamiliar edit survives.

When both sides went on from a version that nobody has any more, different words are kept twice.

## What the service promises

- It knows the person from GoreeCloud Identity, in every call. A key means something only together with that person, so nobody can ask for, guess or block the key of somebody else.
- Numbers of one person have no gaps that fill up later: whoever saw 8 has everything up to 8.
- It limits size, count and rate, and says when to try again.
- It writes no content, title, label or key of a memo into its logs.

## One round of sync

The [draft OpenAPI contract](sync.openapi.json) describes three calls. The client in `core/sync-api.ts` takes an exchange function. Tests supply it in memory or through the [Codi fixture](../service/README.md). No app has network access through this code.

1. Read `GET /v1/sync/state`. Compare the epoch with the account’s saved epoch. A new epoch starts the read at zero.
2. Send `POST /v1/sync/read` with the epoch, cursor and page limit. Apply a complete, validated page in increasing order. If more rows remain, read again before writing.
3. Send `POST /v1/sync/write` with up to 200 changes. Each names its own base. The server must check the epoch and base at commit, serialize positions per person and return results in input order. A stale epoch rejects the request with 409. Read state again. A changed item requires another read. Pause on refusal and keep unsent work.

An accepted write updates that item’s base. Only reads advance the page cursor, so an intervening change to a different item cannot be skipped. A lost reply leaves the sent trail available for reconciliation. Preserve a deletion’s trail separately if the storage engine clears content. Never use an unconditional delete. Check the version even when deleting.

Use a separate store for each account. Keep settings with Open Sync. The adapter must bind each round to one authenticated session, cancel it on sign-out, pass its abort signal to the round and transport, and discard late replies. Enforce HTTPS, origin checks for browser writes and per-person authorization on every call. Reject ambiguous credentials. Do not log bodies, tokens or memo keys.

Bound decoded response bytes before parsing. Reject duplicate JSON fields. Limit requests to 1 MiB, responses to 4 MiB and each content record to 900,000 UTF-8 bytes. A page can end early to stay in bounds. On 429, wait for Retry-After. A record over the limit stays on the device and is reported as refused. The client sends everything else first, so one long memo never holds up the others. What still waits after that is what the person has to shorten. Store a page and its cursor atomically, and persist sent trails before transmission.

These are requirements for the service and storage adapters. Tests cover the protocol in memory. Live authentication, persistence, rate enforcement and recovery still need integration tests.

## How it is tested

`core/sync.test.ts` checks each rule. It also builds 3,000 small worlds by chance on every run: three devices write, tick, move, label and delete, the connection breaks before or after a request arrives, and in half of them the server comes back from old backups. In the end every device must show the same, nothing may wait, and every word that nobody deleted must still be somewhere. On December 27, 2026, 120,000 such worlds passed. Leaving out one of five central rules on purpose made the tests fail each time.

**Two apps, one set of rules.** `core/android-sync.test.ts` writes what the web app answers into `sync-examples.json`: single cases, and everything that happened to 26 devices in eight of these worlds and one special case. The Android app has to give the same answers in its own tests. After a change on purpose, the file is made again with `UPDATE_EXAMPLES=1`. On December 27, 2026, both also agreed on 60,000 single cases and 1,200 worlds that are too large to keep here.

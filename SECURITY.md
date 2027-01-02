# Security

Memos is development software. Report security problems to GoreeCloud Support, as described under [Report a problem](#report-a-problem). Other problems can go into a GitHub issue, without private memo text.

## Protections in place

- **No way out for memo text.** The built page carries a content policy that allows only its own files and blocks every connection. The development server is exempt, because it needs one.
- **The offline copy is checked.** Every file must match the hash from the build before it is kept, and the copy can hold nothing but the app's own files. The service worker sees no memo. It runs outside the page policy, so it is kept short, makes requests only for those files, and is covered by tests.
- **A photo stays on the device.** Its words are read by an engine in the browser or on the phone. It gets gray dots, not the file, and the photo is not kept. In the web app it runs in a worker, which the page policy does not cover. Before the first photo arrives, the worker therefore loses every way to the network and to what the browser keeps, and a test checks that. On Android, it runs in the system's browser part, where a policy of its own and the missing internet permission block every connection.
- **Text cannot become code.** Memo text is never inserted as HTML. Only `http`, `https`, `mailto` and `tel` links without embedded credentials are clickable, and they open without a referrer.
- **Changes cannot silently overwrite each other.** Every write checks the revision it was based on and saves the memo with its history in one transaction.
- **Imports and restores are checked first.** Files are limited in size, read as strict UTF-8 and validated in full. A restore only adds memos and undoes itself if anything fails.
- **Encrypted backups** use the browser's Web Crypto: AES-256-GCM, with a key from PBKDF2-HMAC-SHA-256 at 600,000 rounds, and a new salt and nonce for each file. A wrong passphrase or a changed file is rejected before anything is saved.
- **Deleting for good** works only from the trash, asks first and removes all history of those memos.

## Limits

- Memos and drafts in the browser are not encrypted. Anyone who can use that browser profile can read them, and so can some browser extensions.
- Readable backups are plain text. A lost passphrase cannot be recovered.
- Clearing browser data deletes everything. The browser may also clear it when space is short, unless it agrees to protect it.
- Deleting a memo does not erase it from backups, and the browser decides when the disk space is overwritten.
- The browser limits what a page can remove from memory, so passphrases and text may stay there for a while.
- The backup encryption has not been reviewed independently.
- The content policy is set in the page. A host should also send it as a header, with `frame-ancestors 'none'`, which a page cannot set for itself. `reader/reader.js` needs its own: `default-src 'none'; script-src 'self' 'wasm-unsafe-eval'; connect-src 'self'`.
- The engine that reads photos was written by others and has not been reviewed here. [IMPORTS](IMPORTS.md) says what it is and how it is kept apart.

## Later

A future server must check every request, separate each person's data, limit uploads, support sign-out everywhere, and never be public by default. None of that exists yet.

## Report a problem

Security problems in Memos go to **GoreeCloud Support**, like those of every GoreeCloud product. Please don't open a public issue.

1. Open the [private form](https://github.com/GoreeCloud/support/security/advisories/new). Only GoreeCloud can read what you write there. You need a GitHub account.
2. Write "Memos", and the version or the commit.
3. Say what happens and how to make it happen again. Leave out passwords, keys and personal data, yours and those of other people.

Support has no server of its own yet. Until it has, this form on GitHub takes its place.

# Import evaluation
Use Memos https://github.com/usememos/memos, tag 26.11.3, commit 09a874553a767d0b627c430b896809cf4cf8c3e6. MIT copyright (c) 2025 Memos; source checkout and LICENSE examined. Candidate boundaries: store/migrations, markdown, core/memoexport. Export module has bounded ZIP parsing, path validation, SHA-256 verification and upstream tests; dependency closure includes internal/identifier and github.com/pkg/errors; full audit pending. Store also imports profile, storage and cache, requiring further review. Exclude web, upstream identity/AI provider setup, demo data, branding and unrelated services unless dependency evidence warrants retention. Upstream Go requirement 1.27.4; local available launcher failed permission checks, so no upstream execution or test evidence. Do not import until exact dependency, licensing, security and build qualification. Preserve notices, tests, recovery controls. NotallyX GPL source excluded; proprietary Google Keep/Pinterest sources/assets excluded. No imported code in this revision.

Dependency lock: 69 transitive entries, registry metadata declares MIT, Apache-2.0, MPL-2.0, ISC and BSD-3-Clause. MPL-covered tooling retains file-level obligations if distributed; no dependency artifacts are included in this repository. Full dependency license verification and notice packaging are required before distribution. npm lockfile audit returned zero reported vulnerabilities; this is a limited advisory check, not a full security assessment. Initial whitespace check detected extra EOF newlines; normalized text files and rechecked.

## Local recovery development checkpoint

The export engine remains unadmitted. Stable 26.11.3 pin remains unchanged. Post-stable #6721 affects validation and the server export adapter/specification/tests; #6740 affects filename handling and its regression test. Neither change is incorporated. Local JSON recovery code is first-party; fake-indexeddb 6.2.9 is an Apache-2.0 test-only dependency based on registry metadata.

## Qualification and benchmark checkpoint

Pinned stable archive candidate inventory confirmed at 09a874553a767d0b627c430b896809cf4cf8c3e6: core/memoexport source, regression tests and two ZIP fixtures; internal/identifier source and tests; two JSON schemas and export-format specification. Direct external Go imports are github.com/pkg/errors v0.9.1 and test dependency github.com/stretchr/testify v1.12.1; transitive dependencies and advisory/license review remain incomplete. The upstream MIT notice is Copyright (c) 2025 Memos. No source is admitted; Go 1.27.4 qualification and post-stable patch verification remain gated.

## Import compatibility assessment checkpoint

Stable archive 1.0 schema and import semantics reviewed. First-party core/interop.ts assesses metadata supplied by a future qualified adapter; it neither reads archives nor persists records. Existing identity collisions, unsupported visibility/state, attachments, Spaces, comments, location and unresolved relationships are blocking findings. Creator and original creation time require provenance mapping; tags, reactions and supported relationships require review. Exact tag license metadata: pkg/errors v0.9.1 BSD-2-Clause; testify v1.12.1 MIT; declared test dependency objx v0.5.3 MIT with no further declared dependencies; go.yaml.in/yaml/v3 v3.0.5 license classification NOASSERTION requires manual text review. These are candidate dependency declarations, not a resolved or security-qualified module graph. Preserve all required notices. No upstream source admitted.

## Issue remediation checkpoint

Qualification update: exact YAML v3.0.5 LICENSE states MIT for libyaml-derived files and Apache License 2.0 for other covered files; preserve both notices and verify redistribution obligations. Existing authorized VPS Go 1.27.5 successfully ran retained tests, module verification and go vet for the minimal archive candidate at stable 09a874553a767d0b627c430b896809cf4cf8c3e6 and corrected candidate 4f2cf482e073c5638489f3108b69173e574464e7. Scope includes core/memoexport, internal/identifier, fixtures, schemas, format documentation and license. Resolved external module graph: pkg/errors v0.9.1, testify v1.12.1, objx v0.5.3, go.yaml.in/yaml/v3 v3.0.5. Manifest SHA256 bde605bf4528306582bd32e18dd9110e7855441a4cd62bb2626c7ce03d08c63c; checksum file SHA256 615f325427c2cc9d4375841bdb46abeeba37e7ec7933761c4cee3e4fecde253b. Recommend corrected candidate after full security and rights review; no source imported or published. govulncheck unavailable in checked PATH; advisory qualification outstanding.

## Storage and dependency qualification checkpoint

Corrected candidate 4f2cf482e073c5638489f3108b69173e574464e7: resolved runtime package graph uses pkg/errors v0.9.1 as the only external module; test package graph includes testify v1.12.1 and go.yaml.in/yaml/v3 v3.0.5, with objx v0.5.3 in the module graph but not the observed package graph. OSV exact-version querybatch on 2026-12-15 returned no advisory matches and no pagination for all four external modules. Go 1.27.5 is the official December 8 security-fix release. Retained test coverage: memoexport 75.9%, identifier 100%. Local module license inventory found pkg/errors and testify LICENSE files; objx source cache absent, so full notice inventory is not established. These findings do not substitute for full reachable-code, standard-library, upstream application or redistribution qualification. No source admission.

## Candidate provenance verification checkpoint

Candidate provenance: corrected revision 4f2cf482e073c5638489f3108b69173e574464e7, stable baseline 09a874553a767d0b627c430b896809cf4cf8c3e6. Isolated VPS candidate verified byte-for-byte against Git for 18 upstream files, including MIT license, source, retained tests, fixtures and schemas/specification. Candidate go.mod/go.sum add two files. All four external modules present in Go cache; objx v0.5.3 retrieved through normal Go module workflow and matched upstream go.sum. Five module license/NOTICE files copied and byte-verified in isolated qualification workspace. YAML NOTICE retained. Qualification manifest SHA256 0fb78bea3e50855d625e96739c95d15e5213a9e5c257e6810384a0564845bed9 covers all 20 source/build inputs and five notice files. go mod verify, retained tests and go vet passed again. The manifest and notices are staging evidence, not a published or signed distribution. Full redistribution and integration admission remain outstanding; no source added to the owning repository.

## December 25, 2026 update

The Use Memos export engine will not be imported, because the service will be written in Codi. The review above is kept as a description of the format, which Memos will read with its own code.

No upstream code has been imported. This version adds GoreeCloud UI 1.3.0 (MIT, first-party), pinned by hash from its release, and three test tools that are not shipped: playwright-core (Apache-2.0), axe-core (MPL-2.0) and fake-indexeddb (Apache-2.0). `npm audit` reported no known vulnerabilities on this date. Notices for React and GoreeCloud UI still have to be packaged before anything is distributed.

## January 2, 2027, text from a photo

The web app and the Android app read the words in a photo on the device, with one shared engine in `public/reader/`. Nothing in it was changed.

| What | Version | License | SHA-256 |
| --- | --- | --- | --- |
| `engine.js`, `tesseract-core-simd-lstm.js` of the npm package [tesseract.js-core](https://github.com/naptha/tesseract.js-core) | 6.1.2 | Apache-2.0 | `be3504705d7111d1d1f3f7f9dff326c26d334031ede36e31c4d3cf883027e982` |
| `engine.wasm`, from the same package | 6.1.2 | Apache-2.0, with the libraries in `NOTICE` | `187d76742dfc0d8929f0b49a619f145bb6370730776c7bd0d3e20c6b2098808d` |
| `eng.traineddata`, English, from [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) | 4.1.0 | Apache-2.0 | `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2` |

- **Why it is needed.** The founder asked for the text of a photo in a memo. Recognizing print needs a trained model. The ways that Android and some browsers bring along are closed, missing on many devices, or send the photo away.
- **Can it be smaller?** This is the smallest build that fits: one of several in the package, without the older method, and the small model instead of the accurate one (4 MB instead of 15 MB). The larger project around it, tesseract.js, is not used. A build without the picture formats would be smaller still and is a later step.
- **Can we build it ourselves?** The part around it is ours: `reader.js` evens out shadows, turns the page, joins prices with their line and keeps the lines. The recognizing itself is years of work, so not now.
- **What was checked.** The two engine files were compared with the package on npm, and the model with the tagged file on GitHub. The engine contains older copies of libraries for picture files. Memos never gives it a picture file, only gray dots that the browser or Android has drawn. In the web app it runs without any way to the network or to stored memos. `core/photo-text.test.ts` refuses a file with another hash.
- **Not checked.** The source of the engine was not reviewed or built here.

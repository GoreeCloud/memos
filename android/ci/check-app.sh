#!/usr/bin/env bash
# Checks the finished app, not only its source.
set -euo pipefail
apk="${1:?path of the app}"
aapt="$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -type f -name aapt | sort -V | tail -n 1)"
info="$("$aapt" dump badging "$apk")"
grep -q "^package: name='com.goreecloud.memos'" <<<"$info"
labels="$(grep -E "^application-label" <<<"$info")"
if grep -v "'Memos'$" <<<"$labels"; then echo "The name under the icon has to be Memos." >&2; exit 1; fi
# Libraries add one permission that only the app itself can hold. It gives access to nothing.
asked="$("$aapt" dump permissions "$apk" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" | grep -v '^com\.goreecloud\.memos\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION$' || true)"
if [ -n "$asked" ]; then echo "Memos asks for a permission: $asked" >&2; exit 1; fi
echo "Memos, no permissions"

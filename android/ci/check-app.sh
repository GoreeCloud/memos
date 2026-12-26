#!/usr/bin/env bash
# Checks the finished app, not only its source.
set -euo pipefail
apk="${1:?path of the app}"
kind="${2:-debug}"
aapt="$(find "$ANDROID_HOME/build-tools" -maxdepth 2 -type f -name aapt | sort -V | tail -n 1)"
info="$("$aapt" dump badging "$apk")"
grep -q "^package: name='com.goreecloud.memos'" <<<"$info"
labels="$(grep -E "^application-label" <<<"$info")"
if grep -v "'Memos'$" <<<"$labels"; then echo "The name under the icon has to be Memos." >&2; exit 1; fi
# Libraries add one permission that only the app itself can hold. It gives access to nothing.
asked="$("$aapt" dump permissions "$apk" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" | grep -v '^com\.goreecloud\.memos\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION$' || true)"
if [ -n "$asked" ]; then echo "Memos asks for a permission: $asked" >&2; exit 1; fi
# What goes on a real phone cannot be opened by a debugger and says which source it was made from.
if [ "$kind" = release ]; then
  if grep -q "^application-debuggable" <<<"$info"; then echo "A release must not be open to a debugger." >&2; exit 1; fi
  if "$aapt" dump xmltree "$apk" AndroidManifest.xml | grep -E "android:(testOnly|allowBackup)\(.*0xffffffff"; then echo "A release is not for tests only, and Android does not copy its memos to a cloud." >&2; exit 1; fi
  source="$("$aapt" dump --include-meta-data badging "$apk" | sed -n "s/^meta-data: name='com.goreecloud.memos.SOURCE' value='commit \([0-9a-f]*\)'.*/\1/p")"
  [ "$source" = "$(git -C "$(dirname "$0")" rev-parse HEAD)" ] || { echo "The app was not made from this source." >&2; exit 1; }
fi
echo "Memos, no permissions, $kind"

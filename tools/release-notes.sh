#!/usr/bin/env bash
# Prints the bullets that CHANGELOG.md gained since the last release on main. Needs the full git history with tags.
# shortcut: a reworded old bullet counts as new; fix old wording only if that is fine to show again
set -euo pipefail
cd "$(dirname "$0")/.."

last=$(git describe --tags --abbrev=0 --match 'v[0-9]*')
# Releases up to 2.2.79 had no changelog; what they brought is under their own headings.
old=$(git show "$last:CHANGELOG.md" 2>/dev/null || sed -n '/^## 2\.2\.79$/,$p' CHANGELOG.md)
new=$(grep '^- ' CHANGELOG.md | grep -vxF -f <(grep '^- ' <<<"$old") || true)

echo "## What's new"
echo
echo "${new:-Small fixes and improvements.}"

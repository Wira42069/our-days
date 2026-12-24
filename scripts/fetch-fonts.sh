#!/usr/bin/env bash
# Fetches the two open-licensed (OFL) fonts at a pinned revision of google/fonts.
set -euo pipefail
base="https://raw.githubusercontent.com/google/fonts/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl"
dir="$(dirname "$0")/../app/src/main/res/font"
mkdir -p "$dir"
[ -s "$dir/caprasimo.ttf" ] && [ -s "$dir/reenie_beanie.ttf" ] && exit 0
curl -fsSL --retry 6 --retry-all-errors "$base/caprasimo/Caprasimo-Regular.ttf" -o "$dir/caprasimo.ttf"
curl -fsSL --retry 6 --retry-all-errors "$base/reeniebeanie/ReenieBeanie.ttf" -o "$dir/reenie_beanie.ttf"

#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
file='DailyFreeVPN-Universal.apk'
expected='016b91c383b54ddd1b6bb8d745d73f0c13c1ac4d25a58ecc0a040f4057a36163'
checksum(){
  if command -v shasum >/dev/null;then shasum -a 256 "$1" |cut -d ' ' -f1
  else sha256sum "$1" |cut -d ' ' -f1;fi
}
if [[ ! -e "$file" ]];then
  temp=$(mktemp -d .bundle.XXXXXXXX)
  trap 'if [[ -f "$temp/app" ]];then unlink "$temp/app";fi; rmdir "$temp"' EXIT
  cat "Parts/$file".00{1..7} > "$temp/app"
  [[ "$(checksum "$temp/app")" == "$expected" ]] || { echo "Invalid or incomplete download.";exit 1; }
  ln "$temp/app" "$file"
fi
[[ "$(checksum "$file")" == "$expected" ]] || { echo "Different file already exists. Kept it unchanged.";exit 1; }
echo "Verified original Android package $file"

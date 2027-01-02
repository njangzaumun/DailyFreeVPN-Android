#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
file='DailyFreeVPN-Universal.apk'
expected='8a649d98d482c713673400800eb9064357894391e2312dc4272198d09e708d5f'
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

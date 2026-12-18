#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${PREFIX:?Run in Termux}"
here=$(cd -- "$(dirname -- "$0")" && pwd)
app="$HOME/.local/share/gpt-moto"
bin="$PREFIX/bin/gpt-moto"
if [ -e "$app" ] || [ -e "$bin" ] || [ -L "$app" ] || [ -L "$bin" ]; then
  echo 'Existing gpt-moto installation found. No overwrite was performed.' >&2
  exit 1
fi
command -v python >/dev/null
mkdir -p "$app"
cp "$here/termux/moto.py" "$here/termux/device_base.py" "$here/termux/model_chat.py" "$app/"
python -m compileall -q "$app"
temp=$(mktemp "$PREFIX/bin/.gpt-moto.XXXXXX")
trap 'rm -f "$temp"' EXIT
printf '#!%s\nexec "%s" -Es "$HOME/.local/share/gpt-moto/moto.py" "$@"\n' "$(command -v bash)" "$(command -v python)" > "$temp"
chmod 700 "$temp"
ln "$temp" "$bin"
echo "Installed gpt-moto; existing gpt unchanged."

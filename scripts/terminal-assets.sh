#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .build/web .build/assets/terminal
if ! cmp -s web/package-lock.json .build/web/installed.lock || [[ ! -s .build/web/node_modules/@xterm/xterm/lib/xterm.js ]]; then
  cp web/package*.json .build/web/
  npm ci --prefix .build/web --ignore-scripts --no-audit --no-fund
  cp web/package-lock.json .build/web/installed.lock
fi
cp app/src/main/assets/terminal/* .build/assets/terminal/
modules=.build/web/node_modules/@xterm
cp "$modules/xterm/lib/xterm.js" "$modules/xterm/css/xterm.css" "$modules/addon-fit/lib/addon-fit.js" .build/assets/terminal/
for name in xterm addon-fit; do cp "$modules/$name/LICENSE" ".build/assets/terminal/$name-LICENSE.txt"; done

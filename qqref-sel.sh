#!/bin/bash
# Read highlighted selection or clipboard text
TEXT=$(xclip -o -selection primary 2>/dev/null || xclip -o -selection clipboard 2>/dev/null || wl-paste 2>/dev/null)

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if [ -n "$TEXT" ]; then
    python3 "$HERE/qqref.py" "$TEXT"
else
    python3 "$HERE/qqref.py"
fi

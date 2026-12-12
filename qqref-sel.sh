#!/bin/bash
# Read file argument, direct text argument, or highlighted selection/clipboard
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INPUT="$1"

if [ -n "$INPUT" ]; then
    if [ -f "$INPUT" ]; then
        TEXT=$(cat "$INPUT" 2>/dev/null)
    else
        TEXT="$INPUT"
    fi
else
    TEXT=$(xclip -o -selection primary 2>/dev/null || xclip -o -selection clipboard 2>/dev/null || wl-paste 2>/dev/null)
fi

if [ -n "$TEXT" ]; then
    python3 "$HERE/qqref.py" "$TEXT"
else
    python3 "$HERE/qqref.py"
fi

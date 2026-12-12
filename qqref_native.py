#!/usr/bin/env python3
"""Chrome Native Messaging host for QQRef."""
import json
import os
import struct
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def read_message():
    raw_length = sys.stdin.buffer.read(4)
    if not raw_length or len(raw_length) < 4:
        return None
    length = struct.unpack('@I', raw_length)[0]
    message = sys.stdin.buffer.read(length).decode('utf-8')
    return json.loads(message)


def main():
    msg = read_message()
    if msg and "query" in msg:
        query = msg["query"]
        subprocess.Popen([sys.executable, os.path.join(HERE, "qqref.py"), query])


if __name__ == "__main__":
    main()

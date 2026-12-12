#!/usr/bin/env python3
"""Selection listener for QQRef: shows a floating popup next to mouse cursor when text like 2:255 is selected."""
import os
import re
import subprocess
import sys

from PyQt6.QtCore import QPoint, Qt, QTimer
from PyQt6.QtGui import QCursor
from PyQt6.QtWidgets import QApplication, QPushButton

HERE = os.path.dirname(os.path.abspath(__file__))
REF_PATTERN = re.compile(
    r'(?i)\b([a-zA-Z\'\-\s]{2,30}|\d{1,3})\s*[:/]\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,3}))?\b'
)


def get_selection():
    try:
        p = subprocess.run(["xclip", "-o", "-selection", "primary"], capture_output=True, text=True, timeout=0.5)
        return p.stdout.strip()
    except Exception:
        return ""


class PopButton(QPushButton):
    def __init__(self):
        super().__init__("📖 QQRef")
        self.setWindowFlags(
            Qt.WindowType.ToolTip | Qt.WindowType.FramelessWindowHint | Qt.WindowType.WindowStaysOnTopHint
        )
        self.setStyleSheet("""
            QPushButton {
                background-color: #2e7d32;
                color: white;
                font-weight: bold;
                font-size: 13px;
                padding: 6px 12px;
                border-radius: 12px;
                border: 1px solid #1b5e20;
            }
            QPushButton:hover {
                background-color: #388e3c;
            }
        """)
        self.last_text = ""
        self.clicked.connect(self.on_click)

        self.timer = QTimer(self)
        self.timer.setInterval(500)
        self.timer.timeout.connect(self.check_selection)
        self.timer.start()

    def check_selection(self):
        text = get_selection()
        if text and text != self.last_text and len(text) < 60:
            m = REF_PATTERN.search(text)
            if m:
                self.last_text = text
                pos = QCursor.pos() + QPoint(15, 15)
                self.move(pos)
                self.setText(f"📖 QQRef ({m.group(0)})")
                self.show()
                return
        if not text or len(text) >= 60:
            self.last_text = ""
            self.hide()

    def on_click(self):
        text = self.last_text
        self.hide()
        subprocess.Popen([sys.executable, os.path.join(HERE, "qqref.py"), text])


def main():
    app = QApplication(sys.argv)
    pop = PopButton()
    sys.exit(app.exec())


if __name__ == "__main__":
    main()

import csv
import re
from pathlib import Path

# Matches page markers such as "--- Page 1 ---" (also handles optional "" prefix)
PAGE_PATTERN = re.compile(
    r"^(?:\\s*)?---\s*Page\s+(\d+)\s*---\s*$",
    re.IGNORECASE,
)

# Matches a line starting with Arabic characters (including harakat/diacritics),
# followed by whitespace, "(meaning)", and a trailing colon ":"
HEADWORD_PATTERN = re.compile(
    r"^([\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF]"
    r"+(?:\s+[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF]+)*)"
    r"\s+\(([^()]+)\)\s*:\s*$"
)


def extract_toc_entries(text: str, current_page: str = "") -> tuple[list[dict[str, str]], str]:
    entries: list[dict[str, str]] = []

    for raw_line in text.splitlines():
        line = raw_line.strip()
        if not line:
            continue

        page_match = PAGE_PATTERN.match(line)
        if page_match:
            current_page = page_match.group(1)
            continue

        hw_match = HEADWORD_PATTERN.match(line)
        if hw_match:
            arabic = hw_match.group(1).strip()
            meaning = hw_match.group(2).strip()
            entries.append({
                "headword": arabic,
                "meaning": meaning,
                "page": current_page,
            })

    return entries, current_page


def build_toc_csv(input_paths: list[Path], output_csv: Path) -> None:
    all_entries: list[dict[str, str]] = []
    current_page = ""

    for path in sorted(input_paths):
        content = path.read_text(encoding="utf-8")
        entries, current_page = extract_toc_entries(content, current_page)
        all_entries.extend(entries)

    with output_csv.open("w", newline="", encoding="utf-8-sig") as f:
        writer = csv.DictWriter(f, fieldnames=["headword", "meaning", "page"])
        writer.writeheader()
        writer.writerows(all_entries)


if __name__ == "__main__":
    # Option 1: Point to a folder of fragment files (e.g., fragments/*.txt)
    # Option 2: Pass specific file paths directly
    input_dir = Path("./")
    files = sorted(input_dir.glob("*.txt")) if input_dir.is_dir() else [Path("KamusAlQuran.txt")]

    output_file = Path("TOC.csv")
    build_toc_csv(files, output_file)
    print(f"Wrote TOC to {output_file.resolve()}")
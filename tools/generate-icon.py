"""Rebuild the Figma E icon for the game window, Windows and macOS."""
from pathlib import Path
import struct
import subprocess
import sys
import tempfile

TOOLS = Path(__file__).resolve().parent
TARGET = TOOLS.parent / "app/src/main/resources/com/team10/tetris/icons"
SIZES = (16, 24, 32, 48, 64, 128, 256)


def main():
    with tempfile.TemporaryDirectory() as directory:
        subprocess.run([
            "java", "-Djava.awt.headless=true", str(TOOLS / "GenerateIcon.java"),
            str(TOOLS / "assets/app-icon-e-art.png"), directory,
        ], check=True)
        images = [(Path(directory) / f"{size}.png").read_bytes() for size in SIZES]

    offset = 6 + 16 * len(SIZES)
    entries = bytearray()
    for size, data in zip(SIZES, images):
        entries.extend(struct.pack("<BBBBHHII", size % 256, size % 256, 0, 0, 1, 32, len(data), offset))
        offset += len(data)
    TARGET.mkdir(parents=True, exist_ok=True)
    (TARGET / "tetris.ico").write_bytes(struct.pack("<HHH", 0, 1, len(SIZES)) + entries + b"".join(images))
    (TARGET / "tetris.png").write_bytes(images[-1])
    subprocess.run([
        sys.executable, str(TOOLS / "generate-macos-icon.py"),
        str(TARGET / "tetris.png"), str(TARGET / "tetris.icns"),
    ], check=True)
    print(f"Generated PNG, ICO and ICNS in {TARGET}")


if __name__ == "__main__":
    main()

"""Fetches model files once, and checks they are the expected ones."""
import hashlib
import urllib.request
from pathlib import Path

FOLDER = Path(__file__).resolve().parent.parent / "models"


def fetch(filename: str, url: str, sha256: str) -> str:
    path = FOLDER / filename
    if not path.exists():
        print(f"Downloading {filename} (first run only)...", flush=True)
        with urllib.request.urlopen(url, timeout=60) as response:
            data = response.read()
        if hashlib.sha256(data).hexdigest() != sha256:
            raise SystemExit(f"{filename} did not match its expected checksum")
        FOLDER.mkdir(exist_ok=True)
        partial = path.with_suffix(".part")
        partial.write_bytes(data)
        partial.replace(path)
    return str(path)

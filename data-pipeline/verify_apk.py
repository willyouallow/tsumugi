#!/usr/bin/env python3
"""Compare the packaged course, audio and dictionary with the source assets."""
import argparse
import gzip
import hashlib
from pathlib import Path
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
DEBUG = ROOT / "app/build/outputs/apk/debug/app-debug.apk"


def verify(path):
    with zipfile.ZipFile(path) as apk:
        names = set(apk.namelist())
        if len(apk.namelist()) != len(names) or not {"classes.dex", "AndroidManifest.xml"} <= names:
            raise ValueError("Invalid APK or duplicate entries")
        expected = {}
        for folder in ("course", "course_audio"):
            for source in (ASSETS / folder).rglob("*"):
                if source.is_file() and not source.name.startswith("."):
                    expected["assets/" + source.relative_to(ASSETS).as_posix()] = source
        actual = {name for name in names if not name.endswith("/") and
                  name.startswith(("assets/course/", "assets/course_audio/"))}
        if expected.keys() != actual:
            raise ValueError(f"Unexpected or missing course assets: {sorted(expected.keys() ^ actual)}")
        for key, source in expected.items():
            if key.endswith((".ogg", ".opus")) and apk.getinfo(key).compress_type != zipfile.ZIP_STORED:
                raise ValueError(f"Audio asset must be uncompressed (ZIP_STORED) for openFd: {key}")
            with apk.open(key) as packaged, source.open("rb") as original:
                compare(key, packaged, original)
        # AGP can unpack .gz when merging assets. The app accepts either representation.
        entry = "assets/tsumugi_core.db"
        source = ASSETS / "tsumugi_core.db.gz"
        if entry + ".gz" in names:
            with apk.open(entry + ".gz") as packaged, source.open("rb") as original:
                compare(entry, packaged, original)
        else:
            with apk.open(entry) as packaged, gzip.open(source, "rb") as original:
                compare(entry, packaged, original)
        print(f"APK OK, dictionary and {len(expected)} course assets match")


def compare(key, packaged, original):
    if hashlib.file_digest(packaged, "sha256").digest() != hashlib.file_digest(original, "sha256").digest():
        raise ValueError(f"Packaged content differs at {key}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, nargs="?", default=DEBUG)
    verify(parser.parse_args().apk)

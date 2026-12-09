#!/usr/bin/env python3
"""Build a deterministic standalone ZIP for the Root module."""

import argparse
import hashlib
import json
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/assets/module"
REQUIRED_FILES = (
    "module.prop",
    "customize.sh",
    "action.sh",
    "post-fs-data.sh",
    "post-mount.sh",
    "mount-icons.sh",
    "service.sh",
    "boot-completed.sh",
    "uninstall.sh",
)
MAX_FILE_SIZE = 1024 * 1024
MAX_ARCHIVE_SIZE = 4 * 1024 * 1024


def parse_properties(path):
    properties = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise ValueError(f"Invalid property line: {line}")
        key, value = (part.strip() for part in line.split("=", 1))
        if key in properties:
            raise ValueError(f"Duplicate property: {key}")
        properties[key] = value
    return properties


def build(tag, output):
    if not re.fullmatch(r"[A-Za-z0-9._-]+", tag) or tag in {".", ".."}:
        raise ValueError("tag must contain only letters, digits, '.', '_' or '-'")
    props = parse_properties(SOURCE / "module.prop")
    if props.get("id") != "ColorOSIconsPatch":
        raise ValueError("module.prop id must be ColorOSIconsPatch")
    version = props.get("version", "")
    code = props.get("versionCode", "")
    if not re.fullmatch(r"\d+(?:\.\d+)*", version):
        raise ValueError("module.prop version must be numeric dotted version")
    if not code.isdigit() or int(code) < 1:
        raise ValueError("module.prop versionCode must be a positive integer")
    if props.get("moduleApi") != "1":
        raise ValueError("module.prop moduleApi must be 1")

    files = []
    for name in REQUIRED_FILES:
        path = SOURCE / name
        if not path.is_file():
            raise ValueError(f"Missing required module file: {name}")
        data = path.read_bytes()
        if len(data) > MAX_FILE_SIZE:
            raise ValueError(f"Module file exceeds 1MB: {name}")
        files.append((name, data))

    filename = f"ColorOSIconsPatch-{version}.zip"
    output.mkdir(parents=True, exist_ok=True)
    zip_path = output / filename
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for name, data in files:
            info = zipfile.ZipInfo(name, date_time=(2020, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o100644 << 16
            archive.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
    if zip_path.stat().st_size > MAX_ARCHIVE_SIZE:
        zip_path.unlink()
        raise ValueError("ZIP exceeds 4MB")

    digest = hashlib.sha256(zip_path.read_bytes()).hexdigest()
    (output / f"{filename}.sha256").write_text(f"{digest}  {filename}\n", encoding="ascii")
    metadata = {
        "version": version,
        "versionCode": int(code),
        "moduleApi": 1,
        "downloadUrl": f"https://github.com/ColorIcons/ColorOSIconsPatch/releases/download/{tag}/{filename}",
        "sha256": digest,
    }
    (output / "module.json").write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", required=True, help="GitHub release tag (also supports CI tags such as dev)")
    parser.add_argument("--output", required=True, type=Path, help="Output directory")
    args = parser.parse_args()
    try:
        build(args.tag, args.output)
    except (OSError, ValueError, zipfile.BadZipFile) as exc:
        print(f"package_module: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

#!/usr/bin/env python3
"""Generate Tachimanga (iOS) + Mihon extension repo files for IdolFap.

Writes repo/index.pb, repo/index.json, repo/index.min.json, repo/repo.json.
Legacy index.min.json points at the Tachimanga JAR so older Tachimanga builds
can install it too; Mihon/Android users should sideload the APK directly.
"""

from __future__ import annotations

import gzip
import json
import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
REPO_DIR = ROOT / "repo"
REPOSITORY = os.environ.get("IDOLFAP_REPO", "godhak121605-afk/idolfap-extension")
REPOSITORY_URL = f"https://github.com/{REPOSITORY}"
RAW_BASE_URL = f"https://raw.githubusercontent.com/{REPOSITORY}/repo"

PKG = "eu.kanade.tachiyomi.extension.all.idolfap"
EXT_NAME = "IdolFap"
SOURCE_ID = 5571223948171201
SOURCE_NAME = "IdolFap"
SOURCE_LANG = "all"
SOURCE_HOME = "https://idolfap.com"
VERSION_CODE = 2
VERSION_NAME = "1.0.1"
APK_FILE = f"idolfap-v{VERSION_NAME}.apk"
JAR_FILE = f"idolfap-tachimanga-v{VERSION_NAME}.jar"
ICON_FILE = f"icon/{PKG}.png"
ICON_URL = f"{RAW_BASE_URL}/{ICON_FILE}"
EXTENSION_LIB = "1.4"
SIGNING_KEY = os.environ.get(
    "IDOLFAP_SIGNING_KEY",
    "512543b97eda8d76fc63da8bda55b950724dae3cab915f8f92ee6d6f237874ff",
)

CONTENT_WARNING_DEFAULT = 3  # CONTENT_WARNING_NSFW
CONTENT_WARNING_NAMES = {
    0: "CONTENT_WARNING_UNSPECIFIED",
    1: "CONTENT_WARNING_SAFE",
    2: "CONTENT_WARNING_MIXED",
    3: "CONTENT_WARNING_NSFW",
}


def _varint(value: int) -> bytes:
    if value < 0:
        raise ValueError("Only non-negative integers are supported")
    output = bytearray()
    while value > 0x7F:
        output.append((value & 0x7F) | 0x80)
        value >>= 7
    output.append(value)
    return bytes(output)


def _key(field_number: int, wire_type: int) -> bytes:
    return _varint((field_number << 3) | wire_type)


def _integer(field_number: int, value: int) -> bytes:
    return _key(field_number, 0) + _varint(value)


def _payload(field_number: int, value: bytes) -> bytes:
    return _key(field_number, 2) + _varint(len(value)) + value


def _string(field_number: int, value: str) -> bytes:
    return _payload(field_number, value.encode("utf-8"))


def _encode_source() -> bytes:
    return b"".join(
        [
            _integer(1, SOURCE_ID),
            _string(2, SOURCE_NAME),
            _string(3, SOURCE_LANG),
            _string(4, SOURCE_HOME),
        ]
    )


def _encode_resources() -> bytes:
    return b"".join(
        [
            _string(1, f"{RAW_BASE_URL}/{APK_FILE}"),
            _string(2, ICON_URL),
            _string(501, f"{RAW_BASE_URL}/{JAR_FILE}"),
        ]
    )


def _encode_extension() -> bytes:
    return b"".join(
        [
            _string(1, EXT_NAME),
            _string(2, PKG),
            _payload(3, _encode_resources()),
            _string(4, EXTENSION_LIB),
            _integer(5, VERSION_CODE),
            _string(6, VERSION_NAME),
            _integer(7, CONTENT_WARNING_DEFAULT),
            _payload(8, _encode_source()),
        ]
    )


def _encode_index() -> bytes:
    contact = _string(1, REPOSITORY_URL)
    extension_list = _payload(1, _encode_extension())
    return b"".join(
        [
            _string(1, "IdolFap Extensions"),
            _string(2, "IDOLFAP"),
            _string(3, SIGNING_KEY),
            _payload(4, contact),
            _string(5, ICON_URL),
            _payload(101, extension_list),
        ]
    )


def _modern_json() -> dict[str, object]:
    return {
        "name": "IdolFap Extensions",
        "badgeLabel": "IDOLFAP",
        "signingKey": SIGNING_KEY,
        "contact": {"website": REPOSITORY_URL},
        "iconUrl": ICON_URL,
        "extensionList": {
            "extensions": [
                {
                    "name": EXT_NAME,
                    "packageName": PKG,
                    "resources": {
                        "apkUrl": f"{RAW_BASE_URL}/{APK_FILE}",
                        "iconUrl": ICON_URL,
                        "jarUrl": f"{RAW_BASE_URL}/{JAR_FILE}",
                    },
                    "extensionLib": EXTENSION_LIB,
                    "versionCode": str(VERSION_CODE),
                    "versionName": VERSION_NAME,
                    "contentWarning": CONTENT_WARNING_NAMES[CONTENT_WARNING_DEFAULT],
                    "sources": [
                        {
                            "id": str(SOURCE_ID),
                            "name": SOURCE_NAME,
                            "language": SOURCE_LANG,
                            "homeUrl": SOURCE_HOME,
                        }
                    ],
                }
            ]
        },
    }


def _legacy_json() -> list[dict[str, object]]:
    colon_fp = ":".join(
        SIGNING_KEY[i : i + 2].upper() for i in range(0, len(SIGNING_KEY), 2)
    )
    return [
        {
            "name": f"Tachiyomi: {EXT_NAME}",
            "pkg": PKG,
            "apk": JAR_FILE,
            "lang": SOURCE_LANG,
            "code": VERSION_CODE,
            "version": VERSION_NAME,
            "nsfw": 1,
            "signingKeyFingerprint": colon_fp,
            "sources": [
                {
                    "name": SOURCE_NAME,
                    "lang": SOURCE_LANG,
                    "id": str(SOURCE_ID),
                    "baseUrl": SOURCE_HOME,
                }
            ],
        }
    ]


def _write_json(path: Path, value: object, *, compact: bool = False) -> None:
    options: dict[str, object] = {"ensure_ascii": False}
    if compact:
        options["separators"] = (",", ":")
    else:
        options["indent"] = 2
    path.write_text(json.dumps(value, **options) + "\n", encoding="utf-8")


def main() -> None:
    for name in (APK_FILE, JAR_FILE, ICON_FILE):
        asset = REPO_DIR / name
        if not asset.is_file():
            raise FileNotFoundError(f"Missing repository asset: {asset}")
    _write_json(REPO_DIR / "index.json", _modern_json())
    _write_json(REPO_DIR / "index.min.json", _legacy_json(), compact=True)
    _write_json(
        REPO_DIR / "repo.json",
        {
            "index_v2": f"{RAW_BASE_URL}/index.pb",
            "meta": {
                "name": "IdolFap Extensions",
                "shortName": "IDOLFAP",
                "website": REPOSITORY_URL,
                "signingKeyFingerprint": SIGNING_KEY,
            },
        },
    )
    (REPO_DIR / "index.pb").write_bytes(
        gzip.compress(_encode_index(), compresslevel=9, mtime=0)
    )
    print("Generated index.pb, index.json, index.min.json, repo.json")


if __name__ == "__main__":
    main()

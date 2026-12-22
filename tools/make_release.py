#!/usr/bin/env python3
"""Buat berkas rilis pembaruan Ninja Desa untuk repo publik
dumyryzen203/Ninja-Desa-Update: patch delta dari APK lama, fallback
APK utuh gzip+Base64, dan update.json.

Pakai:
  make_release.py --old APK_LAMA --old-version-code 1 \
      --new APK_BARU --version-code 2 --version-name 1.0.1 \
      --notes "Catatan rilis" --out-dir FOLDER_STAGING

Berkas lama di folder staging dengan pola patch-*/NinjaDesa.apk.gz.b64*
dibersihkan dulu agar tidak ada sisa rilis sebelumnya.
"""
import argparse
import glob
import hashlib
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_patch


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--old", required=True)
    ap.add_argument("--old-version-code", type=int, required=True)
    ap.add_argument("--new", required=True)
    ap.add_argument("--version-code", type=int, required=True)
    ap.add_argument("--version-name", required=True)
    ap.add_argument("--notes", default="")
    ap.add_argument("--out-dir", required=True)
    args = ap.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)
    for stale in glob.glob(os.path.join(args.out_dir, "patch-*.gz.b64*")) + \
            glob.glob(os.path.join(args.out_dir, "NinjaDesa.apk.gz.b64*")):
        os.remove(stale)

    old = open(args.old, "rb").read()
    new = open(args.new, "rb").read()

    patch = make_patch.build_patch(old, new)
    assert make_patch.apply_patch(old, patch) == new
    patch_prefix = os.path.join(
        args.out_dir,
        f"patch-{args.old_version_code}-ke-{args.version_code}")
    patch_info = make_patch.write_b64_chunks(
        make_patch.gzip.compress(patch, 9, mtime=0), patch_prefix)

    full_info = make_patch.write_b64_chunks(
        make_patch.gzip.compress(new, 9, mtime=0),
        os.path.join(args.out_dir, "NinjaDesa.apk"))

    manifest = {
        "versionCode": args.version_code,
        "versionName": args.version_name,
        "notes": args.notes,
        "apkSha256": hashlib.sha256(new).hexdigest(),
        "apkSize": len(new),
        "patches": [{
            "fromVersionCode": args.old_version_code,
            "files": [os.path.basename(f) for f in patch_info["files"]],
            "sha256": patch_info["sha256"],
            "downloadBytes": patch_info["downloadBytes"],
        }],
        "full": {
            "files": [os.path.basename(f) for f in full_info["files"]],
            "sha256": full_info["sha256"],
            "downloadBytes": full_info["downloadBytes"],
        },
    }
    with open(os.path.join(args.out_dir, "update.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=2, ensure_ascii=False)
        f.write("\n")

    print(json.dumps({
        "manifest": manifest,
        "patchRawBytes": len(patch),
        "patchGzipBytes": patch_info["gzipBytes"],
        "fullGzipBytes": full_info["gzipBytes"],
    }, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())

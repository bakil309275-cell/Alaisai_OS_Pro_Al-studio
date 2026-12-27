#!/usr/bin/env python3
"""
Builds side-by-side comparison PNGs (LEFT = original Alaisai OS Pro v2.33.2 reference,
RIGHT = real native Roborazzi PNG generated from Kotlin/Jetpack Compose).

Never fabricates missing original reference screenshots: missing originals are marked
explicitly as `PENDING REFERENCE` in `comparison-manifest.json`.
"""
import argparse
import hashlib
import json
import os
import sys

try:
    from PIL import Image, ImageDraw
except ImportError:
    print("Pillow (PIL) is required to stitch comparison PNGs.", file=sys.stderr)
    sys.exit(2)

PAIRS = [
    ("01_splash_dark_mobile.png", None, "Splash Screen (Dark, 720x1280)"),
    ("02_desktop_dark_mobile.png", "narrow-1-home.png", "Main Desktop Dark Mobile (7 icons, 720x1280)"),
    ("03_desktop_dark_mobile_v2332.png", "narrow-1-home.png", "Main Desktop Dark Mobile v2.33.2 (w/ Claude, 720x1280)"),
    ("04_desktop_dark_wide.png", "wide-1-home.png", "Main Desktop Dark Wide (1280x720)"),
    ("05_desktop_light_mobile.png", None, "Main Desktop Light Mobile (720x1280)"),
    ("06_desktop_light_wide.png", None, "Main Desktop Light Wide (1280x720)"),
    ("07_status_bar_dark_mobile.png", "narrow-1-home.png", "Status Bar Dark Mobile"),
    ("08_status_bar_dark_wide.png", "wide-1-home.png", "Status Bar Dark Wide"),
    ("09_status_bar_light_offline_mobile.png", None, "Status Bar Light Offline Mobile"),
    ("10_search_active_dark_mobile.png", None, "Search Active Dark Mobile"),
    ("11_window_overlay_dark_mobile.png", "narrow-2-addon.png", "Window Overlay Dark Mobile (720x1280)"),
    ("12_dialog_exit_dark_mobile.png", None, "Exit Confirm Dialog Dark Mobile"),
    ("13_toast_variants_dark_mobile.png", None, "Toast Variants Dark Mobile"),
    ("14_starter_card_dark_mobile.png", None, "Starter Empty Desktop Card Dark Mobile"),
]


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def make_side_by_side(ref_path: str, native_path: str, out_path: str, title: str) -> dict:
    left = Image.open(ref_path).convert("RGBA")
    right = Image.open(native_path).convert("RGBA")

    pad = 16
    header_h = 44
    gap = 16
    canvas_w = left.width + right.width + gap + pad * 2
    canvas_h = max(left.height, right.height) + header_h + pad * 2

    canvas = Image.new("RGBA", (canvas_w, canvas_h), (17, 17, 24, 255))
    draw = ImageDraw.Draw(canvas)
    draw.text((pad, 12), f"LEFT: Original v2.33.2 ({left.width}x{left.height})", fill=(76, 201, 240, 255))
    draw.text((pad + left.width + gap, 12), f"RIGHT: Native Compose ({right.width}x{right.height}) | {title}", fill=(74, 222, 128, 255))

    canvas.paste(left, (pad, header_h + pad))
    canvas.paste(right, (pad + left.width + gap, header_h + pad))
    canvas.convert("RGB").save(out_path, "PNG")

    return {
        "ref_size": [left.width, left.height],
        "native_size": [right.width, right.height],
        "size_match": (left.width == right.width and left.height == right.height),
        "comparison_png": os.path.basename(out_path),
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--native-dir", required=True)
    ap.add_argument("--ref-dir", required=True)
    ap.add_argument("--out-dir", required=True)
    args = ap.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)
    manifest = {"comparisons": []}

    for native_file, ref_file, label in PAIRS:
        native_path = os.path.join(args.native_dir, native_file)
        entry = {
            "native_file": native_file,
            "reference_file": ref_file,
            "label": label,
            "native_exists": os.path.exists(native_path),
        }
        if not entry["native_exists"]:
            entry["status"] = "MISSING_NATIVE_PNG"
            manifest["comparisons"].append(entry)
            continue

        entry["native_sha256"] = sha256_file(native_path)
        if not ref_file:
            entry["status"] = "PENDING_REFERENCE_SCREENSHOT"
            manifest["comparisons"].append(entry)
            continue

        ref_path = os.path.join(args.ref_dir, ref_file)
        if not os.path.exists(ref_path):
            entry["status"] = "REFERENCE_FILE_NOT_FOUND"
            manifest["comparisons"].append(entry)
            continue

        entry["reference_sha256"] = sha256_file(ref_path)
        out_name = f"compare_{native_file}"
        out_path = os.path.join(args.out_dir, out_name)
        meta = make_side_by_side(ref_path, native_path, out_path, label)
        entry.update(meta)
        entry["status"] = "COMPARISON_GENERATED"
        manifest["comparisons"].append(entry)

    manifest_path = os.path.join(args.out_dir, "comparison-manifest.json")
    with open(manifest_path, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)

    total = len(manifest["comparisons"])
    compared = sum(1 for c in manifest["comparisons"] if c["status"] == "COMPARISON_GENERATED")
    pending = sum(1 for c in manifest["comparisons"] if c["status"] == "PENDING_REFERENCE_SCREENSHOT")
    missing = sum(1 for c in manifest["comparisons"] if c["status"] in ("MISSING_NATIVE_PNG", "REFERENCE_FILE_NOT_FOUND"))
    print(f"Comparison manifest written: total={total} compared={compared} pending_ref={pending} missing={missing}")


if __name__ == "__main__":
    main()

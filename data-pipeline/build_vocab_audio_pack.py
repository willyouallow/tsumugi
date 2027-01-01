#!/usr/bin/env python3
"""
Tsumugi — Studio Vocabulary & Kana Offline Audio Pack Builder (`tsumugi-vocab-kana-audio-v1.zip`).
Uses Kokoro-82M v1.0 INT8 ONNX (Apache-2.0) + opusenc (16 kbps speech mono).

Covers:
  - 100% of Kana Gate characters (191 Hiragana + Katakana) and practice words (128)
  - 100% of JLPT N5 (25 lessons), N4 (22 lessons), and N3 Bridge (30 units) course_packs lexemes
  - 100% of JLPT N5 dictionary vocabulary
Deduplicates identical readings via `manifest.json` (`byStem` + `byHash`) for O(1) lookup in TsumugiAudioEngine.
"""
import concurrent.futures
import gzip
import hashlib
import json
import os
import re
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import threading
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "data-pipeline"))
import build_course_audio as bca  # noqa: E402

CACHE_DIR = ROOT / "data-pipeline" / "cache" / "kokoro"
PACK_CACHE = ROOT / "data-pipeline" / "cache" / "vocab_audio"
OUT_ZIP = ROOT / "data-pipeline" / "out" / "tsumugi-vocab-kana-audio-v1.zip"
DB_GZ = ROOT / "app" / "src" / "main" / "assets" / "tsumugi_core.db.gz"

PHONETIC_WORD_OVERRIDES = {
    "こんにちは": "こんにちわ",
    "こんばんは": "こんばんわ",
    "では": "でわ",
    "それでは": "それでわ",
    "または": "またわ",
    "ははは": "ははは",
}

_TLS = threading.local()
_VOCAB = None
_VOICE = None


def kata_to_hira(s: str) -> str:
    out = []
    for ch in s:
        o = ord(ch)
        if 0x30A1 <= o <= 0x30F6:
            out.append(chr(o - 0x60))
        else:
            out.append(ch)
    return "".join(out)


def clean_reading(rd: str) -> str:
    s = rd.strip()
    s = re.sub(r"[（）()・\s\u3000～〜…—\-]", "", s)
    return s


def _get_session():
    import onnxruntime as ort
    sess = getattr(_TLS, "sess", None)
    if sess is None:
        opts = ort.SessionOptions()
        opts.intra_op_num_threads = 1
        opts.inter_op_num_threads = 1
        opts.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
        sess = ort.InferenceSession(
            str(CACHE_DIR / "kokoro-v1.0.int8.onnx"),
            sess_options=opts,
            providers=["CPUExecutionProvider"],
        )
        _TLS.sess = sess
    return sess


def collect_pack_entries():
    """Returns (unique_clips, by_stem, by_hash) mapping all Kana + N5/N4/N3 course + JLPT N5 words."""
    # Map canonical hiragana reading -> {id, reading, is_kana, stems: set, hash_texts: set}
    by_norm_rd = {}

    def register(expr: str, reading: str, is_kana: bool = False):
        raw_rd = clean_reading(reading or expr)
        if not raw_rd:
            return
        # Ensure pure kana + long vowel mark
        if re.search(r"[^\u3040-\u30FFー]", raw_rd):
            return
        norm_rd = kata_to_hira(raw_rd)
        entry = by_norm_rd.get(norm_rd)
        if entry is None:
            entry = {
                "norm_rd": norm_rd,
                "synth_rd": PHONETIC_WORD_OVERRIDES.get(norm_rd, raw_rd),
                "is_kana": is_kana,
                "stems": set(),
                "hash_texts": set(),
            }
            by_norm_rd[norm_rd] = entry
        elif is_kana:
            entry["is_kana"] = True

        e = expr.strip()
        r = reading.strip() if reading else ""
        if e and r:
            entry["stems"].add(f"{e}_{r}")
            entry["stems"].add(f"{r}_{e}")
        if e:
            entry["stems"].add(e)
            entry["hash_texts"].add(e)
        if r:
            entry["stems"].add(r)
            entry["hash_texts"].add(r)
        entry["stems"].add(norm_rd)
        entry["hash_texts"].add(norm_rd)

    # 1. Kana Gate: 100% characters (Hiragana + Katakana) and practice words
    kana_kt = (ROOT / "core/nlp/src/main/kotlin/org/tsumugi/core/nlp/KanaCurriculum.kt").read_text(encoding="utf-8")
    for ch in sorted(set(re.findall(r'KanaChar\(\s*"([^"]+)"', kana_kt))):
        register(ch, ch, is_kana=True)
    for w in sorted(set(re.findall(r'PracticeWord\(\s*"([^"]+)"', kana_kt))):
        register(w, w, is_kana=True)

    # 2. Course packs (N5 + N4 + N3) + ALL JLPT N5 dictionary words
    tmp = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
    try:
        with gzip.open(DB_GZ, "rb") as gz:
            shutil.copyfileobj(gz, tmp, length=256 * 1024)
        tmp.close()
        conn = sqlite3.connect(tmp.name)
        cur = conn.cursor()

        for (item_key,) in cur.execute("SELECT DISTINCT item_key FROM course_packs WHERE item_type='LEXEME' ORDER BY item_key"):
            if ":" in item_key:
                expr, rd = item_key.split(":", 1)
            else:
                expr, rd = item_key, item_key
            register(expr, rd, is_kana=False)

        for expr, rd in cur.execute("SELECT DISTINCT expression, reading FROM lexemes WHERE jlpt = 5 ORDER BY id"):
            register(expr, rd or expr, is_kana=False)

        conn.close()
    finally:
        os.unlink(tmp.name)

    # Assign deterministic filenames: k_0001.ogg for kana items, v_0001.ogg for vocab items
    kana_items = sorted((e for e in by_norm_rd.values() if e["is_kana"]), key=lambda x: x["norm_rd"])
    vocab_items = sorted((e for e in by_norm_rd.values() if not e["is_kana"]), key=lambda x: x["norm_rd"])
    clips = []
    for idx, item in enumerate(kana_items, 1):
        item["filename"] = f"k_{idx:04d}.ogg"
        clips.append(item)
    for idx, item in enumerate(vocab_items, 1):
        item["filename"] = f"v_{idx:04d}.ogg"
        clips.append(item)
    return clips


def _synth_clip(item):
    import numpy as np
    fname = item["filename"]
    synth_rd = item["synth_rd"]
    sig = hashlib.sha256(f"kokoro-v1.0-int8-vocab-16k:{synth_rd}".encode("utf-8")).hexdigest()[:16]
    cached_ogg = PACK_CACHE / f"{sig}.ogg"
    if cached_ogg.exists() and cached_ogg.stat().st_size >= 300:
        return (fname, cached_ogg, True, "cached")

    ipa = bca.kana_to_kokoro_ipa(synth_rd, _VOCAB)
    tids = [_VOCAB[c] for c in ipa if c in _VOCAB]
    if not tids:
        return (fname, cached_ogg, False, f"empty_ipa:{synth_rd}")

    sess = _get_session()
    style = _VOICE[min(len(tids), len(_VOICE) - 1)].astype(np.float32)
    if style.ndim == 1:
        style = style[None, :]
    tokens = np.array([[0] + tids + [0]], dtype=np.int64)
    audio = sess.run(None, {
        "tokens": tokens,
        "style": style,
        "speed": np.array([0.96 if item["is_kana"] else 1.0], dtype=np.float32),
    })[0].flatten()
    peak = float(np.max(np.abs(audio))) if len(audio) else 0.0
    if peak < 1e-4:
        return (fname, cached_ogg, False, f"silent:{synth_rd}")
    audio = np.clip(audio / max(peak, 0.95) * 0.92, -1.0, 1.0)
    pcm16 = (audio * 32767.0).astype("<i2").tobytes()

    tmp_ogg = PACK_CACHE / f"{sig}.tmp.ogg"
    subprocess.run(
        [
            "opusenc", "--quiet", "--raw", "--raw-bits", "16", "--raw-rate", "24000",
            "--raw-chan", "1", "--bitrate", "16", "--speech", "-", str(tmp_ogg),
        ],
        input=pcm16,
        check=True,
    )
    if tmp_ogg.stat().st_size < 300:
        tmp_ogg.unlink(missing_ok=True)
        return (fname, cached_ogg, False, f"tiny:{synth_rd}")
    tmp_ogg.replace(cached_ogg)
    return (fname, cached_ogg, True, "ok")


def main():
    import numpy as np
    global _VOCAB, _VOICE
    PACK_CACHE.mkdir(parents=True, exist_ok=True)
    OUT_ZIP.parent.mkdir(parents=True, exist_ok=True)
    _VOCAB = json.loads((CACHE_DIR / "config.json").read_text(encoding="utf-8"))["vocab"]
    with np.load(str(CACHE_DIR / "voices-v1.0.bin")) as v:
        _VOICE = v["jf_alpha"].copy()

    clips = collect_pack_entries()
    print(f"[vocab-pack] Synthesizing {len(clips)} unique Kokoro-82M Opus tracks (16 kbps)...", flush=True)
    t0 = time.time()

    results = {}
    failed = []
    workers = int(os.environ.get("TSUMUGI_AUDIO_WORKERS", "4"))
    with concurrent.futures.ThreadPoolExecutor(max_workers=workers) as pool:
        for i, (fname, path, ok, status) in enumerate(pool.map(_synth_clip, clips), 1):
            if ok:
                results[fname] = path
            else:
                failed.append((fname, status))
            if i % 150 == 0 or i == len(clips):
                elapsed = time.time() - t0
                rate = i / max(elapsed, 0.1)
                eta = (len(clips) - i) / max(rate, 0.01)
                print(
                    f"[vocab-pack] {i}/{len(clips)} done (ok={len(results)}, fail={len(failed)}) "
                    f"elapsed={elapsed:.1f}s eta={eta:.0f}s",
                    flush=True,
                )

    if failed:
        print("FAILED CLIPS:", failed[:20], file=sys.stderr)
        sys.exit(1)

    by_stem = {}
    by_hash = {}
    kana_count = 0
    for item in clips:
        fname = item["filename"]
        if item["is_kana"]:
            kana_count += 1
        for st in sorted(item["stems"]):
            by_stem.setdefault(st, fname)
        for ht in sorted(item["hash_texts"]):
            h = bca.hash12(ht)
            if h:
                by_hash.setdefault(h, fname)

    manifest = {
        "version": 1,
        "packId": "tsumugi-vocab-kana-audio-v1",
        "engine": "Kokoro-82M-v1.0-int8 (Apache-2.0)",
        "format": "ogg/opus 16kbps speech mono",
        "clipCount": len(clips),
        "kanaClipCount": kana_count,
        "stemCount": len(by_stem),
        "byStem": by_stem,
        "byHash": by_hash,
    }

    tmp_zip = OUT_ZIP.with_suffix(".zip.tmp")
    with zipfile.ZipFile(tmp_zip, "w", compression=zipfile.ZIP_STORED) as zf:
        zf.writestr(
            "manifest.json",
            json.dumps(manifest, ensure_ascii=False, separators=(",", ":")).encode("utf-8"),
            compress_type=zipfile.ZIP_DEFLATED,
        )
        for item in clips:
            fname = item["filename"]
            zf.write(results[fname], arcname=fname, compress_type=zipfile.ZIP_STORED)
    tmp_zip.replace(OUT_ZIP)

    digest = hashlib.sha256(OUT_ZIP.read_bytes()).hexdigest()
    size_mb = OUT_ZIP.stat().st_size / (1024 * 1024)
    print(
        f"[vocab-pack] DONE! {OUT_ZIP.name}: {len(clips)} clips ({len(by_stem)} stems, {kana_count} kana) "
        f"= {size_mb:.2f} MiB ({OUT_ZIP.stat().st_size:,} bytes) in {time.time()-t0:.1f}s",
        flush=True,
    )
    print(f"[vocab-pack] SHA256={digest}", flush=True)


if __name__ == "__main__":
    main()

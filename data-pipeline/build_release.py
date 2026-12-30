#!/usr/bin/env python3
"""Build a staged course database or verify the production assets without modifying them."""
import argparse
import gzip
import json
import re
from pathlib import Path
import shutil
import sqlite3
import subprocess
import sys
import tempfile

import build_course_audio as audio

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
COURSE = ASSETS / "course"
DB = ASSETS / "tsumugi_core.db.gz"
COUNTS = dict(lexeme="lexemes", grammar="grammar_points", kanji="kanji",
              starter_text="starter_texts", sentence="sentences",
              word_sentence="word_sentences", stroke="kanji_strokes")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def verify_db(db, test_fixture=False):
    query = db.execute
    require(query("PRAGMA integrity_check").fetchall() == [("ok",)], "Database integrity check failed")
    require(not query("PRAGMA foreign_key_check").fetchall(), "Broken foreign keys")
    meta = dict(query("SELECT key,value FROM metadata"))
    require(meta.get("schema_version") == "8" and meta.get("build_mode") == "full",
            "A release needs a full v8 database")
    for key, table in COUNTS.items():
        total = query("SELECT COUNT(*) FROM " + table).fetchone()[0]
        require(str(total) == meta.get(key + "_count"), f"Stale {table} count")
    require(int(meta["lexeme_count"]) > 200000 and int(meta["kanji_count"]) > 10000,
            "Incomplete dictionary")
    stroke_total = query("SELECT COUNT(*) FROM kanji_strokes").fetchone()[0]
    require(stroke_total >= 6000, f"Incomplete KanjiVG stroke vectors ({stroke_total} < 6000)")
    query("INSERT INTO lexemes_fts(lexemes_fts) VALUES('integrity-check')")
    for probe in ('"эндоскоп"', '"патрульная"', '"пестициды"', '"хлеб"', '"кофе"', '"смартфон"'):
        hits = query("SELECT COUNT(*) FROM lexemes_fts WHERE lexemes_fts MATCH ?", (probe,)).fetchone()[0]
        require(hits >= 1, f"FTS5 index out of sync: 0 hits for {probe}")
    fts_sm = query("SELECT COUNT(*) FROM lexemes_fts WHERE lexemes_fts MATCH '\"см\"'").fetchone()[0]
    raw_sm = query("SELECT COUNT(*) FROM lexemes WHERE gloss_ru LIKE '%см.%'").fetchone()[0]
    require(abs(fts_sm - raw_sm) <= 150, f"FTS5 index drifted from lexemes (fts_sm={fts_sm}, raw_sm={raw_sm})")
    dup_titles = query("SELECT title_jp FROM grammar_points GROUP BY title_jp HAVING COUNT(*) > 1").fetchall()
    require(not dup_titles, f"Duplicate grammar_points title_jp: {dup_titles}")
    n3 = set()
    for key, level, raw in query("SELECT id,jlpt,examples_json FROM grammar_points"):
        examples = json.loads(raw)
        unique = {e["jp"] for e in examples}
        require(len(unique) == len(examples) and len(unique) >= (3 if level >= 3 else 2),
                f"Incomplete examples for {key}")
        if level == 3:
            n3.add(key)
    route = next((ROOT / "core/nlp/src/main").rglob("N3BridgeCourse.kt")).read_text()
    assigned = re.findall(r'"(n3_(?!bridge)[a-z0-9_]+)"', route)
    require(set(assigned) == n3 and len(assigned) == len(n3) == 140, "N3 roadmap differs from database")
    for literal, hint in query("SELECT literal,mnemonic_ru FROM kanji WHERE jlpt IN (1,2,3,4,5)"):
        require(hint and not hint.startswith("Состоит из"), f"Missing kanji hint for {literal}")
    expected = set()
    lessons = sorted(COURSE.glob("n[45]/lesson_*.json"))
    require(len(lessons) == 47, "Missing lesson files")
    for path in lessons:
        lesson = json.loads(path.read_text())
        order = 0
        for kind, field in [("GRAMMAR", "grammarIds"), ("KANJI_READ", "kanjiChars"), ("LEXEME", "vocabKeys")]:
            for key in dict.fromkeys(lesson[field]):
                expected.add((lesson["id"], kind, key, order))
                order += 1
                if kind == "LEXEME":
                    expr, _, kana = key.partition(":")
                    found = query("SELECT 1 FROM lexemes WHERE expression=? AND reading=? AND trim(gloss_ru)!='' LIMIT 1",
                                  (expr, kana)).fetchone()
                elif kind == "GRAMMAR":
                    found = query("SELECT 1 FROM grammar_points WHERE id=?", (key,)).fetchone()
                else:
                    found = query("SELECT 1 FROM kanji WHERE literal=?", (key,)).fetchone()
                require(found, f"{path.name} references missing {kind} {key}")
    require(expected == set(query("SELECT lesson_id,item_type,item_key,sort_order FROM course_packs")),
            "Course packs do not match lessons")
    stories = [json.loads(p.read_text()) for p in COURSE.glob("n[45]/story_*.json")]
    practical = json.loads((COURSE / "practical_mini_texts.json").read_text())
    require(len(stories) == 10 and len(practical) == 10, "Incomplete reading collection")
    for item in stories + practical:
        content = item.get("contentJp") or "\n\n".join(p["jp"] for p in item["paragraphs"])
        row = query("SELECT content FROM starter_texts WHERE id=?", (item["id"],)).fetchone()
        require(row and row[0] == content, f"Stale text {item['id']}")
    for text in json.loads((ROOT / "data-pipeline/extra_readings.json").read_text()):
        row = query("SELECT content FROM starter_texts WHERE id=?", (text["id"],)).fetchone()
        require(row and row[0] == text["content"], f"Missing reading {text['id']}")
    if test_fixture:
        # Keep the integration test tied to the exact dictionary that will be packaged.
        records = [
            dict(id=k, jlpt=lvl, titleJp=title, formation=formation, category=category, summaryEn=en,
                 summaryRu=ru, nuanceEn=ne, nuanceRu=nr, patternRegex=pattern, examples=json.loads(examples))
            for k, lvl, title, formation, category, en, ru, ne, nr, pattern, examples in query(
                "SELECT id,jlpt,title_jp,formation,category,summary_en,summary_ru,nuance_en,nuance_ru,"
                "pattern_regex,examples_json FROM grammar_points ORDER BY id"
            )
        ]
        out = ROOT / "data-pipeline/out/grammar-test.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(records, ensure_ascii=False))
    print(f"v8 OK, {len(expected)} course items, {len(stories)+len(practical)} course readings")


def verify_audio():
    folder = audio.OUT_DIR
    manifest = json.loads((folder / "manifest.json").read_text())
    require(audio.file_digest(folder / "pitch.json") == manifest["pitchChecksum"], "Stale pitch data")
    tasks = audio.collect_all_tasks()
    keys = {t["key"]: t["key"] + ".ogg" for t in tasks}
    require(keys == manifest["byKey"] and manifest["count"] == len(keys) == len(tasks),
            "Stale or duplicate audio keys")
    require(set(keys.values()) == {p.name for p in folder.glob("*.ogg")}, "Audio inventory mismatch")
    pitch = json.loads((folder / "pitch.json").read_text())
    require(set(pitch) == {file for key, file in keys.items() if key.startswith("dlg_")},
            "Incomplete dialogue pitch references")
    for filename, contour in pitch.items():
        require(contour and all(isinstance(v, (int, float)) and 0 <= v <= 1 for v in contour),
                f"Bad pitch values for {filename}")
    hashes = {}
    for task in tasks:
        key = task["key"]
        file = folder / keys[key]
        require(file.stat().st_size > 400 and file.read_bytes().startswith(b"OggS"), f"Bad audio {key}")
        require(manifest["signatures"][key] == audio.fingerprint(task), f"Stale speech {key}")
        require(manifest["checksums"][key] == audio.file_digest(file), f"Damaged audio {key}")
        for value in (task["jp"], task["reading"]):
            if audio.hash12(value):
                hashes.setdefault(audio.hash12(value), keys[key])
    require(hashes == manifest["byHash"], "Stale audio lookup")
    print(f"Audio OK, {len(keys)} recordings")


def check_bundle(source_path, stage, test_fixture):
    with gzip.open(source_path, "rb") as source, (stage / "core.db").open("wb") as target:
        shutil.copyfileobj(source, target)
    db = sqlite3.connect(stage / "core.db")
    try:
        verify_db(db, test_fixture)
    finally:
        db.close()


def build(mode, out, cache, test_fixture=False):
    if mode == "verify":
        with tempfile.TemporaryDirectory() as tmp:
            check_bundle(out, Path(tmp), test_fixture)
        verify_audio()
        return
    require(mode != "seed" or out.resolve() != DB.resolve(), "Seed cannot overwrite production data")
    out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out.parent.parent) as tmp:
        stage = Path(tmp)
        pipeline = stage / "data-pipeline"
        pipeline.mkdir()
        for path in (ROOT / "data-pipeline").iterdir():
            if path.suffix not in (".py", ".json"):
                continue
            shutil.copyfile(path, pipeline / path.name)
        staged = stage / DB.relative_to(ROOT)
        shutil.copytree(COURSE, staged.parent / "course")

        def run(script, *args):
            subprocess.run([sys.executable, "-B", str(pipeline / script), *args], cwd=stage, check=True)

        if mode in ("full", "seed"):
            run("build_core_db.py", "--mode", mode, "--gzip", "--out", str(staged),
                "--cache-dir", str(cache.resolve()), "--keep-large-cache")
            if mode == "seed":
                staged.replace(out)
                print("Seed v4 only, unsuitable for the course:", out)
                return
            for number in (5, 6, 7):
                run(f"upgrade_core_db_v{number}.py")
        else:
            shutil.copyfile(DB, staged)
        run("upgrade_core_db_v8.py")
        check_bundle(staged, stage, test_fixture)
        staged.replace(out)
        print("Installed", out)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mode", choices=["verify", "refresh", "full", "seed"], default="verify")
    parser.add_argument("--cache-dir", type=Path, default=ROOT / "data-pipeline/cache")
    parser.add_argument("--out", type=Path)
    parser.add_argument("--test-fixture", action="store_true", help="Export grammar rows for JVM integration tests")
    args = parser.parse_args()
    default = ROOT / "data-pipeline/out/seed-v4.db.gz" if args.mode == "seed" else DB
    build(args.mode, (args.out or default).resolve(), args.cache_dir, args.test_fixture)

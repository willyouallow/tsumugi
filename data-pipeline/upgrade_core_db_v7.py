#!/usr/bin/env python3
"""
Upgrade Tsumugi Core SQLite DB from Schema v6 -> Schema v7 (Stage 5A / v4.3.0).

Idempotent in-place patch over `app/src/main/assets/tsumugi_core.db.gz`:
1. Applies 189 hand-crafted Russian kanji mnemonics (33 N5 + 156 N4 -> 284/284 = 100%)
   and 46 learner-friendly Warodai `meanings_ru` cleanups from `kanji_mnemonics_n5_n4_ru.py`.
2. Inserts canonical kana demonstrative pronoun rows for これ / それ / あれ (JLPT N5, freq_rank 20..22)
   so they rank ahead of rare interjection homographs.
3. Fixes mis-tagged JLPT N5 lexemes: 誰, 鉛筆, 傘, 鍵, 椅子, 机 -> jlpt = 5.
4. Populates missing `gloss_ru` on top-ranked duplicate rows used in course packs
   (バス, ホーム, アルバイト, サッカー, メール, 元, フォーク, etc.).
5. Inserts 17 canonical modern kana headwords (あなた, おはよう, ありがとう, すみません,
   もらう, くれる, まだ, とても, あまり, うるさい, たくさん, いくつ, りんご, みかん,
   きれい, くださる, いたす) and updates `course_packs` to replace the 18 ateji keys.
6. Fixes 4 broken/weak grammar `pattern_regex` entries (`n4_causative`, `n4_yasui_hajimeru_owaru`,
   `n5_verb_groups`, `n5_adj_te_connect`) and fixes `n4_v_kata` translation typo ("мамы Юки" -> "мамы Танаки").
7. Rebuilds `lexemes_fts`, updates `metadata` (`schema_version = '7'`), verifies `PRAGMA integrity_check = ok`,
   and re-compresses to `app/src/main/assets/tsumugi_core.db.gz`.
"""

from __future__ import annotations

import datetime
import gzip
import json
import os
import pathlib
import sqlite3
import sys
import tempfile

SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent
DB_GZ_PATH = REPO_ROOT / "app" / "src" / "main" / "assets" / "tsumugi_core.db.gz"

sys.path.insert(0, str(SCRIPT_DIR))
from kanji_mnemonics_n5_n4_ru import KANJI_MEANINGS_RU_CLEAN, KANJI_MNEMONICS_N5_N4_RU


CANONICAL_KANA_LEXEMES = [
    # Demonstrative pronouns (fixing interjection-only kana rows!)
    (
        "これ", "これ", "pronoun",
        "this; this one (near the speaker)",
        "это; вот это (рядом с говорящим)",
        20, 5, "0",
    ),
    (
        "それ", "それ", "pronoun",
        "that; that one (near the listener)",
        "то; это (рядом с собеседником или упомянутое ранее)",
        21, 5, "0",
    ),
    (
        "あれ", "あれ", "pronoun",
        "that over there (far from both speaker and listener)",
        "вон то (далеко от обоих собеседников)",
        22, 5, "0",
    ),
    # 17 modern kana headwords replacing ateji/hyogai kanji forms
    (
        "あなた", "あなた", "pronoun",
        "you",
        "вы; ты (вежливое обращение)",
        180, 5, "2",
    ),
    (
        "おはよう", "おはよう", "expressions (phrases, clauses, etc.)",
        "good morning",
        "доброе утро! (вежл. おはようございます)",
        240, 5, "3",
    ),
    (
        "ありがとう", "ありがとう", "expressions (phrases, clauses, etc.)",
        "thank you; thanks",
        "спасибо; благодарю (вежл. ありがとうございます)",
        150, 5, "2",
    ),
    (
        "すみません", "すみません", "expressions (phrases, clauses, etc.)",
        "excuse me; pardon me; I'm sorry; thank you",
        "извините; простите; благодарю (за беспокойство)",
        160, 5, "4",
    ),
    (
        "もらう", "もらう", "Godan verb with 'u' ending,transitive verb",
        "to receive; to take; to accept; to have someone do something",
        "получать; брать (от кого-л.); просить сделать для себя (〜てもらう)",
        210, 5, "0",
    ),
    (
        "くれる", "くれる", "Ichidan verb,transitive verb",
        "to give (to me or my in-group); to do for me",
        "давать (мне/нам); делать что-л. для меня (〜てくれる)",
        215, 5, "0",
    ),
    (
        "まだ", "まだ", "adverb (fukushi)",
        "still; as yet; (not) yet",
        "ещё; всё ещё; (с отриц.) ещё не",
        170, 5, "1",
    ),
    (
        "とても", "とても", "adverb (fukushi)",
        "very; awfully; exceedingly",
        "очень; весьма",
        140, 5, "0",
    ),
    (
        "あまり", "あまり", "adverb (fukushi)",
        "(with negative) not very; not much; too much",
        "(с отриц.) не очень, не особенно; слишком",
        220, 5, "3",
    ),
    (
        "うるさい", "うるさい", "adjective (keiyoushi)",
        "noisy; loud; annoying; fussy",
        "шумный; громкий; надоедливый, докучливый",
        420, 5, "3",
    ),
    (
        "たくさん", "たくさん", "adverb (fukushi),noun",
        "a lot; lots; plenty; many; much",
        "много; в большом количестве; достаточно",
        230, 5, "3",
    ),
    (
        "いくつ", "いくつ", "noun,interrogative",
        "how many?; how old?",
        "сколько? (штук, предметов); сколько лет?",
        260, 5, "1",
    ),
    (
        "りんご", "りんご", "noun (common) (futsuumeishi)",
        "apple",
        "яблоко",
        520, 5, "0",
    ),
    (
        "みかん", "みかん", "noun (common) (futsuumeishi)",
        "mandarin orange; tangerine (satsuma)",
        "мандарин",
        650, 5, "1",
    ),
    (
        "きれい", "きれい", "adjectival nouns or quasi-adjectives (keiyodoshi)",
        "pretty; lovely; beautiful; clean; neat",
        "красивый; чистый; опрятный (な-прилагательное)",
        250, 5, "1",
    ),
    (
        "くださる", "くださる", "Godan verb - -aru special class,transitive verb,honorific",
        "to give (honorific); to kindly do for one",
        "давать, жаловать (уваж. от くれる); вежливо просить (ください)",
        310, 4, "3",
    ),
    (
        "いたす", "いたす", "Godan verb with 'su' ending,humble (kenjougo)",
        "to do (humble)",
        "делать (скромн. кэйго от する)",
        320, 4, "2",
    ),
]

JLPT_N5_FIXES = [
    ("誰", "だれ"),
    ("鉛筆", "えんぴつ"),
    ("傘", "かさ"),
    ("鍵", "かぎ"),
    ("椅子", "いす"),
    ("机", "つくえ"),
]

MISSING_GLOSS_RU_FIXES = {
    ("バス", "バス"): "автобус; ванна",
    ("ホーム", "ホーム"): "платформа (вокзала), перрон; дом",
    ("アルバイト", "アルバイト"): "подработка, временная работа (для студентов)",
    ("サッカー", "サッカー"): "футбол",
    ("メール", "メール"): "электронная почта, письмо (e-mail), сообщение",
    ("元", "もと"): "источник, начало, основа; бывший, прежний",
    ("フォーク", "フォーク"): "вилка",
}

ATEJI_COURSE_PACK_REPLACEMENTS = {
    "貴方:あなた": "あなた:あなた",
    "一:ひと": "一:いち",
    "お早う:おはよう": "おはよう:おはよう",
    "有難う:ありがとう": "ありがとう:ありがとう",
    "済みません:すみません": "すみません:すみません",
    "貰う:もらう": "もらう:もらう",
    "呉れる:くれる": "くれる:くれる",
    "未だ:まだ": "まだ:まだ",
    "迚も:とても": "とても:とても",
    "余り:あまり": "あまり:あまり",
    "煩い:うるさい": "うるさい:うるさい",
    "沢山:たくさん": "たくさん:たくさん",
    "幾つ:いくつ": "いくつ:いくつ",
    "林檎:りんご": "りんご:りんご",
    "蜜柑:みかん": "みかん:みかん",
    "綺麗:きれい": "きれい:きれい",
    "下さる:くださる": "くださる:くださる",
    "致す:いたす": "いたす:いたす",
}

GRAMMAR_REGEX_FIXES = {
    "n4_causative": r"(?:させ|かせ|ませ|ばせ|なせ|らせ|たせ|わせ|がせ)(?:る|ます|ました|ません|て|た|ない)",
    "n4_yasui_hajimeru_owaru": r"(?:始め|はじめ|終わ|おわ)(?:る|ます|ました|ません|り|った|って|た|て)",
    "n5_verb_groups": r"(?:[一-龥ぁ-ん]+(?:ます|ました|ません|ませんでした))",
    "n5_adj_te_connect": r"(?:[ぁ-ん一-龥]くて|(?:静か|きれい|有名|元気|親切|便利|暇|学生|先生|医者|日本人|ロシア人)で)",
}


def upgrade_db(conn: sqlite3.Connection) -> None:
    cur = conn.cursor()

    # 1. Apply 189 hand-crafted RU kanji mnemonics + 46 Warodai meanings_ru cleanups
    mnemonic_updated = 0
    for literal, mnemonic in KANJI_MNEMONICS_N5_N4_RU.items():
        cur.execute("UPDATE kanji SET mnemonic_ru = ? WHERE literal = ?", (mnemonic, literal))
        mnemonic_updated += cur.rowcount

    meanings_updated = 0
    for literal, clean_ru in KANJI_MEANINGS_RU_CLEAN.items():
        cur.execute("UPDATE kanji SET meanings_ru = ? WHERE literal = ?", (clean_ru, literal))
        meanings_updated += cur.rowcount

    # Verify 100% N5 + N4 kanji have rich RU mnemonics
    n5_n4_total = cur.execute("SELECT COUNT(*) FROM kanji WHERE jlpt IN (4, 5)").fetchone()[0]
    n5_n4_dry = cur.execute(
        "SELECT COUNT(*) FROM kanji WHERE jlpt IN (4, 5) AND (mnemonic_ru = '' OR mnemonic_ru LIKE 'Состоит из%' OR mnemonic_ru LIKE 'Базовый иероглиф%')"
    ).fetchone()[0]
    print(f"[1/7] Kanji mnemonics updated: {mnemonic_updated}, meanings_ru cleaned: {meanings_updated} | N5+N4 total={n5_n4_total}, remaining dry={n5_n4_dry}")
    assert n5_n4_dry == 0, f"Found {n5_n4_dry} dry N5/N4 kanji mnemonics!"

    # 2. Upsert canonical kana lexemes (これ/それ/あれ + 17 modern kana headwords)
    inserted_kana = 0
    updated_kana = 0
    for expr, read, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch in CANONICAL_KANA_LEXEMES:
        existing = cur.execute(
            "SELECT id, freq_rank, pos FROM lexemes WHERE expression = ? AND reading = ? AND freq_rank <= 1000 LIMIT 1",
            (expr, read),
        ).fetchone()
        if existing:
            cur.execute(
                """
                UPDATE lexemes
                SET pos = ?, gloss_en = ?, gloss_ru = ?, freq_rank = ?, jlpt = ?, pitch_pattern = ?
                WHERE id = ?
                """,
                (pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch, existing[0]),
            )
            updated_kana += 1
        else:
            cur.execute(
                """
                INSERT INTO lexemes (expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (expr, read, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch),
            )
            inserted_kana += 1
    print(f"[2/7] Canonical kana lexemes: inserted={inserted_kana}, updated={updated_kana}")

    # 3. Fix mis-tagged JLPT N5 lexemes
    jlpt_fixed = 0
    for expr, read in JLPT_N5_FIXES:
        cur.execute(
            "UPDATE lexemes SET jlpt = 5 WHERE expression = ? AND reading = ?",
            (expr, read),
        )
        jlpt_fixed += cur.rowcount
    print(f"[3/7] JLPT N5 tags fixed: {jlpt_fixed} rows")

    # 4. Populate missing gloss_ru on top-ranked rows used in course packs
    gloss_fixed = 0
    for (expr, read), ru_gloss in MISSING_GLOSS_RU_FIXES.items():
        cur.execute(
            "UPDATE lexemes SET gloss_ru = ? WHERE expression = ? AND reading = ? AND (gloss_ru = '' OR gloss_ru IS NULL)",
            (ru_gloss, expr, read),
        )
        gloss_fixed += cur.rowcount
    print(f"[4/7] Empty gloss_ru rows populated: {gloss_fixed}")

    # 5. Update course_packs replacing ateji keys with canonical modern kana keys
    cp_replaced = 0
    for old_key, new_key in ATEJI_COURSE_PACK_REPLACEMENTS.items():
        rows = cur.execute(
            "SELECT lesson_id, sort_order FROM course_packs WHERE item_type = 'LEXEME' AND item_key = ?",
            (old_key,),
        ).fetchall()
        for lesson_id, sort_order in rows:
            cur.execute(
                "DELETE FROM course_packs WHERE lesson_id = ? AND item_type = 'LEXEME' AND item_key = ?",
                (lesson_id, old_key),
            )
            cur.execute(
                "INSERT OR IGNORE INTO course_packs (lesson_id, item_type, item_key, sort_order) VALUES (?, 'LEXEME', ?, ?)",
                (lesson_id, new_key, sort_order),
            )
            cp_replaced += 1
    print(f"[5/7] course_packs ateji keys replaced: {cp_replaced}")

    # 6. Fix 4 broken/weak grammar pattern_regex entries + n4_v_kata translation typo
    regex_fixed = 0
    for gid, pattern in GRAMMAR_REGEX_FIXES.items():
        cur.execute("UPDATE grammar_points SET pattern_regex = ? WHERE id = ?", (pattern, gid))
        regex_fixed += cur.rowcount

    row_vkata = cur.execute("SELECT examples_json FROM grammar_points WHERE id = 'n4_v_kata'").fetchone()
    typo_fixed = 0
    if row_vkata and "у мамы Юки" in row_vkata[0]:
        fixed_examples = row_vkata[0].replace("у мамы Юки", "у мамы Танаки")
        # Validate JSON integrity
        json.loads(fixed_examples)
        cur.execute("UPDATE grammar_points SET examples_json = ? WHERE id = 'n4_v_kata'", (fixed_examples,))
        typo_fixed = 1
    print(f"[6/7] Grammar regexes fixed: {regex_fixed}, n4_v_kata typo fixed: {typo_fixed}")

    # 7. Rebuild lexemes_fts, refresh metadata, analyze, integrity check
    cur.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES('rebuild')")
    lex_count = cur.execute("SELECT COUNT(*) FROM lexemes").fetchone()[0]
    now_iso = datetime.datetime.now(datetime.timezone.utc).isoformat()
    cur.execute("INSERT OR REPLACE INTO metadata(key, value) VALUES ('schema_version', '7')")
    cur.execute("INSERT OR REPLACE INTO metadata(key, value) VALUES ('lexeme_count', ?)", (str(lex_count),))
    cur.execute("INSERT OR REPLACE INTO metadata(key, value) VALUES ('built_at', ?)", (now_iso,))
    conn.commit()

    cur.execute("ANALYZE")
    conn.commit()
    integrity = cur.execute("PRAGMA integrity_check").fetchone()[0]
    assert integrity == "ok", f"SQLite integrity check failed: {integrity}"

    # Self-assertions on critical fixes
    for pron in ("これ", "それ", "あれ"):
        top = cur.execute(
            "SELECT pos, jlpt, gloss_ru FROM lexemes WHERE expression = ? AND reading = ? ORDER BY freq_rank ASC LIMIT 1",
            (pron, pron),
        ).fetchone()
        assert top and "pronoun" in top[0] and top[1] == 5, f"Pronoun check failed for {pron}: {top}"

    empty_cp_ru = cur.execute(
        """
        SELECT cp.lesson_id, cp.item_key
        FROM course_packs cp
        WHERE cp.item_type = 'LEXEME'
          AND COALESCE(
              (SELECT l.gloss_ru FROM lexemes l
               WHERE l.expression = substr(cp.item_key, 1, instr(cp.item_key, ':') - 1)
                 AND l.reading = substr(cp.item_key, instr(cp.item_key, ':') + 1)
               ORDER BY CASE WHEN l.gloss_ru != '' THEN 0 ELSE 1 END, l.freq_rank ASC
               LIMIT 1),
              ''
          ) = ''
        """
    ).fetchall()
    assert len(empty_cp_ru) == 0, f"Course pack lexemes still missing gloss_ru: {empty_cp_ru}"

    print(f"[7/7] Rebuilt FTS5, metadata schema_version=7, lexeme_count={lex_count}, integrity_check=ok, empty_cp_ru=0!")


def main() -> None:
    if not DB_GZ_PATH.exists():
        raise FileNotFoundError(f"Core DB archive not found: {DB_GZ_PATH}")

    print(f"Decompressing {DB_GZ_PATH} ...")
    with tempfile.NamedTemporaryFile(delete=False, suffix=".db") as tf:
        tmp_db_path = pathlib.Path(tf.name)
        with gzip.open(DB_GZ_PATH, "rb") as gz_in:
            while True:
                chunk = gz_in.read(1 << 20)
                if not chunk:
                    break
                tf.write(chunk)

    try:
        conn = sqlite3.connect(str(tmp_db_path))
        try:
            upgrade_db(conn)
        finally:
            conn.close()

        tmp_gz_path = DB_GZ_PATH.with_suffix(".gz.tmp")
        print(f"Re-compressing Schema v7 DB to {DB_GZ_PATH} ...")
        with open(tmp_db_path, "rb") as raw_in, gzip.open(tmp_gz_path, "wb", compresslevel=6) as gz_out:
            while True:
                chunk = raw_in.read(1 << 20)
                if not chunk:
                    break
                gz_out.write(chunk)

        os.replace(tmp_gz_path, DB_GZ_PATH)
        size_mb = DB_GZ_PATH.stat().st_size / (1024 * 1024)
        print(f"Done! {DB_GZ_PATH} ({size_mb:.2f} MB)")
    finally:
        if tmp_db_path.exists():
            tmp_db_path.unlink()


if __name__ == "__main__":
    main()

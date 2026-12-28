#!/usr/bin/env python3
"""
Tsumugi Core Offline Database Upgrader v3 -> v4 (GPL-3.0-or-later)

Upgrades an existing Schema v3 `tsumugi_core.db.gz` in-place to Schema v4 while preserving
100% of existing Tatoeba sentences, Tanaka word->sentence links, KanjiVG stroke vectors,
Grammar Encyclopedia rules, Guided Path units, and Starter/Aozora immersion texts.

Improvements applied deterministically from bundled open datasets (`JMdict.gz`, `kanjidic2.xml.gz`):
  1. Warodai markup cleanup in `lexemes.gloss_ru` (strips stray `{...}`, `[...]`, `1)`/`а)` sense
     markers, `((тж.) ...)` cross-reference tags, dangling colons/parentheses, and excess whitespace
     without deleting real Russian translations) + full FTS5 rebuild & optimize.
  2. Russian meanings for Joyo/JLPT kanji (`kanji.meanings_ru`) verified against `kanjidic2.xml.gz`
     `m_lang="ru"` and enriched offline from high-confidence `JMdict.gz` entries (single-kanji
     headwords, exact kunyomi inflections, and exact-gloss compound/EN->RU matches), plus refreshed
     auto-generated `kanji.mnemonic_ru` where previously falling back to English.
  3. Accurate JLPT N5-N1 calibration for both `kanji.jlpt` (official KANJIDIC2 JLPT + Joyo grade
     mapping) and `lexemes.jlpt` + `freq_rank` (strictly canonical modern spellings, excluding
     `sK`/`rK`/`oK`/`iK`/fullwidth-digit variants and archaic entries from JLPT buckets, elevating
     core `ichi1` everyday vocabulary over newspaper jargon, and aligning with Guided Path units).
"""

from __future__ import annotations

import argparse
import datetime
import gzip
import re
import shutil
import sqlite3
import sys
import tempfile
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(SCRIPT_DIR))
from curriculum_catalog import GUIDED_PATH_UNITS, KANJI_MNEMONICS  # noqa: E402

SCHEMA_VERSION = "4"

# Curated core vocabulary overrides (also mirrored in build_core_db.py)
CURATED_LEXEME_OVERRIDES: List[Tuple[str, str, str, int, int]] = [
    # (expression, reading, fallback_gloss_ru, freq_rank, jlpt)
    ("私", "わたし", "я", 18, 5),
    ("行く", "いく", "идти; ехать", 24, 5),
    ("見る", "みる", "смотреть; видеть", 29, 5),
    ("今日", "きょう", "сегодня", 45, 5),
    ("聞く", "きく", "слушать; слышать; спрашивать", 98, 5),
    ("話す", "はなす", "говорить; разговаривать", 148, 5),
    ("言葉", "ことば", "слово; язык", 160, 5),
    ("早い", "はやい", "ранний; быстрый", 165, 5),
    ("書く", "かく", "писать", 170, 5),
    ("水", "みず", "вода", 175, 5),
    ("読む", "よむ", "читать", 185, 5),
    ("朝", "あさ", "утро", 190, 5),
    ("食べる", "たべる", "есть; кушать", 198, 5),
    ("起きる", "おきる", "вставать; просыпаться", 280, 5),
    ("飲む", "のむ", "пить", 390, 5),
    ("天気", "てんき", "погода", 420, 5),
    ("勉強", "べんきょう", "учёба; изучение", 530, 5),
    ("電車", "でんしゃ", "поезд; электричка", 540, 5),
    ("日本語", "にほんご", "японский язык", 610, 5),
    ("公園", "こうえん", "парк", 680, 5),
    ("猫", "ねこ", "кошка; кот", 890, 5),
    ("散歩", "さんぽ", "прогулка", 1420, 5),
    ("辞書", "じしょ", "словарь", 1590, 5),
    ("喫茶店", "きっさてん", "кофейня; кафе", 2250, 5),
    ("小説", "しょうせつ", "роман; повесть", 920, 4),
    ("物語", "ものがたり", "история; рассказ", 910, 3),
    ("紡ぐ", "つむぐ", "прясть; сплетать слова и нити", 5300, 1),
    ("和紙", "わし", "васи (японская бумага)", 5600, 1),
    ("栞", "しおり", "закладка", 6200, 1),
]

# ---------- Warodai Russian Gloss Cleaner ----------

CROSSREF_START_RE = re.compile(r"^\s*(?:\((?:см|ср|ант)\.\)|(?:см|ср|ант)\.)(?:\s|$)", re.I)
WARODAI_XREF_PAREN_RE = re.compile(r"\(\((?:тж|тк|ср|см|ант)\.\)\s*[^()]*\)")
SENSE_NUM_RE = re.compile(r"(?:^|(?<=;\s)|(?<=;))\s*\d{1,2}\)\s*:?\s*")
SUBSENSE_LETTER_RE = re.compile(r"(?:^|(?<=[\s;:]))[а-ж]\)\s*:?\s*")
JP_CHAR_RE = re.compile(r"[ぁ-んァ-ン一-龯～]")
BAD_KE_INF = {
    "search-only kanji form",
    "rarely used kanji form",
    "word containing out-dated kanji or kanji usage",
    "word containing irregular kanji usage",
    "irregular okurigana usage",
    "ateji (phonetic) reading",
}
BAD_MISC_JLPT = {
    "archaic",
    "obsolete term",
    "obscure term",
    "historical term",
    "vulgar expression or word",
    "derogatory",
    "dated term",
    "rare term",
    "rude or X-rated term (not displayed in educational software)",
}
FULLWIDTH_OR_ASCII_DIGIT_RE = re.compile(r"[0-9０-９A-Za-zＡ-Ｚａ-ｚ]")
AFFIX_POS_ONLY = {"prefix", "suffix", "noun, used as a suffix", "noun, used as a prefix", "counter"}


def split_top_level_semicolons(s: str) -> List[str]:
    """Splits on `;` only at parenthesis depth 0 so explanatory parens are never torn apart."""
    parts: List[str] = []
    buf: List[str] = []
    depth = 0
    for ch in s:
        if ch == "(":
            depth += 1
            buf.append(ch)
        elif ch == ")":
            if depth > 0:
                depth -= 1
            buf.append(ch)
        elif ch == ";" and depth == 0:
            parts.append("".join(buf))
            buf.clear()
        else:
            buf.append(ch)
    if buf:
        parts.append("".join(buf))
    return parts


def balance_parens(s: str) -> str:
    """Balances parens: drops stray unmatched `)` and cleanly closes truncated trailing `(`."""
    out: List[str] = []
    open_indices: List[int] = []
    for ch in s:
        if ch == "(":
            open_indices.append(len(out))
            out.append(ch)
        elif ch == ")":
            if open_indices:
                open_indices.pop()
                out.append(ch)
        else:
            out.append(ch)
    if len(open_indices) == 1:
        # JMdict occasionally truncates long trailing parenthetical notes; close cleanly instead of leaving `(` dangling.
        out.append(")")
    else:
        for idx in reversed(open_indices):
            out[idx] = ""
    return "".join(out)


def flatten_nested_parens(s: str) -> str:
    out: List[str] = []
    depth = 0
    for ch in s:
        if ch == "(":
            depth += 1
            if depth == 1:
                out.append(ch)
        elif ch == ")":
            if depth == 1:
                out.append(ch)
            if depth > 0:
                depth -= 1
        else:
            out.append(ch)
    return "".join(out)


def clean_warodai_gloss(raw: str) -> str:
    """Cleanly strips Warodai dictionary markup from Russian glosses without dropping translations."""
    if not raw or not raw.strip():
        return ""
    s = raw.strip()

    # 1. Strip Warodai double-paren alternate-kanji / crossref tags before converting 【】 -> ()
    without_xref = WARODAI_XREF_PAREN_RE.sub("", s)
    if re.search(r"[А-Яа-яЁё]", without_xref):
        s = without_xref

    # 2. Convert fullwidth Japanese editorial brackets and strip Warodai [] and {}
    s = re.sub(r"【([^】]+)】", r" (\1)", s)
    s = s.replace("[", "").replace("]", "").replace("{", "").replace("}", "")

    # 3. Strip leading/stray colons and numbered/lettered sense markers BEFORE balancing parens!
    s = re.sub(r"^:\s*", "", s)
    s = re.sub(r";\s*:\s*", "; ", s)
    s = SENSE_NUM_RE.sub("", s)
    s = re.sub(r"^\s*\d{1,2}\)\s*:?\s*", "", s)
    s = re.sub(r"([;])\s*\d{1,2}\)\s*:?\s*", r"\1 ", s)
    s = re.sub(r":\s*(?=～)", " ", s)
    s = SUBSENSE_LETTER_RE.sub("", s)

    # 4. Balance unmatched parens & flatten Warodai nested ((...)) into clean single (...)
    s = balance_parens(s)
    s = flatten_nested_parens(s)
    s = re.sub(r"\(\s*\)", "", s)

    # 5. Split on top-level semicolons; drop pure (ср.)/(см.)/(ант.) cross-refs if Russian senses exist
    parts = [p.strip(" \t\r\n;:") for p in split_top_level_semicolons(s)]
    parts = [p for p in parts if p]
    non_xref = [p for p in parts if not CROSSREF_START_RE.match(p)]
    if non_xref and any(re.search(r"[А-Яа-яЁё]", p) for p in non_xref):
        parts = non_xref
    else:
        parts = [re.sub(r"^\((см|ср|ант)\.\)\s*", r"\1. ", p) for p in parts]

    dedup: List[str] = []
    seen: Set[str] = set()
    for p in parts:
        p = balance_parens(p)
        p = flatten_nested_parens(p)
        p = re.sub(r"\(\s*\)", "", p)
        p = re.sub(r"\s{2,}", " ", p)
        p = re.sub(r"\s+([,.;:!?])", r"\1", p)
        p = re.sub(r"\(\s+", "(", p)
        p = re.sub(r"\s+\)", ")", p)
        p = p.strip(" ;:")
        if not p:
            continue
        key = p.lower()
        if key not in seen:
            seen.add(key)
            dedup.append(p)

    res = "; ".join(dedup).strip()
    if not res:
        res = balance_parens(
            re.sub(
                r"\s{2,}", " ", raw.replace("{", "").replace("}", "").replace("[", "").replace("]", "")
            ).strip()
        )
    return res


def concise_ru_meaning(clean_ru: str, max_items: int = 3) -> str:
    """Extracts up to `max_items` crisp Russian primary meanings suitable for kanji cards."""
    if not clean_ru:
        return ""
    items: List[str] = []
    seen: Set[str] = set()
    for seg in split_top_level_semicolons(clean_ru):
        seg = seg.strip()
        if not seg:
            continue
        if JP_CHAR_RE.search(seg):
            continue
        if CROSSREF_START_RE.match(seg):
            continue
        # Strip leading grammatical/domain tags like (перен.), (уст.), (бот.)
        seg_clean = re.sub(r"^(?:\([^)]{1,32}\)\s*)+", "", seg).strip()
        if len(seg_clean) > 36:
            seg_clean = re.sub(r"\s*\([^)]*\)$", "", seg_clean).strip()
        # Skip proper-noun / capitalized place-name descriptions like "Тюо (бывш. р-ны...)"
        if seg_clean and seg_clean[0].isupper() and not seg_clean.isupper() and len(items) > 0:
            continue
        if not seg_clean or not re.search(r"[А-Яа-яЁё]", seg_clean):
            continue
        if len(seg_clean) > 48:
            seg_clean = seg_clean.split(",")[0].strip()
        if not seg_clean or len(seg_clean) > 48:
            continue
        # Drop ellipsis-only affix glosses like "дешевле на…"
        if seg_clean.endswith("…") and len(seg_clean) < 16:
            continue
        key = seg_clean.lower()
        if key not in seen:
            seen.add(key)
            items.append(seg_clean)
            if len(items) >= max_items:
                break
    return "; ".join(items)


def en_meaning_tokens(s: str) -> Set[str]:
    toks: Set[str] = set()
    stop = {"the", "and", "for", "with", "one", "etc", "esp", "from", "into", "out", "off", "over", "used"}
    for part in re.split(r"[;,/]", s.lower()):
        part = re.sub(r"\([^)]*\)", "", part).strip()
        part = re.sub(r"^to\s+", "", part)
        for w in re.findall(r"[a-z]{3,}", part):
            if w not in stop:
                toks.add(w)
    return toks


def exact_en_phrases(s: str) -> Set[str]:
    phrases: Set[str] = set()
    for part in s.split(";"):
        p = re.sub(r"\([^)]*\)", "", part).strip().lower()
        p_bare = re.sub(r"^to\s+", "", p).strip()
        for cand in (p, p_bare):
            if 3 <= len(cand) <= 28:
                phrases.add(cand)
    return phrases


def compute_kanji_jlpt(old_jlpt: int, grade: int, freq: int) -> int:
    """
    Accurate modern JLPT N5-N1 mapping from official KANJIDIC2 old JLPT (4..1) + Joyo school grade:
      - old JLPT 4 -> N5 (103 kanji)
      - old JLPT 3 -> N4 (181 kanji)
      - old JLPT 2 -> split cleanly by school grade: Grade 1-4 (or Grade 5 freq <= 400) -> N3, rest -> N2
      - old JLPT 1 -> N1
      - Remaining Joyo without old JLPT tag: Grade 1->N5, Grade 2->N4, Grade 3-4->N3, Grade 5-6->N2, Grade 8->N1
    """
    if old_jlpt == 4:
        return 5
    if old_jlpt == 3:
        return 4
    if old_jlpt == 2:
        if grade in (1, 2, 3, 4) or (grade == 5 and freq <= 400):
            return 3
        return 2
    if old_jlpt == 1:
        return 1
    if grade == 1:
        return 5
    if grade == 2:
        return 4
    if grade in (3, 4):
        return 3
    if grade in (5, 6):
        return 2
    if grade == 8:
        return 1
    return 0


def parse_kanjidic_metadata(
    kanjidic_gz: Path,
) -> Tuple[Dict[str, Tuple[int, int, int, str, str, str]], int]:
    """Reads official KANJIDIC2 grade, old_jlpt, freq, kunyomi, meanings_en, meanings_ru (if any)."""
    info: Dict[str, Tuple[int, int, int, str, str, str]] = {}
    native_ru_count = 0
    with gzip.open(kanjidic_gz, "rb") as gz:
        for _, elem in ET.iterparse(gz, events=("end",)):
            if elem.tag != "character":
                continue
            lit = elem.findtext("./literal")
            if not lit:
                elem.clear()
                continue
            g_t = elem.findtext("./misc/grade") or "0"
            j_t = elem.findtext("./misc/jlpt") or "0"
            f_t = elem.findtext("./misc/freq") or "999999"
            grade = int(g_t) if g_t.isdigit() else 0
            old_jlpt = int(j_t) if j_t.isdigit() else 0
            freq = int(f_t) if f_t.isdigit() else 999999

            kuns: List[str] = []
            for r in elem.findall("./reading_meaning/rmgroup/reading"):
                if r.attrib.get("r_type") == "ja_kun" and r.text:
                    kuns.append(r.text)

            m_en: List[str] = []
            m_ru: List[str] = []
            for m in elem.findall("./reading_meaning/rmgroup/meaning"):
                if not m.text:
                    continue
                lang = m.attrib.get("m_lang", "en")
                if lang == "en":
                    m_en.append(m.text)
                elif lang == "ru":
                    m_ru.append(m.text)
            if m_ru:
                native_ru_count += 1

            info[lit] = (grade, old_jlpt, freq, ",".join(kuns), "; ".join(m_en[:6]), "; ".join(m_ru[:6]))
            elem.clear()
    return info, native_ru_count


def parse_jmdict_for_v4(
    jmdict_gz: Path,
    kanji_jlpt_map: Dict[str, int],
) -> Tuple[
    Dict[Tuple[str, str], Tuple[int, int]],  # (expr, read) -> (freq_rank, jlpt)
    Dict[str, List[Tuple[int, int, int, int, str, str]]],  # 1-char kanji -> [(is_affix, is_adv, freq, keb_idx, en, ru)]
    Dict[Tuple[str, str], List[Tuple[int, int, int, int, str, str]]],  # (expr, read) -> [...]
    Dict[str, List[Tuple[int, Set[str], str]]],  # kanji char -> [(freq, primary_en_phrases, concise_ru)]
    Dict[str, List[Tuple[int, int, str]]],  # primary_en_phrase -> [(freq, n_en, concise_ru)]
]:
    """Single streaming pass over JMdict.gz collecting both JLPT calibration & kanji Russian enrichment data."""
    print("[v4] Streaming JMdict.gz for canonical JLPT calibration & kanji Russian gloss index...")

    lexeme_meta: Dict[Tuple[str, str], Tuple[int, int]] = {}
    jmd_1char: Dict[str, List[Tuple[int, int, int, int, str, str]]] = {}
    jmd_er: Dict[Tuple[str, str], List[Tuple[int, int, int, int, str, str]]] = {}
    jmd_comp_by_kanji: Dict[str, List[Tuple[int, Set[str], str]]] = {}
    en_exact_ru: Dict[str, List[Tuple[int, int, str]]] = {}

    with gzip.open(jmdict_gz, "rb") as gz:
        for _, elem in ET.iterparse(gz, events=("end",)):
            if elem.tag != "entry":
                continue

            k_elems = elem.findall("./k_ele")
            r_elems = elem.findall("./r_ele")
            rebs = [r.findtext("./reb") for r in r_elems]
            rebs = [r for r in rebs if r]
            if not rebs:
                elem.clear()
                continue
            primary_read = rebs[0]

            kebs_info: List[Tuple[str, Set[str], Set[str]]] = []
            for ke in k_elems:
                keb = ke.findtext("./keb")
                if not keb:
                    continue
                infs = {x.text for x in ke.findall("./ke_inf") if x.text}
                pris = {x.text for x in ke.findall("./ke_pri") if x.text}
                kebs_info.append((keb, infs, pris))

            all_pris: Set[str] = set()
            for _, _, pris in kebs_info:
                all_pris |= pris
            for re_el in r_elems:
                for p in re_el.findall("./re_pri"):
                    if p.text:
                        all_pris.add(p.text)

            has_i1 = "ichi1" in all_pris
            has_i2 = "ichi2" in all_pris
            has_n1 = "news1" in all_pris
            has_n2 = "news2" in all_pris
            has_s1 = "spec1" in all_pris
            has_s2 = "spec2" in all_pris
            nfs = [int(p[2:]) for p in all_pris if p.startswith("nf") and p[2:].isdigit()]
            min_nf = min(nfs) if nfs else 999

            # Refined frequency rank: everyday ichi1 ranks cleanly ahead of newspaper-only news1
            if has_i1 and min_nf <= 48:
                base_freq = min_nf * 350
            elif has_i1:
                base_freq = 4500
            elif has_s1 and min_nf <= 48:
                base_freq = min(min_nf * 450 + 500, 7500)
            elif has_s1:
                base_freq = 7500
            elif has_n1 and min_nf <= 48:
                base_freq = min_nf * 550 + 3000
            elif has_n1:
                base_freq = 12000
            elif has_i2:
                base_freq = min(min_nf * 500 + 6000, 18000) if min_nf <= 48 else 18000
            elif has_s2:
                base_freq = min(min_nf * 550 + 8000, 22000) if min_nf <= 48 else 22000
            elif has_n2 and min_nf <= 48:
                base_freq = min_nf * 600 + 8000
            elif has_n2:
                base_freq = 28000
            elif min_nf <= 48:
                base_freq = min_nf * 600 + 10000
            else:
                base_freq = 999999

            senses = elem.findall("./sense")
            first_miscs = {m.text for m in senses[0].findall("./misc") if m.text} if senses else set()
            is_uk = "word usually written using kana alone" in first_miscs
            is_bad_misc = bool(first_miscs & BAD_MISC_JLPT)

            pos_list: List[str] = []
            gloss_en: List[str] = []
            primary_gloss_en: List[str] = []
            gloss_ru: List[str] = []
            for s_idx, s in enumerate(senses):
                for p in s.findall("./pos"):
                    if p.text and p.text not in pos_list:
                        pos_list.append(p.text)
                for g in s.findall("./gloss"):
                    if not g.text:
                        continue
                    lang = g.attrib.get("{http://www.w3.org/XML/1998/namespace}lang", "eng")
                    if lang == "eng":
                        if s_idx == 0 and len(primary_gloss_en) < 4:
                            primary_gloss_en.append(g.text)
                        if len(gloss_en) < 6:
                            gloss_en.append(g.text)
                    elif lang == "rus" and len(gloss_ru) < 6:
                        gloss_ru.append(g.text)

            is_affix = 1 if (pos_list and all(p in AFFIX_POS_ONLY for p in pos_list)) else 0
            is_adv_only = 1 if (pos_list and all("adverb" in p for p in pos_list)) else 0

            # Pick the SINGLE canonical primary kanji spelling (first keb without bad ke_inf or digits)
            primary_keb: Optional[str] = None
            for keb, infs, _ in kebs_info:
                if not (infs & BAD_KE_INF) and not FULLWIDTH_OR_ASCII_DIGIT_RE.search(keb):
                    primary_keb = keb
                    break

            target_kebs = kebs_info[:2] if kebs_info else [(primary_read, set(), all_pris)]
            # For `uk` entries where every keb is tagged rK/oK (e.g. 迚も [とても]), the stored lexeme row is target_kebs[0].
            if primary_keb is not None:
                canonical_expr = primary_keb
            elif is_uk and target_kebs:
                canonical_expr = target_kebs[0][0]
            else:
                canonical_expr = primary_read

            kanji_chars = [c for c in canonical_expr if 0x4E00 <= ord(c) <= 0x9FFF]
            if is_uk or not kanji_chars:
                min_kanji_jlpt = 5
            else:
                lvls = [kanji_jlpt_map.get(c, 0) for c in kanji_chars]
                min_kanji_jlpt = min(lvls) if lvls else 0

            canonical_jlpt = 0
            if (
                not is_bad_misc
                and not FULLWIDTH_OR_ASCII_DIGIT_RE.search(canonical_expr)
                and (gloss_en or gloss_ru)
                and not is_affix
            ):
                if has_i1:
                    if (
                        (min_kanji_jlpt == 5 and (min_nf <= 14 or (min_nf == 999 and len(canonical_expr) <= 3)))
                        or (is_uk and (min_nf <= 10 or (min_nf == 999 and len(primary_read) <= 4)))
                    ):
                        canonical_jlpt = 5
                    elif (
                        (min_kanji_jlpt >= 4 and (min_nf <= 24 or min_nf == 999))
                        or (is_uk and min_nf <= 22)
                    ):
                        canonical_jlpt = 4
                    elif (
                        (min_kanji_jlpt >= 3 and (min_nf <= 36 or min_nf == 999))
                        or (min_kanji_jlpt == 2 and min_nf <= 12)
                        or is_uk
                    ):
                        canonical_jlpt = 3
                    elif min_kanji_jlpt >= 1:
                        canonical_jlpt = 2
                elif has_s1 or has_n1:
                    if min_kanji_jlpt >= 4 and min_nf <= 8:
                        canonical_jlpt = 3
                    elif min_kanji_jlpt >= 2 and min_nf <= 22:
                        canonical_jlpt = 2
                    elif min_kanji_jlpt >= 1 and min_nf <= 40:
                        canonical_jlpt = 1
                elif has_i2 or has_s2 or (has_n2 and min_nf <= 36):
                    if min_kanji_jlpt >= 1:
                        canonical_jlpt = 1

            # Record per-(expr, read) freq_rank and jlpt: ONLY the canonical target gets jlpt > 0!
            for idx_k, (expr, infs, _) in enumerate(target_kebs):
                is_variant_bad = (
                    (bool(infs & BAD_KE_INF) and not (is_uk and primary_keb is None and idx_k == 0))
                    or bool(FULLWIDTH_OR_ASCII_DIGIT_RE.search(expr))
                )
                is_canonical_target = (expr == canonical_expr) and not is_variant_bad and (
                    idx_k == 0 or primary_keb == expr
                )
                row_freq = base_freq if is_canonical_target else (
                    base_freq + 50000 if base_freq < 900000 else base_freq
                )
                row_jlpt = canonical_jlpt if is_canonical_target else 0

                key = (expr, primary_read)
                prev = lexeme_meta.get(key)
                if prev is None or (row_freq < prev[0]) or (row_freq == prev[0] and row_jlpt > prev[1]):
                    lexeme_meta[key] = (row_freq, row_jlpt)

            # Build Russian kanji enrichment indices from cleaned JMdict rus glosses (primary sense EN for Pass 3!)
            if gloss_ru and not is_bad_misc:
                clean_ru = clean_warodai_gloss("; ".join(gloss_ru))
                concise = concise_ru_meaning(clean_ru)
                if concise:
                    en_joined = "; ".join(gloss_en)
                    prim_en_phr = exact_en_phrases("; ".join(primary_gloss_en))
                    for idx_k, (keb, infs, _) in enumerate(kebs_info):
                        if infs & {"search-only kanji form", "word containing out-dated kanji or kanji usage"}:
                            continue
                        if len(keb) == 1:
                            jmd_1char.setdefault(keb, []).append(
                                (is_affix, is_adv_only, base_freq, idx_k, en_joined, concise)
                            )
                        for r in rebs[:2]:
                            jmd_er.setdefault((keb, r), []).append(
                                (is_affix, is_adv_only, base_freq, idx_k, en_joined, concise)
                            )
                        if base_freq <= 30000 and 1 <= len(keb) <= 3 and prim_en_phr and not is_affix:
                            for ch in set(keb):
                                if 0x4E00 <= ord(ch) <= 0x9FFF:
                                    jmd_comp_by_kanji.setdefault(ch, []).append((base_freq, prim_en_phr, concise))
                    if base_freq <= 30000 and prim_en_phr and not is_affix:
                        for phr in prim_en_phr:
                            if " " not in phr:
                                en_exact_ru.setdefault(phr, []).append((base_freq, len(primary_gloss_en), concise))

            elem.clear()

    return lexeme_meta, jmd_1char, jmd_er, jmd_comp_by_kanji, en_exact_ru


def resolve_kanji_ru_meaning(
    lit: str,
    kunyomi: str,
    meanings_en: str,
    native_ru: str,
    jmd_1char: Dict[str, List[Tuple[int, int, int, int, str, str]]],
    jmd_er: Dict[Tuple[str, str], List[Tuple[int, int, int, int, str, str]]],
    jmd_comp_by_kanji: Dict[str, List[Tuple[int, Set[str], str]]],
    en_exact_ru: Dict[str, List[Tuple[int, int, str]]],
) -> str:
    """Computes concise Russian meanings for a kanji strictly from KANJIDIC2 + JMdict."""
    if native_ru:
        return native_ru
    if not meanings_en:
        return ""

    target_words = en_meaning_tokens(meanings_en)
    target_phrases = exact_en_phrases(meanings_en)
    head_en_phrases = exact_en_phrases(meanings_en.split(";")[0])

    # Pass 1+2 unified pool: exact 1-char JMdict headwords + exact kunyomi inflected words
    direct_cands: List[Tuple[int, int, int, int, str, str]] = []
    direct_cands.extend(jmd_1char.get(lit, []))
    for k in kunyomi.split(","):
        k = k.strip().lstrip("-").rstrip("-")
        if not k:
            continue
        if "." in k:
            stem, oku = k.split(".", 1)
            direct_cands.extend(jmd_er.get((lit + oku, stem + oku), []))
        else:
            direct_cands.extend(jmd_er.get((lit, k), []))

    if direct_cands:
        def direct_score(item: Tuple[int, int, int, int, str, str]) -> Tuple[int, int, int, int, int, int, int]:
            is_affix, is_adv, freq, keb_idx, en_j, _ = item
            cand_phrases = exact_en_phrases(en_j)
            cand_head = exact_en_phrases(en_j.split(";")[0])
            head_match = 1 if (head_en_phrases & cand_head) else 0
            exact_hits = len(target_phrases & cand_phrases)
            tok_hits = len(target_words & en_meaning_tokens(en_j))
            return (is_affix, -head_match, -exact_hits, is_adv, -tok_hits, freq, keb_idx)

        best = min(direct_cands, key=direct_score)
        best_exact = len(target_phrases & exact_en_phrases(best[4]))
        best_tok = len(target_words & en_meaning_tokens(best[4]))
        if best[0] == 0 or best_exact > 0 or best_tok > 0:
            return best[5]

    # Pass 3a: compound JMdict word containing `lit` whose primary English gloss equals one of `meanings_en`
    comp_hits: List[Tuple[int, int, str]] = []
    for freq, phr_set, concise in jmd_comp_by_kanji.get(lit, []):
        exact_ov = len(target_phrases & phr_set)
        if exact_ov > 0:
            comp_hits.append((-exact_ov, freq, concise))
    if comp_hits:
        comp_hits.sort()
        return comp_hits[0][2]

    # Pass 3b: exact single-word primary English gloss bridge from high-frequency JMdict entries
    for m in meanings_en.split(";"):
        p = re.sub(r"\([^)]*\)", "", m).strip().lower()
        p_bare = re.sub(r"^to\s+", "", p).strip()
        for key in (p, p_bare):
            if key in en_exact_ru:
                return min(en_exact_ru[key], key=lambda x: (x[0], x[1]))[2]

    # Fallback: if direct_cands only had an affix entry, still return it
    if direct_cands:
        return min(direct_cands, key=lambda x: (x[2], x[3]))[5]

    return ""


def collect_guided_path_word_targets() -> Dict[str, int]:
    """Maps Guided Path target_words to their stage JLPT level (keeping easiest/highest level if repeated)."""
    word_jlpt: Dict[str, int] = {}
    for unit in GUIDED_PATH_UNITS:
        jlpt = unit[3]
        target_words = unit[11]
        for raw_w in target_words.split(","):
            w = raw_w.strip()
            if not w:
                continue
            prev = word_jlpt.get(w, 0)
            if jlpt > prev:
                word_jlpt[w] = jlpt
    return word_jlpt


def upgrade_db_v4(
    src_gz: Path,
    out_gz: Path,
    cache_dir: Path,
) -> Dict[str, object]:
    jmdict_gz = cache_dir / "JMdict.gz"
    kanjidic_gz = cache_dir / "kanjidic2.xml.gz"
    if not jmdict_gz.exists() or not kanjidic_gz.exists():
        raise FileNotFoundError(f"Required cache files missing in {cache_dir}: JMdict.gz & kanjidic2.xml.gz")

    with tempfile.TemporaryDirectory(prefix="tsumugi_v4_") as tmp_dir:
        work_db = Path(tmp_dir) / "tsumugi_core_v4.db"
        print(f"[v4] Unpacking {src_gz} -> {work_db}...")
        with gzip.open(src_gz, "rb") as fin, open(work_db, "wb") as fout:
            shutil.copyfileobj(fin, fout)

        conn = sqlite3.connect(str(work_db))
        conn.execute("PRAGMA journal_mode = OFF")
        conn.execute("PRAGMA synchronous = OFF")
        conn.execute("PRAGMA temp_store = MEMORY")

        # Snapshot BEFORE metrics
        before_tables = {
            t: conn.execute(f'SELECT COUNT(*) FROM "{t}"').fetchone()[0]
            for (t,) in conn.execute(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'lexemes_fts%' AND name != 'sqlite_sequence'"
            ).fetchall()
        }
        before_kanji_jlpt = dict(conn.execute("SELECT jlpt, COUNT(*) FROM kanji GROUP BY jlpt").fetchall())
        before_lex_jlpt = dict(conn.execute("SELECT jlpt, COUNT(*) FROM lexemes GROUP BY jlpt").fetchall())
        before_joyo_ru = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE grade IN (1,2,3,4,5,6,8) AND meanings_ru != ''"
        ).fetchone()[0]
        before_joyo_tot = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE grade IN (1,2,3,4,5,6,8)"
        ).fetchone()[0]
        before_union_ru = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE (grade IN (1,2,3,4,5,6,8) OR jlpt IN (1,2,3,4,5)) AND meanings_ru != ''"
        ).fetchone()[0]
        before_union_tot = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE grade IN (1,2,3,4,5,6,8) OR jlpt IN (1,2,3,4,5)"
        ).fetchone()[0]

        # 1. Read KANJIDIC2 official metadata & compute accurate Kanji JLPT
        print("[v4] Parsing KANJIDIC2 official grades, JLPT & readings...")
        kanjidic_info, native_ru_count = parse_kanjidic_metadata(kanjidic_gz)
        kanji_jlpt_map: Dict[str, int] = {}
        for lit, (grade, old_jlpt, freq, _, _, _) in kanjidic_info.items():
            lvl = compute_kanji_jlpt(old_jlpt, grade, freq)
            if lvl > 0:
                kanji_jlpt_map[lit] = lvl

        # 2. Stream JMdict.gz once for JLPT/freq calibration + kanji Russian enrichment
        lexeme_meta, jmd_1char, jmd_er, jmd_comp_by_kanji, en_exact_ru = parse_jmdict_for_v4(
            jmdict_gz, kanji_jlpt_map
        )

        # 3. Clean Warodai markup in lexemes.gloss_ru & apply recalibrated jlpt + freq_rank
        print("[v4] Cleaning Warodai markup in lexemes.gloss_ru and calibrating lexemes.jlpt...")
        warodai_cleaned = 0
        warodai_emptied = 0
        lex_updates: List[Tuple[str, int, int, int]] = []
        for row_id, expr, read, old_ru, old_freq, old_jlpt in conn.execute(
            "SELECT id, expression, reading, gloss_ru, freq_rank, jlpt FROM lexemes"
        ).fetchall():
            new_ru = clean_warodai_gloss(old_ru) if old_ru else ""
            if old_ru and not new_ru:
                warodai_emptied += 1
                new_ru = old_ru
            if new_ru != old_ru:
                warodai_cleaned += 1

            meta = lexeme_meta.get((expr, read))
            if meta is not None:
                new_freq, new_jlpt = meta
            else:
                new_freq, new_jlpt = old_freq, 0

            if new_ru != old_ru or new_freq != old_freq or new_jlpt != old_jlpt:
                lex_updates.append((new_ru, new_freq, new_jlpt, row_id))

        conn.executemany(
            "UPDATE lexemes SET gloss_ru = ?, freq_rank = ?, jlpt = ? WHERE id = ?",
            lex_updates,
        )
        print(f"[v4] Updated {len(lex_updates)} lexeme rows ({warodai_cleaned} Warodai gloss_ru cleaned, {warodai_emptied} emptied).")

        # 4. Align Guided Path target words & CURATED_LEXEME_OVERRIDES strictly onto canonical rows
        guided_targets = collect_guided_path_word_targets()
        for word, target_jlpt in guided_targets.items():
            row = conn.execute(
                """
                SELECT id, freq_rank FROM lexemes
                WHERE expression = ? OR reading = ?
                ORDER BY CASE WHEN expression = ? THEN 0 ELSE 1 END,
                         CASE WHEN gloss_ru != '' THEN 0 ELSE 1 END,
                         freq_rank ASC
                LIMIT 1
                """,
                (word, word, word),
            ).fetchone()
            if row is not None:
                rid, rfreq = row
                target_freq = min(rfreq, 2200 if target_jlpt == 5 else (4200 if target_jlpt == 4 else rfreq))
                conn.execute(
                    "UPDATE lexemes SET jlpt = ?, freq_rank = ? WHERE id = ?",
                    (target_jlpt, target_freq, rid),
                )

        for expr, read, ru_fallback, target_freq, target_jlpt in CURATED_LEXEME_OVERRIDES:
            conn.execute(
                """
                UPDATE lexemes
                SET gloss_ru = CASE WHEN gloss_ru = '' THEN ? ELSE gloss_ru END,
                    jlpt = ?,
                    freq_rank = MIN(freq_rank, ?)
                WHERE expression = ? AND reading = ?
                """,
                (ru_fallback, target_jlpt, target_freq, expr, read),
            )

        # 5. Update kanji.jlpt, enrich kanji.meanings_ru, and refresh auto-generated kanji.mnemonic_ru
        print("[v4] Updating kanji.jlpt & enriching kanji.meanings_ru from KANJIDIC2 + JMdict...")
        kanji_rows = conn.execute(
            "SELECT literal, grade, jlpt, freq, kunyomi, meanings_en, meanings_ru, prereq_kanji, mnemonic_ru FROM kanji"
        ).fetchall()

        new_ru_by_lit: Dict[str, str] = {}
        new_jlpt_by_lit: Dict[str, int] = {}
        en_head_by_lit: Dict[str, str] = {}
        for lit, grade, old_jlpt_col, freq, kun, m_en, old_m_ru, prereqs, old_mn_ru in kanji_rows:
            kinfo = kanjidic_info.get(lit)
            if kinfo is not None:
                k_grade, k_old_jlpt, k_freq, k_kun, k_en, k_native_ru = kinfo
                lvl = compute_kanji_jlpt(k_old_jlpt, k_grade, k_freq)
                resolved_kun = k_kun or kun
                resolved_en = k_en or m_en
            else:
                lvl = old_jlpt_col
                k_native_ru = ""
                resolved_kun = kun
                resolved_en = m_en
            new_jlpt_by_lit[lit] = lvl
            en_head_by_lit[lit] = resolved_en.split(";")[0].strip() if resolved_en else ""

            if old_m_ru.strip():
                resolved_ru = old_m_ru.strip()
            else:
                resolved_ru = resolve_kanji_ru_meaning(
                    lit=lit,
                    kunyomi=resolved_kun,
                    meanings_en=resolved_en,
                    native_ru=k_native_ru,
                    jmd_1char=jmd_1char,
                    jmd_er=jmd_er,
                    jmd_comp_by_kanji=jmd_comp_by_kanji,
                    en_exact_ru=en_exact_ru,
                )
            new_ru_by_lit[lit] = resolved_ru

        kanji_updates: List[Tuple[int, str, str, str]] = []
        for lit, grade, old_jlpt_col, freq, kun, m_en, old_m_ru, prereqs, old_mn_ru in kanji_rows:
            lvl = new_jlpt_by_lit[lit]
            m_ru = new_ru_by_lit[lit]
            mn_ru = old_mn_ru
            if lit not in KANJI_MNEMONICS and prereqs and old_mn_ru.startswith("Состоит из "):
                comp_list = [c for c in prereqs.split(",") if c][:3]
                parts_ru = [
                    f"{c} ({(new_ru_by_lit.get(c, '').split(';')[0].strip()) or en_head_by_lit.get(c) or 'ключ'})"
                    for c in comp_list
                ]
                head_ru = m_ru.split(";")[0].strip() if m_ru else (en_head_by_lit.get(lit) or "значение")
                mn_ru = f"Состоит из {' + '.join(parts_ru)} → {head_ru}."
            kanji_updates.append((lvl, m_ru, mn_ru, lit))

        conn.executemany(
            "UPDATE kanji SET jlpt = ?, meanings_ru = ?, mnemonic_ru = ? WHERE literal = ?",
            kanji_updates,
        )

        # 6. Rebuild & optimize FTS5 index so search stays 100% consistent with cleaned gloss_ru
        print("[v4] Rebuilding & optimizing lexemes_fts FTS5 index...")
        conn.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES('rebuild')")
        conn.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES('optimize')")

        # 7. Update metadata to Schema v4
        now_iso = datetime.datetime.now(datetime.timezone.utc).isoformat()
        conn.execute("INSERT OR REPLACE INTO metadata(key, value) VALUES ('schema_version', ?)", (SCHEMA_VERSION,))
        conn.execute("INSERT OR REPLACE INTO metadata(key, value) VALUES ('built_at', ?)", (now_iso,))
        conn.commit()

        print("[v4] Running ANALYZE, VACUUM, and PRAGMA integrity_check...")
        conn.execute("ANALYZE")
        conn.commit()
        conn.execute("VACUUM")
        conn.commit()

        integrity = conn.execute("PRAGMA integrity_check").fetchall()
        if integrity != [("ok",)]:
            raise RuntimeError(f"SQLite integrity check failed: {integrity}")

        # Verify FTS5 queries work cleanly
        fts_test_ru = conn.execute(
            """
            SELECT l.expression, l.gloss_ru
            FROM lexemes_fts f JOIN lexemes l ON l.id = f.rowid
            WHERE lexemes_fts MATCH '"погода"*'
            ORDER BY l.freq_rank ASC LIMIT 3
            """
        ).fetchall()
        fts_test_jp = conn.execute(
            """
            SELECT l.expression, l.gloss_ru
            FROM lexemes_fts f JOIN lexemes l ON l.id = f.rowid
            WHERE lexemes_fts MATCH '"学校"*'
            ORDER BY l.freq_rank ASC LIMIT 3
            """
        ).fetchall()
        if not fts_test_ru or not fts_test_jp:
            raise RuntimeError(f"FTS5 verification failed: ru={fts_test_ru}, jp={fts_test_jp}")

        # Snapshot AFTER metrics
        after_tables = {
            t: conn.execute(f'SELECT COUNT(*) FROM "{t}"').fetchone()[0]
            for (t,) in conn.execute(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'lexemes_fts%' AND name != 'sqlite_sequence'"
            ).fetchall()
        }
        after_kanji_jlpt = dict(conn.execute("SELECT jlpt, COUNT(*) FROM kanji GROUP BY jlpt").fetchall())
        after_lex_jlpt = dict(conn.execute("SELECT jlpt, COUNT(*) FROM lexemes GROUP BY jlpt").fetchall())
        after_joyo_ru = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE grade IN (1,2,3,4,5,6,8) AND meanings_ru != ''"
        ).fetchone()[0]
        after_union_ru = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE (grade IN (1,2,3,4,5,6,8) OR jlpt IN (1,2,3,4,5)) AND meanings_ru != ''"
        ).fetchone()[0]
        after_union_tot = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE grade IN (1,2,3,4,5,6,8) OR jlpt IN (1,2,3,4,5)"
        ).fetchone()[0]
        after_all_kanji_ru = conn.execute(
            "SELECT COUNT(*) FROM kanji WHERE meanings_ru != ''"
        ).fetchone()[0]

        # Verify zero preserved-table loss
        for preserved in ("sentences", "word_sentences", "kanji_strokes", "grammar_points", "starter_texts", "learning_units", "lexemes", "kanji"):
            if before_tables.get(preserved) != after_tables.get(preserved):
                raise RuntimeError(
                    f"Row count mismatch on preserved table {preserved}: "
                    f"before={before_tables.get(preserved)} after={after_tables.get(preserved)}"
                )

        conn.close()

        # Atomic gzip write to out_gz
        out_gz.parent.mkdir(parents=True, exist_ok=True)
        tmp_gz = out_gz.with_suffix(out_gz.suffix + ".tmp")
        print(f"[v4] Compressing {work_db} -> {out_gz}...")
        with open(work_db, "rb") as fin, gzip.open(tmp_gz, "wb", compresslevel=6) as fout:
            shutil.copyfileobj(fin, fout)
        tmp_gz.replace(out_gz)

        return {
            "before_tables": before_tables,
            "after_tables": after_tables,
            "warodai_cleaned": warodai_cleaned,
            "warodai_emptied": warodai_emptied,
            "kanjidic_native_ru": native_ru_count,
            "joyo_ru_before": (before_joyo_ru, before_joyo_tot),
            "joyo_ru_after": (after_joyo_ru, before_joyo_tot),
            "union_ru_before": (before_union_ru, before_union_tot),
            "union_ru_after": (after_union_ru, after_union_tot),
            "all_kanji_ru_after": after_all_kanji_ru,
            "kanji_jlpt_before": before_kanji_jlpt,
            "kanji_jlpt_after": after_kanji_jlpt,
            "lex_jlpt_before": before_lex_jlpt,
            "lex_jlpt_after": after_lex_jlpt,
            "out_gz_bytes": out_gz.stat().st_size,
            "fts_test_ru": fts_test_ru,
            "fts_test_jp": fts_test_jp,
        }


def main() -> int:
    parser = argparse.ArgumentParser(description="Upgrade Tsumugi offline SQLite DB from v3 to v4")
    parser.add_argument("--src", default="app/src/main/assets/tsumugi_core.db.gz", help="Input .db.gz path")
    parser.add_argument("--out", default="app/src/main/assets/tsumugi_core.db.gz", help="Output .db.gz path")
    parser.add_argument("--cache-dir", default="data-pipeline/cache", help="Cache dir with JMdict.gz & kanjidic2.xml.gz")
    args = parser.parse_args()

    stats = upgrade_db_v4(Path(args.src), Path(args.out), Path(args.cache_dir))
    print("\n=== Tsumugi Core DB v4 Upgrade Summary ===")
    print("Tables (verified identical counts):", stats["after_tables"])
    print(f"Warodai gloss_ru cleaned: {stats['warodai_cleaned']} (emptied: {stats['warodai_emptied']})")
    print(f"KANJIDIC2 native m_lang='ru' entries: {stats['kanjidic_native_ru']}")
    jb, jt = stats["joyo_ru_before"]
    ja, _ = stats["joyo_ru_after"]
    ub, ut = stats["union_ru_before"]
    ua, uat = stats["union_ru_after"]
    print(f"Joyo (grade 1..6,8) meanings_ru: {jb}/{jt} -> {ja}/{jt} ({100.0 * ja / jt:.1f}%)")
    print(f"Joyo U JLPT meanings_ru:         {ub}/{ut} -> {ua}/{uat} ({100.0 * ua / uat:.1f}%)")
    print(f"All kanji meanings_ru after:     {stats['all_kanji_ru_after']}/{stats['after_tables']['kanji']}")
    print("Kanji JLPT before:", stats["kanji_jlpt_before"])
    print("Kanji JLPT after: ", stats["kanji_jlpt_after"])
    print("Lexemes JLPT before:", stats["lex_jlpt_before"])
    print("Lexemes JLPT after: ", stats["lex_jlpt_after"])
    print(f"Output .db.gz size: {stats['out_gz_bytes']:,} bytes ({stats['out_gz_bytes'] / (1024*1024):.2f} MiB)")
    print("FTS5 RU verify ('погода'):", stats["fts_test_ru"])
    print("FTS5 JP verify ('学校'):", stats["fts_test_jp"])
    return 0


if __name__ == "__main__":
    sys.exit(main())

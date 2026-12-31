#!/usr/bin/env python3
"""
Tsumugi Core Offline Database Builder v4 (GPL-3.0-or-later)

Compiles official open Japanese linguistic datasets into a single compact,
FTS5-indexed SQLite database (`tsumugi_core.db` / `.db.gz`) bundled inside Tsumugi:
  - JMdict (EDRDG multilingual EN + RU, 255k+ lexemes with cleaned Warodai Russian glosses & calibrated JLPT N5-N1)
  - KANJIDIC2 (EDRDG 13k+ kanji with EN + enriched offline RU meanings, official JLPT/Joyo levels, radicals, prerequisite tree & mnemonics)
  - Kanjium (pitch accent patterns)
  - KanjiVG (6.5k+ vector SVG stroke paths + handwriting recognition vectors)
  - Tatoeba + Tanaka Corpus (55k+ natural JP-RU-EN example sentences + word->sentence index)
  - Tsumugi CC0 Bilingual Grammar Encyclopedia (279 N5-N1 rules with live regex detectors)
  - Tsumugi Guided Path Curriculum (24 structured units: Kana -> N5 -> N4 -> N3 -> N2 -> N1)
  - Built-in Immersion Library (29 texts: 15 graded CC0 stories + 14 Public Domain Aozora Bunko classics)
"""

from __future__ import annotations

import argparse
import bz2
import datetime
import gzip
import html
import json
import math
import re
import shutil
import sqlite3
import sys
import tarfile
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(SCRIPT_DIR))
from curriculum_catalog import (  # noqa: E402
    AOZORA_CLASSICS,
    GRADED_STORIES,
    GUIDED_PATH_UNITS,
    KANJI_MNEMONICS,
)
from grammar_catalog import GRAMMAR_POINTS  # noqa: E402
from grammar_catalog_ext import EXTENDED_GRAMMAR_POINTS  # noqa: E402
from upgrade_core_db_v4 import (  # noqa: E402
    clean_warodai_gloss,
    collect_guided_path_word_targets,
    compute_kanji_jlpt,
    parse_jmdict_for_v4,
    resolve_kanji_ru_meaning,
)

SCHEMA_VERSION = "4"

JMDICT_URL = "https://www.edrdg.org/pub/Nihongo/JMdict.gz"
KANJIDIC2_URL = "https://www.edrdg.org/pub/Nihongo/kanjidic2.xml.gz"
KANJIVG_URL = "https://github.com/KanjiVG/kanjivg/releases/download/r20260714/kanjivg-20260714.xml.gz"
KANJIUM_ACCENTS_URL = (
    "https://raw.githubusercontent.com/mifunetoshiro/kanjium/master/data/source_files/raw/accents.txt"
)
TATOEBA_JPN_URL = "https://downloads.tatoeba.org/exports/per_language/jpn/jpn_sentences.tsv.bz2"
TATOEBA_RUS_URL = "https://downloads.tatoeba.org/exports/per_language/rus/rus_sentences.tsv.bz2"
TATOEBA_ENG_URL = "https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2"
TATOEBA_JPN_RUS_LINKS_URL = "https://downloads.tatoeba.org/exports/per_language/jpn/jpn-rus_links.tsv.bz2"
TATOEBA_JPN_ENG_LINKS_URL = "https://downloads.tatoeba.org/exports/per_language/jpn/jpn-eng_links.tsv.bz2"
TATOEBA_JPN_INDICES_URL = "https://downloads.tatoeba.org/exports/jpn_indices.tar.bz2"

STARTER_TEXTS: List[Tuple[str, str, str, str, str, str, str, str, str]] = [
    (
        "starter_n5_morning",
        "朝の散歩と小さな猫",
        "A Morning Walk and a Small Cat",
        "Утренняя прогулка и маленький кот",
        "紡ぎ編集部",
        "Tsumugi Graded Originals",
        "N5",
        "CC0 1.0",
        (
            "今日はいい天気です。私は朝早く起きて、近くの公園へ散歩に行きました。\n\n"
            "公園の木の下で、白い小さな猫を見つけました。猫は静かに座って、空を見ていました。"
            "私が近づくと、猫はゆっくり歩いてきました。とてもかわいい声で鳴きました。\n\n"
            "かばんの中にパンがありましたが、猫にはあげませんでした。"
            "代わりに、きれいな水を少しだけ置きました。猫はうれしそうに水を飲みました。\n\n"
            "時計を見ると、もう八時でした。今日は日本語の勉強をしなければなりません。"
            "私は猫に「また明日ね」と言って、家へ帰りました。"
        ),
    ),
    (
        "starter_n4_cafe",
        "雨の日の喫茶店",
        "A Coffee Shop on a Rainy Day",
        "Кофейня в дождливый день",
        "紡ぎ編集部",
        "Tsumugi Graded Originals",
        "N4",
        "CC0 1.0",
        (
            "朝からずっと強い雨が降っていた。傘をさして駅前の古い喫茶店に入ると、"
            "温かいコーヒーの香りが店いっぱいに広がっていた。\n\n"
            "窓の近くの席に座って、昨日買ったばかりの小説を開いた。"
            "最初は難しい漢字が多くて、何度も辞書を引かなければならなかったが、"
            "少しずつ物語の世界に引き込まれていった。\n\n"
            "隣の席では、おじいさんが新聞を読みながら静かに紅茶を飲んでいる。"
            "外では雨が窓ガラスを叩き続けているのに、この店の中だけは時間がゆっくり流れているように感じられた。\n\n"
            "気づけば二時間も経ってしまった。店を出る頃には、雨はもう上がっていて、"
            "雲の間からやわらかい夕日の光が差し込んでいた。"
        ),
    ),
    (
        "starter_n3_night_train",
        "夜の電車と古い栞",
        "The Night Train and an Old Bookmark",
        "Ночной поезд и старая закладка",
        "紡ぎ編集部",
        "Tsumugi Graded Originals",
        "N3",
        "CC0 1.0",
        (
            "最終電車に乗るたび、車窓に映る自分の顔と遠くの街の灯りをぼんやり眺める癖がある。"
            "昼間あれほど騒がしかった駅前も、深夜になると嘘のように静まり返ってしまう。\n\n"
            "コートのポケットから古本屋で見つけた文庫本を取り出した。"
            "ページをめくると、誰かが忘れていったらしい和紙の栞がひらりと膝の上に落ちた。"
            "そこには細い万年筆の文字で、たった一行だけ言葉が書かれていた。\n\n"
            "「急がなくても、言葉は少しずつ心の奥に根を張っていく。」\n\n"
            "見知らぬ誰かが何年も前に残した言葉なのに、今の自分に向けられた手紙のように思えて、"
            "思わず小さく微笑んだ。電車が次の駅に近づき、ブレーキの低い音が夜気に響いた。"
        ),
    ),
    (
        "starter_n2_bookstore",
        "古本屋の午後と記憶の糸",
        "An Afternoon in a Secondhand Bookshop",
        "Полдень в букинистической лавке и нити памяти",
        "紡ぎ編集部",
        "Tsumugi Graded Originals",
        "N2",
        "CC0 1.0",
        (
            "学生の頃は、講義が終わるたびに神保町の古本屋で何時間も過ごしたものだ。"
            "狭い通路に積み上げられた背表紙を眺めているうちに、現実の忙しさをすっかり忘れてしまう。\n\n"
            "ページをめくるにつれて、前にこの本を読んだ人の気配がふと蘇ることがある。"
            "鉛筆で引かれた薄い傍線や、角が少し折られた頁には、名前も知らない読者の思考が残っているに違いない。\n\n"
            "語学というものは、最初からすべてを理解できなくても焦ることはない。"
            "毎日少しずつ生の言葉に触れ続けているうちに、かつて難解だった表現が自然と心に馴染んでいく。"
            "雨の日の午後は、温かい紅茶と読みかけの文庫本に限る。"
        ),
    ),
    (
        "starter_n1_washi",
        "和紙を漉く手と静かな時間",
        "Hands That Make Washi and Quiet Time",
        "Руки мастера бумаги васи и тихое время",
        "紡ぎ編集部",
        "Tsumugi Graded Originals",
        "N1",
        "CC0 1.0",
        (
            "山の奥にある小さな工房ながらも、冷たい湧き水と楮の繊維が織りなす空気は凛として澄んでいた。"
            "職人が簀桁を揺らすたびに、水面が微かな波紋を描き、やがて一枚の薄い和紙へと姿を変えていく。\n\n"
            "効率ばかりが求められる現代にあって、こうした手仕事は一見すると取るに足りない遅さに見えるかもしれない。"
            "しかし、何百年もの歳月を経て磨かれた技は、何度見ても息を呑むに足る静謐な美しさを宿している。\n\n"
            "言葉もまた、和紙の繊維のように一本ずつ丁寧に紡ぎ重ねることで初めて強さを持つ。"
            "この静かな伝統がこれからも次の世代へと受け継がれていくことを願ってやまない。"
        ),
    ),
] + GRADED_STORIES

CURATED_LEXEME_BOOST: List[Tuple[str, str, str, str, str, int, int, str]] = [
    ("今日", "きょう", "n", "today; this day", "сегодня", 45, 5, "1"),
    ("天気", "てんき", "n", "weather; fair weather", "погода", 420, 5, "1"),
    ("私", "わたし", "pn", "I; me", "я", 18, 5, "0"),
    ("朝", "あさ", "n", "morning", "утро", 190, 5, "1"),
    ("早い", "はやい", "adj-i", "early; fast; quick", "ранний; быстрый", 165, 5, "2"),
    ("起きる", "おきる", "v1", "to get up; to wake up", "вставать; просыпаться", 280, 5, "2"),
    ("公園", "こうえん", "n", "public park", "парк", 680, 5, "0"),
    ("散歩", "さんぽ", "n,vs", "walk; stroll", "прогулка", 1420, 5, "0"),
    ("行く", "いく", "v5k-s", "to go; to move towards", "идти; ехать", 24, 5, "0"),
    ("猫", "ねこ", "n", "cat", "кошка; кот", 890, 5, "1"),
    ("水", "みず", "n", "water", "вода", 175, 5, "0"),
    ("飲む", "のむ", "v5m", "to drink", "пить", 390, 5, "1"),
    ("食べる", "たべる", "v1", "to eat", "есть; кушать", 198, 5, "2"),
    ("読む", "よむ", "v5m", "to read", "читать", 185, 5, "1"),
    ("書く", "かく", "v5k", "to write", "писать", 170, 5, "1"),
    ("見る", "みる", "v1", "to see; to watch", "смотреть; видеть", 29, 5, "1"),
    ("聞く", "きく", "v5k", "to listen; to hear; to ask", "слушать; слышать; спрашивать", 98, 5, "0"),
    ("話す", "はなす", "v5s", "to speak; to talk", "говорить; разговаривать", 148, 5, "2"),
    ("日本語", "にほんご", "n", "Japanese language", "японский язык", 610, 5, "0"),
    ("勉強", "べんきょう", "n,vs", "study", "учёба; изучение", 530, 5, "0"),
    ("喫茶店", "きっさてん", "n", "coffee shop; cafe", "кофейня; кафе", 2250, 5, "3"),
    ("小説", "しょうせつ", "n", "novel; story", "роман; повесть", 920, 4, "0"),
    ("辞書", "じしょ", "n", "dictionary", "словарь", 1590, 5, "1"),
    ("物語", "ものがたり", "n", "story; tale", "история; рассказ", 910, 3, "3"),
    ("電車", "でんしゃ", "n", "train", "поезд; электричка", 540, 5, "1"),
    ("言葉", "ことば", "n", "word; language", "слово; язык", 160, 5, "3"),
    ("和紙", "わし", "n", "washi; traditional Japanese paper", "васи (японская бумага)", 5600, 1, "1"),
    ("栞", "しおり", "n", "bookmark", "закладка", 6200, 1, "0"),
    ("紡ぐ", "つむぐ", "v5g", "to spin yarn; to weave words", "прясть; сплетать слова и нити", 5300, 1, "2"),
]

SEED_SENTENCES: List[Tuple[int, str, str, str, str, int, List[str]]] = [
    (1, "今日はとてもいい天気ですね。", "きょうはとてもいいてんきですね。", "The weather is really nice today, isn't it?", "Сегодня действительно прекрасная погода, правда?", 5, ["今日", "天気"]),
    (2, "毎朝コーヒーを飲みながら新聞を読みます。", "まいあさコーヒーをのみながらしんぶんをよみます。", "Every morning I read the newspaper while drinking coffee.", "Каждое утро я читаю газету за чашкой кофе.", 5, ["朝", "飲む", "読む"]),
    (3, "公園の木の下で小さな猫が寝ています。", "こうえんのきのしたでちいさなねこがねています。", "A small cat is sleeping under the tree in the park.", "Под деревом в парке спит маленький кот.", 5, ["公園", "猫"]),
    (4, "日本語の小説を辞書なしで読めるようになりたい。", "にほんごのしょうせつをじしょなしでよめるようになりたい。", "I want to become able to read Japanese novels without a dictionary.", "Я хочу научиться читать японские романы без словаря.", 4, ["日本語", "小説", "辞書", "読む"]),
    (5, "駅まで歩いて十分ぐらいかかります。", "えきまであるいてじゅっぷんぐらいかかります。", "It takes about ten minutes to walk to the station.", "До станции пешком идти примерно десять минут.", 5, ["駅", "歩く"]),
    (6, "言葉は和紙の繊維のように丁寧に紡ぐものだ。", "ことばはわしのせんいのようにていねいにつむぐものだ。", "Words, like washi fibers, are woven carefully thread by thread.", "Слова, подобно волокнам бумаги васи, сплетаются бережно нить за нитью.", 2, ["言葉", "和紙", "紡ぐ"]),
]

# ---------- SVG Path Sampler for KanjiVG Handwriting Vector Index ----------
SVG_TOKEN_RE = re.compile(r"[MmCcSsLlHhVvZz]|[-+]?(?:\d*\.\d+|\d+)(?:[eE][-+]?\d+)?")


def sample_svg_path_points(d: str) -> List[Tuple[float, float]]:
    tokens = SVG_TOKEN_RE.findall(d)
    pts: List[Tuple[float, float]] = []
    cx, cy = 0.0, 0.0
    last_ctrl: Optional[Tuple[float, float]] = None
    cmd = ""
    i = 0

    def next_f() -> float:
        nonlocal i
        val = float(tokens[i])
        i += 1
        return val

    def eval_cubic(p0, p1, p2, p3, steps=8):
        for s in range(1, steps + 1):
            t = s / steps
            mt = 1.0 - t
            x = mt**3 * p0[0] + 3 * mt**2 * t * p1[0] + 3 * mt * t**2 * p2[0] + t**3 * p3[0]
            y = mt**3 * p0[1] + 3 * mt**2 * t * p1[1] + 3 * mt * t**2 * p2[1] + t**3 * p3[1]
            pts.append((x, y))

    while i < len(tokens):
        tok = tokens[i]
        if tok.isalpha():
            cmd = tok
            i += 1
            if cmd in ("Z", "z"):
                continue
        if not cmd:
            break
        try:
            if cmd == "M":
                cx, cy = next_f(), next_f()
                pts.append((cx, cy))
                cmd = "L"
                last_ctrl = None
            elif cmd == "m":
                cx += next_f()
                cy += next_f()
                pts.append((cx, cy))
                cmd = "l"
                last_ctrl = None
            elif cmd == "L":
                cx, cy = next_f(), next_f()
                pts.append((cx, cy))
                last_ctrl = None
            elif cmd == "l":
                cx += next_f()
                cy += next_f()
                pts.append((cx, cy))
                last_ctrl = None
            elif cmd == "H":
                cx = next_f()
                pts.append((cx, cy))
                last_ctrl = None
            elif cmd == "h":
                cx += next_f()
                pts.append((cx, cy))
                last_ctrl = None
            elif cmd == "V":
                cy = next_f()
                pts.append((cx, cy))
                last_ctrl = None
            elif cmd == "v":
                cy += next_f()
                pts.append((cx, cy))
                last_ctrl = None
            elif cmd == "C":
                x1, y1 = next_f(), next_f()
                x2, y2 = next_f(), next_f()
                x3, y3 = next_f(), next_f()
                eval_cubic((cx, cy), (x1, y1), (x2, y2), (x3, y3))
                last_ctrl = (x2, y2)
                cx, cy = x3, y3
            elif cmd == "c":
                x1, y1 = cx + next_f(), cy + next_f()
                x2, y2 = cx + next_f(), cy + next_f()
                x3, y3 = cx + next_f(), cy + next_f()
                eval_cubic((cx, cy), (x1, y1), (x2, y2), (x3, y3))
                last_ctrl = (x2, y2)
                cx, cy = x3, y3
            elif cmd == "S":
                x1 = 2 * cx - last_ctrl[0] if last_ctrl else cx
                y1 = 2 * cy - last_ctrl[1] if last_ctrl else cy
                x2, y2 = next_f(), next_f()
                x3, y3 = next_f(), next_f()
                eval_cubic((cx, cy), (x1, y1), (x2, y2), (x3, y3))
                last_ctrl = (x2, y2)
                cx, cy = x3, y3
            elif cmd == "s":
                x1 = 2 * cx - last_ctrl[0] if last_ctrl else cx
                y1 = 2 * cy - last_ctrl[1] if last_ctrl else cy
                x2, y2 = cx + next_f(), cy + next_f()
                x3, y3 = cx + next_f(), cy + next_f()
                eval_cubic((cx, cy), (x1, y1), (x2, y2), (x3, y3))
                last_ctrl = (x2, y2)
                cx, cy = x3, y3
            else:
                i += 1
        except (IndexError, ValueError):
            break
    return pts


def resample_4pt_vector(pts: List[Tuple[float, float]]) -> List[int]:
    if not pts:
        return [50, 50, 50, 50, 50, 50, 50, 50]
    if len(pts) == 1:
        x = max(0, min(100, int(round(pts[0][0] * 100.0 / 109.0))))
        y = max(0, min(100, int(round(pts[0][1] * 100.0 / 109.0))))
        return [x, y, x, y, x, y, x, y]

    cum = [0.0]
    for k in range(1, len(pts)):
        dx = pts[k][0] - pts[k - 1][0]
        dy = pts[k][1] - pts[k - 1][1]
        cum.append(cum[-1] + math.hypot(dx, dy))
    total = cum[-1]
    if total < 1e-6:
        x = max(0, min(100, int(round(pts[0][0] * 100.0 / 109.0))))
        y = max(0, min(100, int(round(pts[0][1] * 100.0 / 109.0))))
        return [x, y, x, y, x, y, x, y]

    out: List[int] = []
    for frac in (0.0, 1.0 / 3.0, 2.0 / 3.0, 1.0):
        target = frac * total
        idx = 0
        while idx < len(cum) - 2 and cum[idx + 1] < target:
            idx += 1
        seg_len = cum[idx + 1] - cum[idx]
        ratio = (target - cum[idx]) / seg_len if seg_len > 1e-6 else 0.0
        px = pts[idx][0] + ratio * (pts[idx + 1][0] - pts[idx][0])
        py = pts[idx][1] + ratio * (pts[idx + 1][1] - pts[idx][1])
        out.append(max(0, min(100, int(round(px * 100.0 / 109.0)))))
        out.append(max(0, min(100, int(round(py * 100.0 / 109.0)))))
    return out


def download_file(url: str, dest: Path) -> Path:
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and dest.stat().st_size > 0:
        print(f"[cache] Using cached {dest.name}")
        return dest
    print(f"[download] Fetching {url} -> {dest}")
    tmp = dest.with_suffix(dest.suffix + ".part")
    req = urllib.request.Request(url, headers={"User-Agent": "Tsumugi-DataPipeline/3.0"})
    try:
        with urllib.request.urlopen(req, timeout=180) as resp, open(tmp, "wb") as out:
            shutil.copyfileobj(resp, out)
        tmp.replace(dest)
    except Exception:
        if tmp.exists():
            tmp.unlink()
        raise
    return dest


def fetch_aozora_text(url: str, cache_path: Path) -> Optional[str]:
    """Downloads and cleanly parses an Aozora Bunko Shift-JIS HTML masterpiece into clean UTF-8 paragraphs."""
    try:
        download_file(url, cache_path)
        raw = cache_path.read_bytes()
        text_html = raw.decode("shift_jis", errors="ignore")
        m = re.search(r'<div class="main_text">(.*?)<div class="bibliographical_information">', text_html, re.S)
        body = m.group(1) if m else text_html
        # Strip <rt>...</rt> and <rp>...</rp> ruby annotations (Tsumugi generates adaptive furigana!)
        body = re.sub(r"<rp>.*?</rp>", "", body, flags=re.S)
        body = re.sub(r"<rt>.*?</rt>", "", body, flags=re.S)
        # Convert <br /> to newline and strip remaining tags
        body = re.sub(r"<br\s*/?>", "\n", body, flags=re.I)
        body = re.sub(r"</p>|</div>", "\n\n", body, flags=re.I)
        body = re.sub(r"<[^>]+>", "", body)
        body = html.unescape(body)
        # Strip Aozora editorial brackets ［＃...］
        body = re.sub(r"［＃[^］]*］", "", body)
        lines = [ln.strip(" \t\u3000") for ln in body.splitlines()]
        paragraphs: List[str] = []
        buf: List[str] = []
        for ln in lines:
            if not ln:
                if buf:
                    paragraphs.append("".join(buf))
                    buf.clear()
            else:
                buf.append(ln)
                paragraphs.append(ln)
                buf.clear()
        clean = "\n\n".join(p for p in paragraphs if p)
        # Trim ultra-long texts safely to ~12,000 chars for instant mobile reader rendering
        if len(clean) > 14000:
            cut = clean.rfind("。", 0, 14000)
            if cut > 4000:
                clean = clean[: cut + 1]
        return clean if len(clean) >= 200 else None
    except Exception as exc:
        print(f"[warn] Could not parse Aozora {url}: {exc}")
        return None


def init_schema(conn: sqlite3.Connection) -> None:
    conn.executescript(
        """
        PRAGMA page_size = 4096;
        PRAGMA journal_mode = OFF;
        PRAGMA synchronous = OFF;
        PRAGMA temp_store = MEMORY;

        DROP TABLE IF EXISTS metadata;
        DROP TABLE IF EXISTS lexemes_fts;
        DROP TABLE IF EXISTS lexemes;
        DROP TABLE IF EXISTS kanji;
        DROP TABLE IF EXISTS kanji_strokes;
        DROP TABLE IF EXISTS grammar_points;
        DROP TABLE IF EXISTS starter_texts;
        DROP TABLE IF EXISTS sentences;
        DROP TABLE IF EXISTS word_sentences;
        DROP TABLE IF EXISTS learning_units;

        CREATE TABLE metadata (
            key TEXT PRIMARY KEY NOT NULL,
            value TEXT NOT NULL
        );

        CREATE TABLE lexemes (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            expression TEXT NOT NULL,
            reading TEXT NOT NULL,
            pos TEXT NOT NULL DEFAULT '',
            gloss_en TEXT NOT NULL DEFAULT '',
            gloss_ru TEXT NOT NULL DEFAULT '',
            freq_rank INTEGER NOT NULL DEFAULT 999999,
            jlpt INTEGER NOT NULL DEFAULT 0,
            pitch_pattern TEXT NOT NULL DEFAULT ''
        );

        CREATE INDEX idx_lexemes_expression ON lexemes(expression);
        CREATE INDEX idx_lexemes_reading ON lexemes(reading);
        CREATE INDEX idx_lexemes_freq ON lexemes(freq_rank);
        CREATE INDEX idx_lexemes_jlpt ON lexemes(jlpt);

        CREATE VIRTUAL TABLE lexemes_fts USING fts5(
            expression,
            reading,
            gloss_en,
            gloss_ru,
            content='lexemes',
            content_rowid='id',
            tokenize='unicode61'
        );

        CREATE TABLE kanji (
            literal TEXT PRIMARY KEY NOT NULL,
            strokes INTEGER NOT NULL DEFAULT 0,
            grade INTEGER NOT NULL DEFAULT 0,
            jlpt INTEGER NOT NULL DEFAULT 0,
            freq INTEGER NOT NULL DEFAULT 999999,
            onyomi TEXT NOT NULL DEFAULT '',
            kunyomi TEXT NOT NULL DEFAULT '',
            meanings_en TEXT NOT NULL DEFAULT '',
            meanings_ru TEXT NOT NULL DEFAULT '',
            radicals TEXT NOT NULL DEFAULT '',
            prereq_kanji TEXT NOT NULL DEFAULT '',
            mnemonic_en TEXT NOT NULL DEFAULT '',
            mnemonic_ru TEXT NOT NULL DEFAULT ''
        );

        CREATE INDEX idx_kanji_jlpt ON kanji(jlpt);
        CREATE INDEX idx_kanji_grade ON kanji(grade);
        CREATE INDEX idx_kanji_strokes ON kanji(strokes);
        CREATE INDEX idx_kanji_freq ON kanji(freq);

        CREATE TABLE kanji_strokes (
            literal TEXT PRIMARY KEY NOT NULL,
            stroke_count INTEGER NOT NULL,
            category TEXT NOT NULL,
            paths_json TEXT NOT NULL,
            vectors_json TEXT NOT NULL
        );

        CREATE INDEX idx_kanji_strokes_count ON kanji_strokes(stroke_count);
        CREATE INDEX idx_kanji_strokes_cat ON kanji_strokes(category);

        CREATE TABLE grammar_points (
            id TEXT PRIMARY KEY NOT NULL,
            jlpt INTEGER NOT NULL,
            title_jp TEXT NOT NULL,
            formation TEXT NOT NULL,
            category TEXT NOT NULL,
            summary_en TEXT NOT NULL,
            summary_ru TEXT NOT NULL,
            nuance_en TEXT NOT NULL,
            nuance_ru TEXT NOT NULL,
            pattern_regex TEXT NOT NULL,
            examples_json TEXT NOT NULL
        );

        CREATE INDEX idx_grammar_jlpt ON grammar_points(jlpt);

        CREATE TABLE starter_texts (
            id TEXT PRIMARY KEY NOT NULL,
            title_jp TEXT NOT NULL,
            title_en TEXT NOT NULL,
            title_ru TEXT NOT NULL,
            author_jp TEXT NOT NULL,
            author_en TEXT NOT NULL,
            level_hint TEXT NOT NULL,
            license TEXT NOT NULL,
            content TEXT NOT NULL
        );

        CREATE TABLE sentences (
            id INTEGER PRIMARY KEY NOT NULL,
            jp TEXT NOT NULL,
            reading TEXT NOT NULL DEFAULT '',
            en TEXT NOT NULL DEFAULT '',
            ru TEXT NOT NULL DEFAULT '',
            jlpt_hint INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE word_sentences (
            expression TEXT NOT NULL,
            sentence_id INTEGER NOT NULL,
            PRIMARY KEY (expression, sentence_id)
        );

        CREATE TABLE learning_units (
            id TEXT PRIMARY KEY NOT NULL,
            order_index INTEGER NOT NULL,
            stage TEXT NOT NULL,
            jlpt INTEGER NOT NULL,
            title_jp TEXT NOT NULL,
            title_en TEXT NOT NULL,
            title_ru TEXT NOT NULL,
            summary_en TEXT NOT NULL,
            summary_ru TEXT NOT NULL,
            target_kana TEXT NOT NULL DEFAULT '',
            target_kanji TEXT NOT NULL DEFAULT '',
            target_words TEXT NOT NULL DEFAULT '',
            target_grammar TEXT NOT NULL DEFAULT '',
            story_id TEXT NOT NULL DEFAULT ''
        );

        CREATE INDEX idx_learning_units_order ON learning_units(order_index);
        """
    )


def katakana_to_hiragana(text: str) -> str:
    return "".join(chr(ord(c) - 0x60) if 0x30A1 <= ord(c) <= 0x30F6 else c for c in text)


def parse_kanjium_accents(path: Path) -> Dict[Tuple[str, str], str]:
    accents: Dict[Tuple[str, str], str] = {}
    with open(path, "r", encoding="utf-8") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\r\n").split("\t")
            if len(parts) >= 3:
                kanji, reading, pattern = parts[0].strip(), parts[1].strip(), parts[2].strip()
                if not reading:
                    reading = kanji
                if not kanji:
                    kanji = reading
                clean_pat = pattern.split(",")[0].strip()
                if not clean_pat:
                    continue
                accents.setdefault((kanji, reading), clean_pat)
                accents.setdefault((reading, reading), clean_pat)
                kh = katakana_to_hiragana(kanji)
                rh = katakana_to_hiragana(reading)
                accents.setdefault((kh, rh), clean_pat)
                accents.setdefault((rh, rh), clean_pat)
    return accents


def populate_kanjivg(conn: sqlite3.Connection, kanjivg_gz: Path) -> Tuple[int, Dict[str, str]]:
    print("[parse] Streaming KanjiVG XML (Hiragana, Katakana, Kanji)...")
    kvg_element_attr = "{http://kanjivg.tagaini.net}element"
    radicals_map: Dict[str, str] = {}
    batch: List[Tuple[str, int, str, str, str]] = []
    inserted = 0

    with gzip.open(kanjivg_gz, "rb") as gz:
        context = ET.iterparse(gz, events=("end",))
        for _, elem in context:
            if elem.tag != "kanji":
                continue
            kid = elem.attrib.get("id", "")
            m = re.search(r"kanji_([0-9a-fA-F]+)", kid)
            if not m:
                elem.clear()
                continue
            cp = int(m.group(1), 16)
            ch = chr(cp)

            if 0x3041 <= cp <= 0x3096:
                category = "HIRAGANA"
            elif 0x30A1 <= cp <= 0x30F6:
                category = "KATAKANA"
            elif 0x4E00 <= cp <= 0x9FFF:
                category = "KANJI"
            else:
                elem.clear()
                continue

            paths = [p.attrib["d"].strip() for p in elem.iter("path") if "d" in p.attrib and p.attrib["d"].strip()]
            if not paths:
                elem.clear()
                continue

            comps: List[str] = []
            for g in elem.iter("g"):
                el = g.attrib.get(kvg_element_attr, "")
                if el and el != ch and len(el) == 1 and el not in comps:
                    comps.append(el)
            if comps:
                radicals_map[ch] = ",".join(comps[:8])

            vectors = [resample_4pt_vector(sample_svg_path_points(d)) for d in paths]
            batch.append(
                (
                    ch,
                    len(paths),
                    category,
                    json.dumps(paths, separators=(",", ":")),
                    json.dumps(vectors, separators=(",", ":")),
                )
            )

            if len(batch) >= 1000:
                conn.executemany(
                    "INSERT OR REPLACE INTO kanji_strokes(literal, stroke_count, category, paths_json, vectors_json) VALUES (?, ?, ?, ?, ?)",
                    batch,
                )
                inserted += len(batch)
                batch.clear()
            elem.clear()

    if batch:
        conn.executemany(
            "INSERT OR REPLACE INTO kanji_strokes(literal, stroke_count, category, paths_json, vectors_json) VALUES (?, ?, ?, ?, ?)",
            batch,
        )
        inserted += len(batch)
    print(f"[parse] Inserted {inserted} KanjiVG character stroke sets.")
    return inserted, radicals_map


def populate_full_kanjidic(
    conn: sqlite3.Connection,
    kanjidic_gz: Path,
    radicals_map: Dict[str, str],
) -> Tuple[int, Dict[str, int]]:
    print("[parse] Streaming KANJIDIC2 XML with prerequisite tree & mnemonics...")
    raw_rows: List[Tuple[str, int, int, int, int, str, str, str, str, str]] = []
    kanji_jlpt_map: Dict[str, int] = {}
    kanji_strokes_map: Dict[str, int] = {}
    kanji_meaning_en_map: Dict[str, str] = {}
    kanji_meaning_ru_map: Dict[str, str] = {}

    with gzip.open(kanjidic_gz, "rb") as gz:
        context = ET.iterparse(gz, events=("end",))
        for _, elem in context:
            if elem.tag != "character":
                continue

            lit = elem.findtext("./literal")
            if not lit:
                elem.clear()
                continue

            strokes_txt = elem.findtext("./misc/stroke_count") or "0"
            grade_txt = elem.findtext("./misc/grade") or "0"
            jlpt_old_txt = elem.findtext("./misc/jlpt") or "0"
            freq_txt = elem.findtext("./misc/freq") or "999999"

            strokes = int(strokes_txt) if strokes_txt.isdigit() else 0
            grade = int(grade_txt) if grade_txt.isdigit() else 0
            freq = int(freq_txt) if freq_txt.isdigit() else 999999
            old_jlpt = int(jlpt_old_txt) if jlpt_old_txt.isdigit() else 0

            jlpt = compute_kanji_jlpt(old_jlpt, grade, freq)

            if jlpt > 0:
                kanji_jlpt_map[lit] = jlpt
            kanji_strokes_map[lit] = strokes

            onyomi: List[str] = []
            kunyomi: List[str] = []
            meanings_en: List[str] = []
            meanings_ru: List[str] = []

            for r in elem.findall("./reading_meaning/rmgroup/reading"):
                r_type = r.attrib.get("r_type", "")
                if r.text:
                    if r_type == "ja_on":
                        onyomi.append(r.text)
                    elif r_type == "ja_kun":
                        kunyomi.append(r.text)

            for m in elem.findall("./reading_meaning/rmgroup/meaning"):
                if not m.text:
                    continue
                m_lang = m.attrib.get("m_lang", "en")
                if m_lang == "en":
                    meanings_en.append(m.text)
                elif m_lang == "ru":
                    meanings_ru.append(m.text)

            if meanings_en:
                kanji_meaning_en_map[lit] = meanings_en[0]
            if meanings_ru:
                kanji_meaning_ru_map[lit] = meanings_ru[0]

            raw_rows.append(
                (
                    lit,
                    strokes,
                    grade,
                    jlpt,
                    freq,
                    ",".join(onyomi[:6]),
                    ",".join(kunyomi[:6]),
                    "; ".join(meanings_en[:6]),
                    "; ".join(meanings_ru[:6]),
                    radicals_map.get(lit, ""),
                )
            )
            elem.clear()

    # Second pass: compute strict simpler prerequisite kanji + automatic component mnemonics
    enriched: List[Tuple[str, int, int, int, int, str, str, str, str, str, str, str, str]] = []
    for (lit, strokes, grade, jlpt, freq, onyomi, kunyomi, m_en, m_ru, rads) in raw_rows:
        comp_list = [c for c in rads.split(",") if c and c != lit]
        prereqs = [
            c for c in comp_list
            if c in kanji_strokes_map and 0 < kanji_strokes_map[c] < strokes
        ][:5]
        if lit in KANJI_MNEMONICS:
            mn_en, mn_ru = KANJI_MNEMONICS[lit]
        elif prereqs:
            parts_en = [f"{c} ({kanji_meaning_en_map.get(c, 'component')})" for c in prereqs[:3]]
            parts_ru = [f"{c} ({kanji_meaning_ru_map.get(c) or kanji_meaning_en_map.get(c, 'ключ')})" for c in prereqs[:3]]
            head_en = m_en.split(";")[0].strip() if m_en else "meaning"
            head_ru = m_ru.split(";")[0].strip() if m_ru else head_en
            mn_en = f"Combines {' + '.join(parts_en)} → {head_en}."
            mn_ru = f"Состоит из {' + '.join(parts_ru)} → {head_ru}."
        else:
            mn_en = ""
            mn_ru = ""

        enriched.append(
            (lit, strokes, grade, jlpt, freq, onyomi, kunyomi, m_en, m_ru, rads, ",".join(prereqs), mn_en, mn_ru)
        )

    conn.executemany(
        """
        INSERT OR REPLACE INTO kanji(
            literal, strokes, grade, jlpt, freq, onyomi, kunyomi,
            meanings_en, meanings_ru, radicals, prereq_kanji, mnemonic_en, mnemonic_ru
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        enriched,
    )
    print(f"[parse] Inserted {len(enriched)} enriched kanji rows with prerequisite tree & mnemonics.")
    return len(enriched), kanji_jlpt_map


def populate_full_jmdict(
    conn: sqlite3.Connection,
    jmdict_gz: Path,
    accents: Dict[Tuple[str, str], str],
    kanji_jlpt_map: Dict[str, int],
) -> int:
    print("[parse] Streaming JMdict multilingual XML (EN + RU)...")
    batch: List[Tuple[str, str, str, str, str, int, int, str]] = []
    inserted = 0

    with gzip.open(jmdict_gz, "rb") as gz:
        context = ET.iterparse(gz, events=("end",))
        for _, elem in context:
            if elem.tag != "entry":
                continue

            kebs = [k.text for k in elem.findall("./k_ele/keb") if k.text]
            rebs = [r.text for r in elem.findall("./r_ele/reb") if r.text]
            if not rebs:
                elem.clear()
                continue

            misc_tags = {
                (m.text or "").strip().lower()
                for m in elem.findall("./sense/misc")
            }
            usually_kana = any("usually written using kana alone" in t or t == "uk" for t in misc_tags)

            primary_read = rebs[0]
            primary_expr = primary_read if (usually_kana or not kebs) else kebs[0]

            freq_rank = 999999
            pri_tags = [
                p.text
                for p in elem.findall("./k_ele/ke_pri") + elem.findall("./r_ele/re_pri")
                if p.text
            ]
            for tag in pri_tags:
                if tag.startswith("nf") and tag[2:].isdigit():
                    freq_rank = min(freq_rank, int(tag[2:]) * 500)
                elif tag in ("ichi1", "news1", "spec1"):
                    freq_rank = min(freq_rank, 8000)
                elif tag in ("ichi2", "news2", "spec2"):
                    freq_rank = min(freq_rank, 28000)

            jlpt = 0
            if freq_rank <= 25000:
                kanji_levels = [kanji_jlpt_map.get(c, 0) for c in primary_expr if 0x4E00 <= ord(c) <= 0x9FFF]
                has_non_jlpt_kanji = any(l == 0 for l in kanji_levels)
                min_kanji_lvl = min((l for l in kanji_levels if l > 0), default=0)
                if has_non_jlpt_kanji:
                    jlpt = 1 if freq_rank <= 15000 else 0
                elif freq_rank <= 2500 and (min_kanji_lvl in (0, 5)):
                    jlpt = 5
                elif freq_rank <= 6000 and (min_kanji_lvl in (0, 5, 4)):
                    jlpt = 4
                elif freq_rank <= 12000 and (min_kanji_lvl in (0, 5, 4, 3)):
                    jlpt = 3
                elif freq_rank <= 20000:
                    jlpt = 2
                else:
                    jlpt = 1

            pos_set: List[str] = []
            gloss_en: List[str] = []
            gloss_ru: List[str] = []

            for sense in elem.findall("./sense"):
                for p in sense.findall("./pos"):
                    if p.text and p.text not in pos_set:
                        pos_set.append(p.text)
                for g in sense.findall("./gloss"):
                    if not g.text:
                        continue
                    lang = g.attrib.get("{http://www.w3.org/XML/1998/namespace}lang", "eng")
                    if lang == "eng" and len(gloss_en) < 6:
                        gloss_en.append(g.text)
                    elif lang == "rus" and len(gloss_ru) < 6:
                        gloss_ru.append(g.text)

            if not gloss_en and not gloss_ru:
                elem.clear()
                continue

            expr_h = katakana_to_hiragana(primary_expr)
            read_h = katakana_to_hiragana(primary_read)
            pitch = (
                accents.get((primary_expr, primary_read))
                or accents.get((primary_read, primary_read))
                or accents.get((expr_h, read_h))
                or accents.get((read_h, read_h))
                or ""
            )

            targets = [primary_read] + [k for k in kebs[:1] if k != primary_read] if usually_kana else (kebs[:2] if kebs else [primary_read])
            cleaned_ru = clean_warodai_gloss("; ".join(gloss_ru)) if gloss_ru else ""
            for expr in targets:
                batch.append(
                    (
                        expr,
                        primary_read,
                        ",".join(pos_set[:3]),
                        "; ".join(gloss_en),
                        cleaned_ru,
                        freq_rank,
                        jlpt,
                        pitch,
                    )
                )

            if len(batch) >= 5000:
                conn.executemany(
                    """
                    INSERT INTO lexemes(expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    batch,
                )
                inserted += len(batch)
                batch.clear()

            elem.clear()

    if batch:
        conn.executemany(
            """
            INSERT INTO lexemes(expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            batch,
        )
        inserted += len(batch)
    print(f"[parse] Inserted {inserted} lexeme rows from JMdict.")
    return inserted


def populate_tatoeba(
    conn: sqlite3.Connection,
    cache_dir: Path,
    kanji_jlpt_map: Dict[str, int],
    max_sentences: int = 55000,
    cleanup_large_cache: bool = True,
) -> Tuple[int, int]:
    """Downloads Tatoeba JP/RU/EN + Tanaka word indices and inserts ~55k natural JP-RU-EN sentences."""
    print("[tatoeba] Fetching Tatoeba multilingual sentence corpus & Tanaka word indices...")
    jpn_bz2 = download_file(TATOEBA_JPN_URL, cache_dir / "jpn_sentences.tsv.bz2")
    jpn_rus_bz2 = download_file(TATOEBA_JPN_RUS_LINKS_URL, cache_dir / "jpn-rus_links.tsv.bz2")
    jpn_eng_bz2 = download_file(TATOEBA_JPN_ENG_LINKS_URL, cache_dir / "jpn-eng_links.tsv.bz2")
    rus_bz2 = download_file(TATOEBA_RUS_URL, cache_dir / "rus_sentences.tsv.bz2")
    eng_bz2 = download_file(TATOEBA_ENG_URL, cache_dir / "eng_sentences.tsv.bz2")
    indices_tar = download_file(TATOEBA_JPN_INDICES_URL, cache_dir / "jpn_indices.tar.bz2")

    # 1. Load JP sentences (keep concise clean sentences 4..85 chars)
    jp_map: Dict[int, str] = {}
    with bz2.open(jpn_bz2, "rt", encoding="utf-8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3 and parts[0].isdigit():
                txt = parts[2].strip()
                if 4 <= len(txt) <= 85:
                    jp_map[int(parts[0])] = txt
    print(f"[tatoeba] Loaded {len(jp_map)} candidate Japanese sentences.")

    # 2. Load JP->RU and JP->EN link maps (first translation per JP id)
    jp_to_ru_id: Dict[int, int] = {}
    needed_ru_ids: Set[int] = set()
    with bz2.open(jpn_rus_bz2, "rt", encoding="utf-8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 2 and parts[0].isdigit() and parts[1].isdigit():
                jid, rid = int(parts[0]), int(parts[1])
                if jid in jp_map and jid not in jp_to_ru_id:
                    jp_to_ru_id[jid] = rid
                    needed_ru_ids.add(rid)

    jp_to_en_id: Dict[int, int] = {}
    needed_en_ids: Set[int] = set()
    with bz2.open(jpn_eng_bz2, "rt", encoding="utf-8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 2 and parts[0].isdigit() and parts[1].isdigit():
                jid, eid = int(parts[0]), int(parts[1])
                if jid in jp_map and jid not in jp_to_en_id:
                    jp_to_en_id[jid] = eid
                    needed_en_ids.add(eid)

    # 3. Parse Tanaka jpn_indices.csv -> map jp_id -> list of clean headwords
    tanaka_words: Dict[int, List[str]] = {}
    with tarfile.open(indices_tar, "r:bz2") as tf:
        for member in tf.getmembers():
            if member.name.endswith(".csv"):
                fobj = tf.extractfile(member)
                if fobj is None:
                    continue
                for raw_line in fobj:
                    line = raw_line.decode("utf-8", errors="ignore").rstrip("\n")
                    parts = line.split("\t")
                    if len(parts) >= 3 and parts[0].isdigit():
                        jid = int(parts[0])
                        if jid not in jp_map:
                            continue
                        tokens: List[str] = []
                        for tok in parts[2].split(" "):
                            if not tok:
                                continue
                            # Strip reading (...), meaning index [...], surface {...}, checked ~
                            head = re.split(r"[\(\[\{~]", tok, maxsplit=1)[0].strip()
                            if len(head) >= 1 and any(
                                (0x4E00 <= ord(c) <= 0x9FFF) or (0x30A1 <= ord(c) <= 0x30FA) or len(head) >= 2
                                for c in head
                            ):
                                if head not in tokens:
                                    tokens.append(head)
                        if tokens:
                            tanaka_words[jid] = tokens[:12]

    print(f"[tatoeba] Links: RU={len(jp_to_ru_id)}, EN={len(jp_to_en_id)}, Tanaka indexed={len(tanaka_words)}.")

    # 4. Select best <= max_sentences:
    # Priority 1: JP sentences with RU + EN + Tanaka
    # Priority 2: JP sentences with RU (even without Tanaka)
    # Priority 3: JP sentences with EN + Tanaka (shortest/cleanest first)
    all_candidates = list(set(jp_to_ru_id.keys()) | set(jp_to_en_id.keys()))

    def rank_sentence(jid: int) -> Tuple[int, int, int]:
        has_ru = 0 if jid in jp_to_ru_id else 1
        has_en = 0 if jid in jp_to_en_id else 1
        has_tanaka = 0 if jid in tanaka_words else 1
        return (has_ru, has_tanaka, has_en * 2 + abs(len(jp_map[jid]) - 24))

    all_candidates.sort(key=rank_sentence)
    selected_jids = all_candidates[:max_sentences]
    selected_set = set(selected_jids)

    # Filter needed RU/EN IDs strictly to selected sentences so memory stays tiny!
    sel_ru_ids = {jp_to_ru_id[j] for j in selected_jids if j in jp_to_ru_id}
    sel_en_ids = {jp_to_en_id[j] for j in selected_jids if j in jp_to_en_id}

    ru_texts: Dict[int, str] = {}
    with bz2.open(rus_bz2, "rt", encoding="utf-8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3 and parts[0].isdigit():
                rid = int(parts[0])
                if rid in sel_ru_ids:
                    ru_texts[rid] = parts[2].strip()

    en_texts: Dict[int, str] = {}
    with bz2.open(eng_bz2, "rt", encoding="utf-8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3 and parts[0].isdigit():
                eid = int(parts[0])
                if eid in sel_en_ids:
                    en_texts[eid] = parts[2].strip()

    # 5. Insert sentences & word_sentences index
    sent_batch: List[Tuple[int, str, str, str, str, int]] = []
    word_index_batch: List[Tuple[str, int]] = []
    word_counts: Dict[str, int] = {}

    for jid in selected_jids:
        jp = jp_map[jid]
        ru = ru_texts.get(jp_to_ru_id.get(jid, -1), "")
        en = en_texts.get(jp_to_en_id.get(jid, -1), "")
        if not ru and not en:
            continue

        kanji_lvls = [kanji_jlpt_map.get(c, 0) for c in jp if 0x4E00 <= ord(c) <= 0x9FFF]
        jlpt_hint = min((l for l in kanji_lvls if l > 0), default=5)
        sent_batch.append((jid, jp, "", en, ru, jlpt_hint))

        # Index Tanaka headwords (up to 6 examples per word to keep index super lean!)
        words = tanaka_words.get(jid, [])
        if not words:
            # Lightweight fallback extraction of kanji chunks for RU sentences without Tanaka entry
            words = list(dict.fromkeys(re.findall(r"[一-龯]{1,4}[ぁ-ん]{0,2}", jp)))[:6]
        for w in words:
            cnt = word_counts.get(w, 0)
            if cnt < 6:
                word_counts[w] = cnt + 1
                word_index_batch.append((w, jid))

    conn.executemany(
        "INSERT OR REPLACE INTO sentences(id, jp, reading, en, ru, jlpt_hint) VALUES (?, ?, ?, ?, ?, ?)",
        sent_batch,
    )
    conn.executemany(
        "INSERT OR IGNORE INTO word_sentences(expression, sentence_id) VALUES (?, ?)",
        word_index_batch,
    )

    if cleanup_large_cache:
        for p in (rus_bz2, eng_bz2, jpn_bz2, jpn_rus_bz2, jpn_eng_bz2, indices_tar):
            if p.exists():
                p.unlink()
        print("[tatoeba] Cleaned up raw Tatoeba archives to preserve device storage.")

    print(f"[tatoeba] Inserted {len(sent_batch)} sentences and {len(word_index_batch)} word->sentence links.")
    return len(sent_batch), len(word_index_batch)


def build_db(mode: str, out_path: Path, cache_dir: Path, gzip_out: bool, cleanup_large_cache: bool) -> None:
    out_path.parent.mkdir(parents=True, exist_ok=True)
    raw_db_path = out_path.with_suffix("") if gzip_out and out_path.suffix == ".gz" else out_path
    if raw_db_path.exists():
        raw_db_path.unlink()

    # Merge & deduplicate grammar catalog
    grammar_seen: Set[str] = set()
    all_grammar = []
    for g in list(GRAMMAR_POINTS) + list(EXTENDED_GRAMMAR_POINTS):
        if g[0] not in grammar_seen:
            grammar_seen.add(g[0])
            all_grammar.append(g)

    conn = sqlite3.connect(str(raw_db_path))
    try:
        init_schema(conn)

        strokes_count = 0
        radicals_map: Dict[str, str] = {}
        kanji_jlpt_map: Dict[str, int] = {}
        sent_count = 0
        link_count = 0
        all_texts = list(STARTER_TEXTS)

        if mode == "full":
            jmdict_gz = download_file(JMDICT_URL, cache_dir / "JMdict.gz")
            kanjidic_gz = download_file(KANJIDIC2_URL, cache_dir / "kanjidic2.xml.gz")
            kanjium_txt = download_file(KANJIUM_ACCENTS_URL, cache_dir / "accents.txt")
            kanjivg_gz = download_file(KANJIVG_URL, cache_dir / "kanjivg.xml.gz")

            strokes_count, radicals_map = populate_kanjivg(conn, kanjivg_gz)

            accents = parse_kanjium_accents(kanjium_txt)
            kanji_count, kanji_jlpt_map = populate_full_kanjidic(conn, kanjidic_gz, radicals_map)
            lex_count = populate_full_jmdict(conn, jmdict_gz, accents, kanji_jlpt_map)

            # Apply v4 canonical JLPT/freq calibration & offline Joyo kanji Russian enrichment
            lexeme_meta, jmd_1char, jmd_er, jmd_comp_by_kanji, en_exact_ru = parse_jmdict_for_v4(
                jmdict_gz, kanji_jlpt_map
            )
            lex_cal_updates: List[Tuple[int, int, int]] = []
            for row_id, expr, read, old_freq, old_jlpt in conn.execute(
                "SELECT id, expression, reading, freq_rank, jlpt FROM lexemes"
            ).fetchall():
                meta = lexeme_meta.get((expr, read))
                if meta is not None:
                    new_freq, new_jlpt = meta
                else:
                    new_freq, new_jlpt = old_freq, 0
                if new_freq != old_freq or new_jlpt != old_jlpt:
                    lex_cal_updates.append((new_freq, new_jlpt, row_id))
            conn.executemany("UPDATE lexemes SET freq_rank = ?, jlpt = ? WHERE id = ?", lex_cal_updates)

            for word, target_jlpt in collect_guided_path_word_targets().items():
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
                    conn.execute("UPDATE lexemes SET jlpt = ?, freq_rank = ? WHERE id = ?", (target_jlpt, target_freq, rid))

            for (expr, read, pos, en, ru, freq, jlpt, pitch) in CURATED_LEXEME_BOOST:
                conn.execute(
                    """
                    UPDATE lexemes
                    SET gloss_ru = CASE WHEN gloss_ru = '' THEN ? ELSE gloss_ru END,
                        jlpt = ?,
                        freq_rank = MIN(freq_rank, ?),
                        pitch_pattern = CASE WHEN pitch_pattern = '' THEN ? ELSE pitch_pattern END
                    WHERE expression = ? AND reading = ?
                    """,
                    (ru, jlpt, freq, pitch, expr, read),
                )

            # Enrich blank kanji.meanings_ru & auto-generated mnemonic_ru offline from JMdict
            kanji_rows = conn.execute(
                "SELECT literal, kunyomi, meanings_en, meanings_ru, prereq_kanji, mnemonic_ru FROM kanji"
            ).fetchall()
            new_ru_by_lit: Dict[str, str] = {}
            en_head_by_lit: Dict[str, str] = {}
            for lit, kun, m_en, m_ru, prereqs, mn_ru in kanji_rows:
                en_head_by_lit[lit] = m_en.split(";")[0].strip() if m_en else ""
                new_ru_by_lit[lit] = m_ru.strip() or resolve_kanji_ru_meaning(
                    lit=lit,
                    kunyomi=kun,
                    meanings_en=m_en,
                    native_ru="",
                    jmd_1char=jmd_1char,
                    jmd_er=jmd_er,
                    jmd_comp_by_kanji=jmd_comp_by_kanji,
                    en_exact_ru=en_exact_ru,
                )
            kanji_ru_updates: List[Tuple[str, str, str]] = []
            for lit, kun, m_en, m_ru, prereqs, old_mn_ru in kanji_rows:
                resolved_ru = new_ru_by_lit[lit]
                mn_ru = old_mn_ru
                if lit not in KANJI_MNEMONICS and prereqs and old_mn_ru.startswith("Состоит из "):
                    comp_list = [c for c in prereqs.split(",") if c][:3]
                    parts_ru = [
                        f"{c} ({(new_ru_by_lit.get(c, '').split(';')[0].strip()) or en_head_by_lit.get(c) or 'ключ'})"
                        for c in comp_list
                    ]
                    head_ru = resolved_ru.split(";")[0].strip() if resolved_ru else (en_head_by_lit.get(lit) or "значение")
                    mn_ru = f"Состоит из {' + '.join(parts_ru)} → {head_ru}."
                kanji_ru_updates.append((resolved_ru, mn_ru, lit))
            conn.executemany("UPDATE kanji SET meanings_ru = ?, mnemonic_ru = ? WHERE literal = ?", kanji_ru_updates)

            # Populate Tatoeba JP-RU-EN sentences
            sent_count, link_count = populate_tatoeba(
                conn, cache_dir, kanji_jlpt_map, max_sentences=55000, cleanup_large_cache=cleanup_large_cache
            )

            # Fetch 14 verified Aozora Bunko Public Domain classics
            aozora_dir = cache_dir / "aozora"
            aozora_ok = 0
            for (aid, url, t_jp, t_en, t_ru, a_jp, a_en, lvl) in AOZORA_CLASSICS:
                content = fetch_aozora_text(url, aozora_dir / f"{aid}.html")
                if content:
                    all_texts.append((aid, t_jp, t_en, t_ru, a_jp, a_en, lvl, "Public Domain (Aozora Bunko)", content))
                    aozora_ok += 1
            print(f"[aozora] Loaded {aozora_ok}/{len(AOZORA_CLASSICS)} classic Japanese works.")
            if cleanup_large_cache and aozora_dir.exists():
                shutil.rmtree(aozora_dir, ignore_errors=True)
        else:
            conn.executemany(
                """
                INSERT INTO lexemes(expression, reading, pos, gloss_en, gloss_ru, freq_rank, jlpt, pitch_pattern)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                CURATED_LEXEME_BOOST,
            )
            lex_count = len(CURATED_LEXEME_BOOST)
            kanji_count = 0
            for (sid, jp, rd, en, ru, jlpt_h, words) in SEED_SENTENCES:
                conn.execute(
                    "INSERT INTO sentences(id, jp, reading, en, ru, jlpt_hint) VALUES (?, ?, ?, ?, ?, ?)",
                    (sid, jp, rd, en, ru, jlpt_h),
                )
                for w in words:
                    conn.execute("INSERT OR IGNORE INTO word_sentences(expression, sentence_id) VALUES (?, ?)", (w, sid))
            sent_count = len(SEED_SENTENCES)
            link_count = sum(len(x[6]) for x in SEED_SENTENCES)

        conn.executemany(
            """
            INSERT INTO grammar_points(id, jlpt, title_jp, formation, category, summary_en, summary_ru, nuance_en, nuance_ru, pattern_regex, examples_json)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            all_grammar,
        )

        conn.executemany(
            """
            INSERT OR REPLACE INTO starter_texts(id, title_jp, title_en, title_ru, author_jp, author_en, level_hint, license, content)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            all_texts,
        )

        conn.executemany(
            """
            INSERT OR REPLACE INTO learning_units(
                id, order_index, stage, jlpt, title_jp, title_en, title_ru,
                summary_en, summary_ru, target_kana, target_kanji, target_words, target_grammar, story_id
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            GUIDED_PATH_UNITS,
        )

        print("[index] Building FTS5 full-text search index...")
        conn.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES('rebuild')")
        conn.execute("INSERT INTO lexemes_fts(lexemes_fts) VALUES('optimize')")

        now_iso = datetime.datetime.now(datetime.timezone.utc).isoformat()
        conn.executemany(
            "INSERT INTO metadata(key, value) VALUES (?, ?)",
            [
                ("schema_version", SCHEMA_VERSION),
                ("build_mode", mode),
                ("built_at", now_iso),
                ("lexeme_count", str(lex_count)),
                ("kanji_count", str(kanji_count)),
                ("stroke_count", str(strokes_count)),
                ("grammar_count", str(len(all_grammar))),
                ("starter_text_count", str(len(all_texts))),
                ("sentence_count", str(sent_count)),
                ("word_sentence_count", str(link_count)),
                ("unit_count", str(len(GUIDED_PATH_UNITS))),
            ],
        )

        conn.commit()
        print("[vacuum] Analyzing and compacting SQLite database...")
        conn.execute("ANALYZE")
        conn.commit()
        conn.execute("VACUUM")
        conn.commit()
    finally:
        conn.close()

    raw_mb = raw_db_path.stat().st_size / (1024.0 * 1024.0)
    print(
        f"[done] Built {raw_db_path} ({raw_mb:.2f} MiB, mode={mode}, "
        f"lexemes={lex_count}, kanji={kanji_count}, strokes={strokes_count}, "
        f"grammar={len(all_grammar)}, texts={len(all_texts)}, sentences={sent_count}, units={len(GUIDED_PATH_UNITS)})"
    )

    if gzip_out:
        gz_target = out_path if out_path.suffix == ".gz" else Path(str(out_path) + ".gz")
        print(f"[gzip] Compressing -> {gz_target}...")
        with open(raw_db_path, "rb") as fin, gzip.open(gz_target, "wb", compresslevel=6) as fout:
            shutil.copyfileobj(fin, fout)
        gz_mb = gz_target.stat().st_size / (1024.0 * 1024.0)
        print(f"[done] Compressed {gz_target} ({gz_mb:.2f} MiB)")
        if raw_db_path != out_path:
            raw_db_path.unlink()


def main() -> int:
    parser = argparse.ArgumentParser(description="Build Tsumugi offline SQLite dictionary DB v3")
    parser.add_argument("--mode", choices=("seed", "full"), default="full")
    parser.add_argument("--out", required=True, help="Output SQLite file path (or .db.gz with --gzip)")
    parser.add_argument("--cache-dir", default="data-pipeline/cache", help="Download cache directory")
    parser.add_argument("--gzip", action="store_true", help="Compress output SQLite DB to .gz")
    parser.add_argument("--keep-large-cache", action="store_true", help="Keep raw Tatoeba archives after build")
    args = parser.parse_args()

    build_db(args.mode, Path(args.out), Path(args.cache_dir), args.gzip, not args.keep_large_cache)
    return 0


if __name__ == "__main__":
    sys.exit(main())

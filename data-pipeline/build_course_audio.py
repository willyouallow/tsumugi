#!/usr/bin/env python3
"""
Tsumugi (紡ぎ) — Multi-Voice Japanese Opus Course Audio Generator
Uses Kokoro-82M v1.0 INT8 ONNX (Apache-2.0, 100% FOSS) + opusenc or FFmpeg.

Generates:
  - 30 exam 聴解 tasks including questions and quick responses
  - All 47 JLPT N5 (25) + N4/N4+ (22) lesson dialogues (352 lines, distinct character voices)
  - All LISTENING exercises across lessons & checkpoints
  - All 10 module stories (60 paragraphs, warm narrator voice)
  - Both recordings for each of the 12 kana minimal pairs
  - Measured pitch contours for dialogue lines in pitch.json
  - app/src/main/assets/course_audio/manifest.json (byKey + byHash lookup for TsumugiAudioEngine)
"""
import concurrent.futures
import glob
import hashlib
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path
import shutil
import tempfile

ROOT = Path(__file__).resolve().parent.parent
CACHE_DIR = ROOT / "data-pipeline" / "cache" / "kokoro"
MODEL_PATH = CACHE_DIR / "kokoro-v1.0.int8.onnx"
VOICES_PATH = CACHE_DIR / "voices-v1.0.bin"
CONFIG_PATH = CACHE_DIR / "config.json"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "course_audio"

# Character -> Kokoro-82M Japanese Voice mapping
VOICE_MAP = {
    "мама юки": "jf_tebukuro",
    "аня": "jf_alpha",
    "юки": "jf_nezumi",
    "кэн": "jm_kumo",
    "ямада": "jm_kumo",
    "сэнсэй": "jm_kumo",
    "такахаси": "jm_kumo",
    "бутё": "jm_kumo",
    "врач": "jm_kumo",
    "доктор": "jm_kumo",
    "официант": "jm_kumo",
    "проводник": "jm_kumo",
    "менеджер": "jm_kumo",
    "директор": "jm_kumo",
    "продавец": "jm_kumo",
    "отец": "jm_kumo",
    "папа": "jm_kumo",
    "сато": "jm_kumo",
    "мама": "jf_tebukuro",
    "официантка": "jf_gongitsune",
    "медсестра": "jf_gongitsune",
    "хана": "jf_nezumi",
    "кассир": "jf_nezumi",
    "регистратор": "jf_nezumi",
    "подруга": "jf_nezumi",
    "учительница": "jf_tebukuro",
    "коллега": "jf_tebukuro",
    "рассказчик": "jf_gongitsune",
}

SPEAKER_VOICES = {
    "anya": "jf_alpha", "ken": "jm_kumo", "yuki": "jf_nezumi",
    "sato": "jm_kumo", "takahashi": "jm_kumo", "yamada": "jm_kumo",
    "yuki_mother": "jf_tebukuro", "yuki_father": "jm_kumo",
    "author": "jm_kumo", "clerk": "jf_gongitsune",
    "station": "jm_kumo", "club": "jm_kumo",
}


def pick_voice(speaker: str, fallback: str = "jf_alpha") -> str:
    low = (speaker or "").lower()
    for key, voice in VOICE_MAP.items():
        if key in low:
            return voice
    return fallback

# Exact Kana (Katakana/Hiragana) -> Kokoro-82M IPA Phoneme table (100% inside config.json vocab!)
KANA_2_IPA = {
    # 2-char palatalized / extended moras first
    "キャ": "kja", "キュ": "kjɯ", "キョ": "kjo", "キェ": "kje",
    "ギャ": "ɡja", "ギュ": "ɡjɯ", "ギョ": "ɡjo", "ギェ": "ɡje",
    "シャ": "ɕa",  "シュ": "ɕɯ",  "ショ": "ɕo",  "シェ": "ɕe",
    "ジャ": "ʥa",  "ジュ": "ʥɯ",  "ジョ": "ʥo",  "ジェ": "ʥe",
    "チャ": "ʨa",  "チュ": "ʨɯ",  "チョ": "ʨo",  "チェ": "ʨe",
    "ヂャ": "ʥa",  "ヂュ": "ʥɯ",  "ヂョ": "ʥo",  "ヂェ": "ʥe",
    "ニャ": "ɲa",  "ニュ": "ɲɯ",  "ニョ": "ɲo",  "ニェ": "ɲe",
    "ヒャ": "ça",  "ヒュ": "çɯ",  "ヒョ": "ço",  "ヒェ": "çe",
    "ビャ": "bja", "ビュ": "bjɯ", "ビョ": "bjo", "ビェ": "bje",
    "ピャ": "pja", "ピュ": "pjɯ", "ピョ": "pjo", "ピェ": "pje",
    "ミャ": "mja", "ミュ": "mjɯ", "ミョ": "mjo", "ミェ": "mje",
    "リャ": "ɾja", "リュ": "ɾjɯ", "リョ": "ɾjo", "リェ": "ɾje",
    "ファ": "ɸa",  "フィ": "ɸi",  "フェ": "ɸe",  "フォ": "ɸo",
    "ティ": "ti",  "ディ": "di",  "トゥ": "tɯ",  "ドゥ": "dɯ",
    "デュ": "djɯ", "テュ": "tjɯ",
    "ウィ": "wi",  "ウェ": "we",  "ウォ": "wo",
    "ヴァ": "va",  "ヴィ": "vi",  "ヴェ": "ve",  "ヴォ": "vo",
    "ツァ": "ʦa",  "ツィ": "ʦi",  "ツェ": "ʦe",  "ツォ": "ʦo",
    "イェ": "je",
    # 1-char moras
    "ア": "a", "イ": "i", "ウ": "ɯ", "エ": "e", "オ": "o",
    "ァ": "a", "ィ": "i", "ゥ": "ɯ", "ェ": "e", "ォ": "o",
    "カ": "ka", "キ": "ki", "ク": "kɯ", "ケ": "ke", "コ": "ko",
    "ガ": "ɡa", "ギ": "ɡi", "グ": "ɡɯ", "ゲ": "ɡe", "ゴ": "ɡo",
    "サ": "sa", "シ": "ɕi", "ス": "sɯ", "セ": "se", "ソ": "so",
    "ザ": "za", "ジ": "ʥi", "ズ": "zɯ", "ゼ": "ze", "ゾ": "zo",
    "タ": "ta", "チ": "ʨi", "ツ": "ʦɯ", "テ": "te", "ト": "to",
    "ダ": "da", "ヂ": "ʥi", "ヅ": "zɯ", "デ": "de", "ド": "do",
    "ナ": "na", "ニ": "ɲi", "ヌ": "nɯ", "ネ": "ne", "ノ": "no",
    "ハ": "ha", "ヒ": "çi", "フ": "ɸɯ", "ヘ": "he", "ホ": "ho",
    "バ": "ba", "ビ": "bi", "ブ": "bɯ", "ベ": "be", "ボ": "bo",
    "パ": "pa", "ピ": "pi", "プ": "pɯ", "ペ": "pe", "ポ": "po",
    "マ": "ma", "ミ": "mi", "ム": "mɯ", "メ": "me", "モ": "mo",
    "ヤ": "ja", "ユ": "jɯ", "ヨ": "jo",
    "ャ": "ja", "ュ": "jɯ", "ョ": "jo",
    "ラ": "ɾa", "リ": "ɾi", "ル": "ɾɯ", "レ": "ɾe", "ロ": "ɾo",
    "ワ": "wa", "ヲ": "o",  "ン": "ɴ",  "ッ": "ʔ",  "ー": "ː",
    "ヴ": "vɯ", "ヵ": "ka", "ヶ": "ke",
    # Punctuation
    "、": ", ", "。": ". ", "！": "! ", "？": "? ", "・": " ",
    "「": " ", "」": " ", "『": " ", "』": " ", "（": " ", "）": " ",
    ",": ", ", ".": ". ", "!": "! ", "?": "? ", "…": "… ",
}

def hira_to_kata(s: str) -> str:
    out = []
    for ch in s:
        o = ord(ch)
        if 0x3041 <= o <= 0x3096:
            out.append(chr(o + 0x60))
        else:
            out.append(ch)
    return "".join(out)

def kana_to_kokoro_ipa(text: str, vocab: dict) -> str:
    # Convert hiragana to katakana and map moras to Kokoro IPA
    kata = hira_to_kata(text.strip())
    # Fix common particle reading when raw hiragana/katakana is supplied
    out = []
    i = 0
    n = len(kata)
    while i < n:
        if i + 2 <= n and kata[i:i+2] in KANA_2_IPA:
            out.append(KANA_2_IPA[kata[i:i+2]])
            i += 2
        elif kata[i] in KANA_2_IPA:
            out.append(KANA_2_IPA[kata[i]])
            i += 1
        elif kata[i] in (" ", "\u3000", "\n", "\t"):
            if out and not out[-1].endswith(" "):
                out.append(" ")
            i += 1
        else:
            if kata[i] not in "—〜「」『』：・～―":
                raise ValueError(f"Unmapped sound {kata[i]!r} in {text!r}")
            out.append(" ")
            i += 1
    ipa = re.sub(r"\s+", " ", "".join(out)).strip()
    # Keep strictly characters present in Kokoro vocab
    return "".join(c for c in ipa if c in vocab)

def normalize_for_hash(raw: str) -> str:
    s = raw.strip()
    s = re.sub(r"[\s\u3000「」『』（）()・]", "", s)
    return s.replace("?", "？").replace("!", "！")

def hash12(raw: str) -> str:
    norm = normalize_for_hash(raw)
    return hashlib.sha256(norm.encode("utf-8")).hexdigest()[:12]

# Particle-corrected phonetic readings (は→わ, へ→え) for Chokai synthesis while
# preserving orthographic kana readings in ChokaiAndOutputCatalog.kt for learner UI.
CHOKAI_AUDIO_READINGS = {
    "chokai_chokai_n5_01_1": "じゅうじわどうですか。",
    "chokai_chokai_n5_01_q": "ふたりわなんじにあいますか。",
    "chokai_chokai_n5_02_2": "わたしわあいすてぃーにします。あ、やっぱりきょうわさむいから、あたたかいこうちゃにしてください。",
    "chokai_chokai_n5_02_q": "ゆきさんわなにをたのみましたか。",
    "chokai_chokai_n5_03_0": "すみません、このりんごわひとついくらですか。",
    "chokai_chokai_n5_03_3": "みかんわいつつでにひゃくごじゅうえんです。ぜんぶでろっぴゃくごじゅうえんです。",
    "chokai_chokai_n5_04_1": "はじめわうみえいくつもりでした。でも、てんきよほうでわあめだそうです。",
    "chokai_chokai_n5_05_3": "いいえ、そこわまがらないで、ふたつめのかどをひだりにまがってください。すぐみぎがわにとしょかんがあります。",
    "chokai_chokai_n4_01_0": "ぶちょう、ごごにじのかいぎわさんがいのへやでよろしいでしょうか。",
    "chokai_chokai_n4_01_1": "あ、さっきでんわがあって、さんがいわえあこんがこしょうしたらしいんだ。",
    "chokai_chokai_n4_01_2": "でわ、ごかいのだいかいぎしつにうつしましょうか。",
    "chokai_chokai_n4_01_3": "ごかいわさんじまでほかのぶがつかっているよ。しかたないから、かいぎをさんじからにして、ごかいでやろう。",
    "chokai_chokai_n4_02_2": "じゃあ、りょうりのほんか、かわいいまぐかっぷわ？",
    "chokai_chokai_n4_02_q": "ふたりわゆきさんになにをあげることにしましたか。",
    "chokai_chokai_n4_03_2": "いいえ、しろいくすりわまいしょくご、つまりごはんのあとでのんでください。でも、きいろいくすりわねつがあるときだけでいいですよ。",
    "chokai_chokai_n4_03_3": "わかりました。ねつがさがったら、きいろいのわのまなくてもいいんですね。",
    "chokai_chokai_n4_03_q": "きいろいくすりわいつのみますか。",
    "chokai_chokai_n4_04_1": "やこうばすわやすいけど、あまりねられないからつかれちゃうよね。",
    "chokai_chokai_n4_04_2": "たしかに。じゃあ、いきわしんかんせんにして、かえりだけばすわどう？かえったらつぎのひやすみだし。",
    "chokai_chokai_n4_04_q": "ふたりわきょうとえどうやっていきますか（いき・かえり）。",
    "chokai_chokai_n4_05_1": "きんようび？わたしわひるならだいじょうぶだけど、よるわようじがあるんだ。",
    "chokai_chokai_n4_05_2": "わたしのしふとわちょうどごぜんじゅうじからごごさんじまでなんです！",
    "chokai_chokai_n5_06_0": "ふくろわ いりますか。",
    "chokai_chokai_n5_10_0": "この かさわ だれのですか。",
    "chokai_chokai_n5_11_1": "すみません、わたしわ こうちゃが いいです。",
    "chokai_chokai_n5_12_0": "バスわ くじに きますか。",
    "chokai_chokai_n5_12_1": "きょうわ にちようびだから、くじはんですよ。",
    "chokai_chokai_n5_13_1": "たまごわ まだ あります。ぎゅうにゅうを おねがいします。",
    "chokai_chokai_n5_14_0": "かぎわ つくえの うえですか。",
    "chokai_chokai_n5_14_q": "かぎわ どこですか。",
    "chokai_chokai_n5_15_0": "あるいて こうえんえ いきましょう。",
    "chokai_chokai_n5_15_1": "ちょっと とおいですね。バスわ どうですか。",
    "chokai_chokai_n4_06_0": "さいはいたつわなんじごろがよろしいですか。",
    "chokai_chokai_n4_08_0": "このでんしゃわしんじゅくにとまりますか。",
    "chokai_chokai_n4_12_0": "しゅざいわさんじからでしたね。",
    "chokai_chokai_n4_13_1": "ありがとう。かいぎしつにはこぶのわわたしがやるね。",
    "chokai_chokai_n4_13_2": "じゃ、ぼくわおちゃをよういするよ。",
    "chokai_chokai_n4_13_q": "おんなのひとわ なにを しますか。",
    "chokai_chokai_n4_14_1": "げつようびわやすみのはずだよ。",
    "chokai_chokai_n4_15_2": "ほんとうだ。きょうわかわずにかえろう。",
}

def extract_chokai_lines():
    kt_path = ROOT / "core/nlp/src/main/kotlin/org/tsumugi/core/nlp/ChokaiAndOutputCatalog.kt"
    txt = kt_path.read_text(encoding="utf-8")
    items = []
    # Split by ChokaiDialogue blocks
    blocks = txt.split("ChokaiDialogue(")[1:]
    for b in blocks:
        m_id = re.search(r'id\s*=\s*"([^"]+)"', b)
        if not m_id:
            continue
        cid = m_id.group(1)
        lines = re.findall(r'ChokaiLine\(\s*"([^"]+)"\s*,\s*"([^"]+)"\s*,\s*"([^"]+)"', b)
        for idx, (speaker, jp, reading) in enumerate(lines):
            key = f"chokai_{cid}_{idx}"
            items.append({
                "key": key,
                "jp": jp,
                "reading": CHOKAI_AUDIO_READINGS.get(key, reading),
                "voice": pick_voice(speaker, "jf_alpha"),
            })
        m_q = re.search(r'questionJp\s*=\s*"([^"]+)"', b)
        if m_q:
            q_jp = m_q.group(1)
            q_key = f"chokai_{cid}_q"
            items.append({
                "key": q_key,
                "jp": q_jp,
                "reading": CHOKAI_AUDIO_READINGS.get(q_key, q_jp.replace("払い", "はらい")),
                "voice": "jf_gongitsune",
            })
    return items

def collect_all_tasks():
    tasks = []
    # 1. Exam 聴解 dialogues (43 lines)
    tasks.extend(extract_chokai_lines())
    curriculum = next((ROOT / "core/nlp/src/main").rglob("KanaCurriculum.kt")).read_text()
    pairs = re.findall(r'MinimalPair\(PracticeWord\("([^"]+)"[^\n]*?PracticeWord\("([^"]+)"', curriculum)
    if not pairs:
        raise ValueError("No minimal pairs found")
    for idx, pair in enumerate(pairs):
        for side, word in enumerate(pair):
            tasks.append({"key": f"kana_{idx}_{side}", "jp": word,
                          "reading": word, "voice": "jf_alpha"})

    # 2. All 47 N5 + N4 lesson dialogues + LISTENING exercises
    lesson_files = sorted(glob.glob(str(ROOT / "app/src/main/assets/course/n5/lesson_*.json"))) + \
                   sorted(glob.glob(str(ROOT / "app/src/main/assets/course/n4/lesson_*.json")))
    lesson_files += sorted(glob.glob(str(ROOT / "app/src/main/assets/course/*/checkpoint_*.json")))
    for lf in lesson_files:
        d = json.loads(Path(lf).read_text(encoding="utf-8"))
        lid = d["id"]
        for idx, line in enumerate(d.get("dialogue", [])):
            jp = line.get("jp", "").strip()
            rd = line.get("audioReading") or line["reading"].strip()
            if jp:
                tasks.append({
                    "key": f"dlg_{lid}_{idx}",
                    "jp": jp,
                    "reading": rd,
                    "voice": SPEAKER_VOICES[line["speakerId"]],
                })
        # LISTENING exercises with kana-readable audioText
        for idx, ex in enumerate(d.get("exercises", d.get("questions", []))):
            if ex.get("kind", "").upper() == "LISTENING":
                at = (ex.get("audioText") or ex.get("promptJp") or "").strip()
                if at:
                    # Only if predominantly kana or has kana reading
                    tasks.append({
                        "key": f"listen_{lid}_{idx}",
                        "jp": at,
                        "reading": ex["audioReading"],
                        "voice": "jf_gongitsune",
                    })

    # 3. All 10 module stories (narrator voice, using kana reading if present)
    story_files = sorted(glob.glob(str(ROOT / "app/src/main/assets/course/n5/story_*.json"))) + \
                  sorted(glob.glob(str(ROOT / "app/src/main/assets/course/n4/story_*.json")))
    for sf in story_files:
        d = json.loads(Path(sf).read_text(encoding="utf-8"))
        sid = d["id"]
        for idx, p in enumerate(d.get("paragraphs", [])):
            jp = p.get("jp", "").strip()
            rd = p.get("audioReading") or p["reading"].strip()
            if jp and rd:
                tasks.append({
                    "key": f"story_{sid}_{idx}",
                    "jp": jp,
                    "reading": rd,
                    "voice": "jf_gongitsune",
                })

    # 4. All 12 modern N3-N2 graded readings (60 paragraphs, varied Japanese narrator voices)
    extra_readings_path = ROOT / "data-pipeline/extra_readings_n3_n2.json"
    if extra_readings_path.exists():
        reading_voices = {
            "modern_n3_remote_work": "jf_alpha",
            "modern_n3_shinkansen_ekiben": "jm_kumo",
            "modern_n3_konbini_seasons": "jf_nezumi",
            "modern_n3_baito_cafe": "jf_alpha",
            "modern_n3_used_bookstore": "jm_kumo",
            "modern_n3_garbage_sorting": "jf_tebukuro",
            "modern_n2_digital_detox": "jm_kumo",
            "modern_n2_regional_revitalization": "jf_gongitsune",
            "modern_n2_washoku_dashi": "jf_tebukuro",
            "modern_n2_workstyle_career": "jm_kumo",
            "modern_n2_disaster_preparedness": "jf_gongitsune",
            "modern_n2_language_nuance": "jf_gongitsune",
        }
        for r in json.loads(extra_readings_path.read_text(encoding="utf-8")):
            rid = r["id"]
            paras = [p.strip() for p in r["content"].split("\n\n") if p.strip()]
            prons = r.get("paragraphReadings") or []
            if len(prons) != len(paras):
                raise ValueError(f"{rid}: paragraphReadings count mismatch ({len(prons)} vs {len(paras)})")
            voice = reading_voices.get(rid, "jf_gongitsune")
            for idx, (jp, rd) in enumerate(zip(paras, prons)):
                tasks.append({
                    "key": f"read_{rid}_{idx}",
                    "jp": jp,
                    "reading": rd,
                    "voice": voice,
                })

    return tasks

import threading

_TLS = threading.local()
_VOCAB_GLOBAL = None
_VOICES_GLOBAL = None

def _get_session():
    import onnxruntime as ort
    sess = getattr(_TLS, "sess", None)
    if sess is None:
        opts = ort.SessionOptions()
        opts.intra_op_num_threads = 2
        opts.inter_op_num_threads = 1
        opts.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
        sess = ort.InferenceSession(str(MODEL_PATH), sess_options=opts, providers=["CPUExecutionProvider"])
        _TLS.sess = sess
    return sess

def file_digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def fingerprint(task):
    return hashlib.sha256(json.dumps(
        ["kokoro-v1.0-int8-ja-2", task["jp"], task["reading"], task["voice"]],
        ensure_ascii=False, separators=(",", ":")
    ).encode()).hexdigest()


def _synth_one(task):
    import numpy as np
    key = task["key"]
    out_file = OUT_DIR / f"{key}.ogg"
    stamp = CACHE_DIR / "stamps" / key
    digest = fingerprint(task)
    cached = stamp.read_text() if stamp.exists() else ""
    if out_file.exists() and out_file.stat().st_size > 400:
        checksum = file_digest(out_file)
        if (cached == digest + ":" + checksum or
                (_OLD_SIGNATURES.get(key) == digest and _OLD_CHECKSUMS.get(key) == checksum)):
            return (key, task["jp"], task["reading"], True, "cached")

    ipa = kana_to_kokoro_ipa(task["reading"], _VOCAB_GLOBAL)
    if len(ipa) < 2:
        return (key, task["jp"], task["reading"], False, "empty_ipa")

    # Split long paragraphs gently on sentence boundaries so tokens <= 420
    chunks = [c.strip() for c in re.split(r"(?<=[.!?])\s+", ipa) if c.strip()]
    if not chunks:
        chunks = [ipa]

    sess = _get_session()
    pcm_parts = []
    voice_arr = _VOICES_GLOBAL[task["voice"]]
    for ch in chunks:
        tids = [_VOCAB_GLOBAL[c] for c in ch if c in _VOCAB_GLOBAL]
        if len(tids) > 450:
            raise ValueError(f"{key}: sentence too long, split the source at a natural pause")
        if not tids:
            continue
        style = voice_arr[min(len(tids), len(voice_arr) - 1)].astype(np.float32)
        if style.ndim == 1:
            style = style[None, :]
        tokens = np.array([[0] + tids + [0]], dtype=np.int64)
        audio = sess.run(None, {
            "tokens": tokens,
            "style": style,
            "speed": np.array([1.0], dtype=np.float32),
        })[0].flatten()
        pcm_parts.append(audio)
        if len(chunks) > 1:
            pcm_parts.append(np.zeros(int(24000 * 0.25), dtype=np.float32))

    if not pcm_parts:
        return (key, task["jp"], task["reading"], False, "no_audio")

    full_audio = np.concatenate(pcm_parts)
    # Peak-normalize gently to -1 dB to keep all voices consistent
    peak = float(np.max(np.abs(full_audio))) if len(full_audio) else 0.0
    if peak < 1e-4:
        return (key, task["jp"], task["reading"], False, "silent")
    full_audio = np.clip(full_audio / max(peak, 0.95) * 0.92, -1.0, 1.0)
    pcm16 = (full_audio * 32767.0).astype("<i2").tobytes()

    with tempfile.TemporaryDirectory(dir=OUT_DIR) as tmp:
        target = Path(tmp) / out_file.name
        if shutil.which("opusenc"):
            cmd = ["opusenc", "--quiet", "--raw", "--raw-bits", "16", "--raw-rate", "24000",
                   "--raw-chan", "1", "--bitrate", "24", "--speech", "-", str(target)]
        else:
            cmd = ["ffmpeg", "-v", "error", "-f", "s16le", "-ar", "24000", "-ac", "1",
                   "-i", "pipe:0", "-c:a", "libopus", "-b:a", "24k", "-application", "voip", str(target)]
        subprocess.run(cmd, input=pcm16, check=True)
        if target.stat().st_size < 400:
            raise ValueError(f"{key}: empty recording")
        target.replace(out_file)
    stamp.write_text(digest + ":" + file_digest(out_file))
    return (key, task["jp"], task["reading"], True, "ok")


_OLD_SIGNATURES = {}
_OLD_CHECKSUMS = {}


def main():
    import numpy as np
    manifest_path = OUT_DIR / "manifest.json"
    if manifest_path.exists():
        previous = json.loads(manifest_path.read_text())
        _OLD_SIGNATURES.update(previous.get("signatures", {}))
        _OLD_CHECKSUMS.update(previous.get("checksums", {}))
    (CACHE_DIR / "stamps").mkdir(parents=True, exist_ok=True)
    global _VOCAB_GLOBAL, _VOICES_GLOBAL
    if not MODEL_PATH.exists() or not VOICES_PATH.exists():
        print("Missing Kokoro model files in", CACHE_DIR, file=sys.stderr)
        sys.exit(1)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    _VOCAB_GLOBAL = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))["vocab"]
    tasks = collect_all_tasks()
    if len({t["key"] for t in tasks}) != len(tasks):
        raise ValueError("Duplicate recording key")
    with np.load(str(VOICES_PATH)) as voices:
        _VOICES_GLOBAL = {voice: voices[voice] for voice in {t["voice"] for t in tasks}}
    for task in tasks:
        kana_to_kokoro_ipa(task["reading"], _VOCAB_GLOBAL)
    print(f"[kokoro] Starting synthesis of {len(tasks)} multi-voice Japanese Opus tracks...", flush=True)
    t0 = time.time()

    by_key = {}
    by_hash = {}
    ok_count = 0
    skip_count = 0

    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        for i, (key, jp, rd, ok, status) in enumerate(pool.map(_synth_one, tasks), 1):
            if ok:
                ok_count += 1
                fname = f"{key}.ogg"
                by_key[key] = fname
                h_jp = hash12(jp)
                if h_jp:
                    by_hash.setdefault(h_jp, fname)
                h_rd = hash12(rd)
                if h_rd:
                    by_hash.setdefault(h_rd, fname)
            else:
                skip_count += 1
            if i % 40 == 0 or i == len(tasks):
                elapsed = time.time() - t0
                print(f"[kokoro] {i}/{len(tasks)} done (ok={ok_count}, skip={skip_count}) in {elapsed:.1f}s", flush=True)

    if skip_count:
        raise RuntimeError(f"{skip_count} failed recordings")
    import pitch
    measured = {name: pitch.contour(OUT_DIR / name) for key, name in by_key.items() if key.startswith("dlg_")}
    pitch_tmp = OUT_DIR / "pitch.tmp"
    pitch_tmp.write_text(json.dumps(measured, separators=(",", ":")))
    pitch_tmp.replace(OUT_DIR / "pitch.json")
    manifest = {
        "checksums": {k: file_digest(OUT_DIR / v) for k, v in by_key.items()},
        "pitchChecksum": file_digest(OUT_DIR / "pitch.json"),
        "signatures": {t["key"]: fingerprint(t) for t in tasks},
        "engine": "Kokoro-82M-v1.0-int8 (Apache-2.0)",
        "format": "ogg/opus 24kbps speech mono",
        "count": len(by_key),
        "byKey": by_key,
        "byHash": by_hash,
    }
    tmp = manifest_path.with_suffix(".tmp")
    tmp.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    tmp.replace(manifest_path)
    total_bytes = sum(p.stat().st_size for p in OUT_DIR.glob("*.ogg"))
    print(f"[kokoro] DONE! {len(by_key)} Opus tracks = {total_bytes / (1024*1024):.2f} MiB in {time.time()-t0:.1f}s", flush=True)

if __name__ == "__main__":
    main()

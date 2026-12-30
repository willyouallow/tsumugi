package org.tsumugi.feature.reader

import org.tsumugi.core.model.AppThemeMode
import org.tsumugi.core.model.FuriganaMode
import org.tsumugi.core.model.KnowledgeStatus
import org.tsumugi.core.model.ReaderOrientation
import org.tsumugi.core.model.TextToken
import org.tsumugi.core.nlp.KanaUtils

/**
 * Generates an isolated, zero-network HTML document for Android WebView supporting
 * authentic vertical-rl (縦書き) and horizontal-tb (横書き) Japanese typography,
 * adaptive Knowledge Graph ruby furigana, i+1 sentence highlighting, and 1-tap lookup.
 */
object ReaderHtmlBuilder {

    private data class ReaderPalette(
        val bg: String,
        val fg: String,
        val muted: String,
        val unknownUnderline: String,
        val learningUnderline: String,
        val iPlusOneBg: String,
    )

    fun buildHtml(
        titleJp: String,
        rawText: String,
        tokens: List<TextToken>,
        orientation: ReaderOrientation,
        furiganaMode: FuriganaMode,
        themeMode: AppThemeMode,
        fontSizeSp: Int,
        highlightIPlusOne: Boolean,
        initialScrollPercent: Float = 0f,
        knownKanji: Set<String> = emptySet(),
        fluencyMode: Boolean = false,
    ): String {
        val (bg, fg, muted, unknownUnderline, learningUnderline, iPlusOneBg) = when (themeMode) {
            AppThemeMode.WASHI_LIGHT -> ReaderPalette("#F7F4EE", "#1C1B18", "#6B6559", "rgba(184,67,46,0.42)", "rgba(46,74,98,0.45)", "rgba(217,164,65,0.16)")
            AppThemeMode.SUMI_AMOLED -> ReaderPalette("#000000", "#ECE8DF", "#A09A8E", "rgba(226,115,94,0.48)", "rgba(127,168,202,0.50)", "rgba(227,179,65,0.15)")
            AppThemeMode.E_INK -> ReaderPalette("#FFFFFF", "#000000", "#333333", "#555555", "#777777", "#EAEAEA")
        }

        val isVertical = orientation == ReaderOrientation.VERTICAL_RL
        val tokenDecorCss = if (fluencyMode) {
            ""
        } else if (isVertical) {
            """
            .tok-new {
              border-left: 1.5px dotted $unknownUnderline;
              padding-left: 2px;
            }
            .tok-learning {
              border-left: 1.5px dashed $learningUnderline;
              padding-left: 2px;
            }
            """.trimIndent()
        } else {
            """
            .tok-new {
              text-decoration: underline dotted $unknownUnderline;
              text-underline-offset: 4px;
            }
            .tok-learning {
              text-decoration: underline dashed $learningUnderline;
              text-underline-offset: 4px;
            }
            """.trimIndent()
        }

        val layoutCss = if (isVertical) {
            """
            html {
              height: 100%;
              margin: 0;
              padding: 0;
              background-color: $bg;
              writing-mode: vertical-rl;
              -webkit-writing-mode: vertical-rl;
              text-orientation: mixed;
            }
            body {
              height: 100%;
              min-width: 100%;
              margin: 0;
              padding: 24px 28px 28px 28px;
            }
            h1 {
              font-size: 1.3em;
              font-weight: 600;
              margin: 0 0 0 1.4em;
              padding-top: 0.4em;
              color: $fg;
            }
            p {
              margin: 0 0 0 0.85em;
              text-indent: 1em;
            }
            """.trimIndent()
        } else {
            """
            html, body {
              width: 100%;
              min-height: 100%;
              margin: 0;
              padding: 0;
              background-color: $bg;
            }
            body {
              writing-mode: horizontal-tb;
              max-width: 720px;
              margin: 0 auto;
              padding: 18px 22px 72px 22px;
            }
            h1 {
              font-size: 1.35em;
              font-weight: 600;
              margin: 0 0 1em 0;
              color: $fg;
            }
            p {
              margin: 0 0 1em 0;
              text-indent: 1em;
            }
            """.trimIndent()
        }

        val clampedPct = initialScrollPercent.coerceIn(0f, 1f)
        val initScrollJs = if (isVertical) {
            """
            var __tsVertNeg = false;
            window.addEventListener('load', function() {
              try {
                var maxX = Math.max(0, document.documentElement.scrollWidth - window.innerWidth);
                if (maxX > 0) {
                  window.scrollTo(-1, 0);
                  __tsVertNeg = (window.scrollX < 0);
                  if (__tsVertNeg) {
                    window.scrollTo(-maxX * $clampedPct, 0);
                  } else {
                    window.scrollTo(maxX * (1.0 - $clampedPct), 0);
                  }
                }
              } catch (e) {}
            });
            var __tsTimer = null;
            window.addEventListener('scroll', function() {
              if (__tsTimer) clearTimeout(__tsTimer);
              __tsTimer = setTimeout(function() {
                var maxX = Math.max(1, document.documentElement.scrollWidth - window.innerWidth);
                var pct = __tsVertNeg ? (-window.scrollX / maxX) : (1.0 - (window.scrollX / maxX));
                if (window.TsumugiBridge && window.TsumugiBridge.onScrollProgress) {
                  window.TsumugiBridge.onScrollProgress(Math.max(0, Math.min(1, pct)));
                }
              }, 350);
            });
            """.trimIndent()
        } else {
            """
            window.addEventListener('load', function() {
              try {
                var maxY = Math.max(0, document.documentElement.scrollHeight - window.innerHeight);
                window.scrollTo(0, maxY * $clampedPct);
              } catch (e) {}
            });
            var __tsTimer = null;
            window.addEventListener('scroll', function() {
              if (__tsTimer) clearTimeout(__tsTimer);
              __tsTimer = setTimeout(function() {
                var maxY = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
                var pct = window.scrollY / maxY;
                if (window.TsumugiBridge && window.TsumugiBridge.onScrollProgress) {
                  window.TsumugiBridge.onScrollProgress(Math.max(0, Math.min(1, pct)));
                }
              }, 350);
            });
            """.trimIndent()
        }

        val effectiveFurigana = if (fluencyMode) FuriganaMode.NONE else furiganaMode
        val effectiveHighlightI1 = !fluencyMode && highlightIPlusOne
        val peekRubyEnabled = !fluencyMode && (effectiveFurigana == FuriganaMode.NONE || effectiveFurigana == FuriganaMode.SMART_ADAPTIVE)
        val bodyHtml = renderTokensToHtml(rawText, tokens, effectiveFurigana, effectiveHighlightI1, knownKanji, emitHiddenPeekRuby = !fluencyMode && effectiveFurigana == FuriganaMode.NONE)
        val bodyClass = buildList {
            if (effectiveFurigana == FuriganaMode.SMART_ADAPTIVE) add("adaptive-ruby")
            if (!fluencyMode && effectiveFurigana == FuriganaMode.NONE) add("none-ruby")
            if (fluencyMode) add("fluency-mode")
        }.joinToString(" ")

        val lookupListenerJs = if (fluencyMode) {
            """
            (function() {
              var contentEl = document.getElementById('content');
              var lpTimer = null;
              var startX = 0, startY = 0;
              function fireLookup(target) {
                var el = target && target.closest ? target.closest('[data-offset]') : null;
                if (!el) return;
                var offset = parseInt(el.getAttribute('data-offset'), 10);
                var sentEl = el.closest('[data-sentence]');
                var sentence = sentEl ? sentEl.getAttribute('data-sentence') : '';
                if (window.TsumugiBridge && window.TsumugiBridge.onWordTap) {
                  window.TsumugiBridge.onWordTap(offset, sentence);
                }
              }
              contentEl.addEventListener('touchstart', function(e) {
                if (!e.touches || e.touches.length !== 1) return;
                startX = e.touches[0].clientX;
                startY = e.touches[0].clientY;
                var target = e.target;
                if (lpTimer) clearTimeout(lpTimer);
                lpTimer = setTimeout(function() {
                  lpTimer = null;
                  fireLookup(target);
                }, 460);
              }, { passive: true });
              contentEl.addEventListener('touchmove', function(e) {
                if (!lpTimer || !e.touches || !e.touches.length) return;
                var dx = Math.abs(e.touches[0].clientX - startX);
                var dy = Math.abs(e.touches[0].clientY - startY);
                if (dx > 14 || dy > 14) { clearTimeout(lpTimer); lpTimer = null; }
              }, { passive: true });
              contentEl.addEventListener('touchend', function() {
                if (lpTimer) { clearTimeout(lpTimer); lpTimer = null; }
              }, { passive: true });
              contentEl.addEventListener('touchcancel', function() {
                if (lpTimer) { clearTimeout(lpTimer); lpTimer = null; }
              }, { passive: true });
              contentEl.addEventListener('contextmenu', function(e) {
                e.preventDefault();
                fireLookup(e.target);
              });
            })();
            """.trimIndent()
        } else if (peekRubyEnabled) {
            """
            (function() {
              var peekTimers = new WeakMap();
              document.getElementById('content').addEventListener('click', function(e) {
                var sel = window.getSelection ? window.getSelection().toString() : '';
                if (sel && sel.trim().length > 0) return;
                var el = e.target.closest('[data-offset]');
                if (!el) return;
                var hasHiddenRt = el.querySelector('rt') && (
                  document.body.classList.contains('none-ruby') ||
                  (document.body.classList.contains('adaptive-ruby') && (el.classList.contains('tok-known') || el.classList.contains('tok-kanji-known')))
                );
                if (hasHiddenRt && !el.classList.contains('tok-peek')) {
                  el.classList.add('tok-peek');
                  var prev = peekTimers.get(el);
                  if (prev) clearTimeout(prev);
                  peekTimers.set(el, setTimeout(function() {
                    el.classList.remove('tok-peek');
                    peekTimers.delete(el);
                  }, 2500));
                  return;
                }
                if (el.classList.contains('tok-peek')) {
                  var pt = peekTimers.get(el);
                  if (pt) clearTimeout(pt);
                  el.classList.remove('tok-peek');
                  peekTimers.delete(el);
                }
                var offset = parseInt(el.getAttribute('data-offset'), 10);
                var sentEl = el.closest('[data-sentence]');
                var sentence = sentEl ? sentEl.getAttribute('data-sentence') : '';
                if (window.TsumugiBridge && window.TsumugiBridge.onWordTap) {
                  window.TsumugiBridge.onWordTap(offset, sentence);
                }
              });
            })();
            """.trimIndent()
        } else {
            """
            document.getElementById('content').addEventListener('click', function(e) {
              var sel = window.getSelection ? window.getSelection().toString() : '';
              if (sel && sel.trim().length > 0) return;
              var el = e.target.closest('[data-offset]');
              if (!el) return;
              var offset = parseInt(el.getAttribute('data-offset'), 10);
              var sentEl = el.closest('[data-sentence]');
              var sentence = sentEl ? sentEl.getAttribute('data-sentence') : '';
              if (window.TsumugiBridge && window.TsumugiBridge.onWordTap) {
                window.TsumugiBridge.onWordTap(offset, sentence);
              }
            });
            """.trimIndent()
        }

        return """
            <!DOCTYPE html>
            <html lang="ja">
            <head>
            <meta charset="utf-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0" />
            <style>
              * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
              body {
                background-color: $bg;
                color: $fg;
                font-family: "Noto Serif CJK JP", "Droid Serif", serif;
                font-size: ${fontSizeSp}px;
                line-height: 2.15;
                letter-spacing: 0.04em;
                word-break: normal;
                overflow-wrap: break-word;
                line-break: strict;
              }
              body.none-ruby, body.fluency-mode {
                line-height: 1.85;
              }
              $layoutCss
              ruby {
                white-space: nowrap;
              }
              ruby rt {
                font-size: 0.46em;
                color: $muted;
                user-select: none;
              }
              body.adaptive-ruby .tok-known rt,
              body.adaptive-ruby .tok-kanji-known rt {
                visibility: hidden;
              }
              body.none-ruby .tok:not(.tok-peek) rt {
                display: none;
              }
              .tok-peek rt {
                display: ruby-text !important;
                visibility: visible !important;
                color: $fg !important;
              }
              body.fluency-mode {
                -webkit-user-select: none;
                user-select: none;
              }
              .bunsetsu, .tok, .fn {
                white-space: nowrap;
              }
              .tok {
                cursor: pointer;
                border-radius: 3px;
              }
              $tokenDecorCss
              .sent-i1 {
                background-color: $iPlusOneBg;
                border-radius: 4px;
              }
            </style>
            </head>
            <body class="$bodyClass">
              <h1>${escapeHtml(titleJp)}</h1>
              <div id="content">$bodyHtml</div>
              <script>
                $initScrollJs
                window.__tsumugiPatchStatus = function(key, status) {
                  var nodes = document.querySelectorAll('[data-key]');
                  for (var i = 0; i < nodes.length; i++) {
                    var n = nodes[i];
                    if (n.getAttribute('data-key') !== key) continue;
                    n.classList.remove('tok-new', 'tok-learning', 'tok-known', 'tok-kanji-known');
                    if (status === 'NEW') n.classList.add('tok-new');
                    else if (status === 'LEARNING') n.classList.add('tok-learning');
                    else if (status === 'KNOWN' || status === 'IGNORED') n.classList.add('tok-known');
                  }
                };
                $lookupListenerJs
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun renderTokensToHtml(
        rawText: String,
        tokens: List<TextToken>,
        furiganaMode: FuriganaMode,
        highlightIPlusOne: Boolean,
        knownKanji: Set<String> = emptySet(),
        emitHiddenPeekRuby: Boolean = false,
    ): String {
        val sb = StringBuilder(rawText.length * 4)
        val paragraphs = mutableListOf<List<TextToken>>()
        var currentPara = mutableListOf<TextToken>()

        for (tok in tokens) {
            if (tok.surface == "\n") {
                if (currentPara.isNotEmpty()) {
                    paragraphs.add(currentPara)
                    currentPara = mutableListOf()
                }
            } else {
                currentPara.add(tok)
            }
        }
        if (currentPara.isNotEmpty()) paragraphs.add(currentPara)

        for (para in paragraphs) {
            sb.append("<p>")
            val sentences = splitIntoSentences(para)
            for (sent in sentences) {
                val sentenceText = sent.joinToString("") { it.surface }.trim()
                val contentTokens = sent.filter { it.isContentWord }
                val unknownUnique = contentTokens
                    .filter { it.status != KnowledgeStatus.KNOWN && it.status != KnowledgeStatus.IGNORED }
                    .map { it.resolvedKnowledgeKey }
                    .toSet()
                val isIPlusOne = highlightIPlusOne && contentTokens.size >= 2 && unknownUnique.size == 1

                val sentClass = if (isIPlusOne) " class=\"sent-i1\"" else ""
                sb.append("<span$sentClass data-sentence=\"${escapeAttr(sentenceText)}\">")
                val closingPunct = "。、．，！？!?,.:;）」』】〉》〕］）…・ー〜"
                val openingPunct = "「『（【《〈〔［("
                var inBunsetsu = false
                for (tokIdx in sent.indices) {
                    val tok = sent[tokIdx]
                    val nextTok = sent.getOrNull(tokIdx + 1)
                    val nextSurface = nextTok?.surface.orEmpty()
                    val endsWithOpening = tok.surface.isNotEmpty() && tok.surface.last() in openingPunct
                    val nextIsClosing = nextSurface.isNotEmpty() && nextSurface[0] in closingPunct
                    val nextIsBoundSuffix = nextTok != null &&
                        !nextTok.isContentWord &&
                        nextSurface.length <= 4 &&
                        nextSurface.isNotEmpty() &&
                        nextSurface[0] !in openingPunct
                    val bindToNext = nextTok != null && (endsWithOpening || nextIsClosing || nextIsBoundSuffix)

                    if (!inBunsetsu && bindToNext) {
                        sb.append("<span class=\"bunsetsu\">")
                        inBunsetsu = true
                    }

                    val escapedSurface = escapeHtml(tok.surface)
                    if (!tok.isContentWord) {
                        sb.append("<span class=\"fn\" data-offset=\"${tok.startIndex}\">$escapedSurface</span>")
                    } else {
                        val cssClass = when (tok.status) {
                            KnowledgeStatus.NEW -> "tok tok-new"
                            KnowledgeStatus.LEARNING -> "tok tok-learning"
                            KnowledgeStatus.KNOWN -> "tok tok-known"
                            else -> "tok"
                        }

                        val hasKanji = KanaUtils.containsKanji(tok.surface)
                        val hasReading = !tok.reading.isNullOrBlank() && tok.reading != tok.surface
                        val tokenKanji = if (hasKanji) KanaUtils.extractUniqueKanji(tok.surface) else emptyList()
                        val allKanjiKnown = tokenKanji.isNotEmpty() && tokenKanji.all { it in knownKanji }
                        val satoriAsKana = furiganaMode == FuriganaMode.SATORI_ADAPTIVE_KANJI &&
                            tok.status != KnowledgeStatus.KNOWN &&
                            !allKanjiKnown &&
                            hasKanji &&
                            hasReading

                        // Emit ruby in ALWAYS, SMART_ADAPTIVE (hidden via CSS on known words/kanji for Tap-to-Peek), or NONE (hidden by CSS for Tap-to-Peek)
                        val showRuby = when (furiganaMode) {
                            FuriganaMode.NONE -> emitHiddenPeekRuby
                            FuriganaMode.ALWAYS -> true
                            FuriganaMode.SMART_ADAPTIVE -> true
                            FuriganaMode.SATORI_ADAPTIVE_KANJI -> false
                        } && hasKanji && hasReading
                        val fullCssClass = if (furiganaMode == FuriganaMode.SMART_ADAPTIVE && allKanjiKnown) {
                            "$cssClass tok-kanji-known"
                        } else {
                            cssClass
                        }

                        sb.append("<span class=\"$fullCssClass\" data-offset=\"${tok.startIndex}\" data-key=\"${escapeAttr(tok.resolvedKnowledgeKey)}\">")
                        when {
                            satoriAsKana -> {
                                sb.append(escapeHtml(tok.reading!!))
                            }
                            showRuby -> {
                                sb.append(renderRubyWithOkurigana(tok.surface, tok.reading!!))
                            }
                            else -> {
                                sb.append(escapedSurface)
                            }
                        }
                        sb.append("</span>")
                    }

                    if (bindToNext) {
                        sb.append("&#8288;")
                    } else {
                        if (inBunsetsu) {
                            sb.append("</span>")
                            inBunsetsu = false
                        }
                        if (nextTok != null) sb.append("<wbr>")
                    }
                }
                if (inBunsetsu) sb.append("</span>")
                sb.append("</span>")
            }
            sb.append("</p>")
        }
        return sb.toString()
    }

    /** Places ruby furigana over the kanji stem only, leaving matching prefix/okurigana kana unannotated. */
    private fun renderRubyWithOkurigana(surface: String, reading: String): String {
        var sStart = 0
        var rStart = 0
        while (sStart < surface.length && rStart < reading.length &&
            !KanaUtils.isKanji(surface[sStart]) &&
            KanaUtils.katakanaToHiragana(surface[sStart].toString()) == reading[rStart].toString()
        ) {
            sStart++
            rStart++
        }
        var sEnd = surface.length
        var rEnd = reading.length
        while (sEnd > sStart && rEnd > rStart &&
            !KanaUtils.isKanji(surface[sEnd - 1]) &&
            KanaUtils.katakanaToHiragana(surface[sEnd - 1].toString()) == reading[rEnd - 1].toString()
        ) {
            sEnd--
            rEnd--
        }
        val stem = surface.substring(sStart, sEnd)
        val stemReading = reading.substring(rStart, rEnd)
        if (stem.isEmpty() || stemReading.isEmpty() || !KanaUtils.containsKanji(stem)) {
            return "<ruby>${escapeHtml(surface)}<rt>${escapeHtml(reading)}</rt></ruby>"
        }
        val prefix = escapeHtml(surface.substring(0, sStart))
        val suffix = escapeHtml(surface.substring(sEnd))
        return "$prefix<ruby>${escapeHtml(stem)}<rt>${escapeHtml(stemReading)}</rt></ruby>$suffix"
    }

    private fun splitIntoSentences(para: List<TextToken>): List<List<TextToken>> {
        val result = mutableListOf<List<TextToken>>()
        var cur = mutableListOf<TextToken>()
        for (tok in para) {
            cur.add(tok)
            if (tok.surface == "。" || tok.surface == "！" || tok.surface == "？") {
                result.add(cur)
                cur = mutableListOf()
            }
        }
        if (cur.isNotEmpty()) result.add(cur)
        return result
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun escapeAttr(s: String): String =
        escapeHtml(s).replace("\"", "&quot;").replace("'", "&#39;")
}

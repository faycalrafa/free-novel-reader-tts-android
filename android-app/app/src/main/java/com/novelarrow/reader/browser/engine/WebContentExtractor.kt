package com.novelarrow.reader.browser.engine

import com.novelarrow.reader.util.AppLogger
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

data class ExtractedContent(
    val title: String,
    val paragraphs: List<String>,
    val matchedContainerSelector: String? = null,
    val ignoredSelectorStats: Map<String, Int> = emptyMap(),
    val containerFilteredChars: Int = 0,
    val nextUrl: String? = null
)

object WebContentExtractor {

    private const val TAG = "WebContentExtractor"

    /** JavaScript lists for [LABEL_JS]: the whole label of a link to the next or previous page. */
    internal const val NEXT_LABELS_JS = "['التالي', 'التالية', 'الفصل التالي', 'الصفحة التالية', 'الجزء التالي']"
    internal const val PREV_LABELS_JS = "['السابق', 'السابقة', 'الفصل السابق', 'الصفحة السابقة', 'الجزء السابق']"

    /** `hasLabel(el, labels)`: the text, title or aria-label is one of the labels. Often only an icon is visible. */
    internal val LABEL_JS = """
        function hasLabel(el, labels) {
            return [el.innerText || el.textContent, el.getAttribute('title'), el.getAttribute('aria-label')].some(function(t) {
                return labels.indexOf((t || '').replace(/\s+/g, ' ').trim()) !== -1;
            });
        }
    """.trimIndent()

    /** `visibleMatches(selector)`: at most 10 matches, without those in closed dialogs, tabs and menus. */
    private val VISIBLE_MATCHES_JS = """
        function hasVisibleBox(el) {
            var cs = window.getComputedStyle(el);
            if (cs.display === 'none' || cs.visibility === 'hidden') return false;
            // Such an element never has a box of its own, its children do.
            if (cs.display === 'contents') return Array.from(el.children).some(hasVisibleBox);
            return el.getClientRects().length !== 0;
        }
        function visibleMatches(selector) {
            try {
                return Array.from(document.querySelectorAll(selector)).slice(0, 10).filter(hasVisibleBox);
            } catch(e) {
                console.warn('[WebContentExtractor] Content selector failed: ' + selector, e);
                return [];
            }
        }
    """.trimIndent()

    fun buildContentExtractionScript(
        contentSelector: String,
        ignoredSelectors: List<String>,
        contentSelectorRules: List<com.novelarrow.reader.data.model.ContentSelectorRule> = emptyList(),
        currentUrl: String = ""
    ): String {
        val activeSelectors = mutableListOf<String>()
        if (contentSelector.isNotBlank()) {
            activeSelectors.add(contentSelector.trim())
        }
        for (rule in contentSelectorRules) {
            if (rule.enabled && rule.selector.isNotBlank()) {
                val inScope = when (rule.scopeType) {
                    com.novelarrow.reader.data.model.PronunciationScopeType.URL_PATTERN -> currentUrl.contains(rule.scopePattern, ignoreCase = true)
                    else -> true
                }
                if (inScope && !activeSelectors.contains(rule.selector.trim())) {
                    activeSelectors.add(rule.selector.trim())
                }
            }
        }
        val safeSelectorsArray = JSONArray(activeSelectors).toString()
        val safeIgnoredArray = JSONArray(ignoredSelectors).toString()
        return """
            (function() {
                $VISIBLE_MATCHES_JS
                $LABEL_JS
                try {
                    var candidateSelectors = $safeSelectorsArray;
                    var userIgnored = $safeIgnoredArray;
                    var defaultIgnore = [
                        'a', 'button', 'input', 'select', 'textarea', 'form',
                        'header', 'footer', 'aside', 'nav',
                        'script', 'style', 'noscript', 'iframe',
                        '.sidebar', '#sidebar', '.header', '#header', '.footer', '#footer',
                        '.ad', '.ads', '.advertisement', '#comments', '.comments',
                        '#custom-floating-bar', '#na-root', '#na-player-bar', '#na-floating-next'
                    ];
                    var ignored = defaultIgnore.slice();
                    for (var d = 0; d < userIgnored.length; d++) {
                        if (userIgnored[d] && ignored.indexOf(userIgnored[d]) === -1) {
                            ignored.push(userIgnored[d]);
                        }
                    }

                    var container = document.body;
                    var matchedSelector = null;
                    var ignoredStats = {};
                    function isIgnored(el) {
                        if (!el || el === container) return false;
                        for (var i = 0; i < ignored.length; i++) {
                            var sel = ignored[i];
                            if (!sel) continue;
                            try {
                                if (el.matches(sel)) {
                                    var len = (el.textContent || '').length;
                                    ignoredStats[sel] = (ignoredStats[sel] || 0) + len;
                                    return true;
                                }
                                var anc = el.closest(sel);
                                if (anc && anc !== container && container.contains(anc)) {
                                    var len = (el.textContent || '').length;
                                    ignoredStats[sel] = (ignoredStats[sel] || 0) + len;
                                    return true;
                                }
                            } catch(selErr) {
                                console.warn('[WebContentExtractor] Ignored selector check failed: ' + sel, selErr);
                            }
                        }
                        return false;
                    }

                    var navRegex = /^(<|«|<<)?\s*(prev|previous|back|next|forward)\s*(chapter|chap|page|part)?\s*(>|»|>>)?$|^(next|prev|previous)\s*[|•/»>]\s*(next|prev|previous|index|home)$|^(table of contents|index|contents|all chapters|chapter list)$|^((الفصل|الصفحة)\s+)?(التالي|التالية|السابق|السابقة)$|^الفهرس$/i;

                    function extractFrom(container, useFilters) {
                        var allNodes = Array.from(container.querySelectorAll('p, div, li, blockquote, h1, h2, h3, h4, h5, h6'));
                        var paras = [];
                        var elements = [];

                        for (var i = 0; i < allNodes.length; i++) {
                            var el = allNodes[i];
                            if (useFilters && isIgnored(el)) continue;
                            if (!useFilters && (el.matches('script, style, noscript, iframe') || el.closest('script, style, noscript, iframe'))) continue;

                            var tag = el.tagName.toLowerCase();
                            if (['div', 'li', 'blockquote'].indexOf(tag) !== -1) {
                                if (el.querySelector('p, section, article, li, blockquote')) continue;
                            }

                            var cs = window.getComputedStyle(el);
                            if (cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity) === 0) continue;
                            var rect = el.getBoundingClientRect();
                            if (rect.width === 0 && rect.height === 0 && el.offsetHeight === 0) continue;

                            // Clone element and strip child buttons/links/scripts before extracting text
                            // so inline buttons/links don't taint story content or cause the paragraph to be discarded
                            var clone = el.cloneNode(true);
                            var inlineIgnored = clone.querySelectorAll('a, button, input, select, textarea, script, style, noscript, iframe, .btn, .button, [role=button]');
                            for (var k = 0; k < inlineIgnored.length; k++) {
                                inlineIgnored[k].remove();
                            }

                            var text = (clone.textContent || '').replace(/\s+/g, ' ').trim();
                            if (text.length >= 2 && !navRegex.test(text)) {
                                paras.push(text);
                                elements.push(el);
                            }
                        }
                        return { paras: paras, elements: elements };
                    }

                    // 1. The first container with readable text: the user's selectors, usual places, whole page
                    var res = null;
                    var tried = [];
                    function tryContainers(selectors, minParagraphTags, isEnough) {
                        for (var s = 0; s < selectors.length && !res; s++) {
                            var matches = selectors[s] ? visibleMatches(selectors[s]) : [];
                            for (var m = 0; m < matches.length && !res; m++) {
                                if (tried.indexOf(matches[m]) !== -1) continue;
                                if (matches[m].querySelectorAll('p').length < minParagraphTags) continue;
                                container = matches[m];
                                tried.push(container);
                                ignoredStats = {};
                                var found = extractFrom(container, true);
                                if (isEnough(found.paras)) {
                                    res = found;
                                    matchedSelector = selectors[s];
                                }
                            }
                        }
                    }
                    tryContainers(candidateSelectors, 0, function(paras) { return paras.length >= 1; });
                    tryContainers([
                        '#chapter-content', '#content', '.chapter-content', '.entry-content',
                        '.post-content', '.read-content', '.reading-content', '.chapter-c',
                        '.text-left', 'article', '.content', '#chapter_content', '.novel-content',
                        'main', '.chapter-container', '#read-area'
                    ], 2, function(paras) {
                        return paras.length >= 2 || paras.join('').length >= 200;
                    });
                    if (!res) {
                        container = document.body;
                        ignoredStats = {};
                        res = extractFrom(container, true);
                    }
                    var containerFilteredChars = container === document.body ? 0 : (container.textContent || '').length;

                    // 2. Heading
                    var heading = '';
                    var h1 = document.querySelector('h1, .chapter-title, .title-chapter, .entry-title');
                    if (h1 && !isIgnored(h1)) {
                        heading = (h1.textContent || '').replace(/\s+/g, ' ').trim();
                    }
                    if (!heading) heading = (document.title || '').trim();

                    // 3. Paragraphs of the kept container
                    var paras = res.paras;
                    var elements = res.elements;

                    // Tag matched elements for click-to-seek and auto-scroll highlighting
                    for (var idx = 0; idx < elements.length; idx++) {
                        elements[idx].setAttribute('data-novel-para-idx', String(idx));
                    }

                    // Pre-extract Next Chapter URL for background navigation
                    var detectedNextUrl = '';
                    var nextSelectors = [
                        'button[title*="Next Chapter" i]', 'a[title*="Next Chapter" i]',
                        'button[title*="Next chapter" i]', 'a[title*="Next chapter" i]',
                        'button[title="Next"]', 'a[title="Next"]',
                        '#next_chap', '.next-chap', '.next-chapter', '.btn-next', 'a.next',
                        'a[rel="next"]', '.chapter-next a', '#next-chapter', '.nav-next a',
                        '.next a', '.nav-links .nav-next a'
                    ];
                    for (var s = 0; s < nextSelectors.length; s++) {
                        try {
                            var nEl = document.querySelector(nextSelectors[s]);
                            if (nEl) {
                                var aTag = nEl.tagName && nEl.tagName.toLowerCase() === 'a' ? nEl : (nEl.closest('a') || nEl.querySelector('a'));
                                if (aTag && aTag.href && aTag.href.indexOf('http') === 0) {
                                    detectedNextUrl = aTag.href;
                                    break;
                                }
                            }
                        } catch(e) {}
                    }
                    if (!detectedNextUrl) {
                        var labelled = Array.from(document.querySelectorAll('a, button'));
                        for (var n = 0; n < labelled.length; n++) {
                            if (!hasLabel(labelled[n], $NEXT_LABELS_JS)) continue;
                            var link = labelled[n].closest('a') || labelled[n].querySelector('a');
                            if (link && link.href.indexOf('http') === 0 && link.href.split('#')[0] !== location.href.split('#')[0]) {
                                detectedNextUrl = link.href;
                                break;
                            }
                        }
                    }
                    if (!detectedNextUrl) {
                        var cList = Array.from(document.querySelectorAll('a'));
                        for (var cIdx = 0; cIdx < cList.length; cIdx++) {
                            var c = cList[cIdx];
                            var txt = (c.innerText || c.textContent || c.title || '').trim().toLowerCase();
                            if (txt === 'next chapter' || txt === 'next >' || txt === 'next »' || txt === 'next' || txt.indexOf('next chapter') !== -1 || txt === 'next chapter »') {
                                if (c.href && c.href.indexOf('http') === 0) {
                                    detectedNextUrl = c.href;
                                    break;
                                }
                            }
                        }
                    }

                    return JSON.stringify({
                        title: heading,
                        paragraphs: paras,
                        matchedContainerSelector: matchedSelector || '',
                        ignoredSelectorStats: ignoredStats,
                        containerFilteredChars: containerFilteredChars,
                        nextUrl: detectedNextUrl
                    });
                } catch(err) {
                    return JSON.stringify({
                        title: document.title || '',
                        paragraphs: [],
                        matchedContainerSelector: '',
                        ignoredSelectorStats: {},
                        containerFilteredChars: 0,
                        nextUrl: '',
                        error: err.toString()
                    });
                }
            })();
        """.trimIndent()
    }

    fun parseJavascriptResultToJson(result: String?): JSONObject? {
        if (result == null || result == "null" || result.isBlank()) return null
        return try {
            val tokener = JSONTokener(result)
            val value = tokener.nextValue()
            when (value) {
                is JSONObject -> value
                is String -> {
                    val secondTokener = JSONTokener(value)
                    val secondValue = secondTokener.nextValue()
                    if (secondValue is JSONObject) secondValue else JSONObject(value)
                }
                else -> JSONObject(result)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Error decoding JS result: ${e.message}, raw: $result", e)
            null
        }
    }

    fun extractChapterContent(result: String?, fallbackTitle: String): ExtractedContent {
        val json = parseJavascriptResultToJson(result)
        val jsError = json?.optString("error")
        if (!jsError.isNullOrBlank()) {
            AppLogger.w(TAG, "JavaScript DOM extraction reported error: $jsError")
        }
        val title = json?.optString("title", fallbackTitle)?.ifBlank { fallbackTitle } ?: fallbackTitle
        val paragraphsArray = json?.optJSONArray("paragraphs") ?: JSONArray()
        val paragraphs = mutableListOf<String>()
        for (i in 0 until paragraphsArray.length()) {
            val p = paragraphsArray.optString(i, "").trim()
            if (p.isNotBlank()) paragraphs.add(p)
        }
        val matchedContainer = json?.optString("matchedContainerSelector")?.takeIf { it.isNotBlank() }
        val ignoredStats = mutableMapOf<String, Int>()
        val ignoredObj = json?.optJSONObject("ignoredSelectorStats")
        if (ignoredObj != null) {
            val keys = ignoredObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                ignoredStats[k] = ignoredObj.optInt(k, 0)
            }
        }
        val containerFilteredChars = json?.optInt("containerFilteredChars", 0) ?: 0
        val nextUrl = json?.optString("nextUrl")?.takeIf { it.isNotBlank() }
        return ExtractedContent(
            title = title,
            paragraphs = paragraphs,
            matchedContainerSelector = matchedContainer,
            ignoredSelectorStats = ignoredStats,
            containerFilteredChars = containerFilteredChars,
            nextUrl = nextUrl
        )
    }

    fun buildRawHtmlExtractionScript(customSelector: String): String {
        val safeSelector = JSONObject.quote(customSelector.trim())
        return """
            (function() {
                $VISIBLE_MATCHES_JS
                try {
                    var sel = $safeSelector;
                    var el = sel ? visibleMatches(sel)[0] : null;
                    var candidates = ['article', '.chapter-content', '.entry-content', '#chapter-content', '#content', '.content', 'main', '.text-left', '#chapter-c'];
                    for (var i = 0; i < candidates.length && !el; i++) {
                        el = visibleMatches(candidates[i]).find(function(found) {
                            return (found.innerText || '').length > 200;
                        });
                    }
                    if (el) {
                        return el.outerHTML;
                    }
                    return document.documentElement.outerHTML;
                } catch(e) {
                    return document.documentElement.outerHTML;
                }
            })()
        """.trimIndent()
    }
}

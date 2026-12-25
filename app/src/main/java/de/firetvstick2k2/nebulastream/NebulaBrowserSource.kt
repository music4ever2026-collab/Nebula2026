package de.firetvstick2k2.nebulastream

import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class BrowserDomSnapshot(val text: String, val truncated: Boolean, val title: String, val epoch: Long)

internal object BrowserSourcePolicy {
    const val MAX_CHARS = 512 * 1024
    const val PAGE_CHARS = 32 * 1024
    private const val MAX_ENCODED = 8 * MAX_CHARS + 16 * 1024

    fun eligible(url: String?): Boolean = runCatching {
        val uri = URI(url ?: return false)
        (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) && !uri.host.isNullOrBlank()
    }.getOrDefault(false)

    // Read ONLY the current top-level document. Bounded iterative DOM
    // serialization, not a second network request, no frame document access,
    // no storage/cookies/form values, no page/anti-bot changes.
    // Avoid allocating an entire document.outerHTML for very large documents.
    val readDomScript = """
        (function() {
          var cap = 524288, used = 0, parts = [], stopped = false, visited = 0;
          function append(s) {
            if (stopped || !s) return;
            var left = cap - used;
            if (s.length > left) { parts.push(s.slice(0,left)); used += left; stopped = true; }
            else { parts.push(s); used += s.length; }
          }
          function escaped(s, attribute, raw) {
            if (!s) return;
            for (var i = 0; i < s.length && !stopped; i += 1024) {
              var chunk = s.slice(i,i+1024);
              if (!raw) {
                chunk = chunk.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
                if (attribute) chunk = chunk.replace(/"/g,'&quot;');
              }
              append(chunk);
            }
          }
          var root = document.documentElement;
          if (!root || window.top !== window) return JSON.stringify({html:'', truncated:false});
          var doc = document.doctype;
          if (doc) {
            append('<!DOCTYPE '); append(doc.name);
            if (doc.publicId) { append(' PUBLIC "'); escaped(doc.publicId,true,false); append('"'); }
            if (doc.systemId) { append(doc.publicId?' "':' SYSTEM "'); escaped(doc.systemId,true,false); append('"'); }
            append('>\n');
          }
          var voids = /^(area|base|br|col|embed|hr|img|input|link|meta|param|source|track|wbr)$/i;
          var raws = /^(script|style|xmp|iframe|noembed|noframes|plaintext)$/i;
          function isHtml(n) { return n.namespaceURI === 'http://www.w3.org/1999/xhtml'; }
          function tag(n) { return isHtml(n) ? n.localName : n.nodeName; }
          var stack = [{node:root,entered:false,next:null,raw:false}];
          while (stack.length && !stopped) {
            if (stack.length > 512) { stopped=true; break; }
            var frame = stack[stack.length-1], n = frame.node;
            if (!frame.entered) {
              if (++visited > 50000) { stopped=true; break; }
              frame.entered = true;
              if (n.nodeType === 1) {
                var name = tag(n);
                append('<'); append(name);
                for (var a = 0; a < n.attributes.length && !stopped; a++) {
                  var attr = n.attributes[a];
                  append(' '); append(attr.name); append('="'); escaped(attr.value,true,false); append('"');
                }
                append('>');
                if (isHtml(n) && voids.test(name)) { stack.pop(); continue; }
                frame.raw = isHtml(n) && raws.test(name);
                frame.next = (isHtml(n) && name === 'template' && n.content) ? n.content.firstChild : n.firstChild;
              } else {
                if (n.nodeType === 3 || n.nodeType === 4) escaped(n.nodeValue,false,frame.raw);
                else if (n.nodeType === 8) { append('<!--'); escaped(n.nodeValue,false,true); append('-->'); }
                stack.pop(); continue;
              }
            }
            if (frame.next) {
              var child = frame.next;
              frame.next = child.nextSibling;
              stack.push({node:child,entered:false,next:null,raw:frame.raw});
            } else {
              append('</'); append(tag(n)); append('>'); stack.pop();
            }
          }
          return JSON.stringify({html:parts.join(''),truncated:stopped});
        })();
    """.trimIndent()

    fun decode(raw: String?, title: String, epoch: Long): BrowserDomSnapshot? {
        if (raw.isNullOrEmpty() || raw.length > MAX_ENCODED) return null
        return runCatching {
            val encoded = JSONTokener(raw).nextValue() as? String ?: return null
            val obj = JSONObject(encoded)
            val text = obj.getString("html")
            if (text.isEmpty() || text.length > MAX_CHARS) return null
            val safeText = if (text.last().isHighSurrogate()) text.dropLast(1) else text
            if (safeText.isEmpty()) return null
            BrowserDomSnapshot(safeText, obj.getBoolean("truncated") || safeText.length != text.length, title.take(120), epoch)
        }.getOrNull()
    }

    fun pageCount(text: String): Int {
        val n = text.length
        val pairedLast = n > 1 && n % PAGE_CHARS == 1 && text[n-1].isLowSurrogate() && text[n-2].isHighSurrogate()
        return maxOf(1, (n + PAGE_CHARS - 1) / PAGE_CHARS - if (pairedLast) 1 else 0)
    }
    // Keep surrogate pairs together even at a page boundary. Page index
    // remains deterministic for search hits.
    fun page(text: String, index: Int): String {
        val p = index.coerceIn(0, pageCount(text) - 1)
        var start = p * PAGE_CHARS
        var end = minOf(text.length, start + PAGE_CHARS)
        if (start > 0 && start < text.length && text[start].isLowSurrogate() && text[start-1].isHighSurrogate()) start++
        if (end < text.length && end > 0 && text[end-1].isHighSurrogate() && text[end].isLowSurrogate()) end++
        return text.substring(start, end)
    }

    fun filename(snapshot: BrowserDomSnapshot, now: Date = Date()): String {
        val title = snapshot.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "_").trim().take(48).ifBlank { "page" }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(now)
        return "DOM_${title}_${stamp}${if(snapshot.truncated) "_excerpt" else ""}.txt"
    }
}

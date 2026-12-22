package com.busmovie.app.ui.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.viewinterop.AndroidView
import com.busmovie.app.ui.theme.BusMovieColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.lang.ref.WeakReference

data class EmbedQualityLevel(
    val index: Int,
    val label: String,
    val height: Int
)

internal fun parseEmbedQualityLevels(arr: JSONArray?): List<EmbedQualityLevel> {
    if (arr == null || arr.length() == 0) return emptyList()
    val result = ArrayList<EmbedQualityLevel>(arr.length())
    for (i in 0 until arr.length()) {
        val item = arr.optJSONObject(i) ?: continue
        val idx = item.optInt("index", i)
        val rawLabel = item.optString("label", "").trim()
        val height = item.optInt("height", 0).coerceAtLeast(0)
        val displayLabel = when {
            rawLabel.isNotEmpty() -> rawLabel
            height > 0 -> "${height}p"
            idx == 0 -> "Tự động"
            else -> "Mức $idx"
        }
        result += EmbedQualityLevel(index = idx, label = displayLabel, height = height)
    }
    return result
}

data class EmbedPlayerState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val ended: Boolean = false,
    val hasVideo: Boolean = false,
    val videoHeight: Int = 0,
    val canSkipAd: Boolean = false,
    val adSkipLabel: String? = null,
    val embedIntroButtonVisible: Boolean = false,
    val isBuffering: Boolean = false,
    val bufferedAheadMs: Long = 0L,
    val qualityLevels: List<EmbedQualityLevel> = emptyList(),
    val currentQualityIndex: Int = 0
)

object EmbedUrlPolicy {
    private val blockedAdTrackerHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "connect.facebook.net",
        "popads.net",
        "popcash.net",
        "exoclick.com",
        "histats.com",
        "mgid.com",
        "propellerads.com"
    )

    fun isBlockedTrackerOrAdHost(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            return false
        }
        val host = extractHost(trimmed) ?: return false
        return blockedAdTrackerHosts.any { blocked ->
            host == blocked || host.endsWith(".$blocked")
        }
    }
    fun isAllowedNavigation(targetUrl: String, initialEmbedUrl: String): Boolean {
        val trimmed = targetUrl.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("about:blank") || lower.startsWith("blob:") || lower.startsWith("data:")) {
            return true
        }
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            return false
        }

        val targetHost = extractHost(trimmed) ?: return false
        val initialHost = extractHost(initialEmbedUrl)

        if (initialHost != null && targetHost.equals(initialHost, ignoreCase = true)) {
            return true
        }

        return targetHost == "vsmov.com" ||
            targetHost.endsWith(".vsmov.com") ||
            targetHost == "streamvsmov.com" ||
            targetHost.endsWith(".streamvsmov.com")
    }

    private fun extractHost(url: String): String? {
        val schemeIdx = url.indexOf("://")
        val afterScheme = if (schemeIdx >= 0) url.substring(schemeIdx + 3) else url
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPort = authority.substringAfterLast('@')
        val host = hostPort.substringBefore(':').trim().lowercase()
        return host.takeIf { it.isNotEmpty() }
    }
}

class EmbedWebController {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webViewRef: WeakReference<WebView>? = null
    private var latestQualityCapHeight: Int? = null
    private var latestPlaybackSpeed: Float = 1.0f

    internal fun attach(webView: WebView) {
        webViewRef = WeakReference(webView)
    }

    internal fun detach(webView: WebView) {
        if (webViewRef?.get() === webView) {
            webViewRef = null
            latestQualityCapHeight = null
            latestPlaybackSpeed = 1.0f
        }
    }

    fun play() {
        evalJs(
            """
            (function(){
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.play === 'function') { jw.play(true); }
                }
              } catch(e){}
              var v = document.querySelector('video');
              if (v) { v.muted = false; v.play().catch(function(){}); }
              var btn = document.querySelector('.jw-display-icon-container, .vjs-big-play-button, button[aria-label*="Play" i]');
              if (btn && (!v || v.paused)) { try { btn.click(); } catch(e){} }
            })();
            """.trimIndent()
        )
    }

    fun pause() {
        evalJs(
            """
            (function(){
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.pause === 'function') { jw.pause(true); }
                }
              } catch(e){}
              var v = document.querySelector('video');
              if (v) { v.pause(); }
            })();
            """.trimIndent()
        )
    }

    fun togglePlayPause() {
        evalJs(
            """
            (function(){
              var v = document.querySelector('video');
              if (v) {
                if (v.paused) {
                  v.muted = false;
                  v.play().catch(function(){});
                } else {
                  v.pause();
                }
                return;
              }
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.getState === 'function') {
                    if (jw.getState() === 'playing') jw.pause(true); else jw.play(true);
                    return;
                  }
                }
              } catch(e){}
              var btn = document.querySelector('.jw-display-icon-container, .vjs-big-play-button');
              if (btn) { try { btn.click(); } catch(e){} }
            })();
            """.trimIndent()
        )
    }

    fun seekBy(deltaSeconds: Int) {
        evalJs(
            """
            (function(){
              var d = $deltaSeconds;
              var v = document.querySelector('video');
              if (v && isFinite(v.currentTime)) {
                var maxDur = isFinite(v.duration) && v.duration > 0 ? v.duration : 86400;
                v.currentTime = Math.max(0, Math.min(maxDur, v.currentTime + d));
                return;
              }
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.getPosition === 'function' && typeof jw.seek === 'function') {
                    jw.seek(Math.max(0, jw.getPosition() + d));
                  }
                }
              } catch(e){}
            })();
            """.trimIndent()
        )
    }

    fun seekTo(seconds: Double) {
        val safeSec = seconds.coerceAtLeast(0.0)
        evalJs(
            """
            (function(){
              var t = $safeSec;
              var v = document.querySelector('video');
              if (v) { v.currentTime = t; return; }
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.seek === 'function') { jw.seek(t); }
                }
              } catch(e){}
            })();
            """.trimIndent()
        )
    }

    fun reload() {
        mainHandler.post {
            webViewRef?.get()?.reload()
        }
    }

    fun onHostPause() {
        pause()
        mainHandler.post {
            webViewRef?.get()?.onPause()
        }
    }

    fun onHostResume() {
        mainHandler.post {
            webViewRef?.get()?.onResume()
        }
    }

    fun tryAutoStart(resumeSeconds: Double) {
        val safeResume = resumeSeconds.coerceAtLeast(0.0)
        latestQualityCapHeight?.let { setQualityCap(it) }
        if (latestPlaybackSpeed != 1.0f) {
            setPlaybackSpeed(latestPlaybackSpeed)
        }
        evalJs(
            """
            (function(){
              var targetResume = $safeResume;
              function applyFullscreenCss() {
                try {
                  document.documentElement.classList.add('bc-embed');
                  var styleId = 'busmovie-embed-fit';
                  if (!document.getElementById(styleId)) {
                    var st = document.createElement('style');
                    st.id = styleId;
                    st.textContent = 'html,body,#rp-player,#player,.jwplayer,video{width:100%!important;height:100%!important;margin:0!important;padding:0!important;background:#000!important;overflow:hidden!important;} #rp-player > .skip-buttons, .skip-buttons{display:none!important;opacity:0!important;pointer-events:none!important;}';
                    document.head && document.head.appendChild(st);
                  }
                } catch(e){}
              }
              applyFullscreenCss();

              if (targetResume <= 0) {
                try {
                  var lsKeys = [];
                  for (var i = 0; i < localStorage.length; i++) {
                    var k = localStorage.key(i);
                    if (k && k.toLowerCase().indexOf('resume') >= 0) { lsKeys.push(k); }
                  }
                  for (var j = 0; j < lsKeys.length; j++) { localStorage.removeItem(lsKeys[j]); }
                } catch(e){}
              }

              var attempts = 0;
              var seekApplied = false;
              var timer = setInterval(function(){
                attempts++;
                if (targetResume > 5 && !seekApplied) {
                  try {
                    if (typeof jwplayer === 'function') {
                      var jw = jwplayer();
                      if (jw && typeof jw.getDuration === 'function' && (jw.getDuration() || 0) > targetResume && typeof jw.seek === 'function') {
                        jw.seek(targetResume);
                        seekApplied = true;
                      }
                    }
                  } catch(e){}
                }
                var v = document.querySelector('video');
                if (v) {
                  if (targetResume > 5 && !seekApplied && isFinite(v.duration) && v.duration > targetResume) {
                    v.currentTime = targetResume;
                    seekApplied = true;
                  }
                  if (v.paused) {
                    v.muted = false;
                    v.play().catch(function(){});
                    var btn = document.querySelector('.jw-display-icon-container, .vjs-big-play-button');
                    if (btn) { try { btn.click(); } catch(e){} }
                  } else {
                    clearInterval(timer);
                  }
                } else {
                  var btn2 = document.querySelector('.jw-display-icon-container, .vjs-big-play-button');
                  if (btn2) { try { btn2.click(); } catch(e){} }
                }
                if (attempts >= 32) clearInterval(timer);
              }, 500);
            })();
            """.trimIndent()
        )
    }

    fun skipIntro(targetSeconds: Int) {
        val safeSec = targetSeconds.coerceAtLeast(1)
        evalJs(
            """
            (function(){
              var t = $safeSec;
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw) {
                    var dur = typeof jw.getDuration === 'function' ? (jw.getDuration() || 0) : 0;
                    var dest = dur > 5 ? Math.min(t, Math.max(1, dur - 1)) : t;
                    if (typeof jw.seek === 'function') { jw.seek(dest); }
                    if (typeof jw.play === 'function') { jw.play(true); }
                  }
                }
              } catch(e){}
              try {
                var v = document.querySelector('video');
                if (v) {
                  var vDur = (isFinite(v.duration) && v.duration > 5) ? v.duration : 0;
                  var vDest = vDur > 0 ? Math.min(t, Math.max(1, vDur - 1)) : t;
                  if (v.currentTime < vDest) { v.currentTime = vDest; }
                  v.muted = false;
                  v.play().catch(function(){});
                }
              } catch(e){}
              try {
                if (typeof introSkipped !== 'undefined') { introSkipped = true; }
                var wraps = document.querySelectorAll('#rp-player > .skip-buttons, .skip-buttons');
                for (var i = 0; i < wraps.length; i++) {
                  wraps[i].style.display = 'none';
                  wraps[i].setAttribute('aria-hidden', 'true');
                }
              } catch(e){}
            })();
            """.trimIndent()
        )
    }

    fun skipAd() {
        evalJs(
            """
            (function(){
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.skipAd === 'function') { jw.skipAd(); }
                }
              } catch(e){}
              var skips = document.querySelectorAll('.jw-skip.jw-skippable, .jw-skip');
              for (var i = 0; i < skips.length; i++) {
                var el = skips[i];
                var cs = window.getComputedStyle ? window.getComputedStyle(el) : null;
                if (cs && cs.display !== 'none' && cs.visibility !== 'hidden') {
                  try { el.click(); } catch(e){}
                }
              }
            })();
            """.trimIndent()
        )
    }

    fun setQualityCap(maxHeight: Int) {
        val safeMax = maxHeight.coerceAtLeast(0)
        latestQualityCapHeight = safeMax
        evalJs(
            """
            (function(){
              var cap = $safeMax;
              window.__bmTargetMaxHeight = cap;
              if (window.__bmManualQualityPinned) return;
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.getQualityLevels === 'function' && typeof jw.setCurrentQuality === 'function') {
                    var levels = jw.getQualityLevels() || [];
                    if (levels.length <= 1) return;
                    if (cap <= 0) { jw.setCurrentQuality(0); return; }
                    var bestIdx = -1, bestH = -1, lowIdx = -1, lowH = 999999;
                    for (var i = 0; i < levels.length; i++) {
                      var lv = levels[i] || {};
                      var h = Number(lv.height) || 0;
                      if (h <= 0 && lv.label) {
                        var m = String(lv.label).match(/(\d{3,4})\s*p/i);
                        h = m ? Number(m[1]) : 0;
                      }
                      if (h <= 0) continue;
                      if (h < lowH) { lowH = h; lowIdx = i; }
                      if (h <= cap && h > bestH) { bestH = h; bestIdx = i; }
                    }
                    var chosen = bestIdx >= 0 ? bestIdx : lowIdx;
                    if (chosen >= 0) jw.setCurrentQuality(chosen);
                  }
                }
              } catch(e){}
            })();
            """.trimIndent()
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        latestPlaybackSpeed = safeSpeed
        evalJs(
            """
            (function(){
              var s = $safeSpeed;
              window.__bmPlaybackSpeed = s;
              var v = document.querySelector('video');
              if (v) { try { v.playbackRate = s; } catch(e){} }
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.setPlaybackRate === 'function') { jw.setPlaybackRate(s); }
                }
              } catch(e){}
            })();
            """.trimIndent()
        )
    }

    fun selectQuality(index: Int) {
        val safeIdx = index.coerceAtLeast(0)
        evalJs(
            """
            (function(){
              var idx = $safeIdx;
              window.__bmManualQualityPinned = idx > 0;
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.setCurrentQuality === 'function') { jw.setCurrentQuality(idx); }
                }
              } catch(e){}
            })();
            """.trimIndent()
        )
    }

    fun stepDownQuality() {
        evalJs(
            """
            (function(){
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.getQualityLevels === 'function' && typeof jw.setCurrentQuality === 'function') {
                    var levels = jw.getQualityLevels() || [];
                    if (levels.length <= 1) return;
                    function ph(lv) {
                      var h = Number(lv && lv.height) || 0;
                      if (h > 0) return h;
                      var m = String((lv && lv.label) || '').match(/(\d{3,4})\s*p/i);
                      return m ? Number(m[1]) : 0;
                    }
                    var curIdx = typeof jw.getCurrentQuality === 'function' ? Number(jw.getCurrentQuality()) : 0;
                    var curH = (curIdx >= 0 && curIdx < levels.length) ? ph(levels[curIdx]) : 0;
                    if (curH <= 0) {
                      var v = document.querySelector('video');
                      curH = (v && v.videoHeight) ? Number(v.videoHeight) : 0;
                    }
                    var nextIdx = -1, nextH = -1, lowIdx = -1, lowH = 999999;
                    for (var i = 0; i < levels.length; i++) {
                      var h = ph(levels[i]);
                      if (h <= 0) continue;
                      if (h < lowH) { lowH = h; lowIdx = i; }
                      if (curH > 0 && h < curH && h > nextH) { nextH = h; nextIdx = i; }
                    }
                    var chosen = nextIdx >= 0 ? nextIdx : lowIdx;
                    if (chosen >= 0 && chosen !== curIdx) { jw.setCurrentQuality(chosen); }
                  }
                }
              } catch(e){}
            })();
            """.trimIndent()
        )
    }

    fun pollState(
        onState: (EmbedPlayerState) -> Unit
    ) {
        val js = """
            (function(){
              try {
                if (!window.__bmCssApplied) {
                  if (document.getElementById('busmovie-embed-fit')) {
                    window.__bmCssApplied = true;
                  } else if (document.head) {
                    var st = document.createElement('style');
                    st.id = 'busmovie-embed-fit';
                    st.textContent = 'html,body,#rp-player,#player,.jwplayer,video{width:100%!important;height:100%!important;margin:0!important;padding:0!important;background:#000!important;overflow:hidden!important;} #rp-player > .skip-buttons, .skip-buttons{display:none!important;opacity:0!important;pointer-events:none!important;}';
                    document.head.appendChild(st);
                    window.__bmCssApplied = true;
                  }
                }
              } catch(e){}

              var embedIntroVisible = false;
              try {
                var sbWrap = document.querySelector('#rp-player > .skip-buttons, .skip-buttons');
                if (sbWrap && sbWrap.getAttribute('aria-hidden') === 'false') {
                  embedIntroVisible = true;
                }
              } catch(e){}

              var canSkipAd = false;
              var adSkipLabel = '';
              try {
                var jwSkip = document.querySelector('.jw-skip.jw-skippable');
                if (jwSkip) {
                  var cs = window.getComputedStyle ? window.getComputedStyle(jwSkip) : null;
                  var isShown = !cs || (cs.display !== 'none' && cs.visibility !== 'hidden' && cs.opacity !== '0');
                  if (isShown) {
                    canSkipAd = true;
                    adSkipLabel = (jwSkip.innerText || jwSkip.textContent || '').trim();
                  }
                }
              } catch(e){}

              var qualities = [];
              var currentQuality = 0;
              try {
                if (typeof jwplayer === 'function') {
                  var jwQ = jwplayer();
                  if (jwQ && typeof jwQ.getQualityLevels === 'function') {
                    var lvls = jwQ.getQualityLevels() || [];
                    for (var qi = 0; qi < lvls.length; qi++) {
                      var lv = lvls[qi] || {};
                      var qh = Number(lv.height) || 0;
                      if (qh <= 0 && lv.label) {
                        var qm = String(lv.label).match(/(\d{3,4})\s*p/i);
                        qh = qm ? Number(qm[1]) : 0;
                      }
                      var qlbl = String(lv.label || (qh > 0 ? (qh + 'p') : (qi === 0 ? 'Tự động' : ('Mức ' + qi))));
                      qualities.push({index: qi, label: qlbl, height: qh});
                    }
                    if (typeof jwQ.getCurrentQuality === 'function') {
                      var cq = Number(jwQ.getCurrentQuality());
                      currentQuality = (isFinite(cq) && cq >= 0) ? cq : 0;
                    }
                  }
                }
              } catch(e){}

              function calcBufMs(v, durMs) {
                try {
                  if (v && v.buffered && v.buffered.length > 0 && isFinite(v.currentTime)) {
                    var ct = v.currentTime;
                    for (var bi = 0; bi < v.buffered.length; bi++) {
                      var bs = v.buffered.start(bi), be = v.buffered.end(bi);
                      if (ct >= bs - 0.5 && ct <= be) return Math.max(0, Math.floor((be - ct) * 1000));
                    }
                  }
                  if (typeof jwplayer === 'function') {
                    var jwB = jwplayer();
                    if (jwB && typeof jwB.getBuffer === 'function' && durMs > 0) {
                      var pct = Number(jwB.getBuffer()) || 0;
                      var posPct = (v && isFinite(v.currentTime)) ? ((v.currentTime * 1000) / durMs) * 100 : 0;
                      if (pct > posPct) return Math.max(0, Math.floor(((pct - posPct) / 100) * durMs));
                    }
                  }
                } catch(e){}
                return 0;
              }

              var v = document.querySelector('video');
              if (v) {
                if (v.preload !== 'auto') { try { v.preload = 'auto'; } catch(e){} }
                var pos = isFinite(v.currentTime) ? Math.floor(v.currentTime * 1000) : 0;
                var dur = (isFinite(v.duration) && v.duration > 0) ? Math.floor(v.duration * 1000) : 0;
                var bufferedMs = calcBufMs(v, dur);
                var jwSt = '';
                try {
                  if (typeof jwplayer === 'function') {
                    var jwS = jwplayer();
                    if (jwS && typeof jwS.getState === 'function') jwSt = jwS.getState() || '';
                  }
                } catch(e){}
                var buffering = (!v.paused && !v.ended && (v.readyState < 3 || (bufferedMs < 1200 && v.readyState < 4))) || (jwSt === 'buffering');
                var playing = !v.paused && !v.ended && v.readyState >= 2;
                var vh = v.videoHeight || 0;
                return JSON.stringify({hasVideo:true, playing:playing, buffering:buffering, bufferedMs:bufferedMs, pos:pos, dur:dur, ended:!!v.ended, vh:vh, canSkipAd:canSkipAd, adSkipLabel:adSkipLabel, embedIntroVisible:embedIntroVisible, qualities:qualities, currentQuality:currentQuality});
              }
              try {
                if (typeof jwplayer === 'function') {
                  var jw = jwplayer();
                  if (jw && typeof jw.getPosition === 'function') {
                    var st = typeof jw.getState === 'function' ? jw.getState() : '';
                    var p = Math.floor((jw.getPosition() || 0) * 1000);
                    var d = Math.floor((jw.getDuration() || 0) * 1000);
                    var jb = calcBufMs(null, d);
                    return JSON.stringify({hasVideo:true, playing:st==='playing', buffering:st==='buffering', bufferedMs:jb, pos:p, dur:d, ended:st==='complete', vh:0, canSkipAd:canSkipAd, adSkipLabel:adSkipLabel, embedIntroVisible:embedIntroVisible, qualities:qualities, currentQuality:currentQuality});
                  }
                }
              } catch(e){}
              return JSON.stringify({hasVideo:false, playing:false, buffering:false, bufferedMs:0, pos:0, dur:0, ended:false, vh:0, canSkipAd:canSkipAd, adSkipLabel:adSkipLabel, embedIntroVisible:embedIntroVisible, qualities:qualities, currentQuality:currentQuality});
            })();
        """.trimIndent()

        mainHandler.post {
            val wv = webViewRef?.get() ?: return@post
            runCatching {
                wv.evaluateJavascript(js) { raw ->
                    if (raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
                    runCatching {
                        val decoded = (JSONTokener(raw).nextValue() as? String) ?: raw
                        val trimmed = decoded.trim()
                        if (!trimmed.startsWith("{")) return@runCatching
                        val obj = JSONObject(trimmed)
                        val adLabel = obj.optString("adSkipLabel", "").trim().takeIf { it.isNotEmpty() }
                        val qLevels = parseEmbedQualityLevels(obj.optJSONArray("qualities"))
                        onState(
                            EmbedPlayerState(
                                isPlaying = obj.optBoolean("playing", false),
                                positionMs = obj.optLong("pos", 0L).coerceAtLeast(0L),
                                durationMs = obj.optLong("dur", 0L).coerceAtLeast(0L),
                                ended = obj.optBoolean("ended", false),
                                hasVideo = obj.optBoolean("hasVideo", false),
                                videoHeight = obj.optInt("vh", 0).coerceAtLeast(0),
                                canSkipAd = obj.optBoolean("canSkipAd", false),
                                adSkipLabel = adLabel,
                                embedIntroButtonVisible = obj.optBoolean("embedIntroVisible", false),
                                isBuffering = obj.optBoolean("buffering", false),
                                bufferedAheadMs = obj.optLong("bufferedMs", 0L).coerceAtLeast(0L),
                                qualityLevels = qLevels,
                                currentQualityIndex = obj.optInt("currentQuality", 0).coerceAtLeast(0)
                            )
                        )
                    }
                }
            }
        }
    }

    private fun evalJs(script: String) {
        mainHandler.post {
            runCatching {
                webViewRef?.get()?.evaluateJavascript(script, null)
            }
        }
    }
}

private fun safelyDestroyWebView(wv: WebView) {
    runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
    runCatching {
        wv.onPause()
        wv.stopLoading()
        wv.loadUrl("about:blank")
        wv.removeAllViews()
        wv.destroy()
    }
}

private open class BaseEmbedWebViewClient(
    private val embedUrl: String,
    private val resumePositionMs: Long,
    private val controller: EmbedWebController,
    private val onLoadingChanged: (Boolean) -> Unit,
    private val onError: (String?) -> Unit
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
    ): Boolean {
        val target = request?.url?.toString().orEmpty()
        return !EmbedUrlPolicy.isAllowedNavigation(target, embedUrl)
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val url = request?.url?.toString().orEmpty()
        if (EmbedUrlPolicy.isBlockedTrackerOrAdHost(url)) {
            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
        }
        return super.shouldInterceptRequest(view, request)
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        onLoadingChanged(true)
        onError(null)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        onLoadingChanged(false)
        controller.tryAutoStart(resumePositionMs / 1000.0)
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        if (request?.isForMainFrame == true) {
            onLoadingChanged(false)
            val msg = error?.description?.toString()?.takeIf { it.isNotBlank() }
                ?: "Không thể kết nối tới nguồn phát"
            onError(msg)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private class Api26EmbedWebViewClient(
    embedUrl: String,
    resumePositionMs: Long,
    controller: EmbedWebController,
    onLoadingChanged: (Boolean) -> Unit,
    onError: (String?) -> Unit,
    private val onRendererGone: (WebView?) -> Unit
) : BaseEmbedWebViewClient(embedUrl, resumePositionMs, controller, onLoadingChanged, onError) {
    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?
    ): Boolean {
        onRendererGone(view)
        return true
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbedWebPlayer(
    embedUrl: String,
    reloadNonce: Int,
    resumePositionMs: Long,
    controller: EmbedWebController,
    maxQualityHeight: Int = 0,
    onStateUpdate: (EmbedPlayerState) -> Unit,
    onError: (String?) -> Unit
) {
    var isPageLoading by remember(embedUrl, reloadNonce) { mutableStateOf(true) }

    LaunchedEffect(maxQualityHeight, embedUrl, reloadNonce) {
        controller.setQualityCap(maxQualityHeight)
    }

    LaunchedEffect(embedUrl, reloadNonce) {
        while (isActive) {
            delay(1000L)
            controller.pollState { embedState ->
                onStateUpdate(embedState)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor.Black)
    ) {
        key(embedUrl, reloadNonce) {
            var webViewHolder by remember { mutableStateOf<WebView?>(null) }

            DisposableEffect(embedUrl, reloadNonce) {
                onDispose {
                    webViewHolder?.let { wv ->
                        controller.detach(wv)
                        safelyDestroyWebView(wv)
                    }
                    webViewHolder = null
                }
            }

            AndroidView(
                factory = { ctx ->
                    fun createConfiguredWebView(targetCtx: Context): WebView {
                        return WebView(targetCtx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(Color.BLACK)
                            keepScreenOn = true
                            // Prevent WebView from stealing TV remote D-pad focus away from Compose controls.
                            isFocusable = false
                            isFocusableInTouchMode = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(false)
                                builtInZoomControls = false
                                displayZoomControls = false
                                allowFileAccess = false
                                allowContentAccess = false
                                databaseEnabled = false
                                cacheMode = WebSettings.LOAD_DEFAULT
                                javaScriptCanOpenWindowsAutomatically = false
                                setSupportMultipleWindows(false)
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                userAgentString = "Mozilla/5.0 (Linux; Android 12; BusMovieTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
                            }

                            runCatching {
                                val cm = CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this, true)
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun getDefaultVideoPoster(): Bitmap {
                                    // Avoid stripped AOSP ROM Resource.NotFoundException or oversized default poster bitmaps.
                                    return Bitmap.createBitmap(1, 1, Bitmap.Config.RGB_565).apply {
                                        eraseColor(Color.BLACK)
                                    }
                                }

                                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                    result?.cancel()
                                    return true
                                }

                                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                    result?.cancel()
                                    return true
                                }
                            }

                            val onLoadingChanged: (Boolean) -> Unit = { loading -> isPageLoading = loading }
                            webViewClient = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Api26EmbedWebViewClient(
                                    embedUrl = embedUrl,
                                    resumePositionMs = resumePositionMs,
                                    controller = controller,
                                    onLoadingChanged = onLoadingChanged,
                                    onError = onError,
                                    onRendererGone = { goneView ->
                                        isPageLoading = false
                                        goneView?.let { wv ->
                                            controller.detach(wv)
                                            safelyDestroyWebView(wv)
                                            if (webViewHolder === wv) {
                                                webViewHolder = null
                                            }
                                        }
                                        onError("Trình phát nhúng bị khởi động lại do thiếu bộ nhớ")
                                    }
                                )
                            } else {
                                BaseEmbedWebViewClient(
                                    embedUrl = embedUrl,
                                    resumePositionMs = resumePositionMs,
                                    controller = controller,
                                    onLoadingChanged = onLoadingChanged,
                                    onError = onError
                                )
                            }

                            controller.attach(this)
                            webViewHolder = this
                            val headers = mapOf("Referer" to "https://vsmov.com/")
                            loadUrl(embedUrl, headers)
                        }
                    }

                    try {
                        createConfiguredWebView(ctx)
                    } catch (_: Throwable) {
                        try {
                            createConfiguredWebView(ctx.applicationContext)
                        } catch (_: Throwable) {
                            isPageLoading = false
                            onError("Thiết bị không hỗ trợ Android WebView cho nguồn nhúng này")
                            View(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(Color.BLACK)
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isPageLoading) {
            CircularProgressIndicator(
                color = BusMovieColors.Primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

package com.kemyares.nafis;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class ShareWebViewActivity extends Activity {

    private WebView webView;
    private TextView tvStatus;
    private LinearLayout resultBanner;
    private TextView tvResultUrl;
    private String extractedUrl = "";
    private boolean autoTriggered = false;
    private boolean autoShareEnabled = true;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private static final String SHARE_AUTOMATION_JS =
            "(function() {" +
            "  if (window.__sonicShareRunning) return;" +
            "  window.__sonicShareRunning = true;" +
            "  const PACS_HOST = 'pacs.omegascaneg.com';" +
            "  const sleep = (ms) => new Promise(r => setTimeout(r, ms));" +
            "  function sendStatus(msg) { try { AndroidBridge.onStatus(msg); } catch(e) {} }" +
            "  function isVisible(el) {" +
            "    if (!el) return false;" +
            "    const r = el.getBoundingClientRect();" +
            "    const s = window.getComputedStyle(el);" +
            "    return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none';" +
            "  }" +
            "  function realClick(el) {" +
            "    if (!el) return;" +
            "    ['mousedown','mouseup','click'].forEach(t => {" +
            "      el.dispatchEvent(new MouseEvent(t, { bubbles: true, cancelable: true, view: window }));" +
            "    });" +
            "  }" +
            "  function isValidViewerUrl(url) {" +
            "    if (!url || url.length < 25) return false;" +
            "    const lower = url.toLowerCase();" +
            "    const hostOk = lower.includes(PACS_HOST) || lower.includes(window.location.host.toLowerCase());" +
            "    return hostOk && lower.includes('viewer') && !lower.includes('#/list');" +
            "  }" +
            "  function findViewerUrl() {" +
            "    const regex = new RegExp('https?://[^\\\\s<>]+', 'g');" +
            "    const rows = Array.from(document.querySelectorAll('tr, div, li')).filter(el => isVisible(el) && el.innerText && el.innerText.includes('Viewer'));" +
            "    for (const row of rows) {" +
            "      const txt = row.innerText;" +
            "      if (!txt.includes('List\\n') && !txt.includes('Report')) {" +
            "        const matches = txt.match(regex) || [];" +
            "        const v = matches.find(u => isValidViewerUrl(u));" +
            "        if (v) return v.trim();" +
            "      }" +
            "    }" +
            "    const inputs = Array.from(document.querySelectorAll('input, textarea')).filter(i => isVisible(i) && i.value && i.value.startsWith('http')).sort((a,b) => a.getBoundingClientRect().top - b.getBoundingClientRect().top);" +
            "    const vIn = inputs.find(i => isValidViewerUrl(i.value));" +
            "    if (vIn) return vIn.value.trim();" +
            "    if (inputs.length >= 2 && inputs[1].value.includes(PACS_HOST)) return inputs[1].value.trim();" +
            "    return null;" +
            "  }" +
            "  function findShareButton() {" +
            "    const all = Array.from(document.querySelectorAll('button, a, div, span, i, li'));" +
            "    let btn = all.find(el => isVisible(el) && el.innerText && el.innerText.trim() === 'Share' && el.children.length === 0);" +
            "    if (btn) return btn;" +
            "    btn = all.find(el => {" +
            "      if (!isVisible(el)) return false;" +
            "      const r = el.getBoundingClientRect();" +
            "      if (r.top > 350 || r.width > 120 || r.height > 120) return false;" +
            "      const attrs = [" +
            "        el.getAttribute('title')," +
            "        el.getAttribute('aria-label')," +
            "        el.getAttribute('data-original-title')," +
            "        el.getAttribute('ng-click')," +
            "        el.getAttribute('uib-tooltip')," +
            "        el.getAttribute('tooltip')," +
            "        typeof el.className === 'string' ? el.className : ''," +
            "        el.id" +
            "      ].join(' ').toLowerCase();" +
            "      return attrs.includes('share') && !attrs.includes('unshare');" +
            "    });" +
            "    if (btn) return btn.closest('button, a, li') || btn;" +
            "    btn = Array.from(document.querySelectorAll('button, a, li')).find(el => {" +
            "      if (!isVisible(el)) return false;" +
            "      const r = el.getBoundingClientRect();" +
            "      return r.top < 350 && (el.textContent || '').trim().toLowerCase() === 'share';" +
            "    });" +
            "    if (btn) return btn;" +
            "    const icons = Array.from(document.querySelectorAll('button, a, i, span, svg')).filter(el => {" +
            "      if (!isVisible(el)) return false;" +
            "      const r = el.getBoundingClientRect();" +
            "      return r.top > 40 && r.top < 260 && r.width >= 16 && r.width <= 60 && r.height >= 16 && r.height <= 60 && (el.innerText || '').trim() === '';" +
            "    });" +
            "    const unique = [];" +
            "    for (const el of icons) {" +
            "      const r = el.getBoundingClientRect();" +
            "      if (!unique.some(u => Math.abs(u.r.left - r.left) < 12 && Math.abs(u.r.top - r.top) < 12)) {" +
            "        unique.push({ el: el, r: r });" +
            "      }" +
            "    }" +
            "    unique.sort((a, b) => (Math.abs(a.r.top - b.r.top) > 15 ? a.r.top - b.r.top : a.r.left - b.r.left));" +
            "    if (unique.length >= 7) {" +
            "      const target = unique[6].el;" +
            "      return target.closest('button, a, li') || target;" +
            "    }" +
            "    return null;" +
            "  }" +
            "  function selectFirstStudyRow() {" +
            "    const trs = Array.from(document.querySelectorAll('tbody tr, table tr')).filter(tr => {" +
            "      if (!isVisible(tr)) return false;" +
            "      const tds = tr.querySelectorAll('td');" +
            "      return tds.length >= 3 && (tr.innerText || '').trim().length > 5;" +
            "    });" +
            "    if (trs.length > 0) {" +
            "      const firstRow = trs[0];" +
            "      const cb = firstRow.querySelector('input[type=checkbox]');" +
            "      if (cb && !cb.checked) realClick(cb);" +
            "      const firstTd = firstRow.querySelector('td');" +
            "      realClick(firstTd || firstRow);" +
            "      realClick(firstRow);" +
            "      return true;" +
            "    }" +
            "    return false;" +
            "  }" +
            "  async function run() {" +
            "    try {" +
            "      sendStatus('جاري تحميل قائمة الفحوصات وتحديد الفحص تلقائياً...');" +
            "      for (let i = 0; i < 35; i++) {" +
            "        const passInput = document.querySelector('input[type=password]');" +
            "        if (passInput && isVisible(passInput)) {" +
            "          sendStatus('يرجى تسجيل الدخول أولاً، ثم اضغط «استخراج الآن» بالأعلى');" +
            "          return;" +
            "        }" +
            "        const bodyText = document.body ? document.body.innerText : '';" +
            "        if (bodyText.includes('Share Study/Patient') || bodyText.includes('Information of Share')) break;" +
            "        if (selectFirstStudyRow()) {" +
            "          await sleep(500);" +
            "          break;" +
            "        }" +
            "        await sleep(400);" +
            "      }" +
            "      const bodyNow = document.body ? document.body.innerText : '';" +
            "      if (!bodyNow.includes('Share Study/Patient') && !bodyNow.includes('Information of Share')) {" +
            "        sendStatus('جاري الضغط على أيقونة Share...');" +
            "        let shareBtn = null;" +
            "        for (let i = 0; i < 15; i++) {" +
            "          shareBtn = findShareButton();" +
            "          if (shareBtn) break;" +
            "          await sleep(300);" +
            "        }" +
            "        if (!shareBtn) {" +
            "          sendStatus('اضغط على أيقونة Share يدوياً أو اضغط «استخراج الآن» بالأعلى');" +
            "          return;" +
            "        }" +
            "        realClick(shareBtn);" +
            "        for (let i = 0; i < 25; i++) {" +
            "          await sleep(250);" +
            "          if (document.body.innerText.includes('Share Study/Patient')) break;" +
            "        }" +
            "      }" +
            "      if (document.body.innerText.includes('Share Study/Patient')) {" +
            "        sendStatus('جاري تحديد Guest و 90 days...');" +
            "        const guest = Array.from(document.querySelectorAll('label, span, div')).find(el => isVisible(el) && el.innerText && el.innerText.trim() === 'Guest');" +
            "        if (guest) {" +
            "          realClick(guest);" +
            "          const radio = guest.querySelector('input[type=radio]') || guest.previousElementSibling;" +
            "          if (radio) realClick(radio);" +
            "        }" +
            "        await sleep(200);" +
            "        const days = Array.from(document.querySelectorAll('button, span, div, label')).find(el => isVisible(el) && el.innerText && el.innerText.trim() === '90 days');" +
            "        if (days) realClick(days);" +
            "        await sleep(200);" +
            "        const confirms = Array.from(document.querySelectorAll('button')).filter(el => isVisible(el) && el.innerText && el.innerText.trim() === 'Share').sort((a,b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);" +
            "        if (confirms.length > 0) {" +
            "          sendStatus('جاري إنشاء رابط المشاركة...');" +
            "          realClick(confirms[0]);" +
            "        }" +
            "      }" +
            "      let found = null;" +
            "      for (let attempt = 0; attempt < 60; attempt++) {" +
            "        await sleep(250);" +
            "        if (!document.body.innerText.includes('Information of Share')) continue;" +
            "        found = findViewerUrl();" +
            "        if (found) break;" +
            "      }" +
            "      if (found) {" +
            "        AndroidBridge.onShareUrlFound(found);" +
            "      } else {" +
            "        sendStatus('لم يتم العثور على رابط Viewer — اضغط «استخراج الآن»');" +
            "      }" +
            "    } catch (e) {" +
            "      sendStatus('حدث خطأ أثناء الاستخراج، اضغط «استخراج الآن» للمحاولة مرة أخرى');" +
            "    } finally {" +
            "      window.__sonicShareRunning = false;" +
            "    }" +
            "  }" +
            "  run();" +
            "})();";

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_share_webview);

        String url = getIntent().getStringExtra("url");
        String patientId = getIntent().getStringExtra("patient_id");
        autoShareEnabled = getIntent().getBooleanExtra("auto_share", true);

        TextView tvTitle = findViewById(R.id.tvTitle);
        tvStatus = findViewById(R.id.tvStatus);
        resultBanner = findViewById(R.id.resultBanner);
        tvResultUrl = findViewById(R.id.tvResultUrl);
        webView = findViewById(R.id.webView);

        Button btnBack = findViewById(R.id.btnBack);
        Button btnRunShare = findViewById(R.id.btnRunShare);
        Button btnCopyResult = findViewById(R.id.btnCopyResult);
        Button btnShareResult = findViewById(R.id.btnShareResult);

        tvTitle.setText("ID: " + (patientId != null ? patientId : ""));
        if (!autoShareEnabled) {
            tvStatus.setText("وضع العرض المباشر (Viewer)");
        }

        btnBack.setOnClickListener(v -> finish());
        btnRunShare.setOnClickListener(v -> triggerShareScript());
        btnCopyResult.setOnClickListener(v -> {
            if (!extractedUrl.isEmpty()) copyToClipboard(extractedUrl);
        });
        btnShareResult.setOnClickListener(v -> {
            if (!extractedUrl.isEmpty()) shareLink(extractedUrl);
        });

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cookieManager.setAcceptThirdPartyCookies(webView, true);
        }

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String loadedUrl) {
                super.onPageFinished(view, loadedUrl);
                CookieManager.getInstance().flush();
                if (autoShareEnabled && !autoTriggered) {
                    autoTriggered = true;
                    handler.postDelayed(() -> triggerShareScript(), 1200);
                }
            }
        });

        if (url != null) {
            webView.loadUrl(url);
        }
    }

    private void triggerShareScript() {
        if (webView == null) return;
        tvStatus.setText("جاري تحديد الفحص والضغط على أيقونة Share...");
        webView.evaluateJavascript("window.__sonicShareRunning = false; " + SHARE_AUTOMATION_JS, null);
    }

    private void copyToClipboard(String text) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("PACS Viewer Share", text));
            Toast.makeText(this, "تم استخراج ونسخ رابط الـ Viewer بنجاح!", Toast.LENGTH_LONG).show();
        }
    }

    private void shareLink(String text) {
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(sendIntent, "مشاركة رابط الفحص"));
    }

    private class AndroidBridge {
        @JavascriptInterface
        public void onStatus(String message) {
            runOnUiThread(() -> tvStatus.setText(message));
        }

        @JavascriptInterface
        public void onShareUrlFound(String url) {
            runOnUiThread(() -> {
                extractedUrl = url;
                tvStatus.setText("تم استخراج ونسخ رابط الـ Viewer بنجاح!");
                tvResultUrl.setText(url);
                resultBanner.setVisibility(View.VISIBLE);

                SharedPreferences prefs = getSharedPreferences("nafis_prefs", MODE_PRIVATE);
                String itemTitle = getIntent().getStringExtra("title");
                if (itemTitle == null || itemTitle.trim().isEmpty()) {
                    itemTitle = "رابط PACS";
                }
                String histJson = prefs.getString("pacs_share_history_json", "[]");
                try {
                    org.json.JSONArray arr = new org.json.JSONArray(histJson != null ? histJson : "[]");
                    org.json.JSONArray newArr = new org.json.JSONArray();
                    String timeStr = new java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.ENGLISH)
                            .format(new java.util.Date());
                    org.json.JSONObject entry = new org.json.JSONObject();
                    entry.put("title", itemTitle);
                    entry.put("url", url);
                    entry.put("time", timeStr);
                    newArr.put(entry);
                    int count = 1;
                    for (int i = 0; i < arr.length() && count < 25; i++) {
                        org.json.JSONObject obj = arr.optJSONObject(i);
                        if (obj == null || url.equals(obj.optString("url"))) continue;
                        newArr.put(obj);
                        count++;
                    }
                    prefs.edit()
                            .putString("last_pacs_share_link", url)
                            .putString("pacs_share_history_json", newArr.toString())
                            .apply();
                } catch (Exception e) {
                    prefs.edit().putString("last_pacs_share_link", url).apply();
                }

                copyToClipboard(url);
                handler.postDelayed(() -> finish(), 700);
            });
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}

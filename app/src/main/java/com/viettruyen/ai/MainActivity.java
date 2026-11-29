package com.viettruyen.ai;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;
import java.util.Locale;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {
    private FrameLayout rootLayout;
    private WebView webView;
    private LinearLayout rawBrowserContainer;
    private WebView rawWebView;
    private ValueCallback<Uri[]> filePathCallback;
    private TextToSpeech tts;
    private static final int FILE_CHOOSER_REQ = 1001;

    private byte[] readAllBytes(InputStream is) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
        is.close();
        return bos.toByteArray();
    }

    private void showRawBrowser(String targetUrl) {
        if (rawBrowserContainer == null) {
            rawBrowserContainer = new LinearLayout(this);
            rawBrowserContainer.setOrientation(LinearLayout.VERTICAL);
            rawBrowserContainer.setBackgroundColor(0xFF0B0F1A);

            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBackgroundColor(0xFF111827);
            bar.setPadding(16, 12, 16, 12);
            bar.setGravity(Gravity.CENTER_VERTICAL);

            Button btnClose = new Button(this);
            btnClose.setText("← Quay lại");
            btnClose.setTextColor(Color.WHITE);
            btnClose.setBackgroundColor(0xFF334155);
            btnClose.setPadding(24, 10, 24, 10);
            btnClose.setOnClickListener(v -> rawBrowserContainer.setVisibility(View.GONE));

            Button btnGrab = new Button(this);
            btnGrab.setText("⚡ Bắt toàn bộ ảnh trang này");
            btnGrab.setTextColor(0xFF020617);
            btnGrab.setBackgroundColor(0xFF38BDF8);
            btnGrab.setPadding(28, 10, 28, 10);
            LinearLayout.LayoutParams grabLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            grabLp.setMargins(16, 0, 0, 0);
            btnGrab.setLayoutParams(grabLp);
            btnGrab.setOnClickListener(v -> grabImagesFromRawBrowser());

            bar.addView(btnClose);
            bar.addView(btnGrab);

            rawWebView = new WebView(this);
            WebSettings rs = rawWebView.getSettings();
            rs.setJavaScriptEnabled(true);
            rs.setDomStorageEnabled(true);
            rs.setLoadsImagesAutomatically(true);
            rs.setUserAgentString("Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36");
            rawWebView.setWebViewClient(new WebViewClient());

            rawBrowserContainer.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            rawBrowserContainer.addView(rawWebView, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            rootLayout.addView(rawBrowserContainer, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
        rawBrowserContainer.setVisibility(View.VISIBLE);
        rawWebView.loadUrl(targetUrl);
        Toast.makeText(this, "Mở tới chương truyện rồi bấm '⚡ Bắt toàn bộ ảnh' ở thanh trên!", Toast.LENGTH_LONG).show();
    }

    private void grabImagesFromRawBrowser() {
        if (rawWebView == null) return;
        String js = "(function(){"
                + "var out=[], seen={};"
                + "var imgs=document.querySelectorAll('img');"
                + "for(var i=0;i<imgs.length;i++){"
                + "  var el=imgs[i];"
                + "  var u=el.currentSrc||el.getAttribute('data-src')||el.getAttribute('data-original')||el.getAttribute('data-lazy-src')||el.src||'';"
                + "  if(!u||u.indexOf('http')!==0||seen[u]) continue;"
                + "  var w=el.naturalWidth||el.width||0; var h=el.naturalHeight||el.height||0;"
                + "  if((w>=260 && h>=260) || h>=450){ seen[u]=1; out.push(u); }"
                + "}"
                + "return JSON.stringify({title: document.title||'Chương Raw', images: out});"
                + "})()";
        rawWebView.evaluateJavascript(js, value -> {
            if (value == null || "null".equals(value)) {
                Toast.makeText(MainActivity.this, "Chưa lấy được ảnh, hãy cuộn trang xuống rồi bấm lại!", Toast.LENGTH_SHORT).show();
                return;
            }
            rawBrowserContainer.setVisibility(View.GONE);
            webView.evaluateJavascript("window.__onRawBrowserImagesGrabbed(" + value + ");", null);
        });
    }

    public class AndroidBridge {
        @JavascriptInterface
        public void openRawBrowser(String urlStr) {
            runOnUiThread(() -> showRawBrowser(urlStr));
        }

        @JavascriptInterface
        public String httpRequest(String method, String urlStr, String headersJson, String bodyStr) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod(method != null ? method : "GET");
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(45000);
                conn.setRequestProperty("User-Agent", "VietTruyenAIPro/6.0 (Android)");
                if (headersJson != null && !headersJson.isEmpty()) {
                    JSONObject h = new JSONObject(headersJson);
                    Iterator<String> keys = h.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        conn.setRequestProperty(k, h.optString(k, ""));
                    }
                }
                if (bodyStr != null && ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))) {
                    conn.setDoOutput(true);
                    byte[] out = bodyStr.getBytes("UTF-8");
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(out);
                    }
                }
                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String text = is != null ? new String(readAllBytes(is), "UTF-8") : "";
                JSONObject res = new JSONObject();
                res.put("status", code);
                res.put("body", text);
                return res.toString();
            } catch (Exception e) {
                try {
                    JSONObject err = new JSONObject();
                    err.put("status", 500);
                    JSONObject inner = new JSONObject();
                    inner.put("message", String.valueOf(e.getMessage()));
                    JSONObject wrap = new JSONObject();
                    wrap.put("error", inner);
                    JSONObject inner = new JSONObject();
                    inner.put("message", String.valueOf(e.getMessage()));
                    JSONObject wrap = new JSONObject();
                    wrap.put("error", inner);
                    err.put("body", wrap.toString());
                    return err.toString();
                } catch (Exception ex) {
                    return "{\"status\":500,\"body\":\"\"}";
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        @JavascriptInterface
        public String httpGetBase64(String urlStr) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(25000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 Chrome/128.0.0.0 Mobile Safari/537.36");
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) return "";
                String mime = conn.getContentType();
                if (mime == null || !mime.startsWith("image/")) mime = "image/jpeg";
                if (mime.contains(";")) mime = mime.substring(0, mime.indexOf(";"));
                byte[] bytes = readAllBytes(conn.getInputStream());
                return "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
            } catch (Exception e) {
                return "";
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        @JavascriptInterface
        public void saveBase64File(String filename, String mimeType, String base64Data) {
            try {
                byte[] bytes = Base64.decode(base64Data, Base64.DEFAULT);
                String safeName = filename.replaceAll("[^a-zA-Z0-9._-]", "_");
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.Downloads.DISPLAY_NAME, safeName);
                    cv.put(MediaStore.Downloads.MIME_TYPE, mimeType != null ? mimeType : "application/octet-stream");
                    cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/VietTruyenAI");
                    ContentResolver cr = getContentResolver();
                    Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri != null) {
                        try (OutputStream os = cr.openOutputStream(uri)) {
                            if (os != null) os.write(bytes);
                        }
                    }
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "VietTruyenAI");
                    if (!dir.exists()) dir.mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(new File(dir, safeName))) {
                        fos.write(bytes);
                    }
                }
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Đã lưu: Downloads/VietTruyenAI/" + safeName, Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Lỗi lưu file: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }

        @JavascriptInterface
        public void speakVi(String text) {
            if (tts != null && text != null) {
                tts.speak(text, TextToSpeech.QUEUE_ADD, null, "vt_" + System.currentTimeMillis());
            }
        }

        @JavascriptInterface
        public void stopSpeak() {
            if (tts != null) tts.stop();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(0xFF07090F);

        webView = new WebView(this);
        webView.setBackgroundColor(0xFF07090F);
        rootLayout.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(rootLayout);

        try {
            WindowInsetsControllerCompat ctrl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
            if (ctrl != null) {
                ctrl.setAppearanceLightStatusBars(false);
                ctrl.setAppearanceLightNavigationBars(false);
            }
        } catch (Exception ignored) {}

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("vi", "VN"));
            }
        });

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                        return true;
                    } catch (Exception e) {
                        return false;
                    }
                }
                return false;
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                Intent intent = params.createIntent();
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(intent, FILE_CHOOSER_REQ);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQ && filePathCallback != null) {
            Uri[] results = null;
            if (resultCode == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) {
                        results[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{ data.getData() };
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (rawBrowserContainer != null && rawBrowserContainer.getVisibility() == View.VISIBLE) {
            if (rawWebView != null && rawWebView.canGoBack()) rawWebView.goBack();
            else rawBrowserContainer.setVisibility(View.GONE);
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}

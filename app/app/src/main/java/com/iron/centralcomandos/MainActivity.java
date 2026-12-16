package com.iron.centralcomandos;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * Iron — Central de Comandos — casca Android leve da web completa.
 *
 * Abre a central viva em https://iron-central-comandos.orbitatenno.workers.dev
 * (comandos Juniper/Cisco/Huawei/HP, guia, instrutor, labs,
 * novidades e assistente Muse executando de verdade no servidor).
 * Nada de snapshot embutido: atualiza junto com a web, sem
 * republicar o APK. Orientação livre: retrato e paisagem.
 *
 * - Sessão persistente: cookies do WebView ficam guardados e o app
 *   abre logado (cookie de sessão de 30 dias do portal).
 * - Downloads blob/http(s) salvos em Downloads (ponte JS +
 *   DownloadManager), para exportações futuras da central.
 * - Links de fora do Iron (fontes oficiais) abrem no navegador;
 *   a navegação da central fica dentro do app.
 */
public class MainActivity extends Activity {

    private static final String PORTAL_URL =
            "https://iron-central-comandos.orbitatenno.workers.dev";
    private static final String PORTAL_HOST =
            "iron-central-comandos.orbitatenno.workers.dev";
    private static final int FILE_CHOOSER_REQUEST = 1001;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    /** Ponte JS: recebe o PDF (blob) gerado pelo portal e salva. */
    public class DownloadBridge {
        @JavascriptInterface
        public void saveBase64(String fileName, String mimeType, String base64) {
            runOnUiThread(() -> saveDownload(fileName, mimeType, base64));
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#17090b"));

        ImageView splash = new ImageView(this);
        splash.setImageResource(R.drawable.splash);
        splash.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        splash.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(splash);

        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminate(true);
        FrameLayout.LayoutParams spinnerParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        spinnerParams.bottomMargin = 140;
        spinner.getIndeterminateDrawable().setTint(Color.parseColor("#f5b921"));
        spinner.setLayoutParams(spinnerParams);
        root.addView(spinner);

        webView = new WebView(this);
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        webView.setVisibility(View.INVISIBLE);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, false);

        webView.addJavascriptInterface(new DownloadBridge(), "IronAndroid");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme();
                if (scheme.equals("blob") || scheme.equals("data")
                        || scheme.equals("about")) {
                    return false;
                }
                if ((scheme.equals("https") || scheme.equals("http"))
                        && PORTAL_HOST.equals(uri.getHost())) {
                    return false;
                }
                // Fora do Iron (fontes oficiais, referências): navegador.
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                    // Sem app para abrir: fica na central.
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectBlobDownloadHook(view);
                if (view.getVisibility() != View.VISIBLE) {
                    view.setVisibility(View.VISIBLE);
                    splash.animate().alpha(0f).setDuration(150)
                            .withEndAction(() -> {
                                root.removeView(splash);
                                root.removeView(spinner);
                            }).start();
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request.isForMainFrame()) {
                    showOffline(root, splash, spinner);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                try {
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        // Downloads http(s) (ex.: o próprio APK).
        webView.setDownloadListener((url, userAgent, contentDisposition,
                                     mimeType, contentLength) -> {
            if (url != null && (url.startsWith("https://")
                    || url.startsWith("http://"))) {
                try {
                    DownloadManager.Request req =
                            new DownloadManager.Request(Uri.parse(url));
                    req.setMimeType(mimeType);
                    req.addRequestHeader("User-Agent", userAgent);
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) req.addRequestHeader("Cookie", cookie);
                    req.setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    req.setDestinationInExternalPublicDir(
                            Environment.DIRECTORY_DOWNLOADS,
                            URLUtil.guessFileName(url, contentDisposition, mimeType));
                    DownloadManager dm =
                            (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    if (dm != null) dm.enqueue(req);
                    Toast.makeText(this, "Download iniciado",
                            Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Não consegui baixar o arquivo",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        root.addView(webView);
        setContentView(root);
        webView.loadUrl(PORTAL_URL);
    }

    /**
     * Download blob (<a download>) no WebView não vira download
     * sozinho: o gancho intercepta o clique, lê o blob e entrega
     * os bytes para a ponte Android salvar em Downloads.
     */
    private void injectBlobDownloadHook(WebView view) {
        String js = "(function(){"
                + "if(window.__ironDownloadHook)return;"
                + "window.__ironDownloadHook=true;"
                + "document.addEventListener('click',function(e){"
                + "var a=e.target&&e.target.closest?e.target.closest('a[download]'):null;"
                + "if(!a||!a.href||a.href.indexOf('blob:')!==0)return;"
                + "e.preventDefault();"
                + "var name=a.getAttribute('download')||'iron-download';"
                + "fetch(a.href).then(function(r){return r.blob();})"
                + ".then(function(b){var fr=new FileReader();"
                + "fr.onload=function(){var s=String(fr.result);"
                + "var i=s.indexOf(',');"
                + "window.IronAndroid.saveBase64(name,"
                + "b.type||'application/octet-stream',s.slice(i+1));};"
                + "fr.readAsDataURL(b);});"
                + "},true);"
                + "})();";
        view.evaluateJavascript(js, null);
    }

    private void saveDownload(String fileName, String mimeType, String base64) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            String safeName = fileName == null || fileName.isEmpty()
                    ? "iron-download" : fileName.replaceAll("[^A-Za-z0-9._-]", "_");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, safeName);
                values.put(MediaStore.Downloads.MIME_TYPE,
                        mimeType == null ? "application/octet-stream" : mimeType);
                values.put(MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IllegalStateException("sem destino");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("sem fluxo");
                    out.write(bytes);
                }
            } else {
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) throw new IllegalStateException("sem pasta");
                File file = new File(dir, safeName);
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                }
            }
            Toast.makeText(this, "Salvo em Downloads: " + safeName,
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui salvar o arquivo",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void showOffline(FrameLayout root, ImageView splash,
                             ProgressBar spinner) {
        webView.setVisibility(View.INVISIBLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(64, 64, 64, 64);
        TextView title = new TextView(this);
        title.setText("Iron — Central de Comandos");
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        TextView text = new TextView(this);
        text.setText("Sem conexão com a central agora. "
                + "Confira a internet e tente de novo — "
                + "sua sessão continua guardada.");
        text.setTextColor(Color.parseColor("#e8c9a0"));
        text.setTextSize(16);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, 24, 0, 32);
        Button retry = new Button(this);
        retry.setText("Tentar de novo");
        retry.setOnClickListener(v -> {
            root.removeView(box);
            webView.loadUrl(PORTAL_URL);
        });
        box.addView(title);
        box.addView(text);
        box.addView(retry);
        root.addView(box);
        root.removeView(spinner);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && filePathCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Grava os cookies da sessão: o app abre logado na próxima vez.
        CookieManager.getInstance().flush();
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}

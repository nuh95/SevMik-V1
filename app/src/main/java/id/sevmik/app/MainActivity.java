package id.sevmik.app;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.print.PdfPrint;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView web;
    private TextView status;
    private PhpServer server;
    private volatile boolean starting = false;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean printing = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        status = new TextView(this);
        status.setText("Memulai server SevMik…");
        status.setGravity(Gravity.CENTER);
        status.setTextSize(16);
        status.setTextColor(Color.DKGRAY);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(status, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);          // ikuti <meta viewport> => layout responsif
        s.setLoadWithOverviewMode(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Object() {
            /** Cetak halaman (URL) langsung menjadi PDF, tanpa dialog. */
            @JavascriptInterface public void printUrl(final String url) {
                ui.post(() -> printToPdf(url));
            }
            /** window.print() pada halaman yang sedang tampil. */
            @JavascriptInterface public void printPage() {
                ui.post(() -> printToPdf(null));
            }
        }, "AndroidApp");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap f) {
                v.evaluateJavascript("window.print=function(){AndroidApp.printPage();};", null);
            }
            @Override public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript("window.print=function(){AndroidApp.printPage();};", null);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                // jaga-jaga: link print yang terbuka langsung => jadikan PDF, halaman tetap di tempat
                if (url.contains("/voucher/print.php") || url.contains("/report/print.php")) {
                    printToPdf(url);
                    return true;
                }
                return false;
            }
        });
        server = new PhpServer(this);
    }

    /* ---------- Print => PDF langsung ---------- */

    private void printToPdf(final String url) {
        if (printing) return;
        printing = true;
        Toast.makeText(this, "Membuat PDF…", Toast.LENGTH_SHORT).show();
        if (url == null) {
            finishPdf(web, web.getUrl());
            return;
        }
        final WebView pv = new WebView(this);
        WebSettings ps = pv.getSettings();
        ps.setJavaScriptEnabled(true);
        ps.setDomStorageEnabled(true);
        pv.setWebViewClient(new WebViewClient() {
            private boolean done = false;
            @Override public void onPageFinished(final WebView v, final String u) {
                if (done) return;
                done = true;
                waitReady(v, 0, () -> finishPdf(v, u));
            }
        });
        pv.loadUrl(url);
        // pengaman: jangan menggantung bila halaman tidak selesai
        ui.postDelayed(() -> { if (printing && pv.getProgress() < 100) { printing = false; pv.destroy(); toast("Gagal memuat halaman cetak"); } }, 30000);
    }

    /** Tunggu gambar & QR (canvas) selesai digambar. */
    private void waitReady(final WebView v, final int n, final Runnable go) {
        v.evaluateJavascript("(function(){var i=document.images;for(var k=0;k<i.length;k++)if(!i[k].complete)return false;return document.readyState==='complete';})()",
                r -> {
                    if ("true".equals(r) || n >= 12) ui.postDelayed(go, 350);
                    else ui.postDelayed(() -> waitReady(v, n + 1, go), 250);
                });
    }

    private void finishPdf(final WebView v, String url) {
        try {
            File dir = new File(getCacheDir(), "pdf");
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 3600_000L) f.delete();

            boolean single = url != null && url.contains("user=");
            PrintAttributes.MediaSize size = single ? PrintAttributes.MediaSize.ISO_A6 : PrintAttributes.MediaSize.ISO_A4;
            PrintAttributes attrs = new PrintAttributes.Builder()
                    .setMediaSize(size)
                    .setResolution(new PrintAttributes.Resolution("pdf", "pdf", 300, 300))
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build();

            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
            final File out = new File(dir, "Voucher-" + stamp + ".pdf");
            PrintDocumentAdapter adapter = v.createPrintDocumentAdapter("SevMik-" + stamp);
            PdfPrint.write(adapter, attrs, out, ok -> {
                if (v != web) v.destroy();
                printing = false;
                if (!ok || out.length() == 0) { toast("Gagal membuat PDF"); return; }
                saveToDownloads(out);
                openPdf(out);
            });
        } catch (Exception e) {
            printing = false;
            toast("Gagal membuat PDF: " + e.getMessage());
        }
    }

    private void saveToDownloads(File f) {
        if (Build.VERSION.SDK_INT < 29) return;
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, f.getName());
            cv.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SevMik");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (u == null) return;
            try (OutputStream os = getContentResolver().openOutputStream(u); FileInputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[16384]; int r;
                while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
            }
        } catch (Exception ignored) { }
    }

    private void openPdf(File f) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/pdf");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NO_HISTORY);
            startActivity(i);
        } catch (Exception e) {
            try {
                Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("application/pdf");
                i.putExtra(Intent.EXTRA_STREAM, uri);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(i, "PDF voucher"));
            } catch (Exception e2) {
                toast("PDF tersimpan di Download/SevMik");
            }
        }
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); }

    @Override protected void onResume() {
        super.onResume();
        if (server.isAlive() || starting) return;
        starting = true;
        status.setVisibility(View.VISIBLE);
        new Thread(() -> {
            final String err = server.start();
            runOnUiThread(() -> {
                starting = false;
                if (err != null) { status.setText(err); return; }
                status.setVisibility(View.GONE);
                String base = "http://127.0.0.1:" + server.getPort() + "/";
                String cur = web.getUrl();
                if (cur == null || !cur.startsWith(base)) web.loadUrl(base); // port baru => muat ulang dari awal
                else web.reload();
            });
        }).start();
    }

    @Override public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (isFinishing()) server.stop();
        super.onDestroy();
    }
}

package id.sevmik.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.util.Log;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Menyalin SevMik dari assets lalu menjalankan PHP built-in server (libphp.so) di 127.0.0.1. */
public class PhpServer {
    private static final String TAG = "PhpServer";
    private final Context ctx;
    private Process process;
    private int port;
    private final File www;
    private final File logFile;

    public PhpServer(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.www = new File(this.ctx.getFilesDir(), "www");
        this.logFile = new File(this.ctx.getFilesDir(), "php.log");
    }

    public int getPort() { return port; }
    public File getLogFile() { return logFile; }
    public boolean isAlive() {
        if (process == null) return false;
        try { process.exitValue(); return false; } catch (IllegalThreadStateException e) { return true; }
    }

    /** Mengembalikan null bila sukses, atau pesan error. */
    public synchronized String start() {
        try {
            if (isAlive()) return null;
            installAssetsIfNeeded();

            File php = new File(ctx.getApplicationInfo().nativeLibraryDir, "libphp.so");
            if (!php.exists()) return "libphp.so tidak ada di APK (build PHP gagal/terlewat).";
            php.setExecutable(true);

            File sess = new File(ctx.getFilesDir(), "sessions");
            sess.mkdirs();
            File tmp = new File(ctx.getCacheDir(), "tmp");
            tmp.mkdirs();

            port = freePort();
            ProcessBuilder pb = new ProcessBuilder(
                    php.getAbsolutePath(),
                    "-S", "127.0.0.1:" + port,
                    "-t", www.getAbsolutePath(),
                    "-d", "session.save_path=" + sess.getAbsolutePath(),
                    "-d", "sys_temp_dir=" + tmp.getAbsolutePath(),
                    "-d", "upload_tmp_dir=" + tmp.getAbsolutePath(),
                    "-d", "display_errors=0",
                    "-d", "log_errors=1",
                    "-d", "error_log=" + logFile.getAbsolutePath(),
                    "-d", "date.timezone=Asia/Jakarta",
                    "-d", "default_socket_timeout=15",
                    "-d", "memory_limit=256M",
                    "-d", "max_execution_time=180",
                    "-d", "realpath_cache_size=4096K",
                    "-d", "realpath_cache_ttl=600",
                    "-d", "zend.assertions=-1",
                    "-d", "session.gc_probability=0");
            pb.directory(www);
            pb.environment().put("PHP_CLI_SERVER_WORKERS", "4");
            pb.environment().put("TMPDIR", tmp.getAbsolutePath());
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile));
            process = pb.start();

            // tunggu sampai port menerima koneksi
            long end = System.currentTimeMillis() + 15000;
            while (System.currentTimeMillis() < end) {
                if (!isAlive()) return "PHP berhenti saat start. Lihat log: " + tail();
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress("127.0.0.1", port), 300);
                    return null;
                } catch (IOException ignored) { Thread.sleep(200); }
            }
            return "Server tidak merespons dalam 15 detik. " + tail();
        } catch (Exception e) {
            Log.e(TAG, "start failed", e);
            return "Gagal menjalankan server: " + e;
        }
    }

    public synchronized void stop() {
        if (process != null) { process.destroy(); process = null; }
    }

    private int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0, 0, java.net.InetAddress.getByName("127.0.0.1"))) {
            return s.getLocalPort();
        }
    }

    private String tail() {
        try (BufferedReader r = new BufferedReader(new FileReader(logFile))) {
            StringBuilder sb = new StringBuilder(); String l; 
            while ((l = r.readLine()) != null) { sb.append(l).append('\n'); if (sb.length() > 1500) sb.delete(0, sb.length() - 1500); }
            return sb.toString();
        } catch (IOException e) { return "(log kosong)"; }
    }

    /** Ekstrak sevmik.zip ke filesDir/www; saat update versi, data pengguna (include/config.php dst) dipertahankan. */
    private void installAssetsIfNeeded() throws Exception {
        PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
        String ver = String.valueOf(pi.lastUpdateTime);
        File marker = new File(ctx.getFilesDir(), "www.version");
        if (www.isDirectory() && marker.exists() && ver.equals(readText(marker))) return;

        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(ctx.getAssets().open("sevmik.zip")))) {
            ZipEntry e;
            byte[] buf = new byte[16384];
            while ((e = zin.getNextEntry()) != null) {
                File out = new File(www, e.getName());
                if (!out.getCanonicalPath().startsWith(www.getCanonicalPath() + File.separator)) continue; // zip-slip
                if (e.isDirectory()) { out.mkdirs(); continue; }
                String n = e.getName();
                boolean userData = n.equals("include/config.php") || n.startsWith("img/logo") ;
                if (userData && out.exists()) continue;
                out.getParentFile().mkdirs();
                try (OutputStream os = new FileOutputStream(out)) {
                    int r; while ((r = zin.read(buf)) > 0) os.write(buf, 0, r);
                }
            }
        }
        try (FileWriter w = new FileWriter(marker)) { w.write(ver); }
    }

    private static String readText(File f) {
        try (BufferedReader r = new BufferedReader(new FileReader(f))) { return r.readLine(); } catch (IOException e) { return ""; }
    }
}

package android.print;

import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;

import java.io.File;

/** Menulis isi WebView langsung ke file PDF tanpa dialog cetak (harus di package android.print). */
public class PdfPrint {
    public interface Done { void onDone(boolean ok); }

    public static void write(PrintDocumentAdapter adapter, PrintAttributes attrs, File out, Done done) {
        try {
            final ParcelFileDescriptor pfd = ParcelFileDescriptor.open(out,
                    ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE);
            adapter.onStart();
            adapter.onLayout(null, attrs, new CancellationSignal(), new PrintDocumentAdapter.LayoutResultCallback() {
                @Override public void onLayoutFinished(PrintDocumentInfo info, boolean changed) {
                    adapter.onWrite(new PageRange[]{PageRange.ALL_PAGES}, pfd, new CancellationSignal(),
                            new PrintDocumentAdapter.WriteResultCallback() {
                                @Override public void onWriteFinished(PageRange[] pages) {
                                    try { pfd.close(); } catch (Exception ignored) {}
                                    adapter.onFinish();
                                    done.onDone(true);
                                }
                                @Override public void onWriteFailed(CharSequence error) {
                                    try { pfd.close(); } catch (Exception ignored) {}
                                    adapter.onFinish();
                                    done.onDone(false);
                                }
                            });
                }
                @Override public void onLayoutFailed(CharSequence error) {
                    try { pfd.close(); } catch (Exception ignored) {}
                    done.onDone(false);
                }
            }, null);
        } catch (Exception e) {
            done.onDone(false);
        }
    }
}

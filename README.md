# SevMik – APK Android (server PHP di dalam APK)

Aplikasi ini membungkus SevMik (berbasis Mikhmon v3 oleh Laksamadi Guko, GPLv2) (folder `app/src/main/assets/sevmik.zip`) dan menjalankannya
dengan PHP built-in server (`libphp.so`, hasil cross-compile) di `127.0.0.1` lewat WebView.
Tidak perlu Termux atau server luar. Hanya arsitektur **arm64-v8a** (hampir semua HP modern).

## Cara build (paling mudah: GitHub Actions)
1. Buat repo GitHub baru, upload seluruh isi folder ini (termasuk `.github`).
2. Buka tab **Actions** > **Build SevMik APK** > **Run workflow**.
3. Setelah selesai, unduh artifact **SevMik-apk** (berisi `app-release.apk`) dan install di HP.

## Build manual (Linux)
Butuh JDK 17, Android SDK + NDK, Gradle 8.9: `./scripts/build-php.sh && gradle assembleRelease`

## Login awal SevMik
User `sevmik`, password `4321` (ganti di menu setelah login). Data router tersimpan di
penyimpanan internal aplikasi dan dipertahankan saat update APK.

## Catatan
- Tombol cetak voucher memakai dialog cetak/PDF Android.
- Jika server gagal start, layar menampilkan isi log PHP.

## Tampilan modern (v3.22)
Border membulat + icon garis modern (SVG) lewat `css/modern.css` di dalam `sevmik.zip`. Berlaku untuk semua tema.

## v3.22
- Semua tombol/ikon print (Users, Generate, QR, Small, Report) langsung membuat PDF tanpa dialog; PDF dibuka otomatis dan disalin ke Download/SevMik.
- Filter (Search/Profile/Comment) dirapikan: grid 2 kolom, tinggi seragam, tombol print rata 3 kolom; filter halaman lain ikut responsif di ponsel.
- Semua tombol Close/Tutup dihapus.
- Lebih ringan: 1x ambil data pengguna (hanya kolom dipakai), Highcharts hanya di Dashboard/Traffic, Pace dihapus, filter pencarian di-debounce, kolom sekunder disembunyikan di ponsel, cache JS aktif.

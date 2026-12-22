# Ninja Desa — Sumber & Pembaruan

Repo **publik** ini berisi kode sumber game Android orisinal
**Ninja Desa: Jalan Elemen** sekaligus berkas pembaruan di dalam
aplikasinya. Game-nya full offline (tanpa login, iklan, pembelian,
server) + PvP 1 lawan 1 lewat WiFi/hotspot lokal yang sama.
Sejak 1.1.0 ada **Klan offline** di Markas (gabung klan berisi anggota AI,
tugas berhadiah, peringkat antar klan, diskon toko, bonus emas misi) dan
**chat saat PvP WiFi** (frasa cepat + pesan bebas maks 120 huruf, hanya
antar dua HP di jaringan lokal, anti-spam; lawan versi lama tetap bisa duel).

## Pembaruan di dalam aplikasi

Aplikasi memeriksa `update.json` di repo ini lewat
`raw.githubusercontent.com` — **tanpa token**, karena repo publik.
Pembaruan mengunduh **patch delta** (`patch-<dari>-ke-<baru>.gz.b64`),
bukan APK utuh, supaya hemat kuota. Patch diterapkan ke APK terpasang,
lalu SHA-256, package, versi, dan tanda tangan hasilnya diverifikasi
sebelum instalasi ditawarkan. Bila tidak ada patch untuk versi
terpasang (lompat versi), tersedia fallback APK utuh terkompresi
(`NinjaDesa.apk.gz.b64`, berpotong selaras kelipatan 4 bila besar).

`classes.dex` sengaja disimpan tanpa kompresi di APK agar patch delta
antarversi kecil.

## Isi repo

- `src/`, `res/`, `tests/`, `tools/`, `AndroidManifest.xml`, `build.sh` — sumber game. Ikon `res/mipmap-*/ic_launcher.png` dibuat dengan `python3 tools/make_icon.py` sebelum build.
- `update.json` — manifest pembaruan terbaru (versi, catatan, hash, ukuran unduhan).
- `patch-*.gz.b64` — patch delta gzip+Base64 antarversi.
- `NinjaDesa.apk.gz.b64*` — fallback APK utuh gzip+Base64.

**Keystore penandatangan TIDAK ada di repo ini** dan tidak boleh
diunggah; tanpa keystore yang sama, pembaruan tidak bisa dipasang
menimpa versi sebelumnya.

## Build

Butuh JDK 17 dan Android SDK platform 34 + build-tools 34/35.

```sh
./build.sh
```

Hasil: `NinjaDesa.apk`. Keystore dibuat otomatis pada build pertama
bila belum ada — simpan baik-baik dan jangan unggah.

## Membuat rilis pembaruan berikutnya

1. Naikkan `versionCode`/`versionName` di `AndroidManifest.xml` dan
   konstanta versi di `UpdaterCore.java`, lalu `./build.sh` dengan
   keystore yang sama.
2. Buat berkas rilis dari APK versi sebelumnya:

   ```sh
   python3 tools/make_release.py \
     --old NinjaDesa-versi-lama.apk --old-version-code 2 \
     --new NinjaDesa.apk --version-code 3 --version-name 1.0.2 \
     --notes "Catatan rilis Bahasa Indonesia" \
     --out-dir .
   ```

   Ini menulis patch delta, fallback utuh, dan `update.json` baru.
3. Uji patch menghasilkan APK byte-identik:

   ```sh
   python3 tools/make_patch.py --apply NinjaDesa-versi-lama.apk \
     patch-2-ke-3.gz.b64 -o /tmp/hasil.apk
   cmp /tmp/hasil.apk NinjaDesa.apk
   ```

4. Unggah perubahan sumber + `update.json` + berkas patch/fallback ke
   repo ini. Aplikasi akan melihatnya pada pemeriksaan berikutnya
   (manual di Pengaturan, atau otomatis maks 1x/hari).

## Uji

```sh
javac -encoding UTF-8 -d /tmp/nd-test \
  src/id/animasiid/ninjadesa/GameData.java \
  src/id/animasiid/ninjadesa/Profile.java \
  src/id/animasiid/ninjadesa/Battle.java \
  src/id/animasiid/ninjadesa/SaveCodec.java \
  src/id/animasiid/ninjadesa/Lan.java \
  src/id/animasiid/ninjadesa/DeltaPatch.java \
  src/id/animasiid/ninjadesa/UpdateManifest.java \
  src/id/animasiid/ninjadesa/UpdaterCore.java \
  src/id/animasiid/ninjadesa/TokenCrypto.java \
  tests/TestMain.java tests/DeltaFileTest.java
java -cp /tmp/nd-test id.animasiid.ninjadesa.TestMain
```

# Ninja Desa: Jalan Elemen

Game RPG ninja orisinal untuk Android: full offline (tanpa login, iklan,
pembelian, server) + PvP 1 lawan 1 lewat WiFi/hotspot lokal yang sama.
Sejak 1.2.0 aset grafisnya ditingkatkan menyeluruh dengan gambar
orisinal prosedural baru: karakter chibi bersyal elemen (pose serang/
kena, kuncir+pita, kunai bercincin), hewan per jenis yang berbeda,
bangunan desa beratap genteng berpapan lambang, latar berlapis
(langit senja, gunung bersalju, pagoda, tali lentera), ikon jurus
berlambang khas per elemen/jurus umum, efek jurus per elemen, panel
perkamen gulungan, dan ikon launcher baru. Gameplay, save, klan,
chat PvP, dan updater tidak berubah dari 1.1.0.
Sejak 2.0.0 katalog diperbesar dan digambar detail: 64 item (16 senjata,
12 pakaian, 32 aksesori, 4 ramuan), 32 jurus, 6 hewan, dan 40 musuh misi
masing-masing punya gambar prosedural orisinal sendiri-sendiri (siluet,
warna, pola, bingkai kelangkaan Biasa/Bagus/Langka/Legenda, lencana Lv).
Toko/Tas/Akademi/Hewan memakai grid kartu bergambar + panel detail
(statistik, deskripsi, harga emas/token, status Dimiliki/Terpasang) dan
tombol **Pratinjau** yang memutar animasi serang jurus/senjata di panggung
panel. Setiap jurus (32) dan setiap senjata (16) punya animasi serang
berbeda sendiri-sendiri; serangan dasar memakai animasi senjata terpasang
dan karakter terlihat memakai senjata/pakaian/aksesori terpasang di profil,
desa, slot, dan pertarungan. Markas menjadi profil detail (bar HP/CP/XP,
statistik Serang/Tahan/Kelincahan/Kritikal/Hindar/Pemurnian — kelincahan,
kritikal, dan pemurnian adalah tampilan turunan, keseimbangan dan protokol
PvP tidak berubah), panel klan menampilkan 4 fasilitas bergambar berlevel,
dan desa ditambah pohon sakura, bendera festival, kios, serta menu ikon
bawah. Save lama, klan, chat PvP, cheat developer, dan updater delta tetap.
Sejak 1.3.0 ada **Mode Developer (Cheat Tes)** di Pengaturan: emas,
token, XP, naik level/level maksimum, HP & CP penuh, ramuan, semua
jurus elemen sendiri + umum level 5, semua hewan + pendamping Lv.50,
kontribusi klan, semua misi selesai, pandai besi maksimum,
perlengkapan terbaik, dan poin arena. Cheat hanya mengubah karakter
aktif di HP sendiri, langsung tersimpan, dibatasi cap aman, dan
karakter ditandai DEV di menu itu saja (tidak dikirim ke lawan PvP).
Sejak 1.1.0 ada **Klan offline** di Markas (gabung klan berisi anggota AI,
tugas berhadiah, peringkat antar klan, diskon toko, bonus emas misi) dan
**chat saat PvP WiFi** (frasa cepat + pesan bebas maks 120 huruf, hanya
antar dua HP di jaringan lokal, anti-spam; lawan versi lama tetap bisa duel).
Sejak 1.0.1 ada pembaruan di dalam aplikasi dari repo GitHub publik
dumyryzen203/Ninja-Desa-Update dengan patch delta hemat kuota
(tanpa token; token hanya opsi tersembunyi bila repo dijadikan privat).
Semua karakter, jurus, cerita, gambar, dan musik dibuat sendiri di dalam
proyek ini (grafik digambar prosedural dengan Canvas, audio disintesis).

## Build

Butuh JDK 17 dan Android SDK platform 34 + build-tools 34/35.

```sh
./build.sh
```

Hasil: `NinjaDesa.apk`. Keystore `ninjadesa.keystore` dibuat otomatis pada
build pertama dan TIDAK disertakan dalam zip sumber; simpan keystore itu
baik-baik agar pembaruan berikutnya bisa dipasang menimpa tanpa menghapus save.

## Uji logika & jaringan (desktop)

```sh
javac -encoding UTF-8 -d /tmp/nd-test src/id/animasiid/ninjadesa/GameData.java src/id/animasiid/ninjadesa/Art.java src/id/animasiid/ninjadesa/CatalogArt.java \
  src/id/animasiid/ninjadesa/Profile.java src/id/animasiid/ninjadesa/Clan.java \
  src/id/animasiid/ninjadesa/Battle.java \
  src/id/animasiid/ninjadesa/SaveCodec.java src/id/animasiid/ninjadesa/DevCheat.java \
  src/id/animasiid/ninjadesa/Lan.java \
  src/id/animasiid/ninjadesa/DeltaPatch.java src/id/animasiid/ninjadesa/UpdateManifest.java \
  src/id/animasiid/ninjadesa/UpdaterCore.java src/id/animasiid/ninjadesa/TokenCrypto.java \
  tests/TestMain.java tests/DeltaFileTest.java
java -cp /tmp/nd-test id.animasiid.ninjadesa.TestMain
```

## Struktur

- `GameData.java` — elemen, 32 jurus, item, 40 misi, hewan.
- `Art.java` — palet & pemetaan aset orisinal v1.2.0 (warna elemen, ikon jurus, hewan, bangunan); murni Java, teruji di desktop.
- `CatalogArt.java` — deskriptor gambar & animasi katalog v2.0.0 (bentuk/warna/pola/kelangkaan per item, id+nama animasi per jurus & senjata, fasilitas klan); murni Java, keunikannya teruji di desktop.
- `Profile.java` — karakter, progres, toko/tas, akademi, hewan, gelar ujian.
- `Clan.java` — klan offline: anggota AI, tugas, kontribusi, peringkat, manfaat.
- `Battle.java` — mesin pertarungan bergiliran (PvE + PvP host otoritatif).
- `SaveCodec.java` — save lokal + checksum + cadangan ekspor/impor.
- `DevCheat.java` — logika menu developer/cheat tes v1.3.0 (cap aman, murni Java, teruji desktop).
- `Lan.java` — discovery UDP, protokol TCP PvP, chat antar pemain, validasi pesan, reconnect.
- `MainActivity.java` — UI Canvas (slot, buat karakter, desa isometrik, panel, battle radial, lobi PvP).
- `Sound.java` — musik/SFX sintesis orisinal.
- `DeltaPatch.java` — format patch delta COPY/INSERT (generator: `tools/make_patch.py`).
- `UpdateManifest.java` / `UpdaterCore.java` — manifest update.json, Base64/gzip/hash.
- `Updater.java` / `ApkProvider.java` — unduh+verifikasi+instal pembaruan, token opsional terenkripsi Keystore.
- `tools/make_release.py` — buat patch + fallback utuh + update.json untuk rilis berikutnya.
- `tools/make_icon.py` / `tools/make_preview.py` / `tools/make_preview_v2.py` — ikon launcher & pratinjau aset/katalog/animasi/layar orisinal (PIL).

Catatan: `classes.dex` disimpan tanpa kompresi di APK agar patch delta
antarversi kecil; APK sedikit lebih besar tetapi unduhan pembaruan hemat.

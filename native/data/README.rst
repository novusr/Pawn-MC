PawnMC data assets (TOML)


Folder ``native/data/`` berisi data lokalisasi dan basis pengetahuan yang dikirim
sebagai asset aplikasi. Semua berkas TOML dibaca saat runtime oleh localizer,
Explainer, Developer Portal, symbol engine editor, dan minigame Star.

Shared format


* **Lima locale.** Setiap leaf berisi ``en``, ``id``, ``es``, ``ru``, dan ``tl``
  (English, Indonesian, Spanish, Russian, Tagalog). Locale yang kosong jatuh ke
  ``en``, kecuali ``_internal.toml`` yang setiap barisnya berisi kelimanya.
* **Nama tabel mengikuti lookup key.** Pembaca meminta nama bertitik dan bahasa,
  misalnya ``localizer.get('main.file.browse', language)``; header tabel ditulis
  persis seperti cara aplikasi memanggil key tersebut.
* **Asset, bukan build output.** ``app/build.gradle.kts`` menambahkan folder ini
  sebagai asset source (``assets.srcDir(rootProject.file('native/data'))``); berkas
  dibaca saat pertama dipakai.

Berkas


``_extraction.toml``
    Lokalisasi UI semua layar, memakai lookup key yang sama dengan kode Kotlin.

``_explainer.toml``
    Penjelasan pesan compiler (error, fatal error, warning) berdasarkan kode pesan.

``_developer.toml``
    Teks perintah Developer Portal dan balasannya.

``_internal.toml``
    Basis simbol bahasa Pawn dan SA-MP untuk autocomplete dan dokumentasi simbol.

``_titles.toml``
    Judul toast info tombol, key ``button.info.title.<button id>``.

Adding data


1. Pilih berkas: pesan compiler -> ``_explainer.toml``; teks UI ->
   ``_extraction.toml``; teks terminal -> ``_developer.toml``; simbol Pawn/SA-MP ->
   ``_internal.toml``; judul toast -> ``_titles.toml``.
2. Pakai key bertitik yang sudah dipakai aplikasi, atau tambahkan key di sini dan
   lookup-nya di Kotlin sekaligus.
3. Isi kelima locale; Tagalog, Spanish, dan Russian harus mengikuti struktur dan
   maksud teks English.
4. Satu baris per penjelasan di explainer; tanpa kata ragu seperti 'possibly'.

app


``_app_crash_store`` - riwayat crash PawnMC sendiri: satu SQLite database
``Documents/PawnMC/logs/_data_crash.db``, satu baris per exception tak
tertangani. Maksimal 200 baris; setiap tulis membuang baris lama. PocketSAMP
membacanya untuk halaman Crash Info.

Sisi berkas


- Schema - nama database, tabel, kolom, dan index disimpan sebagai ``const val``;
  ``CREATE TABLE``, insert, dan query memakai konstanta yang sama.
- Helper - ``SQLiteOpenHelper`` yang membangun tabel dan mengaktifkan WAL.
- Tulis - ``record`` memvalidasi entri, mengubahnya ke ``ContentValues``, dan
  memangkas baris melewati batas.
- Baca - ``recentEntries`` mengembalikan baris terbaru; dibungkus ``runCatching``
  sehingga database terkunci menghasilkan daftar kosong, bukan crash.

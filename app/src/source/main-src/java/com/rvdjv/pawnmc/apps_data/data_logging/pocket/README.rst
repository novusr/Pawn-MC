pocket


``_pocket_store`` - riwayat output console server PocketSAMP dalam
``_data_console.db``, terpisah dari output compiler. Setiap baris
diklasifikasikan ``error`` / ``warning`` / ``info``. Maksimal 2000 baris.

Sisi berkas


- Schema - nama database, tabel, kolom, dan index disimpan sebagai ``const val``;
  ``CREATE TABLE``, insert, dan query memakai konstanta yang sama.
- Helper - ``SQLiteOpenHelper`` yang membangun tabel dan mengaktifkan WAL.
- Tulis - ``record`` memvalidasi entri, mengubahnya ke ``ContentValues``, dan
  memangkas baris melewati batas.
- Baca - ``recentEntries`` mengembalikan baris terbaru; dibungkus ``runCatching``
  sehingga database terkunci menghasilkan daftar kosong, bukan crash.

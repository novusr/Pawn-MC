compiler


``_compiler_store`` - riwayat kompilasi seluruh app: satu SQLite database
``Documents/PawnMC/logs/_data_compiler.db``, satu baris per kompilasi. Maksimal
500 baris; setiap tulis membuang baris lama. Menyimpan waktu, path dan nama
sumber, exit code, durasi, versi compiler, dan output.

Sisi berkas


- Schema - nama database, tabel, kolom, dan index disimpan sebagai ``const val``;
  ``CREATE TABLE``, insert, dan query memakai konstanta yang sama.
- Helper - ``SQLiteOpenHelper`` yang membangun tabel dan mengaktifkan WAL.
- Tulis - ``record`` memvalidasi entri, mengubahnya ke ``ContentValues``, dan
  memangkas baris melewati batas.
- Baca - ``recentEntries`` mengembalikan baris terbaru; dibungkus ``runCatching``
  sehingga database terkunci menghasilkan daftar kosong, bukan crash.

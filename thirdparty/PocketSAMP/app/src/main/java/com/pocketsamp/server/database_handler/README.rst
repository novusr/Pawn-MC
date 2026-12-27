database_handler
================

Panel database PocketSAMP di atas MariaDB.

English
-------

PocketSAMP's database panel on top of MariaDB.

Berkas
------

``DatabaseManager.kt``
    Satu-satunya klien JDBC ke MariaDB lokal (``127.0.0.1:3306``, user ``root``,
    tanpa password): status koneksi, daftar database/tabel, ``createDatabase``,
    ``dropDatabase``, ``executeQuery``, ``importSql``, dan ``exportSql``. Semua
    panggilan berat berjalan di ``Dispatchers.IO``. Impor memakai
    ``allowMultiQueries=true`` sehingga dump tanpa database default yang memuat
    ``CREATE DATABASE``/``USE`` tetap berjalan; perubahan konteksnya dilaporkan
    sebagai ``DatabaseOperationEvent.ImportContext``. Ekspor mengurutkan tabel
    berdasarkan foreign key, lalu view, trigger, dan event.

``DatabasePortalParser.kt``
    Aturan perintah Database Developer Portal: tokenizer ber-tanda kutip,
    pengenalan perintah bawaan (case-insensitive), SQL passthrough, validasi
    nama database, saran perintah, dan tip typo. Murni JVM agar bisa dites.

``SqlImporter.kt``
    Pemisah script SQL bertahap (streaming): semicolon di dalam string literal,
    statement multi-line, komentar SQL, ``DELIMITER``, dan stored routine
    ditangani tanpa memuat seluruh file ke memori.

``SqlExporter.kt``
    Penulis dump SQL bertahap (streaming) berbasis ``SHOW CREATE TABLE``,
    ``SHOW CREATE VIEW``, trigger, dan event, dengan escaping literal, hex untuk
    kolom biner, ``DELIMITER`` untuk body routine, serta pengecualian database
    sistem pada ekspor semua database. Stored procedure/function, tablespace,
    sequence, dan grant privilege user belum diekspor.

portal


Developer Portal - terminal Pawn di dalam Xed Editor. Perintah diketik pengguna,
dijalankan lewat ``Runner``, dan keluarannya ditampilkan sebagai markdown.
Kompilasi selalu lewat ``Compiler``/``Runner``; tidak ada akses file langsung.

Berkas


``PortalMain.kt``
    Composable utama portal: input perintah, riwayat, status kompilasi, tombol
    salin/unduh log, kartu mengambang yang bisa digeser dan diperluas.

``PortalCommandParser.kt``
    Memecah baris menjadi perintah, argumen, dan opsi; mengenali perintah bawaan,
    saran perintah, dan salah ketik yang mirip.

``PortalDocs.kt``
    Dokumentasi lengkap perintah yang ditampilkan oleh ``docs``.

``PortalText.kt``
    Teks portal dalam lima bahasa dari ``_developer.toml``.

``MarkdownOutput.kt``
    Renderer markdown ringan (judul, bullet, kode, teks).

``CommandSuggestionGrid.kt``
    Grid saran perintah saat input kosong.

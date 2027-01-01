syntax


Highlighter dan pelengkap kode Xed Editor. Tidak ada Compose di sini: kelas
mengimplementasikan antarmuka Sora dan memakai slot warna dari
``xedapi/EditorScheme.kt``.

Berkas


``CodeLanguage.kt``
    ``Language`` untuk file Pawn: analisis, autocomplete (registry + fungsi lokal),
    indentasi, dan pasangan simbol.

``CodeAnalyzer.kt``
    Lexer Pawn. Memetakan token ke ``SpanKind``: **hijau** untuk kata bahasa
    (keyword, tipe, ``stock``, ``forward``, ``public``, ``new``, ``bool``), dan
    **oranye** untuk simbol kode (angka, string, operator, tanda baca, dan
    identifier di dalam ``()``/``[]`` atau setelah ``=``/``:``). Komentar abu netral.

``CodeSymbols.kt``
    Mendeteksi deklarasi ``stock``/``public``/``forward``/``native`` di file yang
    terbuka untuk autocomplete.

``CodeLanguages.kt``
    Memilih bahasa berdasarkan file: ``.pwn``/``.p``/``.inc``/``.pawn`` -> Pawn,
    ``server.cfg`` -> config.

``ServerConfigLanguage.kt`` / ``ServerConfigAnalyzer.kt``
    Highlighter baris-per-baris untuk ``server.cfg`` dengan palet yang sama.

``SyntaxHighlightState.kt``
    Menyimpan status aktif/nonaktif pewarnaan dan memeriksa integritas warna.

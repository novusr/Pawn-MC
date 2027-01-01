data_syntax


Data bahasa Pawn untuk highlighter dan autocomplete. Hanya tabel dan pencarian.

Berkas


``Registry.kt``
    ``PawnRegistry``: jenis sebuah kata (keyword, tipe, konstanta, fungsi,
    direktif), daftar operator terpanjang dulu, dan ``getCompletions(prefix, language)``.

``InternDat.kt`` / ``Index.kt``
    Membaca ``_internal.toml`` (``stock``, ``native``, ``forward``, ``public``) dan
    menyimpan indeks nama untuk pencarian cepat.

``ServerConfig.kt``
    Daftar direktif ``server.cfg`` (``lanmode``, ``rcon_password``, ...) beserta
    deskripsi, petunjuk nilai, dan penyelesaiannya.

Catatan warna


Paket ini tidak menyimpan warna. Slot warna diisi oleh
``user_interface/editor/xedapi/EditorScheme.kt``.

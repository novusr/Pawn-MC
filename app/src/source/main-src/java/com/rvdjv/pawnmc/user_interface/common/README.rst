common


Komponen UI yang dipakai lebih dari satu layar.

Berkas


``VerticalScrollbar.kt``
    Scrollbar vertikal Compose untuk ``MainScreen`` (``LazyListState``),
    ``SettingsScreen`` (``ScrollState``), dan panel output kompiler. Angka di atas
    dan bawah thumb adalah unit pertama dan terakhir yang tercakup.

``SvgAssetPainter.kt``
    Painter Compose yang memuat SVG langsung dari raw asset lewat AndroidSVG,
    merender ke ``Picture`` dan bitmap dengan cache per ukuran, lalu menggambar
    bitmap dengan alpha. Dipakai untuk logo PawnMC di header layar utama.

``DraggableFab.kt`` / ``SectionRule.kt`` / ``ListText.kt``
    Modifier geser untuk tombol mengambang, garis judul bagian, dan teks daftar
    bertanda.

``Button/Info.kt``
    Tombol info yang menampilkan toast judul tombol (teks dari ``_titles.toml``,
    dimatikan lewat marker ``._DISABLE_BUTTON_INFO``).

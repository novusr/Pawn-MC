user_interface


Semua layar Compose dan widget Android PawnMC. Satu subfolder adalah satu
permukaan UI; logika data tinggal di ``apps_data``.

Isi folder


``main/``
    Layar utama, host aktivitas, view model kompilasi, notifikasi sesi,
    ``StartupScramble``, kartu sorotan pengaturan, dan izin penyimpanan.

``settings/``
    ``Activity``, ``Screen``, dan ``ViewModel`` pengaturan: umum, bahasa, tema,
    opsi compiler, include path, editor, pembaruan, tentang.

``filebrowser/``
    ``FileBrowserDialog`` - penjelajah file/folder bawaan sebagai alternatif
    pemilih sistem.

``editor/``
    Xed Editor: ``xedapi/`` (layar dan widget editor), ``syntax/`` (highlighter
    Pawn dan ``server.cfg``), ``workspace/`` (sesi workspace, pohon file, folder
    picker), ``portal/`` (Developer Portal).

``minigame/``
    Panel Star saat kompilasi dimulai, suara ketukan, dan banter.

``theme/``
    Warna, tipografi, dan tema Material 3.

``common/``
    Komponen yang dipakai lebih dari satu layar: ``VerticalScrollbar``,
    ``SvgAssetPainter``, ``DraggableFab``, ``SectionRule``, ``ListText``, dan
    tombol info.

Aturan singkat


* Satu layar satu file ``Screen.kt``; state layar di ``remember``, state proses di
  ``ViewModel``.
* Jangan memanggil compiler atau menulis file langsung dari composable; pakai
  ``viewModelScope`` / ``Dispatchers.IO``.
* Teks UI diambil lewat ``AppLocalization.get(key, language, fallback)``.

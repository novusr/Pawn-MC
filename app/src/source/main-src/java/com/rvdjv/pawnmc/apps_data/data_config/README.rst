data_config


Sumber kebenaran untuk semua pengaturan dan lokasi penyimpanan.

Berkas


``ContentConfig.kt``
    Semua preferensi: tema, bahasa, versi compiler, mode Forced/Auto, opsi
    compiler, include path, explainer, font/auto-close editor, warna kanvas,
    daftar workspace dan tab, file terakhir dipilih. Setiap setter menulis
    SharedPreferences dan cermin JSON di ``Documents/PawnMC/config/``.
    Tidak ada opsi Filesystem atau ignore case.

``ContentConfigFile.kt``
    Membaca, memvalidasi, dan menulis cermin JSON: ``exists``, ``restore``,
    ``validateAndCorrect``, ``mirror``, ``restoreIncludePaths``.

``AppStorage.kt``
    Akar ``Documents/PawnMC`` (fallback folder privat), lokasi ``workspace/``,
    ``library/``, ``compiler/``, ``logs/``, ``config/``, template ``normal.pwn``
    beserta ``default.inc``, dan marker ``._DISABLE_BUTTON_INFO``.

``AppLocalization.kt``
    Pembaca ``_extraction.toml``: tabel bersarang menjadi kunci bertitik; bahasa
    yang tidak ada jatuh ke ``en``.

``PathStore.kt``
    Membaca/menulis daftar path pada file kecil (include path manual) dan membuang
    path yang sudah tidak ada.

``TomlRuntimeData.kt``
    Parser TOML minimal yang dipakai ``AppLocalization``, ``Explanations``,
    ``InternDat``, dan ``StarStorage``.

``StarStorage.kt``
    Folder ``compiler/totalstar/`` dan marker ``Documents/PawnMC/._nostar``.

``SystemNotification.kt`` / ``TaskDoneSound.kt``
    Notifikasi sistem (termasuk restart diperlukan saat versi compiler berubah)
    dan bunyi selesai tugas.

Catatan


* Jangan menambah preferensi tanpa pasangan di ``ContentConfigFile``; nilainya akan
  hilang setelah reinstall.
* ``AppStorage`` selalu mengembalikan folder yang bisa ditulis.

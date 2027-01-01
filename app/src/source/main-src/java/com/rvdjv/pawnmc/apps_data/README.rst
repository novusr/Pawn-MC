apps_data


Lapisan aplikasi tanpa tampilan: konfigurasi, penyimpanan, pipeline compiler, dan
integrasi layanan luar. Semua kelas di sini dipanggil oleh ``user_interface``.

Isi folder


``data_compiler/``
    Kompilasi Pawn: fasad, runner, JNI, deteksi compiler, penjelasan pesan, dan
    penyimpanan diagnosa.

``data_config/``
    Preferensi, lokasi penyimpanan, lokalisasi, parser TOML, total bintang, dan
    notifikasi sistem.

``data_library/``
    ``LibraryStore`` - ekstrak dan verifikasi library native per ABI;
    ``StartupReport`` - catatan keadaan aplikasi saat startup.

``data_logging/``
    Riwayat kompilasi, console PocketSAMP, dan crash aplikasi dalam database dan
    ekspor ``.log``. Lihat subfolder ``app/``, ``compiler/``, ``pocket/``.

``data_runtime/``
    ``PocketSampGateway`` - satu-satunya jalan dari PawnMC menuju PocketSAMP.

``data_syntax/``
    Tabel bahasa Pawn dan ``server.cfg`` untuk highlighter dan autocomplete.

``data_update/``
    ``UpdateManager`` - cek rilis GitHub, unduh APK, serahkan ke installer sistem.

Database log


* ``_app_crash_store`` - koleksi database
* ``_compiler_store`` - koleksi database
* ``_pocket_store`` - koleksi database
* lihat sub-folder ``data_logging/{app,compiler,pocket}`` untuk detail

Catatan


* Tidak ada kelas Compose di folder ini.
* Akses disk berjalan di ``Dispatchers.IO``.
* Ekstraksi library dan parsing TOML tidak pernah menyentuh UI.

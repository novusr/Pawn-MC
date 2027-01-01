data_logging


Penyimpanan riwayat dan ekspor log. Setiap tulis berjalan di ``Dispatchers.IO``
dan jumlah entri dibatasi.

Isi folder


``app/``
    ``_app_crash_store`` - crash PawnMC sendiri; maksimal 200 baris.

``compiler/``
    ``_compiler_store`` - riwayat kompilasi; maksimal 500 baris.

``pocket/``
    ``_pocket_store`` - output console PocketSAMP; maksimal 2000 baris.

Berkas lain


``LogExport.kt``
    ``_log_export`` - header log (tanggal, versi app, perangkat, info kompilasi),
    penulisan ``.log``, dan salin ke clipboard dengan pemotongan aman.

``ConsoleLogFormatter.kt`` / ``HandledFaults.kt`` / ``PawnMcFault.kt``
    Format baris console, pencatatan fault yang ditangani aplikasi, dan tipe
    fault bersama.

``LegacyDbFiles.kt``
    Memindahkan berkas database versi lama ke lokasi baru.

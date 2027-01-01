data_update


Pemeriksa dan pengunduh pembaruan aplikasi.

Berkas


``UpdateManager.kt``
    Membaca rilis terbaru dari GitHub, memilih aset sesuai varian Android,
    mengunduhnya ke ``Documents/Pawn-MC``, lalu menyerahkan APK ke installer
    sistem. Tidak memasang apa pun tanpa izin pengguna (``REQUEST_INSTALL_PACKAGES``
    dan dialog sistem). Berisi juga ``UpdateStatus``, ``UpdateCheckResult``, dan
    utilitas versi.

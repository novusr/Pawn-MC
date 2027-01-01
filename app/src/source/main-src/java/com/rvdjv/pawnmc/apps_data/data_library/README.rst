data_library


Pengelola library native ``pawncc``.

Berkas


``LibraryStore.kt``
    Mengekstrak ``library/<abi>/<abi>.zip`` ke ``Documents/PawnMC/library/<abi>/``,
    memeriksa ukuran dan ELF ABI setiap file, dan mengekstrak ulang bila compiler
    hilang atau berasal dari arsitektur lain. ``deviceAbi()`` memilih folder ABI.

``StartupReport.kt``
    Menyusun dan mencatat laporan singkat keadaan folder aplikasi saat startup
    (storage dan library) untuk console.

Dipakai oleh


``data_compiler/Runner.kt`` sebelum kompilasi; kegagalan ekstraksi dilaporkan
sebagai pesan kompiler, bukan crash.

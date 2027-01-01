main


Layar utama PawnMC dan host aktivitas. Folder ini menggabungkan pemilihan file
dan kompilasi, pintu masuk ke pengaturan, dan pintu masuk ke Xed Editor.

Berkas


``MainActivity.kt``
    Aktivitas tunggal: intent dari aplikasi lain, shortcut ke Xed, pemilihan
    ``MainScreen`` atau ``EditorScreen``, kompilasi yang diminta editor, dan
    penerusan ``diagnosticsRevision``.

``MainScreen.kt``
    Layout utama: header (icon SVG dari ``assets/icons/pawnmc-launcher.svg``,
    ``app.name``, tagline berputar), pemilih file, kartu status, ``OutputPanel``,
    dan sorotan pengaturan. Teks header dimulai dari kiri.

``MainViewModel.kt``
    State kompilasi: file terpilih, jalannya compile, ``outputText``,
    ``lastExitCode``, ``diagnosticsRevision``, streaming console, dan deteksi
    compiler. Tidak ada langkah Filesystem sebelum compile.

``SettingsPromo.kt``
    ``SettingsPromoCard`` - kartu daftar pengaturan di bawah layar utama; setiap
    baris membuka Settings di bagian terkait lewat ``SettingsTarget``.

``MainNotification.kt`` / ``StartupScramble.kt`` / ``StoragePermission.kt``
    Notifikasi sesi kompilasi, animasi console saat startup, dan izin penyimpanan.

``MainScreenPreviews.kt``
    Pratinjau Compose untuk layar utama.

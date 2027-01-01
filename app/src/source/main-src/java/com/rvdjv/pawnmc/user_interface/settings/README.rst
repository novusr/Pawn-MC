settings


Layar pengaturan: ``Screen.kt`` berisi semua bagian (umum, bahasa, tema, opsi
compiler, include path, editor, pembaruan, tentang), ``ViewModel``
membaca/menulis ``ContentConfig``, dan ``Activity`` membungkusnya.

Berkas


``Screen.kt``
    Seluruh UI pengaturan. Termasuk alur include path: tap baris membuka dialog
    informasi path (path lengkap, folder induk, maksimal 4 folder + 3 file isi),
    lalu tombol *Open folder picker*. ``VerticalScrollbar`` di sisi kanan.
    Tidak ada opsi Filesystem.

``ViewModel.kt``
    ``SettingsViewModel``: mengekspos preferensi sebagai state dan menyediakan
    aksi seperti ``addIncludePath``, ``removeIncludePathAt``,
    ``updateCompilerVersion``, ``updateExplainOutput``, ``updateCustomFlags``, dan
    pembersihan path yang hilang.

``Activity.kt``
    ``SettingsActivity`` - menerima ``EXTRA_FOCUS_TARGET`` dari layar utama.

Catatan


* Teks diambil dari ``_extraction.toml`` lewat ``AppLocalization``; key include
  path ada di ``settings.include.*``.
* Folder picker dibuka langsung lewat ``Intent.createChooser`` di atas
  ``ACTION_OPEN_DOCUMENT_TREE``.

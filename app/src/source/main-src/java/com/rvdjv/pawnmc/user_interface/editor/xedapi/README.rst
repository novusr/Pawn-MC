xedapi


Inti Xed Editor: layar Compose, widget Sora, warna, scrollbar, dan injeksi
explainer. Paket ini satu-satunya yang menyentuh ``CodeEditor`` milik Sora.

Berkas


``EditorScreen.kt``
    Layar editor: tab strip, kanvas kode, panel workspace, Developer Portal, bilah
    simbol cepat, bilah status, semua dialog (file baru, folder, jump, hash,
    about, pemilih folder), dan loop sinkronisasi explainer.

``XedCodeEditor.kt``
    Subclass ``CodeEditor``: auto-close, Ctrl+A/C/X/V untuk keyboard fisik, dan
    renderer nomor baris ``baris-kolom`` di gutter.

``EditorScheme.kt``
    ``buildEditorScheme`` - ``EditorColorScheme`` dari tema aplikasi atau warna
    kanvas pengguna, dengan palet sintaks hangat.

``GutterScrollbar.kt``
    Scrollbar vertikal di sisi kanan kode. Menampilkan baris di tepi atas dan bawah
    thumb; bisa di-tap untuk lompat dan di-drag untuk menggulir.

``ExplainInjector.kt``
    Membaca ``compiler/injector_data.json`` dan menambahkan komentar
    ``//// Oops! <<error>> ...`` pada baris yang dilaporkan. Tidak menimpa komentar
    pengguna. Aksi *Discard* menghapus komentar dan seluruh record file itu.

``EditorViewModel.kt`` / ``EditorSearch.kt`` / ``ToolPanel.kt``
    State dokumen (file, konten, dirty flag, simpan/simpan sebagai), pencarian dan
    ganti, serta panel cari/ganti.

``EditorJump.kt`` / ``EditorDiskFingerprint.kt`` / ``CompletionBulletIcon.kt``
    Lompat ke baris/kolom, sidik jari file di disk untuk mendeteksi perubahan
    eksternal, dan ikon bullet autocomplete.

Alur penting


1. Kompilasi berjalan di ``MainViewModel`` dan menulis ``injector_data.json``.
2. ``diagnosticsRevision`` naik; ``LaunchedEffect`` di ``EditorScreen`` memanggil
   ``ExplainInjector.inject`` sehingga komentar muncul.
3. *Discard* menghapus komentar dari buffer dan file simpanan, dan mengosongkan
   record file itu.
4. Kompilasi bersih tidak menghapus komentar yang sudah tampil.

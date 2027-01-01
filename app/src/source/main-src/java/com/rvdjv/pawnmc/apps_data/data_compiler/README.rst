data_compiler


Jalur kompilasi Pawn: memuat library native, menyusun argumen, menjalankan
``pawncc``, membaca keluaran, dan menyimpan diagnosa untuk Xed Editor.

Berkas


``Compiler.kt``
    Fasad yang dipakai UI. Meneruskan kompilasi ke ``Runner``, menyelesaikan versi
    compiler lewat mode Forced/Auto, dan meneruskan penjelasan ke ``Explainer``.

``Runner.kt``
    Eksekusi nyata: satu mutex per kompilasi, pemilihan ABI, argumen per versi,
    cadangan sekali coba ke versi compiler lain saat error mencapai
    ``AUTO_ALTERNATIVE_ERROR_THRESHOLD``, pengalihan ``__addressof`` di mode Auto,
    dan pencatatan riwayat ke ``_compiler_store``.

``NativeBridge.kt``
    Satu-satunya permukaan JNI ke ``lib<versi>.so`` dari ``library/<abi>/``.
    Memuat library dan memeriksa ELF ABI perangkat sebelum kompilasi.

``Detection.kt``
    Membaca ``pawncc`` di disk, versi compiler terdekat dari file sumber, dan
    include path yang relevan.

``CaseConversion.kt``
    ``findFileIgnoreCase``: pencarian satu file di dalam folder yang namanya cocok
    tanpa peduli huruf besar/kecil. Hanya lookup baca; tidak ada rename atau backup.

``Inspector.kt``
    Pemeriksaan setelah kompilasi untuk ``fatal error 100`` (file tidak bisa
    dibaca): mencari kandidat nama file memakai lookup ignore-case dan melaporkan
    apa yang ditemukan.

``Explainer.kt`` / ``Explanations.kt``
    Mengubah baris seperti ``file.pwn(12) : error 017: undefined symbol`` menjadi
    ``<<error>> ...`` (``<<warning>>``, ``<<fatal error>>``) dalam lima bahasa dan
    menyerahkan record ke ``DiagnosticsStore``. Placeholder ``%d``/``%s`` yang
    terisi dibungkus penanda emas agar nilainya bisa dicat di console dan editor.

``ExplainHints.kt`` / ``ExplainerCheckedStore.kt``
    ``ExplainHints`` membuat komentar ``//// Oops! ...`` dan menolak baris yang
    sudah punya komentar pengguna. ``ExplainerCheckedStore`` menyimpan daftar path
    yang sudah disuntik komentar.

``DiagnosticsStore.kt``
    Menulis ``compiler/injector_data.json``: ``line``, ``code``, ``kind``,
    ``message``, ``explainer``, ``at``. Maksimal ``MAX_ENTRIES_PER_FILE`` baris per
    file. Tanpa kolom state: satu kali *Discard* menghapus seluruh record file itu.

``CompileFileMarks.kt`` / ``CompileBracketScan.kt`` / ``BracketRunScanner.kt``
    Penanda status file di panel workspace, deteksi kurung ``()``/``{}``/``[]`` yang
    tidak tertutup, dan pemindaian deretan kurung di sekitar baris error.

``AmxToArchive.kt``
    Menghapus ``.amx`` sisa kompilasi yang gagal, membungkus ``.amx`` besar menjadi
    zip, dan menyalin arsip ke folder pilihan pengguna.

``CompileBanter.kt``
    Umpan kompilasi di console dengan pengurangan berdasarkan total bintang
    (lihat ``user_interface/minigame``).

``NormalOutput.kt``
    Merapikan path ``/storage/emulated/0`` di keluaran compiler.

``OpenedEditors.kt`` / ``Names.kt``
    Daftar file yang sedang terbuka di editor dan konstanta nama bersama.

Kontrak explainer


* Kompilasi memperbarui JSON, terlepas dari toggle *Explain output*.
* Kompilasi bersih tidak menghapus komentar yang sudah tampil.
* Baris yang sudah membawa komentar pengguna tidak pernah ditimpa.
* Satu kali *Discard* memensiunkan seluruh record file itu; komentar dan catatan
  file tersebut tidak muncul lagi sampai edit berikutnya.

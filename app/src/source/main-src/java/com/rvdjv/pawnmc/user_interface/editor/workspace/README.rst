workspace


Semua tentang folder yang sedang dibuka: sesi, pohon file, panel mengapung, dan
pemilihan folder.

Berkas


``Session.kt``
    ``Workspace`` dan ``WorkspaceNode``: daftar workspace terbuka, dokumen aktif,
    dirty state, pencarian dan penggantian, serta persistensi tab antar sesi.

``Panel.kt``
    ``WorkspacePanel`` - panel explorer mengapung: tab, pohon file, hasil
    pencarian, dan output compiler.

``FolderPicker.kt``
    Intent folder picker (``buildFolderPickerIntent`` dan
    ``buildFolderPickerIntentAt``) dan konversi URI tree/dokumen ke ``File`` untuk
    semua volume.

``FolderSourceDialog.kt``
    ``IncludePathInfoDialog``, ``FolderPickerSourceDialog``, dan
    ``BuiltInFolderBrowser``.

``SourceStaging.kt``
    Salinan staging file yang dibuka dari luar sehingga editor bekerja pada
    salinan yang bisa ditulis kembali ke sumber aslinya.

Alur pemilihan folder


1. Pengguna memilih pemilih sistem (``Intent.createChooser`` di atas
   ``ACTION_OPEN_DOCUMENT_TREE``) atau browser bawaan PawnMC.
2. Hasil URI diubah menjadi ``File`` oleh ``resolveTreeToFile``.
3. Folder ``Documents/PawnMC/workspace`` tidak pernah dibuka sebagai workspace.

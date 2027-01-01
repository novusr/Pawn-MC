filebrowser


Penjelajah file dan folder bawaan PawnMC. Dipakai layar utama untuk memilih file
Pawn dan sebagai opsi browser bawaan saat memilih folder.

Berkas


``FileBrowserDialog.kt``
    Dialog full-screen dengan ``FileBrowserMode.FILE`` (hanya file dengan ekstensi
    yang diminta) dan ``FileBrowserMode.FOLDER``. ``initialDirectory`` membuka
    dialog langsung di folder tertentu. Berisi juga ``FileEntry``,
    ``buildBreadcrumbs``, dan navigasi.

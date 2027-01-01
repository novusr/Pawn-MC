Developer Portal Help Guide


The Developer Portal is the mini terminal inside PawnMC's editor. It runs the
native ``pawncc`` compiler with the flags you type plus a set of built-in helper
commands, without leaving the editing screen.

Opening the portal


**Indonesia**

- Di layar editor, ketuk ikon *Extension* (ikon kuning) di tumpukan tombol
  mengambang.
- Portal terbuka sebagai kartu di tengah kanvas kode.
- Portal langsung mengisi dirinya dengan output ``docs`` sehingga tidak kosong.

**English (US)**

- On the editor screen, tap the yellow *Extension* icon in the floating button
  stack.
- The portal opens as a card in the middle of the code canvas.
- It fills itself with the ``docs`` output right away, so it never shows an empty
  console.



Moving and resizing


**Indonesia**

- Kartu portal bisa digeser dengan menyeret pegangan di atasnya.
- Tombol perluas membuat portal penuh layar; kontrol mengambang lain (toolbar,
  panel workspace, tombol kompilasi) mundur dan kembali saat portal ditutup.
- Tombol tutup (X) menutup portal dan menghapus riwayat console.

**English (US)**

- Drag the top handle to move the portal card anywhere.
- The expand toggle makes the portal full-screen; other floating controls
  (toolbar, workspace panel, compile button) step aside and come back when the
  portal closes.
- The close (X) button dismisses the portal and clears the console history.

Commands


**Indonesia**

- Perintah diketik ke kolom input dan dikirim dengan Enter.
- Perintah yang dikenali:

  - ``help`` - daftar perintah.
  - ``docs`` - dokumentasi lengkap portal.
  - ``pawncc <file> [flag...]`` - kompilasi file Pawn eksplisit; ekstensi
    ``.pwn``, ``.pawn``, ``.p``, atau ``.inc``, harus di dalam workspace. Tanpa
    argumen hanya menampilkan cara pakai.
  - ``switch [3.10.7|3.10.11]`` - memilih versi compiler; tanpa argumen versi
    console berganti.
  - ``clear`` - menghapus riwayat console (ejaan ``celar`` juga diterima).
  - ``ls`` - file dan folder di workspace aktif.
  - ``whoami``, ``time``, ``date``, ``version``, ``deviceinfo``, ``github`` - info
    console, waktu, versi, perangkat, dan tautan repositori.
  - ``which <perintah>`` - lokasi program atau perintah bawaan.
  - ``disnotify`` - mengaktifkan/menonaktifkan toast info tombol; marker
    ``Documents/PawnMC/._DISABLE_BUTTON_INFO`` menyimpan statusnya.
  - ``nostar <enable|disable|status>`` - mengatur marker
    ``Documents/PawnMC/._nostar`` untuk menyembunyikan minigame Star.

**English (US)**

- Commands are typed into the input field at the bottom and sent with Enter.
- Recognised commands:

  - ``help`` - the command list.
  - ``docs`` - the portal's full documentation.
  - ``pawncc <file> [flags]`` - compile an explicit Pawn file; extension
    ``.pwn``, ``.pawn``, ``.p``, or ``.inc``, and it must live inside the workspace. A bare
    ``pawncc`` prints usage only.
  - ``switch [3.10.7|3.10.11]`` - pick the compiler version; with no argument the
    console version flips.
  - ``clear`` - clear the console history (the ``celar`` typo works too).
  - ``ls`` - files and folders of the active workspace.
  - ``whoami``, ``time``, ``date``, ``version``, ``deviceinfo``, ``github`` - console user,
    clock, date, version, device info, and repository link.
  - ``which <command>`` - where a program or built-in command lives.
  - ``disnotify`` - toggle the button-info toast; the
    ``Documents/PawnMC/._DISABLE_BUTTON_INFO`` marker stores the state.
  - ``nostar <enable|disable|status>`` - control the
    ``Documents/PawnMC/._nostar`` marker that hides the Star minigame.

Compiling with pawncc


**Indonesia**

- Contoh:

  ::

    pawncc gamemodes/mode.pwn -d=3
    pawncc 'gamemodes/test mode.pwn' -i=includes -o=mode.amx
    switch 3.10.11

- Hanya flag yang ditulis pada perintah yang diteruskan ke ``pawncc``.
- Flag tersimpan, optimisasi, dan include path dari Settings PawnMC tidak
  ditambahkan otomatis; sertakan sendiri, misalnya ``-i=includes``.
- Nama file dengan spasi dibungkus tanda kutip.
- Output muncul di console lengkap dengan penjelasan ``<<error>>`` /
  ``<<warning>>``, exit code, dan waktu kompilasi.
- ``.amx`` hasil kompilasi ada di sebelah file sumber.
- Tombol unduh di bilah atas console menyimpan log sebagai ``.log``.

**English (US)**

- Examples:

  ::

    pawncc gamemodes/mode.pwn -d=3
    pawncc 'gamemodes/test mode.pwn' -i=includes -o=mode.amx
    switch 3.10.11

- Only the flags written on the command are forwarded to ``pawncc``.
- Stored flags, optimization, and include paths from Settings are not added
  automatically; pass them yourself, for example ``-i=includes``.
- File names with spaces are wrapped in quotes.
- Output streams into the console with the ``<<error>>`` / ``<<warning>>``
  explanations, exit code, and compile time.
- The produced ``.amx`` sits next to the source file.
- The download button in the header saves the log as a ``.log`` file.

Switching compiler versions


**Indonesia**

- ``switch`` tanpa argumen berganti antara 3.10.7 dan 3.10.11 untuk console ini
  saja; pengaturan global di Settings tidak berubah.
- ``switch 3.10.11`` (atau ``switch 3.10.7``) memilih versi secara eksplisit.
- Setelah ``switch``, aplikasi memuat library versi terpilih; bila gagal, pesan restart
  ditampilkan.

**English (US)**

- A bare ``switch`` flips between 3.10.7 and 3.10.11 for this console only; the
  global Settings preference is untouched.
- ``switch 3.10.11`` (or ``switch 3.10.7``) picks a version explicitly.
- After ``switch`` the app loads the selected library version; if that fails, a restart
  message is shown.

Copy, download and the log


**Indonesia**

- Bilah atas portal punya tombol salin dan tombol unduh; keduanya aktif setelah
  ada kompilasi.
- **Salin** menaruh seluruh isi console di clipboard, dipecah menjadi beberapa
  chunk agar log panjang tidak terpotong.
- **Unduh** membuka dialog simpan sistem dan menulis log sebagai ``.log``.

**English (US)**

- The portal header has a copy button and a download button; both enable after
  the first compile.
- **Copy** puts the whole console transcript on the clipboard, chunked so a
  long log is not clipped.
- **Download** opens the system save dialog and writes the log as a ``.log``
  text file.

Limitations


**Indonesia**

- Tidak ada ``cd``, pipe, redirect, ekspansi shell, atau program lain.
- ``ls`` hanya membaca folder workspace, bukan seluruh file system.
- Nama perintah tidak case-sensitive; nama file yang diketik harus persis
  seperti di workspace.

**English (US)**

- There is no ``cd``, pipe, redirect, shell expansion, or arbitrary program.
- ``ls`` reads only the workspace folder, not the whole file system.
- Command names are matched loosely; typed file names must match the workspace
  spelling exactly.

Final notes


**Indonesia**

- Portal untuk kompilasi cepat tanpa meninggalkan editor.
- Untuk konfigurasi penuh (flag tersimpan, include path, mode forced) gunakan
  tombol Compile atau layar utama; riwayat dan diagnosa tetap sama.

**English (US)**

- The portal is for a quick compile without leaving the editor.
- For a fully configured build (stored flags, include paths, forced mode) use
  the Compile button or the main screen; history and diagnostics are shared.

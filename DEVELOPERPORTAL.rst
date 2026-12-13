Developer Portal Help Guide
===========================

This guide introduces the Developer Portal — the mini terminal that lives
inside PawnMC's editor. It runs the native ``pawncc`` compiler with the flags
you type, plus a handful of built-in helper commands, without ever leaving the
editing screen. Follow each section to get familiar with everything the portal
can do.

Panduan Developer Portal
------------------------

Panduan lengkap untuk Developer Portal — terminal mini di dalam editor PawnMC.
Portal menjalankan ``pawncc`` asli dengan flag yang kamu tulis, ditambah
beberapa perintah bawaan, tanpa harus meninggalkan layar penyuntingan. Ikuti
setiap bagian untuk mengenal semuanya.

Opening the portal
------------------

**Indonesia**

Di layar editor, ketuk ikon kotak pintar (ikon *Extension*, warna kuning) di
tumpukan tombol mengambang. Portal terbuka sebagai kartu di tengah kanvas kode,
dan langsung mengisi dirinya dengan dokumentasi ``docs`` sehingga tidak pernah
tampak kosong.

**English (US)**

On the editor screen, tap the puzzle-piece icon (the *Extension* icon, tinted
yellow) in the floating button stack. The portal opens as a card in the middle
of the code canvas, and fills itself with the ``docs`` output right away, so it
never shows an empty console.

Moving and resizing
~~~~~~~~~~~~~~~~~~~

**Indonesia**

* Kartu portal bisa digeser ke mana saja dengan menyeret pegangan di atasnya.
* Ketuk tombol perluas untuk mengubahnya menjadi layar penuh — semua kontrol
  mengambang lain (toolbar, panel workspace, tombol kompilasi) mundur selama
  portal mengisi seluruh kanvas, dan kembali saat portal ditutup atau
  diciutkan.
* Tombol tutup (X) menutup portal; riwayat console hilang saat ditutup.

**English (US)**

* The portal card can be dragged anywhere by its top handle.
* Tap the expand toggle to make it full-screen — every other floating control
  (toolbar, workspace panel, compile button) steps aside while the portal owns
  the canvas, and comes back when the portal is closed or collapsed.
* The close (X) button dismisses the portal; the console history is cleared on
  close.

Commands
--------

**Indonesia**

Setiap perintah diketik ke kolom input di bawah dan dikirim dengan Enter.
Hanya perintah berikut yang dikenali — ini bukan shell Android:

* ``help`` — daftar perintah.
* ``docs`` — dokumentasi lengkap portal.
* ``pawncc <file> [flag...]`` — kompilasi file Pawn yang disebut secara
  eksplisit; harus berekstensi ``.pwn``, ``.pawn``, ``.p``, atau ``.inc`` dan
  berada di dalam workspace. ``pawncc`` tanpa argumen hanya menampilkan cara
  pakai.
* ``switch [3.10.7|3.10.11]`` — memilih versi compiler; tanpa argumen, versi
  console berganti.
* ``clear`` — menghapus riwayat console (ejaan ``celar`` juga diterima).
* ``ls`` — melihat file dan folder di workspace aktif.
* ``whoami``, ``time``, ``date``, ``version``, ``deviceinfo``, ``github`` —
  nama pengguna console, jam, tanggal, versi PawnMC, informasi perangkat, dan
  tautan repositori.
* ``which <perintah>`` — lokasi program atau perintah bawaan.
* ``disnotify`` — mengaktifkan/menonaktifkan dialog informasi tombol; marker
  ``Documents/PawnMC/._DISABLE_BUTTON_INFO`` menyimpan statusnya.

**English (US)**

Every command is typed into the input field at the bottom and sent with Enter.
Only the following are recognised — this is not an Android shell:

* ``help`` — the command list.
* ``docs`` — the portal's full documentation.
* ``pawncc <file> [flags]`` — compile the named Pawn file; it must carry a
  ``.pwn``, ``.pawn``, ``.p`` or ``.inc`` extension and live inside the
  workspace. A bare ``pawncc`` prints usage only.
* ``switch [3.10.7|3.10.11]`` — pick the compiler version; with no argument the
  console version flips.
* ``clear`` — clear the console history (the ``celar`` typo works too).
* ``ls`` — list the files and folders of the active workspace.
* ``whoami``, ``time``, ``date``, ``version``, ``deviceinfo``, ``github`` —
  the console username, the clock, the date, the PawnMC version, device info
  and the repository link.
* ``which <command>`` — where a program or built-in command lives.
* ``disnotify`` — toggle the button-info dialog; the
  ``Documents/PawnMC/._DISABLE_BUTTON_INFO`` marker stores the state.

Compiling with pawncc
---------------------

**Indonesia**

Contoh::

    pawncc gamemodes/mode.pwn -d=3
    pawncc "gamemodes/test mode.pwn" -i=includes -o=mode.amx
    switch 3.10.11

Hanya flag yang ditulis pada perintah yang diteruskan ke pawncc. Konfigurasi
flag, optimisasi, dan include path dari Settings PawnMC **tidak** ditambahkan
secara otomatis — sertakan sendiri opsi yang diperlukan, misalnya
``-i=includes``. Nama file yang mengandung spasi dibungkus tanda kutip.

Output kompilasi muncul langsung di console, lengkap dengan penjelasan
``<<error>>`` / ``<<warning>>`` dari Explainer, jumlah exit code, dan waktu
kompilasi. File ``.amx`` hasil kompilasi berada di sebelah file sumber; tombol
unduh di bilah atas console bisa menyimpan lognya sebagai berkas ``.log`` di
folder pilihanmu.

**English (US)**

Examples::

    pawncc gamemodes/mode.pwn -d=3
    pawncc "gamemodes/test mode.pwn" -i=includes -o=mode.amx
    switch 3.10.11

Only the flags written on the command are forwarded to pawncc. The flag,
optimization and include-path configuration from PawnMC's Settings is **not**
added automatically — pass the options you need yourself, for example
``-i=includes``. File names containing spaces are wrapped in quotes.

The compile output streams straight into the console, complete with the
Explainer's ``<<error>>`` / ``<<warning>>`` annotations, the exit code and the
compile time. The produced ``.amx`` sits next to the source file; the download
button in the portal's header saves the log as a ``.log`` file anywhere you
pick.

Switching compiler versions
---------------------------

**Indonesia**

``switch`` tanpa argumen berganti-ganti antara 3.10.7 dan 3.10.11 untuk
console ini saja — pengaturan global di Settings PawnMC tidak berubah.
``switch 3.10.11`` (atau ``switch 3.10.7``) memilih versinya secara eksplisit.

Jika library compiler versi lain sudah dimuat oleh aplikasi (misalnya karena
kompilasi terakhir memakai versi itu), mulai ulang aplikasi setelah ``switch``
agar pilihan berlaku — pemuatan library sekali per proses.

**English (US)**

A bare ``switch`` flips between 3.10.7 and 3.10.11 for this console only —
the global Settings preference is untouched. ``switch 3.10.11`` (or
``switch 3.10.7``) picks a version explicitly.

If the app already loaded the other version's compiler library (for example
because the last compile used it), restart the app after ``switch`` so the
choice takes effect — the library loads once per process.

Copy, download and the log
--------------------------

**Indonesia**

Bilah atas portal punya tombol salin (ikon C bergaris) dan unduh (panah ke
bawah). Keduanya aktif setelah ada satu kali kompilasi:

* **Salin** menaruh seluruh isi console ke clipboard, dipecah menjadi beberapa
  chunk supaya tidak terpotong OS pada log panjang.
* **Unduh** membuka dialog "Simpan sebagai" sistem dan menulis log sebagai
  berkas ``.log`` teks biasa.

**English (US)**

The portal header carries a copy button (the slashed-C icon) and a download
button (the downward arrow). Both enable after the first compile:

* **Copy** puts the whole console transcript on the clipboard, chunked so a
  long log is not clipped by the OS.
* **Download** opens the system "Save as" dialog and writes the log as a plain
  ``.log`` text file.

Limitations
-----------

**Indonesia**

Tidak ada ``cd``, pipe, redirect, ekspansi shell, atau pemanggilan program
lain: ``ls`` hanya membaca folder workspace, bukan seluruh sistem file.
Perintah tidak case-sensitive untuk nama command-nya, tetapi nama file yang
diketik harus persis seperti nama aslinya di workspace.

**English (US)**

There is no ``cd``, no pipes, no redirects, no shell expansion and no running
of arbitrary programs: ``ls`` reads only the workspace folder, not the whole
file system. Command names are matched loosely, but file names you type must
match the workspace's spelling exactly.

Final notes
-----------

**Indonesia**

Portal dibuat untuk satu hal: kompilasi cepat tanpa meninggalkan editor. Untuk
kompilasi dengan konfigurasi penuh (flag tersimpan, include path, mode forced)
tetap gunakan tombol Compile atau layar utama — keduanya berbagi riwayat dan
diagnostik yang sama dengan portal.

**English (US)**

The portal exists for one thing: a quick compile without leaving the editor.
For a fully configured build (stored flags, include paths, forced mode) use
the Compile button or the main screen — all three share the same history and
the same diagnostics.

Xed Editor Help Guide
=====================

This guide covers the built-in Xed Editor inside PawnMC — its interface, its editing features, and the small conveniences that are easy to miss. Follow each section to get familiar with everything the editor can do.

Panduan Xed Editor
------------------

Panduan lengkap untuk Xed Editor bawaan PawnMC — antarmuka, fitur penyuntingan, dan kemudahan kecil yang mudah terlewat. Ikuti setiap bagian untuk mengenal semuanya.

Antarmuka Utama
---------------

**Indonesia**

Editor terbuka dengan file aktif yang dipilih di layar utama atau dari panel workspace. Di bagian atas terdapat bilah judul dengan nama file dan tombol menu; di bawahnya adalah kanvas kode; di bagian paling bawah ada baris status yang menampilkan posisi kursor (baris-kolom) dan status penyimpanan.

**English (US)**

The editor opens with the active file chosen on the main screen or from the workspace panel. The top bar shows the file name and the menu button; below it is the code canvas; the status bar at the bottom shows the cursor position (line-column) and the save state.

**Tagalog**

Bubuksan ang editor na may aktibong file mula sa main screen o sa workspace panel. Nasa itaas ang file name at menu button; sa ibaba ang code canvas; sa pinakailalim ang status bar na may posisyon ng cursor at save state.

**Español**

El editor abre el archivo activo elegido en la pantalla principal o en el panel de workspace. La barra superior muestra el nombre del archivo y el botón de menú; debajo está el lienzo de código; la barra de estado inferior indica la posición del cursor y el estado de guardado.

**Russkiy**

Redaktor otkryvaetsya s aktivnym faylom, vybrannym na glavnom ekrane ili v paneli workspace. Vverhu — imya fayla i knopka menyu; nizhe — oblast koda; v samom nizu stroka sostoyaniya s pozitsiey kursora i sostoyaniem sohraneniya.

Workspace
---------

**Indonesia**

* Buka folder sebagai workspace lewat menu "Show Workspace Panel".
* Hingga tiga workspace bisa terbuka sekaligus; masing-masing punya pohon file dan tab sendiri.
* Tab yang terbuka dan dokumen aktif diingat antar sesi, sehingga saat aplikasi dibuka lagi semuanya kembali seperti sebelumnya.
* Folder workspace juga disimpan di ``Documents/PawnMC/workspace/workspace.json``, sehingga tetap pulih bahkan setelah aplikasi diinstal ulang.

**English (US)**

* Open a folder as a workspace via the "Show Workspace Panel" menu item.
* Up to three workspaces can be open at once; each keeps its own file tree and tabs.
* Open tabs and the active document are remembered between sessions, so reopening the app restores everything.
* Workspace folders are also stored in ``Documents/PawnMC/workspace/workspace.json``, so they survive even a full reinstall.

**Tagalog**

* Buksan ang folder bilang workspace gamit ang "Show Workspace Panel".
* Hanggang tatlong workspace ang pwedeng buksan nang sabay; may sariling file tree at tabs ang bawat isa.
* Naalala ang mga tab at aktibong dokumento sa pagitan ng mga session.
* Nakaimbak din ang folders sa ``Documents/PawnMC/workspace/workspace.json`` para bumalik kahit mag-reinstall.

**Español**

* Abre una carpeta como workspace desde "Show Workspace Panel".
* Se pueden abrir hasta tres workspaces a la vez; cada uno tiene su propio árbol de archivos y pestañas.
* Las pestañas abiertas y el documento activo se recuerdan entre sesiones.
* Las carpetas también se guardan en ``Documents/PawnMC/workspace/workspace.json``, así sobreviven a una reinstalación.

**Russkiy**

* Otkroyte papku kak workspace cherez punkt "Show Workspace Panel".
* Odnovremenno mozhet byt otkryto do tryoh workspace; u kazhdogo svoyo derevo faylov i vkladki.
* Otkrytye vkladki i aktivnyy dokument sohranyayutsya mezhdu zapuskami.
* Papki takzhe hranyatsya v ``Documents/PawnMC/workspace/workspace.json`` i vosstanavlivayutsya dazhe posle pereustanovki.

Fitur yang Jarang Diketahui
---------------------------

**Indonesia**

* **Lompat ke Baris / Kolom**: menu "Jump to Line..." menerima nomor baris dan, lewat "Tampilkan Kolom", nomor kolom. Nomor berbasis satu (baris 1 adalah baris pertama).
* **Tutup Otomatis Kurung**: opsi "Enable/Disable auto-close brackets" tepat di bawah "Jump to Line...". Saat *mati* (bawaan), mengetik ``(``, ``{``, ``[`` tidak pernah menyisipkan penutupnya, jadi ``()`` atau ``{}`` cepat tidak pernah berlipat. Saat *nyala*, pasangan disisipkan otomatis dan mengetik penutup tepat setelahnya melewati penutup yang sudah ada alih-alih menambah yang baru.
* **Lompat ke Kurung Berpasangan**: menu "Jump to Matching Bracket" melompat ke pasangan ``()``/``{}``/``[]`` dari posisi kursor.
* **Quick Keys**: bilah simbol cepat di bawah kanvas untuk karakter yang jarang ada di keyboard ponsel (``;``, ``(``, ``"``, dan lain-lain); bisa disembunyikan lewat menu.
* **Nomor Baris + Kolom**: gutter menampilkan ``baris-kolom`` dengan label yang mengikuti kursor.
* **Pencarian & Ganti seluruh workspace**: dari panel workspace, pencarian dan replace berjalan di semua file dalam folder yang terbuka.
* **Hash Generator**: menu "Hash Generator" menghitung hash (SHA-256 dan lainnya) untuk teks yang ditulis atau file yang dipilih.
* **Developer Portal**: terminal mini (perintah ``help``, ``docs``, ``pawncc``, ``switch``, ``ls``, ``time``, ``deviceinfo``) untuk kompilasi cepat tanpa meninggalkan editor.
* **Tombol Mengambang**: gunakan opsi "Sembunyikan tombol mengambang" di menu untuk menyembunyikan seluruh kontrol mengambang agar kanvas kode bersih; pilih "Tampilkan tombol mengambang" untuk mengembalikan portal, workspace, toolbar, dan tombol kompilasi.
* **Word Wrap / Read-Only / Line Numbers**: ketiganya bisa di-toggle dari menu dan hanya berlaku untuk sesi ini.
* **Ikon Menu Oranye**: setiap ikon di menu opsi editor (Select All, Jump to Line, Word Wrap, dan lain-lain) kini memakai satu warna oranye (``#FF8A00``) yang sama, tidak lagi hitam/putih yang mengikuti tema, jadi tiap baris menu punya aksen tetap.

**English (US)**

* **Jump to Line / Column**: the "Jump to Line..." menu item accepts a line number and, via "Show Column", a column number. Numbers are one-based (line 1 is the first line).
* **Auto-close Brackets**: the "Enable/Disable auto-close brackets" option right below "Jump to Line...". When *off* (the default), typing ``(``, ``{``, ``[`` never inserts its closer, so a fast ``()`` or ``{}`` never doubles. When *on*, the pair is inserted automatically and typing the closer right after it steps over the existing one instead of adding another.
* **Jump to Matching Bracket**: "Jump to Matching Bracket" jumps to the matching ``()``/``{}``/``[]`` from the cursor.
* **Quick Keys**: the quick symbol bar under the canvas for characters the phone keyboard hides (``;``, ``(``, ``"``, and so on); hide it from the menu.
* **Line + Column Numbers**: the gutter shows ``line-column`` with a label that follows the cursor.
* **Workspace-wide Search & Replace**: from the workspace panel, search and replace run over every file in the open folder.
* **Hash Generator**: the "Hash Generator" menu computes hashes (SHA-256 and friends) for typed text or a picked file.
* **Developer Portal**: a mini terminal (``help``, ``docs``, ``pawncc``, ``switch``, ``ls``, ``time``, ``deviceinfo``) for quick compiles without leaving the editor.
* **Floating Buttons**: choose "Hide floating buttons" in the overflow menu for a clear code canvas, then "Show floating buttons" to restore the portal, workspace, toolbar, and compile controls. This toggle lasts for the editor session.
* **Orange Menu Icons**: every icon in the editor options menu (Select All, Jump to Line, Word Wrap, and so on) now shares one orange tint (``#FF8A00``) instead of the theme's black/white, so each row keeps a constant accent.
* **Word Wrap / Read-Only / Line Numbers**: all three toggle from the menu and only last for the session.

**Tagalog**

* **Jump to Line / Column**: tinatanggap ng "Jump to Line..." ang line number at, sa "Show Column", ang column number.
* **Auto-close Brackets**: ang "Enable/Disable auto-close brackets" option pagkatapos ng "Jump to Line...". Kapag *off* (default), walang auto-insert na closing bracket; kapag *on*, awtomatikong mailalagay ang pair.
* **Quick Keys**: mabilisang simbol bar para sa mga karakter na madalang sa phone keyboard.
* **Search & Replace**: tumatakbo sa lahat ng file ng bukas na folder.
* **Hash Generator**: kalkulado ng hash para sa teksto o file.
* **Developer Portal**: maliit na terminal para sa mabilisang compile.

**Español**

* **Ir a línea / columna**: "Jump to Line..." acepta número de línea y, con "Show Column", número de columna (base 1).
* **Cierre automático de llaves**: la opción "Enable/Disable auto-close brackets" justo debajo de "Jump to Line...". Desactivada (por defecto) nunca inserta el cierre; activada, inserta el par y escribir el cierre salta sobre el existente.
* **Quick Keys**: barra de símbolos rápidos bajo el lienzo.
* **Búsqueda y reemplazo**: sobre todos los archivos de la carpeta abierta.
* **Hash Generator**: calcula hashes de texto o archivo.
* **Developer Portal**: terminal mínimo para compilar rápido.

**Russkiy**

* **Perehod k stroke / kolonke**: "Jump to Line..." prinimaet nomer stroki i, cherez "Show Column", nomer kolonki (numeratsiya s 1).
* **Avtozakrytie skobok**: optsiya "Enable/Disable auto-close brackets" srazu pod "Jump to Line...". Vyklyuchena (po umolchaniyu) — zakryvayuschaya skobka nikogda ne vstavlyaetsya sama; vklyuchena — para vstavlyaetsya, a vvod zakryvayuschey pereskakivaet cherez uzhe stoyaschuyu.
* **Quick Keys**: panel bystryh simvolov pod oblastyu koda.
* **Poisk i zamena**: po vsem faylam otkrytoy papki.
* **Hash Generator**: vychislyaet hesh teksta ili fayla.
* **Developer Portal**: mini-terminal dlya bystroy kompilyatsii.

Menyimpan dan Kompilasi
-----------------------

**Indonesia**

"Save" menulis file aktif; "Save All" menulis setiap file yang berubah di semua workspace yang terbuka. Menekan kompilasi dari editor menyimpan semuanya terlebih dahulu — kompilasi dibatalkan bila ada file yang gagal disimpan. File sementara ``normal.pwn`` tidak bisa disimpan: gunakan "Save As" untuk membuat file Pawn asli.

**English (US)**

"Save" writes the active file; "Save All" writes every changed file across all open workspaces. Compiling from the editor saves everything first — the compile is cancelled when any file fails to save. The temporary ``normal.pwn`` cannot be saved: use "Save As" to create a real Pawn file. The starter templates ``normal.pwn``, ``error.pwn`` and ``warning.pwn`` open automatically as workspace tabs, so the compile-error and compile-warning demos sit one tab away.

**Tagalog**

Ang "Save" ay nagsusulat sa aktibong file; ang "Save All" sa lahat ng nabago. Bago mag-compile, lahat ay sina-save muna — kanselado ang compile kapag may file na hindi na-save. Hindi ma-save ang temporaryong ``normal.pwn``: gumamit ng "Save As".

**Español**

"Save" escribe el archivo activo; "Save All" escribe todos los modificados. Antes de compilar se guarda todo — la compilación se cancela si algún archivo no se guarda. El temporal ``normal.pwn`` no se puede guardar: usa "Save As".

**Russkiy**

"Save" zapisyvaet aktivnyy fayl; "Save All" — vse izmenyonnye vo vseh otkrytyh workspace. Pered kompilyatsiey vsyo sohranyaetsya — pri oshibke sohraneniya kompilyatsiya otmenyaetsya. Vremennyy ``normal.pwn`` sohranit nelzya: ispolzuyte "Save As".

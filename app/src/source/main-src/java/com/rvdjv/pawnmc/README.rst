com.rvdjv.pawnmc


Akar kode Kotlin PawnMC dengan dua lapisan: ``apps_data`` tidak tahu soal UI,
``user_interface`` tidak menyentuh disk tanpa perantara.

Peta folder


``apps_data/README.rst``
    Konfigurasi, penyimpanan, kompiler native, library, log, runtime PocketSAMP,
    data sintaks, dan pembaruan. Tanpa Compose.

``user_interface/README.rst``
    Layar utama, pengaturan, penjelajah file, Xed Editor, minigame, tema, dan
    komponen bersama.

Alur besar aplikasi


1. ``MainActivity`` memilih antara ``MainScreen`` (pilih dan kompilasi) dan
   ``EditorScreen`` (Xed Editor).
2. ``MainViewModel`` memanggil ``Compiler`` -> ``Runner`` -> ``NativeBridge``, lalu
   ``Explainer.explainCompilerOutput``. Tidak ada langkah Filesystem sebelum compile.
3. ``Explainer`` menulis ``compiler/injector_data.json`` lewat
   ``DiagnosticsStore``; Xed membacanya di ``ExplainInjector`` dan menempelkan
   komentar ``//// Oops! <<error>> ...`` pada baris yang dilaporkan.
4. Komentar hilang lewat *Discard* (menghapus seluruh record file itu di JSON) atau
   saat pengguna menyunting baris tersebut sendiri.

Berkas penunjuk


* ``TEXTEDITOR.rst`` - panduan pengguna Xed Editor.
* ``DEVELOPERPORTAL.rst`` - panduan Developer Portal.
* ``README.rst`` di akar repositori - pengantar proyek dan catatan rilis.

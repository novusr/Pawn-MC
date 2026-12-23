minigame
========

Minigame Star untuk PawnMC: panel bintang yang muncul saat kompilasi dimulai, total
klik yang disimpan di berkas, dan suara ketukan acak.

English
-------

The Star minigame for PawnMC: a star panel shown when a compile starts, a click
total persisted to a file, and random tap sounds.

Alur
----

1. Saat kompilasi dimulai, ``StarHostViewModel.onCompileRequested`` memeriksa marker
   ``Documents/PawnMC/._nostar``. Bila marker ada, panel tidak muncul.
2. Total bintang dibaca dari ``Documents/PawnMC/compiler/totalstar/`` (lihat bagian
   *Penyimpanan total* di bawah).
3. Setiap ketukan bintang menambah ``sessionTotal`` dan memutar suara acak.
4. Saat panel ditutup, total sesi ditulis ke ``totalstar/`` sekali saja.

``StarGame.kt``
    ``StarHostViewModel`` (state sesi: total terbaca, total sesi, commit saat tutup,
    sembunyikan untuk sesi) dan panel Compose ``StarGamePanel`` / ``StarGameHost``.
    Panel memiliki tombol info, sembunyikan-sesi, perbesar, dan tutup.

``StarTapSound.kt``
    Suara ketukan bintang. Setiap ketukan memutar motif dua nada yang dipilih acak
    dari paling sedikit delapan kombinasi, memakai ``ToneGenerator`` sehingga tidak
    membutuhkan aset audio. Aman bila perangkat gagal membuat generator suara.

Penyimpanan total
-----------------

Lokasi: ``Documents/PawnMC/compiler/totalstar/``

* Total adalah **nama file** tunggal berupa angka; isi file adalah ``_``.
* Sistem menambah **dua** untuk setiap satu bintang. Jadi total 241 bintang disimpan
  sebagai file bernama ``482``, bukan ``241``.
* Nama file yang bukan kelipatan dua (misalnya ``241`` atau ``999``) tidak dianggap
  valid; keseluruhan total dianggap rusak dan kembali ke ``0``. Ini mencegah
  penyalahgunaan dengan mengganti nama file.
* Bila ada beberapa file angka di folder, dipilih yang nilai validnya paling besar;
  bila ada dua file dengan nilai valid sama, salah satunya dipakai.
* File penjaga kosong ``_DO_NOT_EDIT_`` berada di folder tersebut sebagai peringatan
  agar nama file tidak diubah.

Marker NoStar
-------------

``Documents/PawnMC/._nostar`` (dibuat oleh perintah Developer Portal
``nostar enable``) menyembunyikan panel Star pada kompilasi berikutnya.

Banter kompilasi
----------------

Saat kompilasi berjalan lama, ``CompileBanter`` menampilkan banter (umpatan) di
console. Kemunculannya dikurangi berdasarkan total bintang:

* di bawah 100 bintang: banter selalu muncul;
* 100 bintang atau lebih: 80% tidak muncul;
* 500 bintang atau lebih: 50% tidak muncul;
* 900 bintang atau lebih: 100% tidak muncul (dimatikan oleh toggle
  ``CompileBanter.HARD_DISABLE_TOP_TIER``).

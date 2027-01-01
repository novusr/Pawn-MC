minigame


Minigame Star untuk PawnMC: panel bintang saat kompilasi dimulai, total klik yang
disimpan, suara ketukan acak, dan banter kompilasi.

Alur


1. Saat kompilasi dimulai, ``StarHostViewModel.onCompileRequested`` memeriksa
   marker ``Documents/PawnMC/._nostar``. Bila marker ada, panel tidak muncul.
2. Total dibaca dari ``Documents/PawnMC/compiler/totalstar/`` (lihat bagian
   Penyimpanan total).
3. Setiap ketukan bintang menambah ``sessionTotal`` dan memutar suara acak.
4. Saat panel ditutup, total sesi ditulis ke ``totalstar/`` sekali saja.

Berkas


``StarGame.kt``
    ``StarHostViewModel`` (state sesi, commit saat tutup, sembunyikan untuk sesi)
    dan panel Compose ``StarGamePanel`` / ``StarGameHost``. Panel punya tombol info,
    sembunyikan-sesi, perbesar, dan tutup.

``StarTapSound.kt``
    Suara ketukan: motif dua nada dipilih acak dari minimal delapan kombinasi
    memakai ``ToneGenerator``, tanpa aset audio. Aman bila generator gagal dibuat.

Penyimpanan total


Lokasi: ``Documents/PawnMC/compiler/totalstar/``

* Total adalah **nama file** berupa angka; isi file adalah ``_``.
* Sistem menambah **dua** untuk setiap satu bintang: 241 bintang disimpan sebagai
  file ``482``.
* Nama file yang bukan kelipatan dua dianggap rusak dan total kembali ke ``0``.
* Bila ada beberapa file angka, dipilih nilai valid terbesar.
* File penjaga ``_DO_NOT_EDIT_`` ada di folder itu sebagai peringatan.

Marker NoStar


``Documents/PawnMC/._nostar`` (dibuat/dihapus lewat perintah Developer Portal
``nostar enable|disable|status``) menyembunyikan panel Star.

Banter kompilasi


``CompileBanter`` menampilkan banter di console saat kompilasi berjalan lama;
kemunculannya berkurang berdasarkan total bintang:

* di bawah 100 bintang: banter selalu muncul;
* 100 bintang ke atas: 20% muncul;
* 500 bintang ke atas: 50% muncul;
* 900 bintang ke atas: tidak pernah muncul (``HARD_DISABLE_TOP_TIER``).

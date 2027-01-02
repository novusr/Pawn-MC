PawnMC


**New Updates** (Commit: `f3ad2e6f24333b894.. <https://github.com/novusr/Pawn-MC/commit/f3ad2e6f24333b894de473230a95c2937b0827e0>`_)
Unduhan release/link di bawah memerlukan login GitHub terlebih dahulu sebelum berkas bisa diunduh.
Downloads of the release/link below require a GitHub login first before the file can be downloaded.
link: `Android 7/8 <https://github.com/novusr/Pawn-MC/actions/runs/53263366791/artifacts/18451198834>`_

**New Updates** (Commit: `f3ad2e6f24333b894.. <https://github.com/novusr/Pawn-MC/commit/f3ad2e6f24333b894de473230a95c2937b0827e0>`_)
Unduhan release/link di bawah memerlukan login GitHub terlebih dahulu sebelum berkas bisa diunduh.
Downloads of the release/link below require a GitHub login first before the file can be downloaded.
link: `Android 8-15 <https://github.com/novusr/Pawn-MC/actions/runs/53263366791/artifacts/18452286899>`_

*PawnMC* brings easier access to Pawn development tools and features that were previously difficult to access on mobile devices.

*PawnMC* supports compiling Pawn scripts in `.pawn`, `.pwn`, and `.p` formats.

In addition to compilation, *PawnMC* also provides a built-in editor for opening and editing code in these formats directly.

*PawnMC* is designed to make various other development tools and features more accessible, allowing users to manage and develop their Pawn projects directly on Android devices.

Indonesia | Tutorial


`YouTube #1 <https://www.youtube.com/watch?v=ym9E1QH1ABU>`_  `YouTube #2 <https://www.youtube.com/watch?v=sgG58JTytI4>`_  `YouTube #3 <https://www.youtube.com/watch?v=xSit9n80DoM>`_  `YouTube #4 <https://www.youtube.com/watch?v=B_TWmCZ8cvE>`_

Indonesia | Subtitles (EN) | Tutorial


`YouTube #1 <https://www.youtube.com/watch?v=ym9E1QH1ABU&hl=en&cc_lang_pref=en&cc_load_policy=1>`_  `YouTube #2 <https://www.youtube.com/watch?v=sgG58JTytI4&hl=en&cc_lang_pref=en&cc_load_policy=1>`_  `YouTube #3 <https://www.youtube.com/watch?v=xSit9n80DoM&hl=en&cc_lang_pref=en&cc_load_policy=1>`_  `YouTube #4 <https://www.youtube.com/watch?v=B_TWmCZ8cvE&hl=en&cc_lang_pref=en&cc_load_policy=1>`_

Notes


Indonesian | Notes


Selamat datang di repositori resmi PawnMC.

Di sini adalah tempat di mana PawnMC beroperasi, dan kami sangat menyambut kedatangan Anda
dengan penuh rasa syukur.

PawnMC adalah aplikasi Android yang secara khusus dibuat untuk mempermudah dan mempercepat
proses pengembangan Anda sebagai developer.

Kami juga ingin mengucapkan terima kasih yang sebesar-besarnya kepada para tester yang
telah meluangkan waktu, tenaga, dan masukan berharga untuk membantu meningkatkan kualitas
aplikasi ini.

Apresiasi kami juga ditujukan kepada seluruh pengguna PawnMC yang telah mempercayai,
menggunakan, dan mendukung perkembangan aplikasi ini dari waktu ke waktu.

Semoga PawnMC terus bermanfaat, berkembang, dan menjadi tools yang membantu Anda dalam
membuat proyek Pawn dengan lebih efisien.

Discord Kami: https://discord.gg/2YqkmDvTch

English | Notes


Welcome to the official PawnMC repository.

This is the place where PawnMC operates, and we warmly welcome you with great appreciation.

PawnMC is an Android application specifically designed to make your work easier, faster,
and more efficient.

We would also like to express our sincere gratitude to all testers who have given their
time, feedback, and support to help improve the quality of this app.

Our appreciation also goes to all PawnMC users who have trusted, used, and supported this
application throughout its development.

We hope PawnMC will continue to be useful, grow further, and become a valuable tool for
your Pawn development workflow.

Official Community: https://discord.gg/2YqkmDvTch

Need help?


If you need help, `create an Issue <https://github.com/novusr/Pawn-MC/issues/new/choose>`_
in the PawnMC repository and fill in the available form so we can understand and address
your request.

Butuh bantuan?


Jika membutuhkan bantuan, `buat Issue <https://github.com/novusr/Pawn-MC/issues/new/choose>`_
di repositori PawnMC dan isi formulir yang tersedia agar kami dapat memahami serta
menindaklanjuti kebutuhan Anda.

Installation


Download the latest `release <//github.com/novusr/Pawn-MC/releases/latest>`_ for your
Android device and install the provided APK.

Configuration


Settings covers these options; everything can be changed inside the app:

* **Compiler version** - Pawn 3.10.7 or 3.10.11, in Forced or Auto mode.
* **Compiler options** - debug level, optimization, mandatory semicolons and
  parentheses, and custom flags.
* **Include paths** - workspace include folders, with automatic detection of
  ``pawno/include`` and ``gamemodes``.
* **Explain output** - plain-language explanations for warnings and errors.
* **Editor** - canvas colour and auto-close brackets.
* **Theme and language** - light/dark theme, and five interface languages.
* **No Filesystem step** - compilation does not rename files or rewrite includes;
  ``CaseConversion.findFileIgnoreCase`` is only a read-only lookup.

See ``HELPFUL.rst`` for the pawncc flag reference.

Guides


* ``TEXTEDITOR.rst`` - the Xed Editor user guide.
* ``DEVELOPERPORTAL.rst`` - the Developer Portal guide.
* ``POCKETSAMP.rst`` - the PocketSAMP server guide.
* ``HELPFUL.rst`` - the pawncc flag reference.
* ``ROADMAP.rst`` - what works today and what comes next.
* ``WHATSNEW.rst`` - what changed in recent updates.

Testing


Test sources live outside the Android modules under ``native/test/``:

* ``native/test/app/unit`` - host app unit tests
* ``native/test/app/instrumented`` - host app instrumented tests

See ``.github/READFIRST.rst`` for CI and the test layout.

Repository layout


* ``app/src/source/main-src`` - shared app code (Kotlin, resources, manifest)
* ``app/src/source/nougat-src`` and ``app/src/source/newer-src`` - per-flavor trees
* ``native/cpp`` - the JNI compiler bridge (C++) and its ``CMakeLists.txt``
* ``native/data`` - localization and knowledge-base data (``.toml``) shipped as assets
* ``native/test`` - unit and instrumented test sources
* ``assets`` - source SVG icons, including ``icons/pawnmc-launcher.svg``
* ``compilers`` - upstream Pawn compiler git submodules

Building


Requires Git for cloning submodules and JDK 17 for Gradle.

.. code-block:: bash

   git clone --recursive https://github.com/novusr/Pawn-MC.git
   cd Pawn-MC
   ./gradlew assembleNougatRelease
   ./gradlew assembleNewerRelease

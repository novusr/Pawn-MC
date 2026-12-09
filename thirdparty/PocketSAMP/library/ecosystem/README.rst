Ecosystem Binaries
==================

Host-side runtime binaries (QEMU user-mode translator, MariaDB support shared
objects) that cannot be built on the device. Unpacked into the app's private
``filesDir/`` so ``ThirdLauncher.findQemu`` can locate the translator when the
APK's bundled ``jniLibs`` copy is missing.
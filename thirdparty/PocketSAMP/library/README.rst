PocketSAMP Runtime Archives
===========================

This directory holds the prebuilt runtime archives downloaded from GitHub and
extracted by PocketSAMP at first launch.

Layout
------

ecosystem/
    Host-side binaries (QEMU translator, MariaDB support .so) unpacked into
    the app's private filesDir.

mariadb/
    MariaDB server archive, unpacked into filesDir/mariadb/.

rootfs/
    i386 Linux sysroot archive, unpacked into filesDir/rootfs_i386/.

template/
    SA-MP template archive (r_template.tar.gz), unpacked into
    Download/.Pawn-MC/template/ on shared storage. This is the base gamemode
    project folder used by the File Manager when no custom server directory is
    set.
PocketSAMP Help Guide
=====================

This guide introduces the main PocketSAMP interface and explains how to set up and manage a server. Each section covers one part of the application, so first-time users can become familiar with the available features step by step.

Panduan PocketSAMP
-----------------

Panduan singkat untuk menyiapkan dan menggunakan PocketSAMP. Ikuti setiap bagian untuk mengenal fungsi utama aplikasi dan memahami cara mengelola server.

.. contents:: Daftar Isi
   :local:
   :depth: 2

Antarmuka Utama
---------------

**Indonesia**

Di halaman utama, Anda dapat memulai atau menghentikan server. Tersedia dua alamat yang bisa digunakan untuk terhubung ke server:

* **Local:** Gunakan alamat ini untuk bermain melalui perangkat yang sama.
* **LAN:** Gunakan alamat ini agar pemain lain di jaringan Wi-Fi atau hotspot yang sama dapat terhubung.

Ketuk salah satu alamat untuk menyalinnya.

Tombol **Start/Stop** berada di bagian bawah dan digunakan untuk menjalankan atau menghentikan server. Jika server berakhir dengan SIGKILL (137) atau segmentation fault (139), PocketSAMP hanya mencoba pemulihan otomatis satu kali; crash berulang perlu dijalankan kembali secara manual. Untuk exit 139, Console juga mencatat informasi diagnostik binary, plugin, dan akhir ``server_log.txt``.

Jika ``server.cfg`` belum tersedia, PocketSAMP akan membuatnya menggunakan pengaturan awal ketika server pertama kali dijalankan. Pengaturan bawaan runner meliputi:

* Hostname: ``PocketSAMP/PawnMC Runner``
* Port: ``7777``
* Max Players: ``20``
* RCON Password: ``rcon234``

**English (US)**

The main interface is where you start or stop the server. It provides two addresses for connecting to your server:

* **Local:** Use this address to play on the same device.
* **LAN:** Use this address to let other players on the same Wi-Fi or hotspot network connect.

Tap either address to copy it.

The **Start/Stop** button is located at the bottom of the screen and controls the server. After SIGKILL (137) or a segmentation fault (139), PocketSAMP makes only one automatic recovery attempt; repeated crashes must be started manually. For exit 139, the Console also records diagnostic details for the binary, plugins, and the tail of ``server_log.txt``.

If ``server.cfg`` does not exist, PocketSAMP creates it with the default runner settings when the server starts for the first time:

* Hostname: ``PocketSAMP/PawnMC Runner``
* Port: ``7777``
* Max Players: ``20``
* RCON Password: ``rcon234``

**Tagalog**

Dito mo sisimulan o ihihinto ang server. May dalawang address na puwede mong gamitin:

* **Local:** Para maglaro gamit ang mismong device na ito.
* **LAN:** Para makakonekta ang ibang players na nasa parehong Wi-Fi o hotspot network.

I-tap ang alinman sa mga address para makopya ito.

Nasa ibabang bahagi ng screen ang **Start/Stop** button. Gamitin ito para simulan o ihinto ang server. Kapag nagtapos ang server dahil sa system kill (137) o segmentation fault (139), isang beses lang susubukan ng PocketSAMP ang automatic recovery; mano-manong simulan ulit kung umulit ang crash. Para sa exit 139, nagtatala rin ang Console ng detalye ng binary, plugins, at huling bahagi ng ``server_log.txt``.

Kung wala pang ``server.cfg``, awtomatikong gagawa ang PocketSAMP ng file gamit ang default runner settings sa unang pagsisimula:

* Hostname: ``PocketSAMP/PawnMC Runner``
* Port: ``7777``
* Max Players: ``20``
* RCON Password: ``rcon234``

**Español**

Aquí puedes iniciar o detener el servidor. La pantalla muestra dos direcciones para conectarte:

* **Local:** Utiliza esta dirección para jugar desde el mismo dispositivo.
* **LAN:** Utiliza esta dirección para permitir que otros jugadores de la misma red Wi-Fi o hotspot se conecten.

Toca cualquiera de las direcciones para copiarla.

El botón **Start/Stop** está en la parte inferior de la pantalla y permite iniciar o detener el servidor. Tras un cierre por SIGKILL (137) o un fallo de segmentación (139), PocketSAMP solo intenta recuperarlo automáticamente una vez; si vuelve a fallar, debes iniciarlo manualmente. Para el exit 139, Console también registra datos del binario, los plugins y el final de ``server_log.txt``.

Si todavía no existe ``server.cfg``, PocketSAMP lo creará con los valores predeterminados del runner durante el primer inicio:

* Hostname: ``PocketSAMP/PawnMC Runner``
* Port: ``7777``
* Max Players: ``20``
* RCON Password: ``rcon234``

**Russkiy**

Zdes mozhno zapustit ili ostanovit server. Na glavnom ekrane dostupny dva adresa dlya podklyucheniya:

* **Local:** Ispolzuyte etot adres dlya igry na tom zhe ustroystve.
* **LAN:** Ispolzuyte etot adres, chtoby drugie igroki iz toy zhe seti Wi-Fi ili hotspot mogli podklyuchitsya k serveru.

Nazhmite na lyuboy adres, chtoby skopirovat ego.

Knopka **Start/Stop** nahoditsya v nizhney chasti ekrana i otvechaet za zapusk i ostanovku servera. Posle SIGKILL (137) ili segmentation fault (139) PocketSAMP vypolnyaet tolko odnu popytku avtomaticheskogo vosstanovleniya; pri povtornom sboye zapustite server vruchnuyu. Dlya exit 139 Console takzhe zapisyvaet svedeniya o binarnom fayle, plaginah i poslednih strokah ``server_log.txt``.

Esli fayl ``server.cfg`` otsutstvuet, PocketSAMP sozdast ego s nastroykami runner po umolchaniyu pri pervom zapuske:

* Hostname: ``PocketSAMP/PawnMC Runner``
* Port: ``7777``
* Max Players: ``20``
* RCON Password: ``rcon234``

Console
-------

**Indonesia**

Halaman Console menampilkan pesan yang dihasilkan server selama proses berjalan, termasuk:

* Pesan startup ketika server dimulai.
* Informasi plugin yang berhasil dimuat.
* Pesan error ketika plugin atau gamemode gagal dimuat.

Jika server mengalami masalah, periksa bagian ini terlebih dahulu. Pesan berwarna merah biasanya menunjukkan bagian yang perlu diperhatikan.

Anda dapat membersihkan tampilan Console tanpa menghapus log yang sudah tersimpan di perangkat.

**English (US)**

The Console displays messages generated by the server while it is running, including:

* Startup messages when the server launches.
* Information about successfully loaded plugins.
* Errors when a plugin or gamemode fails to load.

If something goes wrong, check the Console first. Red messages usually indicate an issue that needs attention.

You can clear the Console view without deleting logs saved on your device.

**Tagalog**

Dito makikita ang mga mensaheng inilalabas ng server habang tumatakbo ito, kabilang ang:

* Mga startup message kapag nagsisimula ang server.
* Impormasyon tungkol sa mga plugin na na-load.
* Mga error kapag hindi na-load ang plugin o gamemode.

Kapag may problema, dito ka muna tumingin. Karaniwang ipinapakita ng mga pulang mensahe kung saan nanggagaling ang error.

Puwede mong i-clear ang Console view nang hindi binubura ang mga log na naka-save sa device.

**Español**

La sección Console muestra los mensajes generados por el servidor mientras está en ejecución, incluidos:

* Los mensajes de inicio del servidor.
* La información de los plugins cargados correctamente.
* Los errores cuando un plugin o gamemode no consigue cargarse.

Si ocurre algún problema, revisa primero esta sección. Los mensajes en rojo suelen señalar el origen del problema.

Puedes limpiar la vista de Console sin eliminar los registros guardados en el dispositivo.

**Russkiy**

V razdele Console otobrazhayutsya soobscheniya servera vo vremya raboty, vklyuchaya:

* Soobscheniya pri zapuske servera.
* Informatsiyu ob uspeshno zagruzhennyh plaginah.
* Oshibki, voznikayuschie pri zagruzke plaginov ili gamemode.

Esli voznikla problema, snachala proverte Console. Krasnye soobscheniya obychno ukazyvayut na prichinu oshibki.

Ochistka otobrazheniya Console ne udalyaet zhurnaly, sohranyonnye na ustroystve.

File Manager
------------

**Indonesia**

File Manager digunakan untuk mengelola file dan folder server.

Folder dapat dibuka dan ditutup langsung dari daftar, sehingga Anda bisa melihat isi subfolder tanpa harus berpindah ke halaman lain.

Untuk membuat file atau folder baru:

1. Pilih folder tujuan terlebih dahulu.
2. Buat file atau folder baru di dalam folder tersebut.
3. Jika tidak ada folder yang dipilih, item baru akan dibuat di folder yang sedang terbuka.

Tersedia dua cara untuk membuka file atau folder melalui editor:

* **Edit:** Membuka file secara langsung di Xed Editor.
* **Open workspace:** Membuka folder sebagai workspace di Xed Editor.

**English (US)**

File Manager lets you manage server files and folders.

Folders can be expanded and collapsed directly in the file list, allowing you to browse nested contents without navigating to another screen.

To create a new file or folder:

1. Select the destination folder first.
2. Create the new file or folder inside it.
3. If no folder is selected, the new item is created in the currently open folder.

You can open files and folders in the editor in two ways:

* **Edit:** Opens the selected file directly in Xed Editor.
* **Open workspace:** Opens the selected folder as a workspace in Xed Editor.

**Tagalog**

Ginagamit ang File Manager para ayusin ang mga file at folder ng server.

Puwedeng buksan at isara ang mga folder direkta sa listahan. Makikita mo agad ang laman ng mga subfolder nang hindi na kailangang lumipat sa ibang screen.

Para gumawa ng bagong file o folder:

1. Piliin muna ang folder na paglalagyan nito.
2. Gumawa ng bagong file o folder sa loob nito.
3. Kung walang napiling folder, sa kasalukuyang bukas na folder ito gagawin.

May dalawang paraan para buksan ang mga file at folder sa editor:

* **Edit:** Direktang binubuksan ang napiling file sa Xed Editor.
* **Open workspace:** Binubuksan ang napiling folder bilang workspace sa Xed Editor.

**Español**

File Manager permite administrar los archivos y carpetas del servidor.

Puedes expandir y contraer las carpetas directamente desde la lista para consultar su contenido sin tener que cambiar de pantalla.

Para crear un archivo o una carpeta:

1. Selecciona primero la carpeta de destino.
2. Crea el nuevo archivo o carpeta dentro de ella.
3. Si no seleccionas ninguna carpeta, el nuevo elemento se creará en la carpeta que esté abierta actualmente.

Hay dos formas de abrir archivos y carpetas en el editor:

* **Edit:** Abre directamente el archivo seleccionado en Xed Editor.
* **Open workspace:** Abre la carpeta seleccionada como un workspace en Xed Editor.

**Russkiy**

File Manager prednaznachen dlya upravleniya faylami i papkami servera.

Papki mozhno raskryvat i svorachivat pryamo v spiske, prosmatrivaya vlozhennoe soderzhimoe bez perehoda na drugoy ekran.

Chtoby sozdat fayl ili papku:

1. Snachala vyberite papku naznacheniya.
2. Sozdayte novyy fayl ili papku vnutri neyo.
3. Esli papka ne vybrana, novyy element budet sozdan v tekuschey otkrytoy papke.

Otkryt fayly i papki v redaktore mozhno dvumya sposobami:

* **Edit:** Otkryvaet vybrannyy fayl neposredstvenno v Xed Editor.
* **Open workspace:** Otkryvaet vybrannuyu papku kak workspace v Xed Editor.

Database
--------

**Indonesia**

PocketSAMP menjalankan MariaDB bersama server. Melalui halaman Database, Anda dapat:

* Membuat database baru.
* Melihat tabel dalam database.
* Menjalankan perintah SQL.
* Mengimpor file ``.sql``.

Akun bawaan yang umum digunakan adalah ``root`` tanpa password. Sesuaikan akun dan kredensial database jika gamemode yang digunakan memerlukan konfigurasi berbeda. Inisialisasi database sistem dilakukan saat setup pertama; jika bootstrap terputus, jalankan Setup lagi agar skema ``mysql`` yang belum lengkap dapat dibuat ulang.

**English (US)**

PocketSAMP runs MariaDB alongside the server. The Database section lets you:

* Create databases.
* View database tables.
* Execute SQL statements.
* Import ``.sql`` files.

The usual default account is ``root`` with no password. Adjust the database account and credentials if your gamemode requires different settings. System database initialization runs during setup; if bootstrap is interrupted, run Setup again so an incomplete ``mysql`` schema can be rebuilt.

**Tagalog**

Kasabay ng server na tumatakbo ang MariaDB. Sa Database section, puwede mong:

* Gumawa ng bagong database.
* Tingnan ang mga table.
* Magpatakbo ng SQL commands.
* Mag-import ng mga ``.sql`` file.

Karaniwang default account ang ``root`` na walang password. Palitan ang account at credentials kung iba ang kailangan ng gamemode mo.

**Español**

PocketSAMP ejecuta MariaDB junto con el servidor. Desde la sección Database puedes:

* Crear bases de datos.
* Consultar las tablas.
* Ejecutar instrucciones SQL.
* Importar archivos ``.sql``.

La cuenta predeterminada habitual es ``root`` sin contraseña. Ajusta la cuenta y las credenciales si tu gamemode necesita una configuración diferente.

**Russkiy**

PocketSAMP zapuskaet MariaDB vmeste s serverom. V razdele Database mozhno:

* Sozdavat bazy dannyh.
* Prosmatrivat tablitsy.
* Vypolnyat SQL-zaprosy.
* Importirovat fayly ``.sql``.

Obychno po umolchaniyu ispolzuetsya uchyotnaya zapis ``root`` bez parolya. Izmenite uchyotnuyu zapis i parametry dostupa, esli vash gamemode trebuet druguyu konfiguratsiyu.

Crash Logs
----------

**Indonesia**

Halaman Crash Logs menyimpan laporan ketika aplikasi berhenti secara tiba-tiba.

Anda dapat membuka detail laporan untuk melihat informasi lebih lanjut, menyalin bagian yang diperlukan, lalu mengirimkannya kepada developer untuk membantu proses pemeriksaan masalah.

Laporan lama juga dapat dihapus agar daftar tetap rapi.

**English (US)**

Crash Logs stores reports generated when the application stops unexpectedly.

You can open a report to inspect its details, copy the relevant information, and send it to the developer to help investigate the issue.

Old reports can also be deleted to keep the list organized.

**Tagalog**

Dito naka-save ang mga report kapag biglang huminto ang application.

Puwede mong buksan ang report para makita ang detalye, kopyahin ang mahahalagang impormasyon, at ipadala ito sa developer para makatulong sa paghanap ng problema.

Puwede ring burahin ang mga lumang report para manatiling maayos ang listahan.

**Español**

Crash Logs almacena los informes generados cuando la aplicación se cierra inesperadamente.

Puedes abrir un informe para consultar sus detalles, copiar la información importante y enviarla al desarrollador para facilitar la investigación del problema.

También puedes eliminar los informes antiguos para mantener la lista organizada.

**Russkiy**

V Crash Logs sohranyayutsya otchyoty, sozdannye pri neozhidannom zavershenii prilozheniya.

Vy mozhete otkryt otchyot, izuchit podrobnosti, skopirovat vazhnuyu informatsiyu i otpravit eyo razrabotchiku dlya analiza problemy.

Starye otchyoty takzhe mozhno udalit, chtoby spisok ostavalsya uporyadochennym.

Configuration
-------------

**Indonesia**

Halaman Configuration bersifat hanya-baca. Halaman ini menampilkan parameter ``server.cfg`` yang dikenali runner, bentuk nilai yang diterima, serta nilai yang sedang digunakan. Jika berkas belum ada, halaman menampilkan informasi nilai bawaan runner.

Untuk mengubah konfigurasi, buka ``server.cfg`` melalui **Xed Editor**. Perubahan pada berkas akan terlihat saat halaman Configuration dimuat kembali.

**English (US)**

The Configuration section is read-only. It lists the ``server.cfg`` parameters understood by the runner, their accepted value shapes, and the values currently in use. If the file is missing, the page shows the runner defaults for reference.

To change a setting, open ``server.cfg`` in **Xed Editor**. The Configuration page refreshes its values when you return to it.

**Tagalog**

Read-only ang Configuration section. Ipinapakita nito ang mga parameter ng ``server.cfg`` na nauunawaan ng runner, mga tinatanggap na value, at kasalukuyang settings. Kung wala ang file, ipinapakita ang defaults para sa sanggunian.

Para magbago ng setting, buksan ang ``server.cfg`` sa **Xed Editor**. Nagre-refresh ang pahinang ito kapag bumalik ka rito.

**Español**

La sección Configuration es de solo lectura. Muestra los parámetros de ``server.cfg`` que reconoce el runner, los formatos de valor aceptados y los valores actuales. Si falta el archivo, muestra los valores predeterminados del runner como referencia.

Para cambiar un ajuste, abre ``server.cfg`` en **Xed Editor**. La página Configuration actualiza los valores al volver a ella.

**Russkiy**

Razdel Configuration dostupen tolko dlya chteniya. Zdes pokazany parametry ``server.cfg``, podderzhivaemye runner, dopustimye formaty znacheniy i tekuschie nastroyki. Esli fayla net, otobrazhayutsya standartnye znacheniya runner dlya spravki.

Chtoby izmenit nastroyku, otkroyte ``server.cfg`` v **Xed Editor**. Pri vozvraschenii v Configuration znacheniya obnovyatsya.

Troubleshooting
---------------

**Indonesia**

Jika server mengalami masalah atau tidak berjalan sebagaimana mestinya, periksa pesan yang ditampilkan di Console terlebih dahulu.

Pesan startup, kegagalan pemuatan plugin, dan error gamemode biasanya memberikan informasi yang diperlukan untuk mengetahui penyebab masalah.

Jika aplikasi berhenti secara tiba-tiba, periksa Crash Logs untuk mendapatkan laporan yang dapat dibagikan kepada developer.

Kamu bisa menyimpan shared library eksternal (`.so`) di File Manager PocketSAMP, tepat di sebelah folder Game Mode milikmu.

Misalnya, saat terminal PocketSAMP menampilkan pesan error karena ada shared library eksternal yang belum tersedia, seperti ``libcurl.so``, kamu mungkin akan melihat pesan seperti ini:

.. code-block:: text
   
   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file: No such file or directory

Caranya gampang, cukup cari library yang dibutuhkan lewat Google. Setelah menemukan file `.so` yang cocok (dalam contoh ini, ``libcurl.so``), simpan saja di sebelah file executable `samp03svr` melalui File Manager PocketSAMP.

**English (US)**

If the server encounters a problem or does not behave as expected, check the Console messages first.

Startup output, plugin loading failures, and gamemode errors usually provide useful information for identifying the cause.

If the application stops unexpectedly, check Crash Logs for a report that you can share with the developer.

External shared libraries (``.so`` files) placed in your selected game mode folder — the same folder that contains ``samp03svr`` — are automatically loaded by the dynamic linker before the server starts. You do not need to load them manually; simply place the ``.so`` file alongside ``samp03svr`` in your PocketSAMP File Manager and PocketSAMP will make it available to ``LD_LIBRARY_PATH`` at launch.

For example, if PocketSAMP's terminal displays an error saying that an external ``.so`` library is missing, such as ``libcurl.so``, you'll see something like this:

.. code-block:: text

   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file: No such file or directory

All you need to do is search Google for the required library. Once you've found the correct ``.so`` file (in this case, ``libcurl.so``), place it inside your selected game mode folder next to ``samp03svr`` using PocketSAMP File Manager. On the next server start, PocketSAMP adds that folder to ``LD_LIBRARY_PATH`` so the library is resolved automatically.

**Tagalog**

Kung may problema ang server o hindi ito gumagana gaya ng inaasahan, tingnan muna ang mga mensahe sa Console.

Karaniwang makikita sa startup output, plugin loading failures, at gamemode errors ang impormasyong kailangan para malaman ang sanhi ng problema.

Kung biglang huminto ang application, tingnan ang Crash Logs at ipadala ang report sa developer kung kinakailangan.

Puwede kang mag-save ng mga external shared library (``.so`` files) sa File Manager ng PocketSAMP, katabi mismo ng folder ng game mode mo.

Halimbawa, kung may lumabas na error sa PocketSAMP terminal dahil may nawawalang external ``.so`` library, gaya ng ``libcurl.so``, ganito ang maaaring makita mong mensahe:

.. code-block:: text

   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file: No such file or directory

Ang kailangan mo lang gawin ay hanapin sa Google ang tamang library. Kapag nahanap mo na ang kailangang ``.so`` file (sa halimbawang ito, ``libcurl.so``), ilagay mo lang ito katabi ng `samp03svr` executable gamit ang PocketSAMP File Manager.

**Español**

Si el servidor presenta algún problema o no funciona como debería, revisa primero los mensajes de Console.

Los mensajes de inicio, los errores al cargar plugins y los problemas del gamemode suelen proporcionar información útil para identificar la causa.

Si la aplicación se cierra inesperadamente, consulta Crash Logs para obtener un informe que puedas compartir con el desarrollador.

Puedes guardar bibliotecas externas (``.so``) en el administrador de archivos de PocketSAMP, justo al lado de la carpeta de tu Game Mode.

Por ejemplo, si la terminal de PocketSAMP muestra un error porque falta una biblioteca ``.so`` externa, como ``libcurl.so``, verás algo parecido a esto:

.. code-block:: text

   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file: No such file or directory

Solo tienes que buscar la biblioteca que falta en Google. Cuando encuentres el archivo ``.so`` correcto (en este caso, ``libcurl.so``), guárdalo junto al ejecutable `samp03svr` desde el administrador de archivos de PocketSAMP.

**Russkiy**

Vy mozhete razmestit vneshnie biblioteki (``.so``) v faylovom menedzhere PocketSAMP, ryadom s papkoy Game Mode.

Naprimer, esli terminal PocketSAMP soobschaet ob otsutstvii biblioteki, naprimer ``libcurl.so``, vy mozhete uvidet sleduyuschuyu oshibku:

.. code-block:: text

   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file: No such file or directory

Chtoby ustranit etu problemu, naydite podhodyaschuyu versiyu biblioteki, sovmestimuyu s vashey sistemoy. Ubedites, chto ona sootvetstvuet arhitekture i trebovaniyam programmy, a zatem pomestite eyo ryadom s ispolnyaemym faylom `samp03svr` cherez faylovyy menedzher PocketSAMP.

Final Notes
-----------

**Indonesia**

PocketSAMP menyediakan beberapa halaman untuk mengelola server, file, database, dan konfigurasi dalam satu aplikasi. Jika Anda baru pertama kali menggunakannya, pelajari setiap bagian secara bertahap.

Jika masih mengalami masalah, periksa pesan di Console terlebih dahulu. Untuk masalah yang menyebabkan aplikasi berhenti mendadak, gunakan laporan di Crash Logs.

**English (US)**

PocketSAMP brings server management, file management, database tools, and configuration into one application. If you are new to the app, take some time to explore each section.

If you run into a problem, check the Console messages first. For unexpected application shutdowns, refer to the reports in Crash Logs.

**Tagalog**

Pinagsasama ng PocketSAMP ang server management, file management, database tools, at configuration sa iisang application. Kung bago ka pa lang dito, dahan-dahan mong kilalanin ang bawat section.

Kapag may problema, tingnan muna ang Console. Kung biglang nagsara ang application, hanapin ang report sa Crash Logs.

**Español**

PocketSAMP reúne la administración del servidor, la gestión de archivos, las herramientas de base de datos y la configuración en una sola aplicación. Si acabas de empezar a utilizarla, explora cada sección poco a poco.

Si encuentras algún problema, revisa primero los mensajes de Console. Si la aplicación se cierra inesperadamente, consulta los informes de Crash Logs.

**Russkiy**

PocketSAMP obedinyaet upravlenie serverom, faylami, bazami dannyh i konfiguratsiey v odnom prilozhenii. Esli vy tolko nachinaete polzovatsya prilozheniem, izuchayte kazhdyy razdel postepenno.

Pri vozniknovenii problem snachala proverte soobscheniya v Console. Esli prilozhenie neozhidanno zavershilos, vospolzuytes otchyotami v Crash Logs.
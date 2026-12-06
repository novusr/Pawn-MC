package com.pocketsamp.server.user_interface.screens

import com.pocketsamp.server.Locales
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketsamp.server.user_interface.theme.SampThemeColors

/**
 * One help card: [icon], [title], [body].
 * [body] is plain text (blank line = paragraph break), not markdown — readable in every language.
 */
internal data class HelpSection(
    val icon: String,
    val title: String,
    val body: String
)

/**
 * Multi-language walkthrough shown by the (H) button.
 * Intentionally relaxed ("pelan-pelan") for first-time users learning each tab.
 */
internal object HelpContent {

    fun intro(lang: Locales.Lang): String = when (lang) {
        Locales.Lang.ID -> "Panduan singkat untuk menyiapkan dan menggunakan PocketSAMP."
        Locales.Lang.EN -> "A short guide to setting up and using PocketSAMP."
        Locales.Lang.TL -> "Uy! Ito ang maikling gabay sa PocketSAMP. Relax lang, basahin bawat bahagi — ilang minuto lang lahat."
        Locales.Lang.ES -> "¡Hola! Esta es la guía corta de PocketSAMP. Sin prisa, lee una sección a la vez — todo toma un par de minutos."
        Locales.Lang.RU -> "Privet! Eto korotkoe rukovodstvo po PocketSAMP. Ne speshite, chitajte po odnomu razdelu — vsyo zajmyot paru minut."
    }
    
    fun footer(lang: Locales.Lang): String = when (lang) {
        Locales.Lang.ID ->
            "Simpan shared library (.so) eksternal di File Manager PocketSAMP, di sebelah folder Game Mode.\n\n" +
            "Contoh error terminal:\n\n" +
            "   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file\n\n" +
            "Cara memperbaiki:\n\n" +
            "- Cari library yang diperlukan di Google\n\n" +
            "- Simpan file .so yang cocok di sebelah samp03svr via File Manager PocketSAMP"

        Locales.Lang.EN ->
            "Store external shared libraries (.so) in PocketSAMP File Manager, next to your Game Mode folder.\n\n" +
            "Example terminal error:\n\n" +
            "   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file\n\n" +
            "How to fix:\n\n" +
            "- Search for the required library on Google\n\n" +
            "- Place the correct .so file next to samp03svr via PocketSAMP File Manager"

        Locales.Lang.TL ->
            "Magtago ng external shared libraries (.so) sa PocketSAMP File Manager, katabi ng Game Mode folder.\n\n" +
            "Halimbawa ng error sa terminal:\n\n" +
            "   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file\n\n" +
            "Paano ayusin:\n\n" +
            "- Hanapin ang library na kailangan sa Google\n\n" +
            "- Ilagay ang .so file katabi ng samp03svr via PocketSAMP File Manager"

        Locales.Lang.ES ->
            "Guarda bibliotecas externas (.so) en el administrador de archivos de PocketSAMP, junto a tu carpeta Game Mode.\n\n" +
            "Ejemplo de error en terminal:\n\n" +
            "   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file\n\n" +
            "Cómo arreglarlo:\n\n" +
            "- Busca la biblioteca necesaria en Google\n\n" +
            "- Coloca el archivo .so correcto junto a samp03svr desde el administrador de archivos de PocketSAMP"
            
        Locales.Lang.RU ->
            "Razmestite vneshnie biblioteki (.so) v faylovom menedzhere PocketSAMP, ryadom s papkoy Game Mode.\n\n" +
            "Primier oshibki v terminale:\n\n" +
            "   ./samp03svr: error while loading shared libraries: libcurl.so.1: cannot open shared object file\n\n" +
            "Kak ispravit:\n\n" +
            "- Naydite nuzhnuyu biblioteku cherez Google\n\n" +
            "- Pomestite .so file ryadom s samp03svr cherez faylovyy menedzher PocketSAMP"
    }


    fun sections(lang: Locales.Lang): List<HelpSection> = when (lang) {
        Locales.Lang.ID -> listOf(
            HelpSection(
                "dashboard",
                "Halaman Utama",
                "Mulai atau hentikan server di halaman ini.\n\n" +
                    "- alamat Local untuk main di satu perangkat yang menjalankan PocketSAMP.\n\n" +
                    "- alamat LAN...untuk bermain dengan pemain lain yang sedang berada di Wi-Fi yang sama."
            ),
            HelpSection(
                "console",
                "Console",
                "Berbagai informasi seperti startup, plugin, dan error ataupun warning server tampil di sini.\n\n" +
                    "- bisa menyalin informasi\n" +
                    "- bisa mengunduh informasi\n" +
                    "- bisa menghapus seluruh informasi"
            ),
            HelpSection(
                "files",
                "File Manager",
                "Kelola file server dan anak-anakan folder nya di sini.\n\n" +
                    "- bisa memilih folder mana yang mau di buka\n" +
                    "- bisa mencari file dari tombol pencarian di sana\n" +
                    "- bisa membuat folder dan file baru di sana\n" +
                    "- bisa membuka file yang di pilih untuk di buka di editor"
            ),
            HelpSection(
                "database",
                "Database",
                "MariaDB berjalan bersama server.\n\n" +
                    "- ..."
            ),
            HelpSection(
                "crashes",
                "Crash Logs",
                "Lihat dan salin laporan crash aplikasi.\n\n" +
                    "- Hapus laporan lama untuk merapikan daftar"
            ),
            HelpSection(
                "config",
                "Configuration",
                "Ubah hostname, port, pemain, RCON, gamemode, filterscripts, plugins.\n\n" +
                    "- Simpan untuk memperbarui server.cfg"
            )
        )
        Locales.Lang.EN -> listOf(
            HelpSection(
                "dashboard",
                "Main interface",
                "Start or stop the server here.\n\n" +
                    "- Copy Local address to play on this phone\n\n" +
                    "- Copy LAN address for players on same Wi-Fi"
            ),
            HelpSection(
                "console",
                "Console",
                "Startup messages, plugins, and server errors appear here.\n\n" +
                    "- Clear the view without deleting saved logs"
            ),
            HelpSection(
                "files",
                "File Manager",
                "Manage server files and folders here.\n\n" +
                    "- Select a folder to create an item inside it\n\n" +
                    "- Edit: opens a file in Xed\n\n" +
                    "- Open workspace: opens it in the editor workspace"
            ),
            HelpSection(
                "database",
                "Database",
                "MariaDB runs with the server.\n\n" +
                    "- Create databases, view tables, run SQL, import .sql files\n\n" +
                    "- Set credentials if your gamemode requires them"
            ),
            HelpSection(
                "crashes",
                "Crash logs",
                "View and copy reports when the app stops unexpectedly.\n\n" +
                    "- Delete old reports to keep the list tidy"
            ),
            HelpSection(
                "config",
                "Configuration",
                "Edit hostname, port, player limit, RCON, gamemode, filterscripts, plugins.\n\n" +
                    "- Save to update server.cfg"
            )
        )
        Locales.Lang.TL -> listOf(
            HelpSection(
                "dashboard",
                "Pangunahing interface",
                "Dito binubuksan at isinasara ang server.\n\n" +
                    "- Local address (127.0.0.1) para maglaro sa phone na ito\n\n" +
                    "- LAN address para kaibigang nasa parehong Wi-Fi/hotspot. I-tap para kopyahin."
            ),
            HelpSection(
                "console",
                "Console",
                "Dito lumalabas ang lahat ng sinasabi ng server: startup, mga plugin na na-load, at error kapag hindi na-load ang gamemode.\n\n" +
                    "Kung may kakaiba, dito muna tumingin — kadalasan pula ang dahilan.\n\n" +
                    "Hindi binubura ng pag-clear ng view ang lumang log sa device."
            ),
            HelpSection(
                "files",
                "File Manager",
                "Dito inaayos ang mga file ng server. Nagbubukas at nagsasara ang folder sa mismong listahan tulad ng Xed Editor workspace.\n\n" +
                    "- Pumili muna ng folder para gumawa ng file/folder sa loob nito\n\n" +
                    "- Kung wala pang napili, sa kasalukuyang bukas na folder mapupunta ang bago\n\n" +
                    "- Edit: bukas sa Xed; Open workspace: ibinibigay ang folder sa editor"
            ),
            HelpSection(
                "database",
                "Database",
                "Kasabay tumatakbo ang MariaDB engine.\n\n" +
                    "- Gumawa ng database, tumingin ng table, magpatakbo ng SQL, mag-import ng .sql file\n\n" +
                    "- Karaniwang root na walang password ang account; ikaw ang magpalit kung iba ang kailangan ng gamemode mo"
            ),
            HelpSection(
                "crashes",
                "Crash logs",
                "Kapag biglang huminto ang app, nandito ang buong report.\n\n" +
                    "- Buksan ang detalye, kopyahin ang mahalagang bahagi, at ipadala sa developer\n\n" +
                    "- Puwedeng burahin ang lumang report para maikli lang ang listahan"
            ),
            HelpSection(
                "config",
                "Configuration",
                "Editor ng server.cfg: hostname, port, max players, password ng RCON, gamemode, filterscripts at plugins.\n\n" +
                    "- Kung wala pa ang file, ipinapakita ang default ng runner\n\n" +
                    "- Pindutin ang Save para maisulat ito sa server folder"
            )
        )
        Locales.Lang.ES -> listOf(
            HelpSection(
                "dashboard",
                "Interfaz principal",
                "Aquí se inicia y se detiene el servidor.\n\n" +
                    "- Dirección Local (127.0.0.1) para jugar en este teléfono\n\n" +
                    "- Dirección LAN para amigos en la misma Wi-Fi/hotspot. Toca una para copiarla."
            ),
            HelpSection(
                "console",
                "Consola",
                "Aquí aparece todo lo que dice el servidor: arranque, plugins cargados y el error que impidió cargar un gamemode.\n\n" +
                    "Si algo va raro, mira aquí primero: la línea roja suele ser la causa.\n\n" +
                    "Limpiar la vista no borra los registros del dispositivo."
            ),
            HelpSection(
                "files",
                "File Manager",
                "Aquí se organizan los archivos del servidor. Las carpetas se abren y cierran en el mismo listado, como el workspace de Xed Editor.\n\n" +
                    "- Selecciona una carpeta para crear archivos o carpetas dentro\n\n" +
                    "- Si no hay selección, lo nuevo va a la carpeta abierta\n\n" +
                    "- Edit abre el archivo en Xed; Open workspace entrega la carpeta al editor"
            ),
            HelpSection(
                "database",
                "Base de datos",
                "El motor MariaDB corre junto al servidor.\n\n" +
                    "- Crea bases, revisa tablas, ejecuta SQL, importa archivos .sql\n\n" +
                    "- La cuenta habitual es root sin contraseña; cámbiala si tu gamemode necesita otras credenciales"
            ),
            HelpSection(
                "crashes",
                "Informes de fallos",
                "Si la app se detuvo de golpe, el informe completo queda aquí.\n\n" +
                    "- Abre el detalle, copia lo importante y envíalo al desarrollador\n\n" +
                    "- Los informes antiguos se pueden borrar para mantener la lista corta"
            ),
            HelpSection(
                "config",
                "Configuración",
                "El editor de server.cfg: hostname, puerto, jugadores máximos, contraseña RCON, gamemode, filterscripts y plugins.\n\n" +
                    "- Si el archivo aún no existe se muestran los valores por defecto\n\n" +
                    "- Pulsa Save para escribirlos en la carpeta del servidor"
            )
        )
        Locales.Lang.RU -> listOf(
            HelpSection(
                "dashboard",
                "Glavnyj ekran",
                "Zdes server zapuskaetsya i ostanavlivaetsya.\n\n" +
                    "- Adres Local (127.0.0.1) dlya igry na etom telefone\n\n" +
                    "- Adres LAN dlya druzej v toj zhe Wi-Fi/hotspot seti. Nazhmite na adres, chtoby skopirovat."
            ),
            HelpSection(
                "console",
                "Konsol",
                "Zdes vidno vsyo, chto soobshchaet server: zapusk, zagruzhennye plaginy i oshibku, iz-za kotoroj ne zagruzilsya gamemode.\n\n" +
                    "Esli chto-to ne tak, smotrite syuda: krasnaya stroka obychno i est prichina.\n\n" +
                    "Ochistka vida ne udalyaet starye zhurnaly s ustrojstva."
            ),
            HelpSection(
                "files",
                "File Manager",
                "Zdes navodyat poryadok v fajlakh servera. Papki raskryvayutsya pryamo v spiske, kak v workspace Xed Editor.\n\n" +
                    "- Snachala vyberite papku, chtoby sozdat fajl ili papku vnutri neyo\n\n" +
                    "- Bez vybora novyj element popadaet v otkrytuyu sejchas papku\n\n" +
                    "- Edit otkryvaet fajl v Xed; Open workspace peredayot papku redaktoru"
            ),
            HelpSection(
                "database",
                "Baza dannykh",
                "Dvizhok MariaDB rabotaet vmeste s serverom.\n\n" +
                    "- Sozdavat bazy, smotret tablitsy, vypolnyat SQL i importirovat .sql\n\n" +
                    "- Obychnaya uchyotnaya zapis — root bez parolya; smenite eyo, esli gamemode trebuet drugoe"
            ),
            HelpSection(
                "crashes",
                "Zhurnaly sboev",
                "Esli prilozhenie vnezapno zakrylos, polnyj otchyot lezhit zdes.\n\n" +
                    "- Otkrojte detali, skopirujte vazhnoe i otpravte razrabotchiku\n\n" +
                    "- Starye otchyoty mozhno udalit, chtoby spisok ostavalsya korotkim"
            ),
            HelpSection(
                "config",
                "Konfiguratsiya",
                "Redaktor server.cfg: hostname, port, maksimum igrokov, parol RCON, gamemode, filterscripts i plugins.\n\n" +
                    "- Esli fajla eshchyo net, pokazany znacheniya runner po umolchaniyu\n\n" +
                    "- Nazhmite Save, chtoby zapisat ikh v papku servera"
            )
        )
    }
}

/**
 * "PocketSAMP, slowly" screen opened from the (H) button.
 * Plain scrolling read (not a wizard): reader sets the pace; each card explains one tab.
 */
@Composable
fun _Help(lang: Locales.Lang) {
    fun t(key: String): String = Locales.text(lang, key)
    val sections = remember(lang) { HelpContent.sections(lang) }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SampThemeColors.bg)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = HelpContent.intro(lang),
            style = MaterialTheme.typography.bodySmall,
            color = SampThemeColors.textSecondary
        )

        sections.forEachIndexed { index, section ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SampThemeColors.card),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(SampThemeColors.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SampThemeColors.accent
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SampThemeColors.textPrimary
                        )
                    }
                    Text(
                        text = section.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = SampThemeColors.textSecondary
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = SampThemeColors.surface)) {
            Text(
                text = HelpContent.footer(lang),
                modifier = Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = SampThemeColors.textMuted
            )
        }
        Spacer(Modifier.height(64.dp))
    }
}

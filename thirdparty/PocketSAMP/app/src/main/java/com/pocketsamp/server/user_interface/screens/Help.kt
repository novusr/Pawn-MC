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
import com.pocketsamp.server.user_interface.theme.ServerThemeColors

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
        Locales.Lang.TL -> "Isang maikling gabay sa pag-set up at paggamit ng PocketSAMP."
        Locales.Lang.ES -> "Una guía breve para configurar y usar PocketSAMP."
        Locales.Lang.RU -> "Korotkoe rukovodstvo po nastroyke i ispolzovaniyu PocketSAMP."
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
                "Pangunahing pahina",
                "Simulan o ihinto ang server sa pahinang ito.\n\n" +
                    "- Local address para maglaro sa isang device na tumatakbo ng PocketSAMP.\n\n" +
                    "- LAN address...para makapaglaro kasama ang ibang player sa parehong Wi-Fi."
            ),
            HelpSection(
                "console",
                "Console",
                "Iba't ibang impormasyon tulad ng startup, plugin, at error o warning ng server ay lumalabas dito.\n\n" +
                    "- puwedeng kopyahin ang impormasyon\n" +
                    "- puwedeng i-download ang impormasyon\n" +
                    "- puwedeng burahin ang buong impormasyon"
            ),
            HelpSection(
                "files",
                "File Manager",
                "Ayusin ang mga file ng server at mga sub-folder dito.\n\n" +
                    "- puwedeng piliin kung aling folder ang bubuksan\n" +
                    "- puwedeng maghanap ng file gamit ang search button doon\n" +
                    "- puwedeng gumawa ng bagong folder at file doon\n" +
                    "- puwedeng buksan ang piniling file sa editor"
            ),
            HelpSection(
                "crashes",
                "Crash Logs",
                "Tingnan at kopyahin ang mga crash report ng app.\n\n" +
                    "- Burahin ang mga lumang report para maayos ang listahan"
            ),
            HelpSection(
                "config",
                "Configuration",
                "Palitan ang hostname, port, players, RCON, gamemode, filterscripts, plugins.\n\n" +
                    "- I-save para i-update ang server.cfg"
            )
        )
        Locales.Lang.ES -> listOf(
            HelpSection(
                "dashboard",
                "Página principal",
                "Inicia o detén el servidor en esta página.\n\n" +
                    "- dirección Local para jugar en un solo dispositivo que ejecute PocketSAMP.\n\n" +
                    "- dirección LAN...para jugar con otros jugadores en el mismo Wi-Fi."
            ),
            HelpSection(
                "console",
                "Console",
                "Aquí aparece diversa información como el arranque, los plugins y los errores o avisos del servidor.\n\n" +
                    "- puedes copiar la información\n" +
                    "- puedes descargar la información\n" +
                    "- puedes borrar toda la información"
            ),
            HelpSection(
                "files",
                "File Manager",
                "Gestiona los archivos del servidor y sus subcarpetas aquí.\n\n" +
                    "- puedes elegir qué carpeta abrir\n" +
                    "- puedes buscar archivos con el botón de búsqueda de allí\n" +
                    "- puedes crear carpetas y archivos nuevos allí\n" +
                    "- puedes abrir el archivo elegido en el editor"
            ),
            HelpSection(
                "crashes",
                "Crash Logs",
                "Ve y copia los informes de fallos de la app.\n\n" +
                    "- Borra los informes antiguos para ordenar la lista"
            ),
            HelpSection(
                "config",
                "Configuration",
                "Cambia hostname, puerto, jugadores, RCON, gamemode, filterscripts, plugins.\n\n" +
                    "- Guarda para actualizar server.cfg"
            )
        )
        Locales.Lang.RU -> listOf(
            HelpSection(
                "dashboard",
                "Glavnaya stranitsa",
                "Zapustite ili ostanovite server na etoy stranitse.\n\n" +
                    "- adres Local dlya igry na odnom ustrojstve, gde rabotaet PocketSAMP.\n\n" +
                    "- adres LAN...dlya igry s drugimi igrokami v toj zhe Wi-Fi seti."
            ),
            HelpSection(
                "console",
                "Console",
                "Zdes vidna raznaya informatsiya: zapusk, plaginy, oshibki i preduprezhdeniya servera.\n\n" +
                    "- mozhno skopirovat informatsiyu\n" +
                    "- mozhno skachat informatsiyu\n" +
                    "- mozhno udalit vsyu informatsiyu"
            ),
            HelpSection(
                "files",
                "File Manager",
                "Upravlyayte fajlami servera i ikh podpapkami zdes.\n\n" +
                    "- mozhno vybrat, kakuyu papku otkryt\n" +
                    "- mozhno iskat fajly cherez knopku poiska tam\n" +
                    "- mozhno sozdavat novye papki i fajly tam\n" +
                    "- mozhno otkryt vybrannyj fajl v redaktore"
            ),
            HelpSection(
                "crashes",
                "Crash Logs",
                "Smotrite i kopirujte otchyoty o sboyakh prilozheniya.\n\n" +
                    "- Udalyajte starye otchyoty, chtoby spisok ostavalsya poryadochnym"
            ),
            HelpSection(
                "config",
                "Configuration",
                "Izmenite hostname, port, igrokov, RCON, gamemode, filterscripts, plugins.\n\n" +
                    "- Sohranite, chtoby obnovit server.cfg"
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
            .background(ServerThemeColors.bg)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = HelpContent.intro(lang),
            style = MaterialTheme.typography.bodySmall,
            color = ServerThemeColors.textSecondary
        )

        sections.forEachIndexed { index, section ->
            Card(
                colors = CardDefaults.cardColors(containerColor = ServerThemeColors.card),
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
                                .background(ServerThemeColors.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ServerThemeColors.accent
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ServerThemeColors.textPrimary
                        )
                    }
                    Text(
                        text = section.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = ServerThemeColors.textSecondary
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = ServerThemeColors.surface)) {
            Text(
                text = HelpContent.footer(lang),
                modifier = Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = ServerThemeColors.textMuted
            )
        }
        Spacer(Modifier.height(64.dp))
    }
}

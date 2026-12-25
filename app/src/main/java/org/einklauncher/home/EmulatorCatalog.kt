package org.einklauncher.home

import java.util.Locale

data class ConsoleSystem(
    val id: String,
    val shortLabel: String,
    val fullName: String,
    val extensions: List<String>,
    val recommendedApps: String,
    val keywords: List<String>,
    val supportsBuiltIn: Boolean = false,
    val biosHint: String? = null
)

data class RetroGameMeta(
    val id: String,
    val title: String,
    val systemId: String,
    val isInternalFile: Boolean,
    val fileName: String = "",
    val contentUri: String = ""
)

object EmulatorCatalog {

    const val PKG_BUILTIN = "__BUILTIN__"
    const val PKG_AUTO = "__AUTO__"

    val SYSTEMS: List<ConsoleSystem> = listOf(
        ConsoleSystem(
            id = "palm",
            shortLabel = "Palm",
            fullName = "Palm OS",
            extensions = listOf("prc", "pdb"),
            recommendedApps = "Cloudpilot, PumpkinOS (ROM Palm OS à fournir)",
            keywords = listOf("palm", "cloudpilot", "pumpkin", "palmos"),
            biosHint = "ROM Palm OS requise, à fournir par vos soins"
        ),
        ConsoleSystem(
            id = "gb",
            shortLabel = "GB",
            fullName = "Game Boy",
            extensions = listOf("gb"),
            recommendedApps = "Moteur intégré, RetroArch, Lemuroid, Pizza Boy",
            keywords = listOf("gameboy", "gb", "myoldboy", "pizzaboy", "retroarch", "lemuroid", "omnidroid"),
            supportsBuiltIn = true
        ),
        ConsoleSystem(
            id = "gbc",
            shortLabel = "GBC",
            fullName = "Game Boy Color",
            extensions = listOf("gbc"),
            recommendedApps = "Moteur intégré, RetroArch, Lemuroid, Pizza Boy",
            keywords = listOf("gbc", "gameboy", "myoldboy", "pizzaboy", "retroarch", "lemuroid", "omnidroid"),
            supportsBuiltIn = true
        ),
        ConsoleSystem(
            id = "neogeo",
            shortLabel = "Neo Geo",
            fullName = "Neo Geo (MVS / AES)",
            extensions = listOf("neo"),
            recommendedApps = "RetroArch (FinalBurn Neo), NEO.emu, MAME4droid",
            keywords = listOf("neo", "fbneo", "finalburn", "fba", "mame", "arcade", "retroarch", "lemuroid", "omnidroid"),
            biosHint = "BIOS souvent requis dans le dossier ROMs : neogeo.zip"
        ),
        ConsoleSystem(
            id = "dreamcast",
            shortLabel = "Dreamcast",
            fullName = "Sega Dreamcast",
            extensions = listOf("cdi", "gdi"),
            recommendedApps = "Flycast, Redream, RetroArch",
            keywords = listOf("flycast", "redream", "reicast", "dreamcast", "retroarch", "lemuroid", "omnidroid"),
            biosHint = "BIOS souvent recommandé pour Flycast : dc_boot.bin"
        ),
        ConsoleSystem(
            id = "arcade",
            shortLabel = "Arcade",
            fullName = "Arcade / MAME / CPS",
            extensions = emptyList(),
            recommendedApps = "MAME4droid, RetroArch (FBNeo / MAME), FinalBurn Neo",
            keywords = listOf("mame", "fbneo", "finalburn", "fba", "arcade", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "gba",
            shortLabel = "GBA",
            fullName = "Game Boy Advance",
            extensions = listOf("gba"),
            recommendedApps = "Pizza Boy GBA, My Boy!, RetroArch (mGBA), Lemuroid",
            keywords = listOf("gba", "myboy", "mgba", "pizzaboy", "nostalgia", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "nes",
            shortLabel = "NES",
            fullName = "NES / Famicom",
            extensions = listOf("nes", "unf", "fds"),
            recommendedApps = "NES.emu, RetroArch, Lemuroid",
            keywords = listOf("nes", "fceux", "mesen", "nostalgia", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "snes",
            shortLabel = "SNES",
            fullName = "Super Nintendo",
            extensions = listOf("sfc", "smc"),
            recommendedApps = "Snes9x EX+, RetroArch, Lemuroid",
            keywords = listOf("snes", "sfc", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "n64",
            shortLabel = "N64",
            fullName = "Nintendo 64",
            extensions = listOf("n64", "z64", "v64"),
            recommendedApps = "M64Plus FZ, RetroArch, Lemuroid",
            keywords = listOf("m64", "mupen", "n64", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "nds",
            shortLabel = "DS",
            fullName = "Nintendo DS",
            extensions = listOf("nds"),
            recommendedApps = "melonDS, DraStic, RetroArch, Lemuroid",
            keywords = listOf("melonds", "drastic", "nds", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "3ds",
            shortLabel = "3DS",
            fullName = "Nintendo 3DS",
            extensions = listOf("3ds", "cia", "cci"),
            recommendedApps = "Azahar, Lime3DS, Citra, RetroArch",
            keywords = listOf("azahar", "lime3ds", "citra", "3ds", "retroarch", "omnidroid")
        ),
        ConsoleSystem(
            id = "gc_wii",
            shortLabel = "GC/Wii",
            fullName = "GameCube / Wii",
            extensions = listOf("rvz", "gcm", "wbfs", "ciso", "wia"),
            recommendedApps = "Dolphin Emulator",
            keywords = listOf("dolphin", "gamecube", "wii", "retroarch", "omnidroid")
        ),
        ConsoleSystem(
            id = "saturn",
            shortLabel = "Saturn",
            fullName = "Sega Saturn",
            extensions = emptyList(),
            recommendedApps = "Yaba Sanshiro 2, Saturn.emu, RetroArch",
            keywords = listOf("yaba", "saturn", "uo", "retroarch", "omnidroid"),
            biosHint = "BIOS souvent requis selon le cœur : sega_101.bin / mpr-17933.bin"
        ),
        ConsoleSystem(
            id = "megadrive",
            shortLabel = "Mega Drive",
            fullName = "Mega Drive / Genesis",
            extensions = listOf("md", "gen", "smd", "32x"),
            recommendedApps = "MD.emu, RetroArch, Lemuroid",
            keywords = listOf("md.emu", "genesis", "megadrive", "picodrive", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "mastersys",
            shortLabel = "SMS/GG",
            fullName = "Master System / Game Gear",
            extensions = listOf("sms", "gg"),
            recommendedApps = "MasterGear, MD.emu, RetroArch, Lemuroid",
            keywords = listOf("sms", "mastergear", "gamegear", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "ps1",
            shortLabel = "PS1",
            fullName = "PlayStation 1",
            extensions = listOf("pbp"),
            recommendedApps = "DuckStation, RetroArch, Lemuroid, ePSXe",
            keywords = listOf("duckstation", "epsxe", "pcsx", "psx", "ps1", "retroarch", "lemuroid", "omnidroid"),
            biosHint = "BIOS souvent requis : scph1001.bin ou scph5501.bin"
        ),
        ConsoleSystem(
            id = "psp",
            shortLabel = "PSP",
            fullName = "PlayStation Portable",
            extensions = listOf("cso"),
            recommendedApps = "PPSSPP, RetroArch, Lemuroid",
            keywords = listOf("ppsspp", "psp", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "pce",
            shortLabel = "PC Engine",
            fullName = "PC Engine / TurboGrafx-16",
            extensions = listOf("pce"),
            recommendedApps = "PCE.emu, RetroArch, Lemuroid",
            keywords = listOf("pce", "turbografx", "retroarch", "lemuroid", "omnidroid")
        ),
        ConsoleSystem(
            id = "other",
            shortLabel = "Autre",
            fullName = "Autre console rétro",
            extensions = emptyList(),
            recommendedApps = "RetroArch, Lemuroid, ou tout émulateur installé",
            keywords = listOf("retroarch", "lemuroid", "omnidroid", "emu", "dolphin", "ppsspp", "duckstation", "flycast", "redream", "mame")
        )
    )

    private val byId = SYSTEMS.associateBy { it.id }

    fun getSystem(id: String): ConsoleSystem = byId[id] ?: SYSTEMS.last()

    /**
     * Returns 1 system if the extension uniquely identifies the console,
     * or multiple ordered candidates if ambiguous (.zip, .7z, .chd, .iso, .cue, .bin...).
     */
    fun detectCandidates(fileName: String): List<ConsoleSystem> {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val exact = SYSTEMS.filter { ext.isNotEmpty() && it.extensions.contains(ext) }
        if (exact.size == 1) return exact

        return when (ext) {
            "zip", "7z" -> listOf("neogeo", "arcade", "gba", "snes", "nes", "megadrive", "mastersys", "pce", "gb", "gbc", "other").map { getSystem(it) }
            "chd" -> listOf("dreamcast", "ps1", "saturn", "psp", "pce", "other").map { getSystem(it) }
            "cue", "ccd", "img" -> listOf("ps1", "saturn", "dreamcast", "pce", "other").map { getSystem(it) }
            "iso" -> listOf("psp", "gc_wii", "ps1", "dreamcast", "saturn", "other").map { getSystem(it) }
            "m3u" -> listOf("dreamcast", "ps1", "saturn", "other").map { getSystem(it) }
            else -> SYSTEMS
        }
    }

    fun mimeForFile(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "zip" -> "application/zip"
            "7z" -> "application/x-7z-compressed"
            "iso" -> "application/x-iso9660-image"
            else -> "application/octet-stream"
        }
    }

    private val GLOBAL_EMU_KEYWORDS = listOf(
        "retroarch", "lemuroid", "omnidroid", "flycast", "redream", "reicast",
        "dolphin", "ppsspp", "duckstation", "epsxe", "fbneo", "finalburn", "mame",
        "neo.emu", "neodroid", "mgba", "pizzaboy", "myboy", "myoldboy", "snes9x",
        "m64plus", "mupen", "melonds", "drastic", "azahar", "lime3ds", "citra",
        "yaba", "md.emu", "nes.emu", "pce.emu", "mastergear", "emu", "scummvm",
        "dosbox", "aethersx2", "nethersx2", "daijisho", "beacon", "esde"
    )

    fun isMatchingEmulator(app: AppItem, system: ConsoleSystem): Boolean {
        val hay = "${app.packageName} ${app.label}".lowercase(Locale.US)
        return system.keywords.any { hay.contains(it) }
    }

    fun isAnyEmulator(app: AppItem): Boolean {
        val hay = "${app.packageName} ${app.label}".lowercase(Locale.US)
        return GLOBAL_EMU_KEYWORDS.any { hay.contains(it) }
    }
}

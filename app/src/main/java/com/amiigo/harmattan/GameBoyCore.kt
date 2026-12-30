package com.amiigo.harmattan

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.min

/**
 * Pure-Kotlin Game Boy (DMG) & Game Boy Color (GBC) emulator core.
 * Zero external native dependencies.
 * Supports MBC0, MBC1, MBC2, MBC3 (basic RTC stub), MBC5, CGB palettes/banks/HDMA,
 * battery-backed SRAM (.sav), Save States, and lightweight AudioTrack APU output.
 */
class GameBoyCore(romBytes: ByteArray) {

    companion object {
        const val SCREEN_W = 160
        const val SCREEN_H = 144
        const val CYCLES_PER_FRAME = 70224

        // Joypad bit masks (active high in internal state)
        const val BTN_RIGHT = 0x01
        const val BTN_LEFT = 0x02
        const val BTN_UP = 0x04
        const val BTN_DOWN = 0x08
        const val BTN_A = 0x10
        const val BTN_B = 0x20
        const val BTN_SELECT = 0x40
        const val BTN_START = 0x80

        // Palette modes for DMG games
        const val PAL_DMG_GREEN = 0
        const val PAL_EINK_BW = 1
        const val PAL_POCKET = 2
        const val PAL_THEME = 3
        val PAL_LABELS = arrayOf("DMG Vert", "E-Ink N&B", "Pocket", "Thème")

        private const val FLAG_Z = 0x80
        private const val FLAG_N = 0x40
        private const val FLAG_H = 0x20
        private const val FLAG_C = 0x10

        private const val STATE_MAGIC = 0x47425354 // "GBST"
        private const val STATE_VERSION = 1

        fun parseHeaderTitle(rom: ByteArray, fallback: String): String {
            if (rom.size < 0x0150) return fallback
            val end = if ((rom[0x0143].toInt() and 0x80) != 0) 0x0142 else 0x0143
            val sb = StringBuilder()
            for (i in 0x0134..end) {
                val ch = rom[i].toInt() and 0xFF
                if (ch == 0) break
                if (ch in 32..126) sb.append(ch.toChar())
            }
            return sb.toString().trim().ifEmpty { fallback }
        }

        fun isCgbRom(rom: ByteArray): Boolean {
            if (rom.size < 0x0144) return false
            val flag = rom[0x0143].toInt() and 0xFF
            return flag == 0x80 || flag == 0xC0
        }
    }

    // Cartridge
    private val rom: ByteArray = if (romBytes.size >= 0x8000) romBytes else romBytes.copyOf(0x8000)
    val isCgb: Boolean = isCgbRom(rom)
    private val cartType: Int = rom[0x0147].toInt() and 0xFF
    private val romBankCount: Int = (rom.size / 0x4000).coerceAtLeast(2)
    private val mbcType: Int = when (cartType) {
        0x00, 0x08, 0x09 -> 0
        0x01, 0x02, 0x03 -> 1
        0x05, 0x06 -> 2
        0x0F, 0x10, 0x11, 0x12, 0x13 -> 3
        0x19, 0x1A, 0x1B, 0x1C, 0x1D, 0x1E -> 5
        else -> 1
    }
    private val extRamSize: Int = when {
        mbcType == 2 -> 512
        else -> when (rom[0x0149].toInt() and 0xFF) {
            1 -> 2048
            2 -> 8192
            3 -> 32768
            4 -> 131072
            5 -> 65536
            else -> if (cartType in listOf(0x02, 0x03, 0x08, 0x09, 0x0F, 0x10, 0x12, 0x13, 0x1A, 0x1B, 0x1D, 0x1E)) 8192 else 0
        }
    }
    private val extRam = ByteArray(extRamSize.coerceAtLeast(0))
    @Volatile
    var sramDirty: Boolean = false

    // MBC State
    private var ramEnabled = false
    private var romBank = 1
    private var ramBank = 0
    private var mbc1Mode = 0
    private var mbc1HighBits = 0
    private var mbc3RtcReg = 0

    // Memory
    private val vram = ByteArray(0x4000)
    private val wram = ByteArray(0x8000)
    private val oam = ByteArray(0xA0)
    private val hram = ByteArray(0x7F)
    private val io = ByteArray(0x80)
    private var vramBank = 0
    private var wramBank = 1
    private var ieReg = 0
    private var ifReg = 0xE1

    // CGB Palette RAM
    private val bgPalRam = ByteArray(64)
    private val objPalRam = ByteArray(64)
    private var bgpi = 0
    private var obpi = 0
    private val bgPaletteArgb = IntArray(32)
    private val objPaletteArgb = IntArray(32)

    // HDMA State (CGB)
    private var hdmaSrc = 0
    private var hdmaDst = 0x8000
    private var hdmaLen = 0
    private var hdmaActive = false

    // CPU Registers
    private var a = if (isCgb) 0x11 else 0x01
    private var f = 0xB0
    private var b = 0x00
    private var c = 0x13
    private var d = 0x00
    private var e = 0xD8
    private var h = 0x01
    private var l = 0x4D
    private var sp = 0xFFFE
    private var pc = 0x0100
    private var ime = false
    private var imePending = false
    private var halted = false
    private var haltBug = false
    private var doubleSpeed = false
    private var key1 = 0

    // Timer
    private var divCounter = 0xABCC
    private var tima = 0
    private var tma = 0
    private var tac = 0
    private var prevTimerBit = false

    // PPU
    private var lcdc = 0x91
    private var stat = 0x85
    private var scy = 0
    private var scx = 0
    private var ly = 0
    private var lyc = 0
    private var bgp = 0xFC
    private var obp0 = 0xFF
    private var obp1 = 0xFF
    private var wy = 0
    private var wx = 0
    private var ppuDots = 0
    private var ppuMode = 2
    private var windowLine = 0
    private var statIrqLine = false

    // Framebuffer
    val framebuffer = IntArray(SCREEN_W * SCREEN_H)
    private val scanlineColorIdx = IntArray(SCREEN_W)
    private val scanlineBgPrio = BooleanArray(SCREEN_W)

    // Joypad
    @Volatile
    private var joypadState = 0
    private var joypSelect = 0x30

    // DMG Palette
    private var dmgColors = intArrayOf(
        0xFF9BBC0F.toInt(),
        0xFF8BAC0F.toInt(),
        0xFF306230.toInt(),
        0xFF0F380F.toInt()
    )

    // APU
    private val apu = GameBoyApu()

    init {
        initPostBootState()
    }

    private fun initPostBootState() {
        a = if (isCgb) 0x11 else 0x01
        f = 0xB0; b = 0x00; c = 0x13; d = 0x00; e = 0xD8; h = 0x01; l = 0x4D
        sp = 0xFFFE; pc = 0x0100
        ime = false; imePending = false; halted = false; haltBug = false
        doubleSpeed = false; key1 = 0
        divCounter = 0xABCC; tima = 0; tma = 0; tac = 0; prevTimerBit = false
        lcdc = 0x91; stat = 0x85; scy = 0; scx = 0; ly = 0; lyc = 0
        bgp = 0xFC; obp0 = 0xFF; obp1 = 0xFF; wy = 0; wx = 0
        ppuDots = 0; ppuMode = 2; windowLine = 0; statIrqLine = false
        ifReg = 0xE1; ieReg = 0x00
        vramBank = 0; wramBank = 1
        ramEnabled = false; romBank = 1; ramBank = 0; mbc1Mode = 0; mbc1HighBits = 0
        hdmaActive = false; hdmaSrc = 0; hdmaDst = 0x8000; hdmaLen = 0
        io[0x10] = 0x80.toByte(); io[0x11] = 0xBF.toByte(); io[0x12] = 0xF3.toByte()
        io[0x14] = 0xBF.toByte(); io[0x16] = 0x3F.toByte(); io[0x19] = 0xBF.toByte()
        io[0x1A] = 0x7F.toByte(); io[0x1B] = 0xFF.toByte(); io[0x1C] = 0x9F.toByte()
        io[0x1E] = 0xBF.toByte(); io[0x20] = 0xFF.toByte(); io[0x23] = 0xBF.toByte()
        io[0x24] = 0x77.toByte(); io[0x25] = 0xF3.toByte(); io[0x26] = 0xF1.toByte()
        for (i in bgPalRam.indices) {
            bgPalRam[i] = 0xFF.toByte()
            objPalRam[i] = 0xFF.toByte()
        }
        rebuildCgbPalettes()
        framebuffer.fill(dmgColors[0])
    }

    fun reset() {
        vram.fill(0); wram.fill(0); oam.fill(0); hram.fill(0); io.fill(0)
        apu.reset()
        initPostBootState()
    }

    fun setPaletteMode(mode: Int, themeBg: Int, themeMuted: Int, themeSec: Int, themeDark: Int) {
        dmgColors = when (mode) {
            PAL_EINK_BW -> intArrayOf(0xFFFFFFFF.toInt(), 0xFFBBBBBB.toInt(), 0xFF555555.toInt(), 0xFF000000.toInt())
            PAL_POCKET -> intArrayOf(0xFFD0D8C8.toInt(), 0xFF9AA490.toInt(), 0xFF555E4E.toInt(), 0xFF1A2018.toInt())
            PAL_THEME -> intArrayOf(themeBg, themeMuted, themeSec, themeDark)
            else -> intArrayOf(0xFF9BBC0F.toInt(), 0xFF8BAC0F.toInt(), 0xFF306230.toInt(), 0xFF0F380F.toInt())
        }
    }

    fun setButton(mask: Int, pressed: Boolean) {
        val old = joypadState
        joypadState = if (pressed) old or mask else old and mask.inv()
        if (pressed && (old and mask) == 0) {
            ifReg = ifReg or 0x10
            halted = false
        }
    }

    fun setDpadState(up: Boolean, down: Boolean, left: Boolean, right: Boolean) {
        var mask = 0
        if (up) mask = mask or BTN_UP
        if (down) mask = mask or BTN_DOWN
        if (left) mask = mask or BTN_LEFT
        if (right) mask = mask or BTN_RIGHT
        val old = joypadState
        val cleared = old and (BTN_UP or BTN_DOWN or BTN_LEFT or BTN_RIGHT).inv()
        val next = cleared or mask
        joypadState = next
        if ((next and old.inv() and 0x0F) != 0) {
            ifReg = ifReg or 0x10
            halted = false
        }
    }

    fun setMuted(muted: Boolean) {
        apu.setMuted(muted)
    }

    /** Pause (activité en arrière-plan) : plus aucun son, tampon vidé. */
    fun suspendAudio() = apu.suspend()

    fun resumeAudio() = apu.resume()

    fun releaseAudio() {
        apu.release()
    }

    fun exportSaveRam(): ByteArray? {
        if (extRam.isEmpty()) return null
        sramDirty = false
        return extRam.copyOf()
    }

    fun importSaveRam(data: ByteArray) {
        if (extRam.isEmpty()) return
        val n = min(extRam.size, data.size)
        System.arraycopy(data, 0, extRam, 0, n)
        sramDirty = false
    }

    fun saveState(): ByteArray {
        val baos = ByteArrayOutputStream(65536)
        DataOutputStream(baos).use { out ->
            out.writeInt(STATE_MAGIC)
            out.writeInt(STATE_VERSION)
            out.writeInt(a); out.writeInt(f); out.writeInt(b); out.writeInt(c)
            out.writeInt(d); out.writeInt(e); out.writeInt(h); out.writeInt(l)
            out.writeInt(sp); out.writeInt(pc)
            out.writeBoolean(ime); out.writeBoolean(imePending)
            out.writeBoolean(halted); out.writeBoolean(haltBug)
            out.writeBoolean(doubleSpeed); out.writeInt(key1)
            out.writeInt(divCounter); out.writeInt(tima); out.writeInt(tma); out.writeInt(tac)
            out.writeBoolean(prevTimerBit)
            out.writeInt(lcdc); out.writeInt(stat); out.writeInt(scy); out.writeInt(scx)
            out.writeInt(ly); out.writeInt(lyc); out.writeInt(bgp); out.writeInt(obp0); out.writeInt(obp1)
            out.writeInt(wy); out.writeInt(wx); out.writeInt(ppuDots); out.writeInt(ppuMode)
            out.writeInt(windowLine); out.writeBoolean(statIrqLine)
            out.writeInt(ieReg); out.writeInt(ifReg)
            out.writeInt(vramBank); out.writeInt(wramBank)
            out.writeBoolean(ramEnabled); out.writeInt(romBank); out.writeInt(ramBank)
            out.writeInt(mbc1Mode); out.writeInt(mbc1HighBits); out.writeInt(mbc3RtcReg)
            out.writeInt(bgpi); out.writeInt(obpi)
            out.writeInt(hdmaSrc); out.writeInt(hdmaDst); out.writeInt(hdmaLen); out.writeBoolean(hdmaActive)
            out.writeInt(joypSelect)
            out.write(vram); out.write(wram); out.write(oam); out.write(hram); out.write(io)
            out.write(bgPalRam); out.write(objPalRam)
            out.writeInt(extRam.size)
            if (extRam.isNotEmpty()) out.write(extRam)
        }
        return baos.toByteArray()
    }

    fun loadState(bytes: ByteArray): Boolean {
        return try {
            DataInputStream(ByteArrayInputStream(bytes)).use { inp ->
                if (inp.readInt() != STATE_MAGIC || inp.readInt() != STATE_VERSION) return false
                a = inp.readInt(); f = inp.readInt(); b = inp.readInt(); c = inp.readInt()
                d = inp.readInt(); e = inp.readInt(); h = inp.readInt(); l = inp.readInt()
                sp = inp.readInt(); pc = inp.readInt()
                ime = inp.readBoolean(); imePending = inp.readBoolean()
                halted = inp.readBoolean(); haltBug = inp.readBoolean()
                doubleSpeed = inp.readBoolean(); key1 = inp.readInt()
                divCounter = inp.readInt(); tima = inp.readInt(); tma = inp.readInt(); tac = inp.readInt()
                prevTimerBit = inp.readBoolean()
                lcdc = inp.readInt(); stat = inp.readInt(); scy = inp.readInt(); scx = inp.readInt()
                ly = inp.readInt(); lyc = inp.readInt(); bgp = inp.readInt(); obp0 = inp.readInt(); obp1 = inp.readInt()
                wy = inp.readInt(); wx = inp.readInt(); ppuDots = inp.readInt(); ppuMode = inp.readInt()
                windowLine = inp.readInt(); statIrqLine = inp.readBoolean()
                ieReg = inp.readInt(); ifReg = inp.readInt()
                vramBank = inp.readInt(); wramBank = inp.readInt()
                ramEnabled = inp.readBoolean(); romBank = inp.readInt(); ramBank = inp.readInt()
                mbc1Mode = inp.readInt(); mbc1HighBits = inp.readInt(); mbc3RtcReg = inp.readInt()
                bgpi = inp.readInt(); obpi = inp.readInt()
                hdmaSrc = inp.readInt(); hdmaDst = inp.readInt(); hdmaLen = inp.readInt(); hdmaActive = inp.readBoolean()
                joypSelect = inp.readInt()
                inp.readFully(vram); inp.readFully(wram); inp.readFully(oam); inp.readFully(hram); inp.readFully(io)
                inp.readFully(bgPalRam); inp.readFully(objPalRam)
                val ramLen = inp.readInt()
                if (ramLen > 0 && extRam.isNotEmpty()) {
                    val tmp = ByteArray(ramLen)
                    inp.readFully(tmp)
                    System.arraycopy(tmp, 0, extRam, 0, min(tmp.size, extRam.size))
                } else if (ramLen > 0) {
                    var toSkip = ramLen.toLong()
                    while (toSkip > 0L) {
                        val s = inp.skip(toSkip)
                        if (s <= 0L) break
                        toSkip -= s
                    }
                }
                rebuildCgbPalettes()
                sramDirty = true
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun runFrame() {
        val target = if (doubleSpeed) CYCLES_PER_FRAME * 2 else CYCLES_PER_FRAME
        var ran = 0
        while (ran < target) {
            val cycles = stepCpuAndInterrupts()
            val ppuCycles = if (doubleSpeed) cycles shr 1 else cycles
            stepTimer(cycles)
            stepPpu(ppuCycles)
            apu.step(ppuCycles, io)
            ran += cycles
        }
    }

    // ==================== MEMORY BUS & MBC ====================

    private fun read8(addrRaw: Int): Int {
        val addr = addrRaw and 0xFFFF
        return when {
            addr < 0x4000 -> {
                val bank = if (mbcType == 1 && mbc1Mode == 1) ((mbc1HighBits shl 5) % romBankCount) else 0
                val off = bank * 0x4000 + addr
                if (off < rom.size) rom[off].toInt() and 0xFF else 0xFF
            }
            addr < 0x8000 -> {
                val bank = effectiveRomBank()
                val off = bank * 0x4000 + (addr - 0x4000)
                if (off < rom.size) rom[off].toInt() and 0xFF else 0xFF
            }
            addr < 0xA000 -> vram[vramBank * 0x2000 + (addr - 0x8000)].toInt() and 0xFF
            addr < 0xC000 -> {
                if (!ramEnabled || extRam.isEmpty()) return 0xFF
                if (mbcType == 3 && mbc3RtcReg in 0x08..0x0C) return 0x00
                if (mbcType == 2) return (extRam[addr and 0x01FF].toInt() and 0x0F) or 0xF0
                val bank = if (mbcType == 1 && mbc1Mode == 0) 0 else ramBank
                val off = (bank * 0x2000 + (addr - 0xA000)) % extRam.size
                extRam[off].toInt() and 0xFF
            }
            addr < 0xD000 -> wram[addr - 0xC000].toInt() and 0xFF
            addr < 0xE000 -> wram[wramBank * 0x1000 + (addr - 0xD000)].toInt() and 0xFF
            addr < 0xFE00 -> read8(addr - 0x2000)
            addr < 0xFEA0 -> oam[addr - 0xFE00].toInt() and 0xFF
            addr < 0xFF00 -> 0xFF
            addr < 0xFF80 -> readIo(addr)
            addr < 0xFFFF -> hram[addr - 0xFF80].toInt() and 0xFF
            else -> ieReg
        }
    }

    private fun write8(addrRaw: Int, valRaw: Int) {
        val addr = addrRaw and 0xFFFF
        val v = valRaw and 0xFF
        when {
            addr < 0x8000 -> writeMbc(addr, v)
            addr < 0xA000 -> vram[vramBank * 0x2000 + (addr - 0x8000)] = v.toByte()
            addr < 0xC000 -> {
                if (!ramEnabled || extRam.isEmpty()) return
                if (mbcType == 3 && mbc3RtcReg in 0x08..0x0C) return
                if (mbcType == 2) {
                    extRam[addr and 0x01FF] = (v and 0x0F).toByte()
                    sramDirty = true
                    return
                }
                val bank = if (mbcType == 1 && mbc1Mode == 0) 0 else ramBank
                val off = (bank * 0x2000 + (addr - 0xA000)) % extRam.size
                extRam[off] = v.toByte()
                sramDirty = true
            }
            addr < 0xD000 -> wram[addr - 0xC000] = v.toByte()
            addr < 0xE000 -> wram[wramBank * 0x1000 + (addr - 0xD000)] = v.toByte()
            addr < 0xFE00 -> write8(addr - 0x2000, v)
            addr < 0xFEA0 -> oam[addr - 0xFE00] = v.toByte()
            addr < 0xFF00 -> Unit
            addr < 0xFF80 -> writeIo(addr, v)
            addr < 0xFFFF -> hram[addr - 0xFF80] = v.toByte()
            else -> ieReg = v
        }
    }

    private fun effectiveRomBank(): Int {
        val raw = when (mbcType) {
            0 -> 1
            1 -> (mbc1HighBits shl 5) or (romBank and 0x1F)
            2 -> (romBank and 0x0F).coerceAtLeast(1)
            3 -> (romBank and 0x7F).coerceAtLeast(1)
            5 -> romBank and 0x1FF
            else -> 1
        }
        return if (mbcType == 5) {
            raw % romBankCount
        } else {
            val m = raw % romBankCount
            if (m == 0 && romBankCount > 1) 1 else m
        }
    }

    private fun writeMbc(addr: Int, v: Int) {
        when (mbcType) {
            0 -> Unit
            1 -> when {
                addr < 0x2000 -> ramEnabled = (v and 0x0F) == 0x0A
                addr < 0x4000 -> romBank = (v and 0x1F).let { if (it == 0) 1 else it }
                addr < 0x6000 -> {
                    mbc1HighBits = v and 0x03
                    ramBank = v and 0x03
                }
                else -> mbc1Mode = v and 0x01
            }
            2 -> if (addr < 0x4000) {
                if ((addr and 0x0100) == 0) ramEnabled = (v and 0x0F) == 0x0A
                else romBank = (v and 0x0F).let { if (it == 0) 1 else it }
            }
            3 -> when {
                addr < 0x2000 -> ramEnabled = (v and 0x0F) == 0x0A
                addr < 0x4000 -> romBank = (v and 0x7F).let { if (it == 0) 1 else it }
                addr < 0x6000 -> {
                    if (v in 0..3) { ramBank = v; mbc3RtcReg = 0 }
                    else if (v in 0x08..0x0C) mbc3RtcReg = v
                }
            }
            5 -> when {
                addr < 0x2000 -> ramEnabled = (v and 0x0F) == 0x0A
                addr < 0x3000 -> romBank = (romBank and 0x100) or v
                addr < 0x4000 -> romBank = (romBank and 0x0FF) or ((v and 0x01) shl 8)
                addr < 0x6000 -> ramBank = v and 0x0F
            }
        }
    }

    private fun readIo(addr: Int): Int {
        return when (addr) {
            0xFF00 -> {
                var out = joypSelect or 0xCF
                val st = joypadState
                if ((joypSelect and 0x10) == 0) {
                    if ((st and BTN_RIGHT) != 0) out = out and 0x01.inv()
                    if ((st and BTN_LEFT) != 0) out = out and 0x02.inv()
                    if ((st and BTN_UP) != 0) out = out and 0x04.inv()
                    if ((st and BTN_DOWN) != 0) out = out and 0x08.inv()
                }
                if ((joypSelect and 0x20) == 0) {
                    if ((st and BTN_A) != 0) out = out and 0x01.inv()
                    if ((st and BTN_B) != 0) out = out and 0x02.inv()
                    if ((st and BTN_SELECT) != 0) out = out and 0x04.inv()
                    if ((st and BTN_START) != 0) out = out and 0x08.inv()
                }
                out
            }
            0xFF04 -> (divCounter ushr 8) and 0xFF
            0xFF05 -> tima
            0xFF06 -> tma
            0xFF07 -> tac or 0xF8
            0xFF0F -> ifReg or 0xE0
            0xFF40 -> lcdc
            0xFF41 -> (stat and 0x78) or 0x80 or (if (ly == lyc) 0x04 else 0) or (ppuMode and 0x03)
            0xFF42 -> scy
            0xFF43 -> scx
            0xFF44 -> ly
            0xFF45 -> lyc
            0xFF47 -> bgp
            0xFF48 -> obp0
            0xFF49 -> obp1
            0xFF4A -> wy
            0xFF4B -> wx
            0xFF4D -> if (isCgb) (if (doubleSpeed) 0x80 else 0) or (key1 and 1) or 0x7E else 0xFF
            0xFF4F -> if (isCgb) vramBank or 0xFE else 0xFF
            0xFF55 -> if (isCgb) (if (hdmaActive) (hdmaLen and 0x7F) else 0xFF) else 0xFF
            0xFF68 -> if (isCgb) bgpi or 0x40 else 0xFF
            0xFF69 -> if (isCgb) bgPalRam[bgpi and 0x3F].toInt() and 0xFF else 0xFF
            0xFF6A -> if (isCgb) obpi or 0x40 else 0xFF
            0xFF6B -> if (isCgb) objPalRam[obpi and 0x3F].toInt() and 0xFF else 0xFF
            0xFF70 -> if (isCgb) wramBank or 0xF8 else 0xFF
            else -> io[addr - 0xFF00].toInt() and 0xFF
        }
    }

    private fun writeIo(addr: Int, v: Int) {
        when (addr) {
            0xFF00 -> joypSelect = v and 0x30
            0xFF04 -> { divCounter = 0; checkTimerFallingEdge() }
            0xFF05 -> tima = v
            0xFF06 -> tma = v
            0xFF07 -> { tac = v and 0x07; checkTimerFallingEdge() }
            0xFF0F -> ifReg = v and 0x1F
            0xFF40 -> {
                val wasOn = (lcdc and 0x80) != 0
                lcdc = v
                val nowOn = (lcdc and 0x80) != 0
                if (wasOn && !nowOn) {
                    ly = 0; ppuMode = 0; ppuDots = 0; windowLine = 0; statIrqLine = false
                } else if (!wasOn && nowOn) {
                    ppuMode = 2; ppuDots = 0; updateStatIrq()
                }
            }
            0xFF41 -> { stat = (stat and 0x07) or (v and 0x78); updateStatIrq() }
            0xFF42 -> scy = v
            0xFF43 -> scx = v
            0xFF45 -> { lyc = v; updateStatIrq() }
            0xFF46 -> {
                val base = v shl 8
                for (i in 0 until 0xA0) oam[i] = read8(base + i).toByte()
            }
            0xFF47 -> bgp = v
            0xFF48 -> obp0 = v
            0xFF49 -> obp1 = v
            0xFF4A -> wy = v
            0xFF4B -> wx = v
            0xFF4D -> if (isCgb) key1 = v and 0x01
            0xFF4F -> if (isCgb) vramBank = v and 0x01
            0xFF51 -> if (isCgb) hdmaSrc = (hdmaSrc and 0x00FF) or (v shl 8)
            0xFF52 -> if (isCgb) hdmaSrc = (hdmaSrc and 0xFF00) or (v and 0xF0)
            0xFF53 -> if (isCgb) hdmaDst = 0x8000 or (hdmaDst and 0x00FF) or ((v and 0x1F) shl 8)
            0xFF54 -> if (isCgb) hdmaDst = (hdmaDst and 0xFF00) or (v and 0xF0)
            0xFF55 -> if (isCgb) startHdma(v)
            0xFF68 -> if (isCgb) bgpi = v and 0xBF
            0xFF69 -> if (isCgb) {
                val idx = bgpi and 0x3F
                bgPalRam[idx] = v.toByte()
                updateCgbColor(bgPalRam, bgPaletteArgb, idx shr 1)
                if ((bgpi and 0x80) != 0) bgpi = 0x80 or ((idx + 1) and 0x3F)
            }
            0xFF6A -> if (isCgb) obpi = v and 0xBF
            0xFF6B -> if (isCgb) {
                val idx = obpi and 0x3F
                objPalRam[idx] = v.toByte()
                updateCgbColor(objPalRam, objPaletteArgb, idx shr 1)
                if ((obpi and 0x80) != 0) obpi = 0x80 or ((idx + 1) and 0x3F)
            }
            0xFF70 -> if (isCgb) wramBank = (v and 0x07).let { if (it == 0) 1 else it }
            else -> {
                io[addr - 0xFF00] = v.toByte()
                if (addr in 0xFF10..0xFF3F) apu.onRegWrite(addr, v, io)
            }
        }
    }

    private fun startHdma(v: Int) {
        if (hdmaActive && (v and 0x80) == 0) {
            hdmaActive = false
            return
        }
        val len = v and 0x7F
        if ((v and 0x80) == 0) {
            val bytes = (len + 1) * 16
            for (i in 0 until bytes) {
                vram[vramBank * 0x2000 + ((hdmaDst + i) and 0x1FFF)] = read8(hdmaSrc + i).toByte()
            }
            hdmaSrc = (hdmaSrc + bytes) and 0xFFFF
            hdmaDst = 0x8000 or ((hdmaDst + bytes) and 0x1FFF)
            hdmaActive = false
        } else {
            hdmaLen = len
            hdmaActive = true
        }
    }

    private fun stepHblankHdma() {
        if (!hdmaActive || !isCgb) return
        for (i in 0 until 16) {
            vram[vramBank * 0x2000 + ((hdmaDst + i) and 0x1FFF)] = read8(hdmaSrc + i).toByte()
        }
        hdmaSrc = (hdmaSrc + 16) and 0xFFFF
        hdmaDst = 0x8000 or ((hdmaDst + 16) and 0x1FFF)
        if (hdmaLen == 0) {
            hdmaActive = false
        } else {
            hdmaLen--
        }
    }

    private fun rebuildCgbPalettes() {
        for (i in 0 until 32) {
            updateCgbColor(bgPalRam, bgPaletteArgb, i)
            updateCgbColor(objPalRam, objPaletteArgb, i)
        }
    }

    private fun updateCgbColor(ram: ByteArray, dst: IntArray, colorIdx: Int) {
        val lo = ram[colorIdx * 2].toInt() and 0xFF
        val hi = ram[colorIdx * 2 + 1].toInt() and 0xFF
        val rgb555 = lo or (hi shl 8)
        val r5 = rgb555 and 0x1F
        val g5 = (rgb555 ushr 5) and 0x1F
        val b5 = (rgb555 ushr 10) and 0x1F
        val r = (r5 shl 3) or (r5 ushr 2)
        val g = (g5 shl 3) or (g5 ushr 2)
        val b = (b5 shl 3) or (b5 ushr 2)
        dst[colorIdx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    // ==================== TIMER ====================

    private fun stepTimer(tCycles: Int) {
        var remaining = tCycles
        while (remaining > 0) {
            val step = min(remaining, 4)
            divCounter = (divCounter + step) and 0xFFFF
            checkTimerFallingEdge()
            remaining -= step
        }
    }

    private fun checkTimerFallingEdge() {
        val bit = if ((tac and 0x04) == 0) {
            false
        } else {
            val mask = when (tac and 0x03) {
                0 -> 1 shl 9
                1 -> 1 shl 3
                2 -> 1 shl 5
                else -> 1 shl 7
            }
            (divCounter and mask) != 0
        }
        if (prevTimerBit && !bit) {
            tima = (tima + 1) and 0xFF
            if (tima == 0) {
                tima = tma
                ifReg = ifReg or 0x04
            }
        }
        prevTimerBit = bit
    }

    // ==================== PPU ====================

    private fun stepPpu(tCycles: Int) {
        if ((lcdc and 0x80) == 0) return
        ppuDots += tCycles
        when (ppuMode) {
            2 -> if (ppuDots >= 80) {
                ppuDots -= 80
                ppuMode = 3
                updateStatIrq()
            }
            3 -> if (ppuDots >= 172) {
                ppuDots -= 172
                renderScanline(ly)
                ppuMode = 0
                stepHblankHdma()
                updateStatIrq()
            }
            0 -> if (ppuDots >= 204) {
                ppuDots -= 204
                ly++
                if (ly == 144) {
                    ppuMode = 1
                    ifReg = ifReg or 0x01
                } else {
                    ppuMode = 2
                }
                updateStatIrq()
            }
            1 -> if (ppuDots >= 456) {
                ppuDots -= 456
                ly++
                if (ly > 153) {
                    ly = 0
                    windowLine = 0
                    ppuMode = 2
                }
                updateStatIrq()
            }
        }
    }

    private fun updateStatIrq() {
        val lycMatch = (ly == lyc)
        val line = ((stat and 0x40) != 0 && lycMatch) ||
            ((stat and 0x20) != 0 && ppuMode == 2) ||
            ((stat and 0x10) != 0 && ppuMode == 1) ||
            ((stat and 0x08) != 0 && ppuMode == 0)
        if (line && !statIrqLine) {
            ifReg = ifReg or 0x02
        }
        statIrqLine = line
    }

    private fun renderScanline(y: Int) {
        if (y !in 0 until SCREEN_H) return
        val rowOff = y * SCREEN_W
        val bgEnabled = isCgb || (lcdc and 0x01) != 0
        val winEnabled = (lcdc and 0x20) != 0 && y >= wy && wx <= 166
        val bgMapBase = if ((lcdc and 0x08) != 0) 0x1C00 else 0x1800
        val winMapBase = if ((lcdc and 0x40) != 0) 0x1C00 else 0x1800
        val signedTile = (lcdc and 0x10) == 0
        val winX = wx - 7
        var drewWindow = false

        for (x in 0 until SCREEN_W) {
            val useWin = winEnabled && x >= winX
            if (!bgEnabled && !useWin) {
                scanlineColorIdx[x] = 0
                scanlineBgPrio[x] = false
                framebuffer[rowOff + x] = if (isCgb) bgPaletteArgb[0] else dmgColors[0]
                continue
            }
            val mapBase: Int
            val tx: Int
            val ty: Int
            if (useWin) {
                drewWindow = true
                mapBase = winMapBase
                tx = (x - winX) and 0xFF
                ty = windowLine and 0xFF
            } else {
                mapBase = bgMapBase
                tx = (x + scx) and 0xFF
                ty = (y + scy) and 0xFF
            }
            val tileCol = tx ushr 3
            val tileRow = ty ushr 3
            val mapIdx = mapBase + tileRow * 32 + tileCol
            val tileNum = vram[mapIdx].toInt() and 0xFF
            val attr = if (isCgb) (vram[0x2000 + mapIdx].toInt() and 0xFF) else 0
            val tileBank = if (isCgb && (attr and 0x08) != 0) 0x2000 else 0
            val xFlip = (attr and 0x20) != 0
            val yFlip = (attr and 0x40) != 0
            val bgPrio = isCgb && (attr and 0x80) != 0
            val palNum = attr and 0x07

            val signedIdx = if (signedTile) 0x1000 + (tileNum.toByte().toInt() * 16) else tileNum * 16
            val py = if (yFlip) 7 - (ty and 7) else (ty and 7)
            val px = if (xFlip) (tx and 7) else 7 - (tx and 7)
            val tileAddr = tileBank + signedIdx + py * 2
            val lo = vram[tileAddr].toInt() and 0xFF
            val hi = vram[tileAddr + 1].toInt() and 0xFF
            val colIdx = (((hi ushr px) and 1) shl 1) or ((lo ushr px) and 1)

            scanlineColorIdx[x] = colIdx
            scanlineBgPrio[x] = bgPrio
            framebuffer[rowOff + x] = if (isCgb) {
                bgPaletteArgb[palNum * 4 + colIdx]
            } else {
                dmgColors[(bgp ushr (colIdx * 2)) and 0x03]
            }
        }
        if (drewWindow) windowLine++

        if ((lcdc and 0x02) != 0) {
            renderSprites(y, rowOff)
        }
    }

    private fun renderSprites(y: Int, rowOff: Int) {
        val spriteH = if ((lcdc and 0x04) != 0) 16 else 8
        val spriteIndices = IntArray(10)
        val spriteXs = IntArray(10)
        var count = 0

        for (i in 0 until 40) {
            val base = i * 4
            val sy = (oam[base].toInt() and 0xFF) - 16
            if (y >= sy && y < sy + spriteH) {
                spriteIndices[count] = i
                spriteXs[count] = (oam[base + 1].toInt() and 0xFF) - 8
                count++
                if (count == 10) break
            }
        }
        if (count == 0) return

        val order = (0 until count).sortedWith { aIdx, bIdx ->
            if (isCgb) {
                spriteIndices[bIdx].compareTo(spriteIndices[aIdx])
            } else {
                val cmpX = spriteXs[bIdx].compareTo(spriteXs[aIdx])
                if (cmpX != 0) cmpX else spriteIndices[bIdx].compareTo(spriteIndices[aIdx])
            }
        }

        val masterBgPriority = !isCgb || (lcdc and 0x01) != 0
        for (idx in order) {
            val base = spriteIndices[idx] * 4
            val sy = (oam[base].toInt() and 0xFF) - 16
            val sx = (oam[base + 1].toInt() and 0xFF) - 8
            var tile = oam[base + 2].toInt() and 0xFF
            if (spriteH == 16) tile = tile and 0xFE
            val attr = oam[base + 3].toInt() and 0xFF
            val behindBg = (attr and 0x80) != 0
            val yFlip = (attr and 0x40) != 0
            val xFlip = (attr and 0x20) != 0
            val tileBank = if (isCgb && (attr and 0x08) != 0) 0x2000 else 0
            val dmgPal = if ((attr and 0x10) != 0) obp1 else obp0
            val cgbPal = attr and 0x07

            val py = if (yFlip) spriteH - 1 - (y - sy) else (y - sy)
            val tileAddr = tileBank + tile * 16 + py * 2
            val lo = vram[tileAddr].toInt() and 0xFF
            val hi = vram[tileAddr + 1].toInt() and 0xFF

            for (dx in 0 until 8) {
                val pxScreen = sx + dx
                if (pxScreen !in 0 until SCREEN_W) continue
                val bit = if (xFlip) dx else 7 - dx
                val colIdx = (((hi ushr bit) and 1) shl 1) or ((lo ushr bit) and 1)
                if (colIdx == 0) continue

                if (masterBgPriority && (behindBg || scanlineBgPrio[pxScreen]) && scanlineColorIdx[pxScreen] != 0) {
                    continue
                }
                framebuffer[rowOff + pxScreen] = if (isCgb) {
                    objPaletteArgb[cgbPal * 4 + colIdx]
                } else {
                    dmgColors[(dmgPal ushr (colIdx * 2)) and 0x03]
                }
            }
        }
    }

    // ==================== SM83 CPU ====================

    private fun flagZ() = (f and FLAG_Z) != 0
    private fun flagN() = (f and FLAG_N) != 0
    private fun flagH() = (f and FLAG_H) != 0
    private fun flagC() = (f and FLAG_C) != 0

    private fun setFlags(z: Boolean, n: Boolean, h: Boolean, c: Boolean) {
        f = (if (z) FLAG_Z else 0) or
            (if (n) FLAG_N else 0) or
            (if (h) FLAG_H else 0) or
            (if (c) FLAG_C else 0)
    }

    private fun bc() = (b shl 8) or c
    private fun de() = (d shl 8) or e
    private fun hl() = (h shl 8) or l
    private fun setBC(v: Int) { b = (v ushr 8) and 0xFF; c = v and 0xFF }
    private fun setDE(v: Int) { d = (v ushr 8) and 0xFF; e = v and 0xFF }
    private fun setHL(v: Int) { h = (v ushr 8) and 0xFF; l = v and 0xFF }

    private fun imm8(): Int {
        val v = read8(pc)
        pc = (pc + 1) and 0xFFFF
        return v
    }

    private fun imm16(): Int {
        val lo = imm8()
        val hi = imm8()
        return lo or (hi shl 8)
    }

    private fun push16(v: Int) {
        sp = (sp - 1) and 0xFFFF; write8(sp, (v ushr 8) and 0xFF)
        sp = (sp - 1) and 0xFFFF; write8(sp, v and 0xFF)
    }

    private fun pop16(): Int {
        val lo = read8(sp); sp = (sp + 1) and 0xFFFF
        val hi = read8(sp); sp = (sp + 1) and 0xFFFF
        return lo or (hi shl 8)
    }

    private fun stepCpuAndInterrupts(): Int {
        val pending = ifReg and ieReg and 0x1F
        if (halted) {
            if (pending != 0) halted = false
            else return 4
        }
        if (ime && pending != 0) {
            ime = false
            imePending = false
            val bit = when {
                (pending and 0x01) != 0 -> 0
                (pending and 0x02) != 0 -> 1
                (pending and 0x04) != 0 -> 2
                (pending and 0x08) != 0 -> 3
                else -> 4
            }
            ifReg = ifReg and (1 shl bit).inv()
            push16(pc)
            pc = 0x40 + bit * 8
            return 20
        }

        val enableImeAfter = imePending
        imePending = false

        val op = read8(pc)
        if (haltBug) {
            haltBug = false
        } else {
            pc = (pc + 1) and 0xFFFF
        }
        val cycles = execOpcode(op)
        if (enableImeAfter) ime = true
        return cycles
    }

    private fun readReg8(idx: Int): Int = when (idx) {
        0 -> b; 1 -> c; 2 -> d; 3 -> e; 4 -> h; 5 -> l; 6 -> read8(hl()); else -> a
    }

    private fun writeReg8(idx: Int, v: Int) {
        val m = v and 0xFF
        when (idx) {
            0 -> b = m; 1 -> c = m; 2 -> d = m; 3 -> e = m
            4 -> h = m; 5 -> l = m; 6 -> write8(hl(), m); else -> a = m
        }
    }

    private fun inc8(v: Int): Int {
        val r = (v + 1) and 0xFF
        setFlags(r == 0, false, (v and 0x0F) == 0x0F, flagC())
        return r
    }

    private fun dec8(v: Int): Int {
        val r = (v - 1) and 0xFF
        setFlags(r == 0, true, (v and 0x0F) == 0x00, flagC())
        return r
    }

    private fun aluAdd(v: Int, carry: Int) {
        val res = a + v + carry
        val hFlag = ((a and 0x0F) + (v and 0x0F) + carry) > 0x0F
        a = res and 0xFF
        setFlags(a == 0, false, hFlag, res > 0xFF)
    }

    private fun aluSub(v: Int, carry: Int) {
        val res = a - v - carry
        val hFlag = ((a and 0x0F) - (v and 0x0F) - carry) < 0
        a = res and 0xFF
        setFlags(a == 0, true, hFlag, res < 0)
    }

    private fun aluCp(v: Int) {
        val res = a - v
        setFlags((res and 0xFF) == 0, true, ((a and 0x0F) - (v and 0x0F)) < 0, res < 0)
    }

    private fun addHL(v: Int) {
        val cur = hl()
        val res = cur + v
        val hFlag = ((cur and 0x0FFF) + (v and 0x0FFF)) > 0x0FFF
        setHL(res and 0xFFFF)
        setFlags(flagZ(), false, hFlag, res > 0xFFFF)
    }

    private fun execAlu(opIdx: Int, v: Int) {
        when (opIdx) {
            0 -> aluAdd(v, 0)
            1 -> aluAdd(v, if (flagC()) 1 else 0)
            2 -> aluSub(v, 0)
            3 -> aluSub(v, if (flagC()) 1 else 0)
            4 -> { a = a and v; setFlags(a == 0, false, true, false) }
            5 -> { a = a xor v; setFlags(a == 0, false, false, false) }
            6 -> { a = a or v; setFlags(a == 0, false, false, false) }
            else -> aluCp(v)
        }
    }

    private fun execOpcode(op: Int): Int {
        if (op in 0x40..0x7F) {
            if (op == 0x76) {
                if (!ime && (ifReg and ieReg and 0x1F) != 0) haltBug = true
                else halted = true
                return 4
            }
            val dst = (op ushr 3) and 7
            val src = op and 7
            writeReg8(dst, readReg8(src))
            return if (dst == 6 || src == 6) 8 else 4
        }
        if (op in 0x80..0xBF) {
            val src = op and 7
            execAlu((op ushr 3) and 7, readReg8(src))
            return if (src == 6) 8 else 4
        }

        return when (op) {
            0x00 -> 4
            0x01 -> { setBC(imm16()); 12 }
            0x02 -> { write8(bc(), a); 8 }
            0x03 -> { setBC((bc() + 1) and 0xFFFF); 8 }
            0x04 -> { b = inc8(b); 4 }
            0x05 -> { b = dec8(b); 4 }
            0x06 -> { b = imm8(); 8 }
            0x07 -> { val cBit = (a ushr 7) and 1; a = ((a shl 1) or cBit) and 0xFF; setFlags(false, false, false, cBit != 0); 4 }
            0x08 -> { val ad = imm16(); write8(ad, sp and 0xFF); write8(ad + 1, (sp ushr 8) and 0xFF); 20 }
            0x09 -> { addHL(bc()); 8 }
            0x0A -> { a = read8(bc()); 8 }
            0x0B -> { setBC((bc() - 1) and 0xFFFF); 8 }
            0x0C -> { c = inc8(c); 4 }
            0x0D -> { c = dec8(c); 4 }
            0x0E -> { c = imm8(); 8 }
            0x0F -> { val cBit = a and 1; a = ((a ushr 1) or (cBit shl 7)) and 0xFF; setFlags(false, false, false, cBit != 0); 4 }

            0x10 -> {
                imm8()
                if (isCgb && (key1 and 1) != 0) {
                    doubleSpeed = !doubleSpeed
                    key1 = 0
                }
                4
            }
            0x11 -> { setDE(imm16()); 12 }
            0x12 -> { write8(de(), a); 8 }
            0x13 -> { setDE((de() + 1) and 0xFFFF); 8 }
            0x14 -> { d = inc8(d); 4 }
            0x15 -> { d = dec8(d); 4 }
            0x16 -> { d = imm8(); 8 }
            0x17 -> { val oldC = if (flagC()) 1 else 0; val cBit = (a ushr 7) and 1; a = ((a shl 1) or oldC) and 0xFF; setFlags(false, false, false, cBit != 0); 4 }
            0x18 -> { val rel = imm8().toByte().toInt(); pc = (pc + rel) and 0xFFFF; 12 }
            0x19 -> { addHL(de()); 8 }
            0x1A -> { a = read8(de()); 8 }
            0x1B -> { setDE((de() - 1) and 0xFFFF); 8 }
            0x1C -> { e = inc8(e); 4 }
            0x1D -> { e = dec8(e); 4 }
            0x1E -> { e = imm8(); 8 }
            0x1F -> { val oldC = if (flagC()) 0x80 else 0; val cBit = a and 1; a = ((a ushr 1) or oldC) and 0xFF; setFlags(false, false, false, cBit != 0); 4 }

            0x20 -> { val rel = imm8().toByte().toInt(); if (!flagZ()) { pc = (pc + rel) and 0xFFFF; 12 } else 8 }
            0x21 -> { setHL(imm16()); 12 }
            0x22 -> { val ad = hl(); write8(ad, a); setHL((ad + 1) and 0xFFFF); 8 }
            0x23 -> { setHL((hl() + 1) and 0xFFFF); 8 }
            0x24 -> { h = inc8(h); 4 }
            0x25 -> { h = dec8(h); 4 }
            0x26 -> { h = imm8(); 8 }
            0x27 -> {
                var corr = 0
                var cFlag = flagC()
                if (!flagN()) {
                    if (flagH() || (a and 0x0F) > 0x09) corr = corr or 0x06
                    if (cFlag || a > 0x99) { corr = corr or 0x60; cFlag = true }
                    a = (a + corr) and 0xFF
                } else {
                    if (flagH()) corr = corr or 0x06
                    if (cFlag) corr = corr or 0x60
                    a = (a - corr) and 0xFF
                }
                setFlags(a == 0, flagN(), false, cFlag)
                4
            }
            0x28 -> { val rel = imm8().toByte().toInt(); if (flagZ()) { pc = (pc + rel) and 0xFFFF; 12 } else 8 }
            0x29 -> { addHL(hl()); 8 }
            0x2A -> { val ad = hl(); a = read8(ad); setHL((ad + 1) and 0xFFFF); 8 }
            0x2B -> { setHL((hl() - 1) and 0xFFFF); 8 }
            0x2C -> { l = inc8(l); 4 }
            0x2D -> { l = dec8(l); 4 }
            0x2E -> { l = imm8(); 8 }
            0x2F -> { a = a xor 0xFF; setFlags(flagZ(), true, true, flagC()); 4 }

            0x30 -> { val rel = imm8().toByte().toInt(); if (!flagC()) { pc = (pc + rel) and 0xFFFF; 12 } else 8 }
            0x31 -> { sp = imm16(); 12 }
            0x32 -> { val ad = hl(); write8(ad, a); setHL((ad - 1) and 0xFFFF); 8 }
            0x33 -> { sp = (sp + 1) and 0xFFFF; 8 }
            0x34 -> { val ad = hl(); write8(ad, inc8(read8(ad))); 12 }
            0x35 -> { val ad = hl(); write8(ad, dec8(read8(ad))); 12 }
            0x36 -> { write8(hl(), imm8()); 12 }
            0x37 -> { setFlags(flagZ(), false, false, true); 4 }
            0x38 -> { val rel = imm8().toByte().toInt(); if (flagC()) { pc = (pc + rel) and 0xFFFF; 12 } else 8 }
            0x39 -> { addHL(sp); 8 }
            0x3A -> { val ad = hl(); a = read8(ad); setHL((ad - 1) and 0xFFFF); 8 }
            0x3B -> { sp = (sp - 1) and 0xFFFF; 8 }
            0x3C -> { a = inc8(a); 4 }
            0x3D -> { a = dec8(a); 4 }
            0x3E -> { a = imm8(); 8 }
            0x3F -> { setFlags(flagZ(), false, false, !flagC()); 4 }

            0xC0 -> if (!flagZ()) { pc = pop16(); 20 } else 8
            0xC1 -> { setBC(pop16()); 12 }
            0xC2 -> { val ad = imm16(); if (!flagZ()) { pc = ad; 16 } else 12 }
            0xC3 -> { pc = imm16(); 16 }
            0xC4 -> { val ad = imm16(); if (!flagZ()) { push16(pc); pc = ad; 24 } else 12 }
            0xC5 -> { push16(bc()); 16 }
            0xC6 -> { aluAdd(imm8(), 0); 8 }
            0xC7 -> { push16(pc); pc = 0x00; 16 }
            0xC8 -> if (flagZ()) { pc = pop16(); 20 } else 8
            0xC9 -> { pc = pop16(); 16 }
            0xCA -> { val ad = imm16(); if (flagZ()) { pc = ad; 16 } else 12 }
            0xCB -> execCb(imm8())
            0xCC -> { val ad = imm16(); if (flagZ()) { push16(pc); pc = ad; 24 } else 12 }
            0xCD -> { val ad = imm16(); push16(pc); pc = ad; 24 }
            0xCE -> { aluAdd(imm8(), if (flagC()) 1 else 0); 8 }
            0xCF -> { push16(pc); pc = 0x08; 16 }

            0xD0 -> if (!flagC()) { pc = pop16(); 20 } else 8
            0xD1 -> { setDE(pop16()); 12 }
            0xD2 -> { val ad = imm16(); if (!flagC()) { pc = ad; 16 } else 12 }
            0xD4 -> { val ad = imm16(); if (!flagC()) { push16(pc); pc = ad; 24 } else 12 }
            0xD5 -> { push16(de()); 16 }
            0xD6 -> { aluSub(imm8(), 0); 8 }
            0xD7 -> { push16(pc); pc = 0x10; 16 }
            0xD8 -> if (flagC()) { pc = pop16(); 20 } else 8
            0xD9 -> { pc = pop16(); ime = true; 16 }
            0xDA -> { val ad = imm16(); if (flagC()) { pc = ad; 16 } else 12 }
            0xDC -> { val ad = imm16(); if (flagC()) { push16(pc); pc = ad; 24 } else 12 }
            0xDE -> { aluSub(imm8(), if (flagC()) 1 else 0); 8 }
            0xDF -> { push16(pc); pc = 0x18; 16 }

            0xE0 -> { write8(0xFF00 + imm8(), a); 12 }
            0xE1 -> { setHL(pop16()); 12 }
            0xE2 -> { write8(0xFF00 + c, a); 8 }
            0xE5 -> { push16(hl()); 16 }
            0xE6 -> { a = a and imm8(); setFlags(a == 0, false, true, false); 8 }
            0xE7 -> { push16(pc); pc = 0x20; 16 }
            0xE8 -> {
                val rel = imm8().toByte().toInt()
                val hFlag = ((sp and 0x0F) + (rel and 0x0F)) > 0x0F
                val cFlag = ((sp and 0xFF) + (rel and 0xFF)) > 0xFF
                sp = (sp + rel) and 0xFFFF
                setFlags(false, false, hFlag, cFlag)
                16
            }
            0xE9 -> { pc = hl(); 4 }
            0xEA -> { write8(imm16(), a); 16 }
            0xEE -> { a = a xor imm8(); setFlags(a == 0, false, false, false); 8 }
            0xEF -> { push16(pc); pc = 0x28; 16 }

            0xF0 -> { a = read8(0xFF00 + imm8()); 12 }
            0xF1 -> { val af = pop16(); a = (af ushr 8) and 0xFF; f = af and 0xF0; 12 }
            0xF2 -> { a = read8(0xFF00 + c); 8 }
            0xF3 -> { ime = false; imePending = false; 4 }
            0xF5 -> { push16((a shl 8) or (f and 0xF0)); 16 }
            0xF6 -> { a = a or imm8(); setFlags(a == 0, false, false, false); 8 }
            0xF7 -> { push16(pc); pc = 0x30; 16 }
            0xF8 -> {
                val rel = imm8().toByte().toInt()
                val hFlag = ((sp and 0x0F) + (rel and 0x0F)) > 0x0F
                val cFlag = ((sp and 0xFF) + (rel and 0xFF)) > 0xFF
                setHL((sp + rel) and 0xFFFF)
                setFlags(false, false, hFlag, cFlag)
                12
            }
            0xF9 -> { sp = hl(); 8 }
            0xFA -> { a = read8(imm16()); 16 }
            0xFB -> { imePending = true; 4 }
            0xFE -> { aluCp(imm8()); 8 }
            0xFF -> { push16(pc); pc = 0x38; 16 }
            else -> 4
        }
    }

    private fun execCb(cb: Int): Int {
        val x = (cb ushr 6) and 3
        val y = (cb ushr 3) and 7
        val z = cb and 7
        val v = readReg8(z)
        return when (x) {
            0 -> {
                val res: Int
                val cOut: Boolean
                when (y) {
                    0 -> { cOut = (v and 0x80) != 0; res = ((v shl 1) or (if (cOut) 1 else 0)) and 0xFF }
                    1 -> { cOut = (v and 0x01) != 0; res = ((v ushr 1) or (if (cOut) 0x80 else 0)) and 0xFF }
                    2 -> { cOut = (v and 0x80) != 0; res = ((v shl 1) or (if (flagC()) 1 else 0)) and 0xFF }
                    3 -> { cOut = (v and 0x01) != 0; res = ((v ushr 1) or (if (flagC()) 0x80 else 0)) and 0xFF }
                    4 -> { cOut = (v and 0x80) != 0; res = (v shl 1) and 0xFF }
                    5 -> { cOut = (v and 0x01) != 0; res = ((v ushr 1) or (v and 0x80)) and 0xFF }
                    6 -> { cOut = false; res = ((v and 0x0F) shl 4) or ((v and 0xF0) ushr 4) }
                    else -> { cOut = (v and 0x01) != 0; res = (v ushr 1) and 0xFF }
                }
                setFlags(res == 0, false, false, cOut)
                writeReg8(z, res)
                if (z == 6) 16 else 8
            }
            1 -> {
                setFlags((v and (1 shl y)) == 0, false, true, flagC())
                if (z == 6) 12 else 8
            }
            2 -> {
                writeReg8(z, v and (1 shl y).inv())
                if (z == 6) 16 else 8
            }
            else -> {
                writeReg8(z, v or (1 shl y))
                if (z == 6) 16 else 8
            }
        }
    }
}

private class GameBoyApu {
    @Volatile
    var muted: Boolean = false
        private set

    @Volatile
    private var suspended: Boolean = false

    fun setMuted(m: Boolean) {
        muted = m
        // Vider ce qui est déjà dans le tampon, sinon le son continue après la coupure.
        runCatching {
            if (m) {
                audioTrack?.pause()
                audioTrack?.flush()
            } else if (!suspended) {
                audioTrack?.play()
            }
            Unit
        }
        pcmPos = 0
    }

    fun suspend() {
        suspended = true
        pcmPos = 0
        runCatching { audioTrack?.pause(); audioTrack?.flush() }
    }

    fun resume() {
        suspended = false
        if (!muted) runCatching { audioTrack?.play() }
    }

    private val sampleRate = 22050
    private val cyclesPerSample = 4194304.0 / sampleRate
    private var cycleAccum = 0.0
    private val pcmBuf = ShortArray(512)
    private var pcmPos = 0
    private var audioTrack: AudioTrack? = null

    private var ch1Phase = 0.0
    private var ch2Phase = 0.0
    private var ch3Phase = 0.0
    private var ch4Accum = 0.0
    private var lfsr = 0x7FFF

    private val dutyPatterns = arrayOf(
        booleanArrayOf(false, false, false, false, false, false, false, true),
        booleanArrayOf(true, false, false, false, false, false, false, true),
        booleanArrayOf(true, false, false, false, false, true, true, true),
        booleanArrayOf(false, true, true, true, true, true, true, false)
    )

    private var ch1On = false; private var ch1Freq = 0; private var ch1Vol = 0; private var ch1Duty = 2
    private var ch2On = false; private var ch2Freq = 0; private var ch2Vol = 0; private var ch2Duty = 2
    private var ch3On = false; private var ch3Freq = 0; private var ch3VolShift = 4
    private var ch4On = false; private var ch4Vol = 0; private var ch4ClockHz = 1000.0

    // NR50 (volume maître) et NR51 (routage gauche/droite) : c'est par là que
    // les jeux coupent le son en pause (Tetris met le routage ou le volume à 0).
    private var masterVol = 7
    private var panning = 0xFF
    private fun routed(ch: Int): Boolean {
        val left = 0x10 shl (ch - 1)
        val right = 0x01 shl (ch - 1)
        return panning and (left or right) != 0
    }

    // Compteurs de longueur et enveloppes : sans eux, une note déclenchée
    // sonne indéfiniment, y compris pendant la pause du jeu.
    private var len1 = 0; private var len2 = 0; private var len3 = 0; private var len4 = 0
    private var lenOn1 = false; private var lenOn2 = false; private var lenOn3 = false; private var lenOn4 = false
    private var envPeriod1 = 0; private var envUp1 = false; private var envTimer1 = 0
    private var envPeriod2 = 0; private var envUp2 = false; private var envTimer2 = 0
    private var envPeriod4 = 0; private var envUp4 = false; private var envTimer4 = 0
    private var frameSeqCycles = 0
    private var frameSeqStep = 0

    private fun clockLength() {
        if (lenOn1 && len1 > 0 && --len1 == 0) ch1On = false
        if (lenOn2 && len2 > 0 && --len2 == 0) ch2On = false
        if (lenOn3 && len3 > 0 && --len3 == 0) ch3On = false
        if (lenOn4 && len4 > 0 && --len4 == 0) ch4On = false
    }

    private fun clockEnvelope() {
        if (envPeriod1 > 0 && --envTimer1 <= 0) {
            envTimer1 = envPeriod1
            ch1Vol = if (envUp1) minOf(15, ch1Vol + 1) else maxOf(0, ch1Vol - 1)
            if (ch1Vol == 0 && !envUp1) ch1On = false
        }
        if (envPeriod2 > 0 && --envTimer2 <= 0) {
            envTimer2 = envPeriod2
            ch2Vol = if (envUp2) minOf(15, ch2Vol + 1) else maxOf(0, ch2Vol - 1)
            if (ch2Vol == 0 && !envUp2) ch2On = false
        }
        if (envPeriod4 > 0 && --envTimer4 <= 0) {
            envTimer4 = envPeriod4
            ch4Vol = if (envUp4) minOf(15, ch4Vol + 1) else maxOf(0, ch4Vol - 1)
            if (ch4Vol == 0 && !envUp4) ch4On = false
        }
    }

    private fun ensureTrack(): AudioTrack? {
        audioTrack?.let { return it }
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also {
                    it.play()
                    audioTrack = it
                }
        } catch (_: Exception) {
            null
        }
    }

    fun reset() {
        ch1On = false; ch2On = false; ch3On = false; ch4On = false
        ch1Vol = 0; ch2Vol = 0; ch4Vol = 0; pcmPos = 0
        // NR50/NR51 gardent leurs valeurs : un jeu qui ne les réécrit pas après
        // un reset ne doit pas rester muet (le silence NR26 est géré dans step).
        runCatching { audioTrack?.pause(); audioTrack?.flush() }
        if (!muted && !suspended) runCatching { audioTrack?.play() }
    }

    fun onRegWrite(addr: Int, v: Int, io: ByteArray) {
        when (addr) {
            0xFF11 -> { ch1Duty = (v ushr 6) and 3; len1 = 64 - (v and 0x3F) }
            0xFF12 -> {
                ch1Vol = (v ushr 4) and 0x0F; envUp1 = v and 0x08 != 0; envPeriod1 = v and 0x07
                if (v and 0xF8 == 0) ch1On = false
            }
            0xFF13, 0xFF14 -> {
                ch1Freq = (io[0x13].toInt() and 0xFF) or ((io[0x14].toInt() and 0x07) shl 8)
                if (addr == 0xFF14) {
                    lenOn1 = v and 0x40 != 0
                    if (v and 0x80 != 0) {
                        ch1Vol = ((io[0x12].toInt() and 0xFF) ushr 4) and 0x0F
                        envTimer1 = envPeriod1
                        if (len1 == 0) len1 = 64
                        ch1On = io[0x12].toInt() and 0xF8 != 0
                    }
                }
            }
            0xFF16 -> { ch2Duty = (v ushr 6) and 3; len2 = 64 - (v and 0x3F) }
            0xFF17 -> {
                ch2Vol = (v ushr 4) and 0x0F; envUp2 = v and 0x08 != 0; envPeriod2 = v and 0x07
                if (v and 0xF8 == 0) ch2On = false
            }
            0xFF18, 0xFF19 -> {
                ch2Freq = (io[0x18].toInt() and 0xFF) or ((io[0x19].toInt() and 0x07) shl 8)
                if (addr == 0xFF19) {
                    lenOn2 = v and 0x40 != 0
                    if (v and 0x80 != 0) {
                        ch2Vol = ((io[0x17].toInt() and 0xFF) ushr 4) and 0x0F
                        envTimer2 = envPeriod2
                        if (len2 == 0) len2 = 64
                        ch2On = io[0x17].toInt() and 0xF8 != 0
                    }
                }
            }
            0xFF1A -> if ((v and 0x80) == 0) ch3On = false
            0xFF1B -> len3 = 256 - v
            0xFF1C -> ch3VolShift = when ((v ushr 5) and 3) { 1 -> 0; 2 -> 1; 3 -> 2; else -> 4 }
            0xFF1D, 0xFF1E -> {
                ch3Freq = (io[0x1D].toInt() and 0xFF) or ((io[0x1E].toInt() and 0x07) shl 8)
                if (addr == 0xFF1E) {
                    lenOn3 = v and 0x40 != 0
                    if (v and 0x80 != 0 && io[0x1A].toInt() and 0x80 != 0) {
                        if (len3 == 0) len3 = 256
                        ch3On = true
                    }
                }
            }
            0xFF20 -> len4 = 64 - (v and 0x3F)
            0xFF21 -> {
                ch4Vol = (v ushr 4) and 0x0F; envUp4 = v and 0x08 != 0; envPeriod4 = v and 0x07
                if (v and 0xF8 == 0) ch4On = false
            }
            0xFF22 -> {
                val shift = (v ushr 4) and 0x0F
                val divCode = v and 0x07
                val div = if (divCode == 0) 0.5 else divCode.toDouble()
                ch4ClockHz = (524288.0 / div) / (1 shl (shift + 1))
            }
            0xFF23 -> {
                lenOn4 = v and 0x40 != 0
                if (v and 0x80 != 0) {
                    ch4Vol = ((io[0x21].toInt() and 0xFF) ushr 4) and 0x0F
                    envTimer4 = envPeriod4
                    if (len4 == 0) len4 = 64
                    ch4On = io[0x21].toInt() and 0xF8 != 0
                    lfsr = 0x7FFF
                }
            }
            0xFF24 -> masterVol = maxOf((v ushr 4) and 0x07, v and 0x07)
            0xFF25 -> panning = v
            0xFF26 -> if ((v and 0x80) == 0) reset()
        }
    }

    fun step(tCycles: Int, io: ByteArray) {
        if (suspended) return
        // Séquenceur 512 Hz : longueur à 256 Hz, enveloppes à 64 Hz.
        frameSeqCycles += tCycles
        while (frameSeqCycles >= 8192) {
            frameSeqCycles -= 8192
            frameSeqStep = (frameSeqStep + 1) and 7
            if (frameSeqStep % 2 == 0) clockLength()
            if (frameSeqStep == 7) clockEnvelope()
        }
        if (muted || (io[0x26].toInt() and 0x80) == 0 || masterVol == 0) return
        cycleAccum += tCycles
        while (cycleAccum >= cyclesPerSample) {
            cycleAccum -= cyclesPerSample
            var mix = 0.0

            if (ch1On && routed(1) && ch1Vol > 0 && ch1Freq < 2048) {
                val hz = 131072.0 / (2048 - ch1Freq)
                ch1Phase = (ch1Phase + hz / sampleRate) % 1.0
                val hi = dutyPatterns[ch1Duty][(ch1Phase * 8.0).toInt().coerceIn(0, 7)]
                mix += (if (hi) 1.0 else -1.0) * (ch1Vol / 15.0) * 0.25
            }
            if (ch2On && routed(2) && ch2Vol > 0 && ch2Freq < 2048) {
                val hz = 131072.0 / (2048 - ch2Freq)
                ch2Phase = (ch2Phase + hz / sampleRate) % 1.0
                val hi = dutyPatterns[ch2Duty][(ch2Phase * 8.0).toInt().coerceIn(0, 7)]
                mix += (if (hi) 1.0 else -1.0) * (ch2Vol / 15.0) * 0.25
            }
            if (ch3On && routed(3) && ch3VolShift < 4 && ch3Freq < 2048) {
                val hz = 65536.0 / (2048 - ch3Freq)
                ch3Phase = (ch3Phase + hz / sampleRate) % 1.0
                val step = (ch3Phase * 32.0).toInt().coerceIn(0, 31)
                val b = io[0x30 + (step ushr 1)].toInt() and 0xFF
                val nibble = if ((step and 1) == 0) (b ushr 4) else (b and 0x0F)
                val sample = ((nibble ushr ch3VolShift) - (8 ushr ch3VolShift)) / 8.0
                mix += sample * 0.28
            }
            if (ch4On && routed(4) && ch4Vol > 0) {
                ch4Accum += ch4ClockHz / sampleRate
                while (ch4Accum >= 1.0) {
                    ch4Accum -= 1.0
                    val xorBit = (lfsr and 1) xor ((lfsr ushr 1) and 1)
                    lfsr = (lfsr ushr 1) or (xorBit shl 14)
                }
                mix += (if ((lfsr and 1) == 0) 1.0 else -1.0) * (ch4Vol / 15.0) * 0.16
            }

            pcmBuf[pcmPos++] = (mix * (masterVol / 7.0)).coerceIn(-1.0, 1.0).let { (it * 20000.0).toInt().toShort() }
            if (pcmPos == pcmBuf.size) {
                pcmPos = 0
                try {
                    ensureTrack()?.write(pcmBuf, 0, pcmBuf.size, AudioTrack.WRITE_NON_BLOCKING)
                } catch (_: Exception) {}
            }
        }
    }

    fun release() {
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
    }
}

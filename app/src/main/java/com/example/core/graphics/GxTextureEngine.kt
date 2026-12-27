package com.example.core.graphics

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.disc.FormatUtils

enum class GxTextureFormat(val code: Int, val label: String, val bitsPerPixel: Int) {
    I4(0x00, "I4 (Intensidad 4-bit)", 4),
    I8(0x01, "I8 (Intensidad 8-bit)", 8),
    IA4(0x02, "IA4 (Int+Alpha 8-bit)", 8),
    IA8(0x03, "IA8 (Int+Alpha 16-bit)", 16),
    RGB565(0x04, "RGB565 (16-bit)", 16),
    RGB5A3(0x05, "RGB5A3 (16-bit Alpha)", 16),
    RGBA8(0x06, "RGBA8 (32-bit GX)", 32),
    CI4(0x08, "CI4 (Paleta 16 col.)", 4),
    CI8(0x09, "CI8 (Paleta 256 col.)", 8),
    CI14X2(0x0A, "CI14X2 (Paleta 16k)", 16),
    CMPR(0x0E, "CMPR (S3TC/DXT1)", 4),
    UNKNOWN(-1, "Desconocido", 0);

    companion object {
        fun fromCode(code: Int): GxTextureFormat = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

enum class GxPaletteFormat(val code: Int, val label: String) {
    IA8(0, "IA8"),
    RGB565(1, "RGB565"),
    RGB5A3(2, "RGB5A3"),
    NONE(-1, "Sin paleta");

    companion object {
        fun fromCode(code: Int): GxPaletteFormat = entries.firstOrNull { it.code == code } ?: NONE
    }
}

data class TplTextureEntry(
    val index: Int,
    val width: Int,
    val height: Int,
    val format: GxTextureFormat,
    val paletteFormat: GxPaletteFormat,
    val dataOffset: Long,
    val paletteOffset: Long,
)

data class TplContainerInfo(
    val imageCount: Int,
    val textures: List<TplTextureEntry>,
)

/**
 * Pure Kotlin Nintendo GameCube TPL / GX tiled texture header parser and pixel decoder.
 * Decodes real GX tiled formats (I4, I8, IA4, IA8, RGB565, RGB5A3, RGBA8) directly to ARGB pixels.
 */
object GxTextureEngine {
    const val TPL_MAGIC = 0x0020AF30L

    fun parseTplHeader(bytes: ByteArray): Result<TplContainerInfo> = runCatching {
        require(bytes.size >= 12) { "Archivo TPL demasiado pequeño (${bytes.size} bytes)." }
        val magic = FormatUtils.readUInt32BE(bytes, 0)
        require(magic == TPL_MAGIC) { "Firma TPL inválida (esperado 0x0020AF30)." }

        val imageCount = FormatUtils.readUInt32BE(bytes, 4).toInt()
        val tableOffset = FormatUtils.readUInt32BE(bytes, 8).toInt()
        require(imageCount in 1..2048) { "Cantidad de texturas TPL fuera de rango: $imageCount." }
        require(tableOffset >= 12 && tableOffset + imageCount * 8 <= bytes.size) {
            "Tabla de offsets TPL truncada."
        }

        val textures = mutableListOf<TplTextureEntry>()
        for (i in 0 until imageCount) {
            val entryOff = tableOffset + i * 8
            val imgHeaderOff = FormatUtils.readUInt32BE(bytes, entryOff).toInt()
            val palHeaderOff = FormatUtils.readUInt32BE(bytes, entryOff + 4).toInt()
            if (imgHeaderOff <= 0 || imgHeaderOff + 36 > bytes.size) continue

            val height = readU16BE(bytes, imgHeaderOff)
            val width = readU16BE(bytes, imgHeaderOff + 2)
            val fmtCode = FormatUtils.readUInt32BE(bytes, imgHeaderOff + 4).toInt()
            val dataOff = FormatUtils.readUInt32BE(bytes, imgHeaderOff + 8)

            var palFmt = GxPaletteFormat.NONE
            var palDataOff = 0L
            if (palHeaderOff > 0 && palHeaderOff + 12 <= bytes.size) {
                palFmt = GxPaletteFormat.fromCode(FormatUtils.readUInt32BE(bytes, palHeaderOff + 6).toInt())
                palDataOff = FormatUtils.readUInt32BE(bytes, palHeaderOff + 8)
            }
            textures.add(
                TplTextureEntry(
                    index = i,
                    width = width,
                    height = height,
                    format = GxTextureFormat.fromCode(fmtCode),
                    paletteFormat = palFmt,
                    dataOffset = dataOff,
                    paletteOffset = palDataOff,
                )
            )
        }
        TplContainerInfo(imageCount = imageCount, textures = textures)
    }

    /**
     * Decodes supported GameCube GX tiled pixels to linear ARGB8888 IntArray (pure Kotlin, testable on JVM).
     */
    fun decodeTplPixelsToArgb(bytes: ByteArray, entry: TplTextureEntry): Result<IntArray> = runCatching {
        val w = entry.width
        val h = entry.height
        require(w in 1..2048 && h in 1..2048) { "Dimensiones inválidas: ${w}x${h}" }
        val start = entry.dataOffset.toInt()
        require(start >= 0 && start < bytes.size) { "Offset de datos fuera de rango: $start" }

        val pixels = IntArray(w * h)
        when (entry.format) {
            GxTextureFormat.RGB565 -> decodeBlock4x4_16bpp(bytes, start, w, h, pixels) { v ->
                decodeRgb565(v)
            }
            GxTextureFormat.RGB5A3 -> decodeBlock4x4_16bpp(bytes, start, w, h, pixels) { v ->
                decodeRgb5A3(v)
            }
            GxTextureFormat.IA8 -> decodeBlock4x4_16bpp(bytes, start, w, h, pixels) { v ->
                val a = (v ushr 8) and 0xFF
                val i = v and 0xFF
                argb(a, i, i, i)
            }
            GxTextureFormat.I8 -> decodeBlock8x4_8bpp(bytes, start, w, h, pixels) { v ->
                argb(0xFF, v, v, v)
            }
            GxTextureFormat.IA4 -> decodeBlock8x4_8bpp(bytes, start, w, h, pixels) { v ->
                val a = ((v ushr 4) and 0x0F) * 17
                val i = (v and 0x0F) * 17
                argb(a, i, i, i)
            }
            GxTextureFormat.I4 -> {
                var pos = start
                for (ty in 0 until h step 8) {
                    for (tx in 0 until w step 8) {
                        for (py in 0 until 8) {
                            for (px in 0 until 8 step 2) {
                                if (pos >= bytes.size) break
                                val b = bytes[pos++].toInt() and 0xFF
                                val v0 = ((b ushr 4) and 0x0F) * 17
                                val v1 = (b and 0x0F) * 17
                                val y = ty + py
                                if (y < h && tx + px < w) pixels[y * w + tx + px] = argb(0xFF, v0, v0, v0)
                                if (y < h && tx + px + 1 < w) pixels[y * w + tx + px + 1] = argb(0xFF, v1, v1, v1)
                            }
                        }
                    }
                }
            }
            GxTextureFormat.RGBA8 -> {
                var pos = start
                for (ty in 0 until h step 4) {
                    for (tx in 0 until w step 4) {
                        if (pos + 64 > bytes.size) break
                        for (py in 0 until 4) {
                            for (px in 0 until 4) {
                                val off = py * 4 + px
                                val a = bytes[pos + off * 2].toInt() and 0xFF
                                val r = bytes[pos + off * 2 + 1].toInt() and 0xFF
                                val g = bytes[pos + 32 + off * 2].toInt() and 0xFF
                                val b = bytes[pos + 32 + off * 2 + 1].toInt() and 0xFF
                                val x = tx + px
                                val y = ty + py
                                if (x < w && y < h) pixels[y * w + x] = argb(a, r, g, b)
                            }
                        }
                        pos += 64
                    }
                }
            }
            else -> throw UnsupportedOperationException("Decodificación directa pendiente para formato GX ${entry.format.label}.")
        }
        pixels
    }

    fun decodeTplToBitmap(bytes: ByteArray, entry: TplTextureEntry): Result<Bitmap> =
        decodeTplPixelsToArgb(bytes, entry).map { pixels ->
            Bitmap.createBitmap(pixels, entry.width, entry.height, Bitmap.Config.ARGB_8888)
        }

    fun hasVisibleTransparency(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val stepX = (bitmap.width / 32).coerceAtLeast(1)
        val stepY = (bitmap.height / 32).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) < 250) return true
                x += stepX
            }
            y += stepY
        }
        return false
    }

    private fun decodeBlock4x4_16bpp(
        bytes: ByteArray,
        start: Int,
        w: Int,
        h: Int,
        out: IntArray,
        convert: (Int) -> Int,
    ) {
        var pos = start
        for (ty in 0 until h step 4) {
            for (tx in 0 until w step 4) {
                for (py in 0 until 4) {
                    for (px in 0 until 4) {
                        if (pos + 2 > bytes.size) return
                        val raw = readU16BE(bytes, pos)
                        pos += 2
                        val x = tx + px
                        val y = ty + py
                        if (x < w && y < h) out[y * w + x] = convert(raw)
                    }
                }
            }
        }
    }

    private fun decodeBlock8x4_8bpp(
        bytes: ByteArray,
        start: Int,
        w: Int,
        h: Int,
        out: IntArray,
        convert: (Int) -> Int,
    ) {
        var pos = start
        for (ty in 0 until h step 4) {
            for (tx in 0 until w step 8) {
                for (py in 0 until 4) {
                    for (px in 0 until 8) {
                        if (pos >= bytes.size) return
                        val raw = bytes[pos++].toInt() and 0xFF
                        val x = tx + px
                        val y = ty + py
                        if (x < w && y < h) out[y * w + x] = convert(raw)
                    }
                }
            }
        }
    }

    private fun decodeRgb565(v: Int): Int {
        val r = ((v ushr 11) and 0x1F) * 255 / 31
        val g = ((v ushr 5) and 0x3F) * 255 / 63
        val b = (v and 0x1F) * 255 / 31
        return argb(0xFF, r, g, b)
    }

    private fun decodeRgb5A3(v: Int): Int {
        return if ((v and 0x8000) != 0) {
            val r = ((v ushr 10) and 0x1F) * 255 / 31
            val g = ((v ushr 5) and 0x1F) * 255 / 31
            val b = (v and 0x1F) * 255 / 31
            argb(0xFF, r, g, b)
        } else {
            val a = ((v ushr 12) and 0x07) * 255 / 7
            val r = ((v ushr 8) and 0x0F) * 17
            val g = ((v ushr 4) and 0x0F) * 17
            val b = (v and 0x0F) * 17
            argb(a, r, g, b)
        }
    }

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun readU16BE(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
}

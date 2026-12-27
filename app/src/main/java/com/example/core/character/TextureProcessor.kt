package com.example.core.character

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class TextureAdjustments(
    val brightness: Float = 0f,      // -100..+100
    val contrast: Float = 1f,        // 0.5..1.8
    val saturation: Float = 1f,      // 0..2.0
    val tintWarmth: Float = 0f,      // -0.35..+0.35
    val targetSizePx: Int = 256,     // 64, 128, 256, 512
)

/**
 * Offline Android Bitmap texture processor for Face / Body / Clothing editors.
 * Supports power-of-two resizing and real ColorMatrix pixel grading.
 */
object TextureProcessor {

    suspend fun loadBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1024): Result<Bitmap> =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                } ?: throw IllegalStateException("No se pudo abrir la imagen seleccionada.")

                require(boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                    "Formato de imagen no válido o no decodificable por Android."
                }
                var inSample = 1
                while (boundsOpts.outWidth / inSample > maxDim || boundsOpts.outHeight / inSample > maxDim) {
                    inSample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: throw IllegalStateException("Error decodificando textura.")
            }
        }

    fun applyAdjustments(source: Bitmap, adj: TextureAdjustments): Bitmap {
        val target = adj.targetSizePx.coerceIn(64, 512)
        val scaled = if (source.width != target || source.height != target) {
            Bitmap.createScaledBitmap(source, target, target, true)
        } else {
            source
        }

        val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val satMatrix = ColorMatrix().apply { setSaturation(adj.saturation) }
        val c = adj.contrast
        val b = adj.brightness
        val t = (1f - c) * 128f + b
        val rBoost = 1f + adj.tintWarmth.coerceAtLeast(0f)
        val bBoost = 1f + (-adj.tintWarmth).coerceAtLeast(0f)
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c * rBoost, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c * bBoost, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        satMatrix.postConcat(bcMatrix)
        paint.colorFilter = ColorMatrixColorFilter(satMatrix)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        return out
    }

    suspend fun saveTexturePng(
        context: Context,
        bitmap: Bitmap,
        slotName: String,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "staged/textures").apply { mkdirs() }
            val file = File(dir, "${slotName.lowercase()}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
            file
        }
    }
}

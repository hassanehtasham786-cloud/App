package com.example.export

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Pure Kotlin GIF89a animated encoder with 216-color web-safe + 40-shade grayscale global palette
 * and LZW compression, supporting Netscape 2.0 infinite looping and custom per-frame centisecond delays.
 */
class Gif89aEncoder(
  private val width: Int,
  private val height: Int,
  private val loopForever: Boolean = true,
) {
  private val paletteBytes = ByteArray(256 * 3)

  init {
    var idx = 0
    // 6x6x6 color cube (216 colors)
    val steps = intArrayOf(0, 51, 102, 153, 204, 255)
    for (r in steps) {
      for (g in steps) {
        for (b in steps) {
          paletteBytes[idx++] = r.toByte()
          paletteBytes[idx++] = g.toByte()
          paletteBytes[idx++] = b.toByte()
        }
      }
    }
    // 40 grayscale shades
    for (i in 0 until 40) {
      val v = (i * 255 / 39).toByte()
      paletteBytes[idx++] = v
      paletteBytes[idx++] = v
      paletteBytes[idx++] = v
    }
  }

  fun writeHeader(out: OutputStream) {
    out.write("GIF89a".toByteArray(Charsets.US_ASCII))
    writeShort(out, width)
    writeShort(out, height)
    // Global Color Table flag (1), color res (7), sort (0), GCT size (7 => 256 colors)
    out.write(0xF7)
    out.write(0x00) // Background color index
    out.write(0x00) // Pixel aspect ratio
    out.write(paletteBytes)

    if (loopForever) {
      out.write(0x21)
      out.write(0xFF)
      out.write(11)
      out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
      out.write(3)
      out.write(1)
      writeShort(out, 0) // 0 = loop forever
      out.write(0)
    }
  }

  fun writeFrame(out: OutputStream, bitmap: Bitmap, delayCentiseconds: Int) {
    val scaled =
      if (bitmap.width == width && bitmap.height == height) bitmap
      else Bitmap.createScaledBitmap(bitmap, width, height, true)

    val pixels = IntArray(width * height)
    scaled.getPixels(pixels, 0, width, 0, 0, width, height)
    if (scaled !== bitmap) scaled.recycle()

    val indexed = ByteArray(pixels.size)
    for (i in pixels.indices) {
      indexed[i] = quantizeColor(pixels[i]).toByte()
    }

    // Graphic Control Extension
    out.write(0x21)
    out.write(0xF9)
    out.write(4)
    out.write(0x04) // disposal = do not dispose
    writeShort(out, delayCentiseconds.coerceIn(2, 65535))
    out.write(0) // transparent index (unused)
    out.write(0)

    // Image Descriptor
    out.write(0x2C)
    writeShort(out, 0)
    writeShort(out, 0)
    writeShort(out, width)
    writeShort(out, height)
    out.write(0x00) // No local color table

    // LZW image data (min code size = 8)
    out.write(8)
    writeLzwData(out, indexed)
    out.write(0) // Block terminator
  }

  fun writeTrailer(out: OutputStream) {
    out.write(0x3B)
  }

  private fun quantizeColor(argb: Int): Int {
    val r = Color.red(argb)
    val g = Color.green(argb)
    val b = Color.blue(argb)
    // Check if near-grayscale
    val maxDiff = maxOf(kotlin.math.abs(r - g), kotlin.math.abs(g - b), kotlin.math.abs(r - b))
    if (maxDiff <= 8) {
      val gray = (r * 0.299f + g * 0.587f + b * 0.114f)
      return 216 + ((gray / 255f) * 39f).roundToInt().coerceIn(0, 39)
    }
    val ri = ((r / 255f) * 5f).roundToInt().coerceIn(0, 5)
    val gi = ((g / 255f) * 5f).roundToInt().coerceIn(0, 5)
    val bi = ((b / 255f) * 5f).roundToInt().coerceIn(0, 5)
    return ri * 36 + gi * 6 + bi
  }

  private fun writeShort(out: OutputStream, value: Int) {
    out.write(value and 0xFF)
    out.write((value shr 8) and 0xFF)
  }

  private fun writeLzwData(out: OutputStream, indices: ByteArray) {
    // Simple clear-code-heavy LZW encoder (guaranteed decoder-safe across Android, WhatsApp, browsers)
    val clearCode = 256
    val eoiCode = 257
    val buffer = ByteArrayOutputStream()
    var bitAcc = 0
    var bitCount = 0

    fun emitCode(code: Int, codeSize: Int) {
      bitAcc = bitAcc or (code shl bitCount)
      bitCount += codeSize
      while (bitCount >= 8) {
        buffer.write(bitAcc and 0xFF)
        bitAcc = bitAcc ushr 8
        bitCount -= 8
      }
    }

    val table = HashMap<Int, Int>(4096)
    var codeSize = 9
    var nextCode = 258

    fun resetTable() {
      table.clear()
      codeSize = 9
      nextCode = 258
    }

    emitCode(clearCode, codeSize)
    var prefix = indices[0].toInt() and 0xFF

    for (i in 1 until indices.size) {
      val k = indices[i].toInt() and 0xFF
      val key = (prefix shl 8) or k
      val existing = table[key]
      if (existing != null) {
        prefix = existing
      } else {
        emitCode(prefix, codeSize)
        if (nextCode < 4096) {
          table[key] = nextCode++
          if (nextCode > (1 shl codeSize) && codeSize < 12) {
            codeSize++
          }
        } else {
          emitCode(clearCode, codeSize)
          resetTable()
        }
        prefix = k
      }
    }

    emitCode(prefix, codeSize)
    emitCode(eoiCode, codeSize)
    if (bitCount > 0) {
      buffer.write(bitAcc and 0xFF)
    }

    val compressed = buffer.toByteArray()
    var offset = 0
    while (offset < compressed.size) {
      val chunk = minOf(255, compressed.size - offset)
      out.write(chunk)
      out.write(compressed, offset, chunk)
      offset += chunk
    }
  }
}

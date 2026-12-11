package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal object ShareGifEncoder {
    private const val MIN_EDGE = 16
    private const val MAX_EDGE = 480
    private const val GRAY_STEPS = 39

    fun encodeGif(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int = 12,
        frameCount: Int = 44,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        drawFrame: (Canvas, Float) -> Unit,
    ) {
        require(width > 0 && height > 0) { "Dimensions must be positive" }
        require(fps > 0 && frameCount > 0) { "FPS and frame count must be positive" }

        val maxScale = MAX_EDGE.toDouble() / maxOf(width, height)
        val minScale = MIN_EDGE.toDouble() / minOf(width, height)
        val scale = maxOf(1.0, minScale).coerceAtMost(maxScale)
        val gifWidth = (width * scale).roundToInt().coerceAtLeast(MIN_EDGE)
        val gifHeight = (height * scale).roundToInt().coerceAtLeast(MIN_EDGE)
        val pixels = IntArray(gifWidth * gifHeight)
        val bitmap = Bitmap.createBitmap(gifWidth, gifHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(gifWidth.toFloat() / width, gifHeight.toFloat() / height)
            val frameDuration = 100.0 / fps.coerceAtMost(100)
            outputFile.outputStream().buffered().use { output ->
                output.writeHeader(gifWidth, gifHeight)
                val lzw = LzwWriter(output)
                repeat(frameCount) { index ->
                    bitmap.eraseColor(0xff000000.toInt())
                    val saved = canvas.save()
                    try {
                        val fraction = if (frameCount == 1) 1f else index.toFloat() / (frameCount - 1)
                        drawFrame(canvas, fraction)
                    } finally {
                        canvas.restoreToCount(saved)
                    }
                    bitmap.getPixels(pixels, 0, gifWidth, 0, 0, gifWidth, gifHeight)
                    val delay = if (index == frameCount - 1) {
                        120
                    } else {
                        val start = (index * frameDuration).roundToLong()
                        val end = ((index + 1) * frameDuration).roundToLong()
                        (end - start).toInt()
                    }
                    output.writeFrameHeader(gifWidth, gifHeight, delay)
                    lzw.writeFrame(pixels)
                    onProgress(index + 1, frameCount)
                }
                output.write(0x3b)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun OutputStream.writeHeader(width: Int, height: Int) {
        write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        write(byteArrayOf(0xf7.toByte(), 0, 0)) // Global 256-color table and black background.
        for (red in 0..5) {
            for (green in 0..5) {
                for (blue in 0..5) {
                    write(red * 51)
                    write(green * 51)
                    write(blue * 51)
                }
            }
        }
        for (step in 0..GRAY_STEPS) {
            val gray = grayValue(step)
            write(gray)
            write(gray)
            write(gray)
        }
        write(byteArrayOf(0x21, 0xff.toByte(), 11))
        write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        write(byteArrayOf(3, 1, 0, 0, 0)) // Infinite loop.
    }

    private fun OutputStream.writeFrameHeader(width: Int, height: Int, delay: Int) {
        write(byteArrayOf(0x21, 0xf9.toByte(), 4, 4)) // Keep the frame, with no transparency.
        writeShort(delay)
        writeShort(0) // Unused transparent index and extension terminator.
        write(0x2c)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        write(0) // Use the global color table.
        write(8) // LZW minimum code size.
    }

    private fun OutputStream.writeShort(value: Int) {
        write(value and 0xff)
        write(value ushr 8)
    }

    private fun grayValue(step: Int): Int = (step * 255 + GRAY_STEPS / 2) / GRAY_STEPS

    private fun paletteIndex(pixel: Int): Int {
        val red = (pixel ushr 16) and 0xff
        val green = (pixel ushr 8) and 0xff
        val blue = pixel and 0xff
        val cubeRed = (red + 25) / 51
        val cubeGreen = (green + 25) / 51
        val cubeBlue = (blue + 25) / 51
        val cubeError = square(red - cubeRed * 51) + square(green - cubeGreen * 51) +
            square(blue - cubeBlue * 51)
        val grayStep = ((red + green + blue) * GRAY_STEPS + 382) / 765
        val gray = grayValue(grayStep)
        val grayError = square(red - gray) + square(green - gray) + square(blue - gray)
        return if (grayError < cubeError) {
            216 + grayStep
        } else {
            cubeRed * 36 + cubeGreen * 6 + cubeBlue
        }
    }

    private fun square(value: Int): Int = value * value

    private class LzwWriter(private val output: OutputStream) {
        private val keys = IntArray(8192)
        private val codes = IntArray(keys.size)
        private val block = ByteArray(255)
        private var blockSize = 0
        private var pendingBits = 0
        private var bitCount = 0
        private var codeSize = 9
        private var nextCode = FIRST_CODE

        fun writeFrame(pixels: IntArray) {
            resetDictionary()
            writeCode(CLEAR_CODE)
            var prefix = paletteIndex(pixels[0])
            for (index in 1 until pixels.size) {
                val suffix = paletteIndex(pixels[index])
                val key = ((prefix shl 8) or suffix) + 1 // Zero marks an empty slot.
                var slot = (key * -1640531527) ushr 19
                while (keys[slot] != 0 && keys[slot] != key) {
                    slot = (slot + 1) and (keys.size - 1)
                }
                if (keys[slot] == key) {
                    prefix = codes[slot]
                    continue
                }

                writePrefix(prefix)
                if (nextCode < CODE_LIMIT) {
                    keys[slot] = key
                    codes[slot] = nextCode++
                } else {
                    writeCode(CLEAR_CODE)
                    resetDictionary()
                }
                prefix = suffix
            }
            writePrefix(prefix)
            writeCode(END_CODE)
            if (bitCount > 0) writeByte(pendingBits)
            pendingBits = 0
            bitCount = 0
            if (blockSize > 0) flushBlock()
            output.write(0) // Image data sub-block terminator.
        }

        private fun resetDictionary() {
            keys.fill(0)
            codeSize = 9
            nextCode = FIRST_CODE
        }

        private fun writePrefix(prefix: Int) {
            writeCode(prefix)
            // The decoder adds its dictionary entry after reading this prefix.
            if (codeSize < 12 && nextCode == (1 shl codeSize)) codeSize++
        }

        private fun writeCode(code: Int) {
            pendingBits = pendingBits or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                writeByte(pendingBits)
                pendingBits = pendingBits ushr 8
                bitCount -= 8
            }
        }

        private fun writeByte(value: Int) {
            block[blockSize++] = value.toByte()
            if (blockSize == block.size) flushBlock()
        }

        private fun flushBlock() {
            output.write(blockSize)
            output.write(block, 0, blockSize)
            blockSize = 0
        }

        private companion object {
            const val CLEAR_CODE = 256
            const val END_CODE = 257
            const val FIRST_CODE = 258
            const val CODE_LIMIT = 4096
        }
    }
}

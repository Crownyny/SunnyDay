package com.apppao.couplecanvas.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import kotlin.math.max

/**
 * Codifica una secuencia de bitmaps (uno por tramo del plan) como un MP4 de
 * solo vídeo (H.264) usando MediaCodec con superficie de entrada y MediaMuxer.
 * No depende de ninguna librería externa.
 *
 * Cada tramo se renderiza una sola vez y se repite `frames` veces sobre la
 * superficie, así el coste de rasterizado es proporcional al número de trazos
 * y no al número total de frames.
 */
class TimeLapseEncoder {

    fun encode(
        outputFile: File,
        width: Int,
        height: Int,
        model: TimeLapseModel,
        render: (strokeCount: Int) -> Bitmap
    ): Boolean {
        require(width % 2 == 0 && height % 2 == 0) {
            "Las dimensiones del vídeo deben ser pares (recibido ${width}x$height)"
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            width,
            height
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, max(2_000_000, width * height * model.fps / 10))
            setInteger(MediaFormat.KEY_FRAME_RATE, model.fps)
            // I-frames en cada segundo: sin B-frames el orden de salida es el de
            // entrada, así que el PTS propio (sampleIndex * frameIntervalUs) es monótono.
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val bufferInfo = MediaCodec.BufferInfo()

        var muxerStarted = false
        var trackIndex = -1
        var sampleIndex = 0
        var success = false
        val frameIntervalUs = 1_000_000L / model.fps

        fun drain(endOfStream: Boolean) {
            if (endOfStream) codec.signalEndOfInputStream()
            while (true) {
                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return

                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }

                    outIndex >= 0 -> {
                        val encoded = codec.getOutputBuffer(outIndex)
                        if (encoded != null) {
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                bufferInfo.presentationTimeUs = sampleIndex * frameIntervalUs
                                muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                                sampleIndex++
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            success = true
                            return
                        }
                    }
                }
            }
        }

        try {
            for (step in model.steps) {
                val bitmap = render(step.strokeCount)
                try {
                    // El mismo frame se repite step.frames veces para darle la
                    // duración de permanencia del plan; se drena tras cada frame
                    // para que la cola de salida del codec no se llene y bloquee
                    // unlockCanvasAndPost (backpressure).
                    repeat(step.frames) {
                        val canvas = inputSurface.lockCanvas(null)
                            ?: error("No se pudo bloquear la superficie de entrada")
                        canvas.drawBitmap(bitmap, 0f, 0f, null)
                        inputSurface.unlockCanvasAndPost(canvas)
                        drain(endOfStream = false)
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            drain(endOfStream = true)
        } finally {
            runCatching { inputSurface.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { if (muxerStarted) muxer.stop() }
            runCatching { muxer.release() }
        }
        return success
    }
}

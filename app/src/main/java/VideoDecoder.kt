package com.thermasol.airtest

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import android.view.SurfaceView
import java.nio.ByteBuffer

class VideoDecoder(private val surfaceView: SurfaceView) {
    private var mediaCodec: MediaCodec? = null
    private var surface: Surface? = null
    private var isInitialized = false

    fun initialize() {
        try {
            // Create H.264 decoder
            mediaCodec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            surface = surfaceView.holder.surface

            // Configure the decoder
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 1920, 1080).apply {
                // Set additional format parameters if needed
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1024 * 1024) // 1MB max input
            }

            mediaCodec?.configure(format, surface, null, 0)
            mediaCodec?.start()

            isInitialized = true
            Log.d("VideoDecoder", "Video decoder initialized successfully")

        } catch (e: Exception) {
            Log.e("VideoDecoder", "Failed to initialize codec: ${e.message}")
            release() // Clean up on failure
        }
    }

    fun decodeFrame(data: ByteArray) {
        if (!isInitialized || mediaCodec == null) {
            Log.w("VideoDecoder", "Decoder not initialized")
            return
        }

        try {
            val codec = mediaCodec ?: return

            // Get input buffer
            val inputBufferIndex = codec.dequeueInputBuffer(10000) // 10ms timeout
            if (inputBufferIndex >= 0) {
                val inputBuffer: ByteBuffer? = codec.getInputBuffer(inputBufferIndex)
                inputBuffer?.let { buffer ->
                    buffer.clear()
                    if (data.size <= buffer.remaining()) {
                        buffer.put(data)
                        codec.queueInputBuffer(
                            inputBufferIndex,
                            0,
                            data.size,
                            System.nanoTime() / 1000, // presentation time in microseconds
                            0
                        )
                    } else {
                        Log.w("VideoDecoder", "Frame too large for input buffer")
                    }
                }
            } else {
                Log.w("VideoDecoder", "No input buffer available")
            }

            // Process output
            val bufferInfo = MediaCodec.BufferInfo()
            var outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 0)

            while (outputBufferIndex >= 0) {
                // Release the buffer to render it to the surface
                codec.releaseOutputBuffer(outputBufferIndex, true)

                // Get next output buffer
                outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 0)
            }

            when (outputBufferIndex) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val newFormat = codec.outputFormat
                    Log.d("VideoDecoder", "Output format changed: $newFormat")
                }
                MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    // No output available yet
                }
            }

        } catch (e: Exception) {
            Log.e("VideoDecoder", "Decode error: ${e.message}")
        }
    }

    fun release() {
        try {
            mediaCodec?.let { codec ->
                if (isInitialized) {
                    codec.stop()
                    Log.d("VideoDecoder", "MediaCodec stopped")
                }
                codec.release()
                Log.d("VideoDecoder", "MediaCodec released")
            }
        } catch (e: Exception) {
            Log.e("VideoDecoder", "Error releasing codec: ${e.message}")
        } finally {
            mediaCodec = null
            surface = null
            isInitialized = false
        }
    }

    fun isReady(): Boolean {
        return isInitialized && mediaCodec != null
    }

    // Optional: Method to flush the decoder (clear pending frames)
    fun flush() {
        try {
            mediaCodec?.flush()
            Log.d("VideoDecoder", "Decoder flushed")
        } catch (e: Exception) {
            Log.e("VideoDecoder", "Error flushing decoder: ${e.message}")
        }
    }

    // Optional: Method to handle decoder configuration changes
    fun reconfigure(width: Int, height: Int) {
        Log.d("VideoDecoder", "Reconfiguring decoder for ${width}x${height}")
        release()

        try {
            mediaCodec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            surface = surfaceView.holder.surface

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1024 * 1024)
            }

            mediaCodec?.configure(format, surface, null, 0)
            mediaCodec?.start()
            isInitialized = true

        } catch (e: Exception) {
            Log.e("VideoDecoder", "Failed to reconfigure codec: ${e.message}")
            release()
        }
    }
}
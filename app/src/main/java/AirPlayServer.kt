package com.thermasol.airtest

import android.content.Context
import android.provider.Settings
import android.util.Log
import android.view.SurfaceView
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket

class AirPlayServer(private val port: Int, private val context: Context, private val surfaceView: SurfaceView) {
    private lateinit var serverSocket: ServerSocket
    private var isRunning = false

    fun start() {
        isRunning = true
        Thread {
            serverSocket = ServerSocket(port)
            Log.d("AirPlay", "AirPlay server started on port $port")

            while (isRunning) {
                try {
                    val clientSocket = serverSocket.accept()
                    Thread { handleClient(clientSocket) }.start()
                } catch (e: Exception) {
                    Log.e("AirPlay", "Server error: ${e.message}")
                }
            }
        }.start()
    }

    fun stop() {
        isRunning = false
        if (::serverSocket.isInitialized) {
            serverSocket.close()
        }
    }

    private fun handleClient(socket: Socket) {
        val input = BufferedReader(InputStreamReader(socket.getInputStream()))
        val output = PrintWriter(socket.getOutputStream(), true)

        try {
            val requestLine = input.readLine()
            Log.d("AirPlay", "Request: $requestLine")

            when {
                requestLine.contains("GET /server-info") -> handleServerInfo(output)
                requestLine.contains("POST /reverse") -> handleReverse(input, output)
                requestLine.contains("POST /stream") -> handleStream(input, output, socket)
                requestLine.contains("GET /stream") -> handleStreamRequest(output)
                else -> handleDefault(output)
            }
        } catch (e: Exception) {
            Log.e("AirPlay", "Client handling error: ${e.message}")
        } finally {
            socket.close()
        }
    }

    private fun handleReverse(input: BufferedReader, output: PrintWriter) {
        try {
            // Parse headers to get Content-Length
            val headers = parseHeaders(input)
            val contentLength = headers["Content-Length"]?.toIntOrNull() ?: 0

            // Read the reverse connection data if present
            val reverseData = if (contentLength > 0) {
                val buffer = CharArray(contentLength)
                input.read(buffer, 0, contentLength)
                String(buffer)
            } else {
                ""
            }

            Log.d("AirPlay", "Reverse connection request received")
            Log.d("AirPlay", "Reverse data: $reverseData")

            // Send success response
            val response = """
            HTTP/1.1 101 Switching Protocols
            Upgrade: PTTH/1.0
            Connection: Upgrade
            
        """.trimIndent()

            output.print(response)
            output.flush()

            Log.d("AirPlay", "Reverse connection established successfully")

        } catch (e: Exception) {
            Log.e("AirPlay", "Error handling reverse connection: ${e.message}")
            sendHttpResponse(output, "400 Bad Request", "text/plain", "Error processing reverse connection")
        }
    }

    private fun parseHeaders(input: BufferedReader): Map<String, String> {
        val headers = mutableMapOf<String, String>()

        try {
            var line = input.readLine()
            while (line != null && line.isNotEmpty()) {
                val colonIndex = line.indexOf(':')
                if (colonIndex > 0) {
                    val key = line.substring(0, colonIndex).trim()
                    val value = line.substring(colonIndex + 1).trim()
                    headers[key] = value
                }
                line = input.readLine()
            }
        } catch (e: Exception) {
            Log.e("AirPlay", "Error parsing headers: ${e.message}")
        }

        return headers
    }

    private fun handleDefault(output: PrintWriter) {
        val defaultResponse = """
        {
            "status": "AirPlay Receiver Active",
            "version": "1.0",
            "capabilities": ["video", "audio"],
            "ready": true
        }
    """.trimIndent()

        sendHttpResponse(output, "404 Not Found", "application/json", defaultResponse)

        Log.w("AirPlay", "Unhandled request received")
    }

    private fun handleStreamRequest(output: PrintWriter) {
        // Handle GET /stream request - typically used to initiate streaming session
        val response = """
        HTTP/1.1 200 OK
        Content-Type: application/x-apple-binary-plist
        Content-Length: 0
        
    """.trimIndent()

        output.print(response)
        output.flush()

        Log.d("AirPlay", "Stream request handled")
    }

    private fun handleServerInfo(output: PrintWriter) {
        val serverInfo = """
            <?xml version="1.0" encoding="UTF-8"?>
            <plist version="1.0">
            <dict>
                <key>deviceid</key>
                <string>${getDeviceId()}</string>
                <key>features</key>
                <integer>0x5A7FFFF7</integer>
                <key>model</key>
                <string>AppleTV3,2</string>
                <key>protovers</key>
                <string>1.0</string>
                <key>srcvers</key>
                <string>220.68</string>
            </dict>
            </plist>
        """.trimIndent()

        sendHttpResponse(output, "200 OK", "text/x-apple-plist+xml", serverInfo)
    }

    private fun getDeviceId(): String {
        return Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "000000000000"
    }

    private fun handleStream(input: BufferedReader, output: PrintWriter, socket: Socket) {
        // Handle H.264 video stream from iPhone
        val headers = parseHeaders(input)

        if (headers.containsKey("Content-Type") &&
            headers["Content-Type"]?.contains("video") == true) {

            // Start video decoder thread
            Thread {
                decodeVideoStream(socket.getInputStream())
            }.start()
        }

        sendHttpResponse(output, "200 OK", "text/plain", "")
    }

    private fun sendHttpResponse(output: PrintWriter, status: String, contentType: String, body: String) {
        val response = """
        HTTP/1.1 $status
        Content-Type: $contentType
        Content-Length: ${body.toByteArray().size}
        Connection: close
        
        $body
    """.trimIndent()

        output.print(response)
        output.flush()
    }

    private fun decodeVideoStream(inputStream: InputStream) {
        try {
            Log.d("AirPlay", "Starting video stream decoding")

            // Read stream headers first
            val headerBuffer = ByteArray(1024)
            val headerBytesRead = inputStream.read(headerBuffer)

            if (headerBytesRead > 0) {
                val headerString = String(headerBuffer, 0, headerBytesRead)
                Log.d("AirPlay", "Stream headers: $headerString")

                // Parse content type and codec info
                val isH264 = headerString.contains("video/avc") || headerString.contains("h264")
                val isHEVC = headerString.contains("video/hevc") || headerString.contains("h265")

                when {
                    isH264 -> decodeH264Stream(inputStream)
                    isHEVC -> decodeHEVCStream(inputStream)
                    else -> decodeRawVideoStream(inputStream)
                }
            }

        } catch (e: Exception) {
            Log.e("AirPlay", "Error in video stream processing: ${e.message}")
        }
    }

    private fun decodeH264Stream(inputStream: InputStream) {
        val videoDecoder = VideoDecoder(surfaceView)
        videoDecoder.initialize()

        val buffer = ByteArray(16384) // 16KB buffer
        val frameBuffer = ByteArrayOutputStream()

        try {
            var bytesRead: Int
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                frameBuffer.write(buffer, 0, bytesRead)

                // Process complete frames
                processVideoFrames(frameBuffer.toByteArray(), videoDecoder)
            }
        } catch (e: Exception) {
            Log.e("AirPlay", "H.264 decoding error: ${e.message}")
        } finally {
            videoDecoder.release()
        }
    }

    private fun decodeHEVCStream(inputStream: InputStream) {
        // Similar to H.264 but for HEVC/H.265
        Log.d("AirPlay", "HEVC stream detected - implementing HEVC decoder")
        // Implementation would be similar but with HEVC-specific handling
    }

    private fun decodeRawVideoStream(inputStream: InputStream) {
        Log.d("AirPlay", "Raw video stream - attempting generic decode")
        // Fallback for other formats
    }

    private fun processVideoFrames(data: ByteArray, decoder: VideoDecoder) {
        // Look for frame boundaries and decode individual frames
        val nalStartCode = byteArrayOf(0x00, 0x00, 0x00, 0x01)
        var startIndex = 0

        while (startIndex < data.size) {
            val nalIndex = findNalUnit(data, nalStartCode, startIndex)
            if (nalIndex == -1) break

            val nextNalIndex = findNalUnit(data, nalStartCode, nalIndex + 4)
            val frameEnd = if (nextNalIndex != -1) nextNalIndex else data.size

            val frame = data.sliceArray(nalIndex until frameEnd)
            decoder.decodeFrame(frame)

            startIndex = frameEnd
        }
    }

    private fun findNalUnit(data: ByteArray, startCode: ByteArray, startIndex: Int = 0): Int {
        for (i in startIndex..(data.size - startCode.size)) {
            var found = true
            for (j in startCode.indices) {
                if (data[i + j] != startCode[j]) {
                    found = false
                    break
                }
            }
            if (found) return i
        }
        return -1
    }
}
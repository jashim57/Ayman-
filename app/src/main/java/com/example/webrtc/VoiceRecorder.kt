package com.example.webrtc

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    fun startRecording(): File? {
        return try {
            val file = File(context.cacheDir, "ayman_voice_${System.currentTimeMillis()}.m4a")
            outputFile = file
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64000)
                setAudioSamplingRate(44100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            startTimeMs = System.currentTimeMillis()
            file
        } catch (e: Exception) {
            Log.e("VoiceRecorder", "Failed to start recording", e)
            null
        }
    }

    fun stopRecording(): Pair<File, Long>? {
        val mr = recorder ?: return null
        val file = outputFile ?: return null
        val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(500L)
        return try {
            mr.stop()
            mr.release()
            recorder = null
            file to elapsed
        } catch (e: Exception) {
            Log.e("VoiceRecorder", "Failed to stop recording", e)
            mr.release()
            recorder = null
            null
        }
    }

    fun cancelRecording() {
        try {
            recorder?.stop()
        } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

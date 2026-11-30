package com.example.nbook.data.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

/** 录音达到 10 分钟上限自动停止时回调（UI 可据此提示并收尾） */
class RecordingLimitReachedException : IllegalStateException("录音已达 10 分钟上限，已自动停止")

/**
 * 边录边切 WAV 片段（契约 §22.3）：
 * AudioRecord 16000Hz / CHANNEL_IN_MONO / ENCODING_PCM_16BIT；
 * 每 96000 字节 PCM（3 秒，48000 samples）产出一个带 44 字节 WAV 头的片段；
 * 总时长上限 10 分钟（19200000 字节）自动停止。
 * 调用前需已授权 RECORD_AUDIO（UI 负责申请）；回调线程为录音线程，UI 需自行切主线程。
 */
class WavChunkRecorder {
    @Volatile
    private var running = false
    private var audioRecord: AudioRecord? = null
    private var worker: Thread? = null
    private var totalBytes = 0L
    @Volatile
    private var onChunk: ((ByteArray) -> Unit)? = null
    @Volatile
    private var onError: ((Throwable) -> Unit)? = null

    /** 开始录音；重复调用忽略。失败（权限/初始化）通过 onError 回调 */
    fun start(onChunk: (ByteArray) -> Unit, onError: (Throwable) -> Unit) {
        if (running) return
        this.onChunk = onChunk
        this.onError = onError
        totalBytes = 0L
        val record = try {
            createAudioRecord()
        } catch (t: Throwable) {
            onError(t)
            return
        }
        try {
            record.startRecording()
        } catch (t: Throwable) {
            release(record)
            onError(t)
            return
        }
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            release(record)
            onError(IllegalStateException("AudioRecord 启动失败（请检查麦克风权限）"))
            return
        }
        audioRecord = record
        running = true
        worker = Thread({ readLoop(record) }, "nbook-wav-chunk").apply {
            isDaemon = true
            start()
        }
    }

    /** 停止录音（幂等）：停止采集、等录音线程退出并释放 AudioRecord */
    fun stop() {
        if (!running && audioRecord == null) return
        running = false
        runCatching { audioRecord?.stop() }
        val thread = worker
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(1500) }
        }
        release(audioRecord)
        audioRecord = null
        worker = null
    }

    private fun readLoop(record: AudioRecord) {
        val buffer = ByteArray(CHUNK_BYTES)
        var filled = 0
        var failure: Throwable? = null
        try {
            while (running) {
                val read = record.read(buffer, filled, buffer.size - filled)
                if (read < 0) {
                    failure = IllegalStateException("AudioRecord 读取失败，code=" + read)
                    break
                }
                if (read == 0) continue
                filled += read
                if (filled == CHUNK_BYTES) {
                    emit(buffer, CHUNK_BYTES)
                    filled = 0
                    totalBytes += CHUNK_BYTES
                    if (totalBytes >= MAX_TOTAL_BYTES) {
                        failure = RecordingLimitReachedException()
                        break
                    }
                }
            }
        } catch (t: Throwable) {
            failure = t
        } finally {
            val wasRunning = running
            running = false
            runCatching { record.stop() }
            if (failure == null && filled > 0) {
                runCatching { emit(buffer, filled) }
            }
            release(record)
            audioRecord = null
            if (failure != null && wasRunning) {
                onError?.let { callback -> runCatching { callback(failure) } }
            }
        }
    }

    private fun emit(pcm: ByteArray, length: Int) {
        val header = WavFormat.header(length)
        val chunk = ByteArray(header.size + length)
        System.arraycopy(header, 0, chunk, 0, header.size)
        System.arraycopy(pcm, 0, chunk, header.size, length)
        onChunk?.invoke(chunk)
    }

    /**
     * 创建并初始化 AudioRecord。
     * 权限说明：RECORD_AUDIO 由 UI（AutoScreen）在调用 start() 前通过 rememberLauncherForActivityResult
     * 申请并检查，未授权时 UI 不会调用 start()；此处不做运行时权限申请，仅做初始化失败兜底，
     * 因此用 @SuppressLint("MissingPermission") 消除 lint 的静态误报。
     */
    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) {
            // getMinBufferSize 失败（设备/权限异常）：抛给 start() 的 catch 走 onError，不冒泡到调用方
            throw IllegalStateException("AudioRecord 缓冲区不可用（getMinBufferSize=" + minBuffer + "，请检查麦克风权限/设备）")
        }
        val bufferSize = maxOf(minBuffer * 2, CHUNK_BYTES)
        val record = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.MIC)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSize)
            .build()
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            release(record)
            throw IllegalStateException("AudioRecord 初始化失败（state=" + record.state + "，请检查麦克风权限）")
        }
        return record
    }

    private fun release(record: AudioRecord?) {
        if (record == null) return
        runCatching { record.stop() }
        runCatching { record.release() }
    }

    companion object {
        /** 采样率 16000Hz（契约 §22.3） */
        const val SAMPLE_RATE = WavFormat.SAMPLE_RATE
        /** 16bit 单声道每秒字节数 = 32000 */
        const val BYTES_PER_SECOND = SAMPLE_RATE * 2
        /** 每片段 PCM 字节数 = 3 秒 = 96000（48000 samples × 2 字节） */
        const val CHUNK_BYTES = BYTES_PER_SECOND * 3
        /** 10 分钟上限 = 19200000 字节 */
        const val MAX_TOTAL_BYTES = 19_200_000L
    }
}

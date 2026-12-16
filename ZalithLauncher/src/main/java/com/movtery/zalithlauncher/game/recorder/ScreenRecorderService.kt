/*
 * Nish Client
 * Based on Zalith Launcher 2 (GPL-3.0)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.movtery.zalithlauncher.game.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 录屏状态（与游戏界面在同一进程 :game 内共享）
 */
object ScreenRecorderState {
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    internal fun set(value: Boolean) {
        _isRecording.value = value
    }
}

/**
 * 低开销录屏服务
 *
 * 为了尽量不影响游戏帧率：
 * - 使用 MediaProjection 镜像屏幕，由硬件 H.264 编码器直接从 Surface 取帧，不经过 CPU 拷贝
 * - 固定 30 帧/秒，最长边限制在 1280 像素，码率 8 Mbps
 * - 所有录屏相关操作都在独立的后台线程上执行，不占用游戏渲染线程
 *
 * 目前只录制画面，不录制声音
 */
class ScreenRecorderService : Service() {
    companion object {
        private const val ACTION_START = "com.movtery.zalithlauncher.recorder.START"
        private const val ACTION_STOP = "com.movtery.zalithlauncher.recorder.STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "data"

        private const val CHANNEL_ID = "nish_screen_recorder"
        private const val NOTIFICATION_ID = 6767

        private const val MAX_EDGE = 1280
        private const val FRAME_RATE = 30
        private const val BIT_RATE = 8_000_000

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenRecorderService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenRecorderService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }

    private var workThread: HandlerThread? = null
    private var handler: Handler? = null
    private var projection: MediaProjection? = null
    private var recorder: MediaRecorder? = null
    private var display: VirtualDisplay? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var outputFile: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForegroundCompat()
                @Suppress("DEPRECATION")
                val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                if (data == null || !beginRecording(resultCode, data)) {
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                finishRecording(showToast = true)
                stopSelf()
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        finishRecording(showToast = false)
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Screen recording", NotificationManager.IMPORTANCE_LOW)
        )
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, ScreenRecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Nish Client")
            .setContentText("Recording the screen")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop", stopIntent).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginRecording(resultCode: Int, data: Intent): Boolean {
        if (ScreenRecorderState.isRecording.value) return false
        return runCatching {
            val thread = HandlerThread("NishRecorder").also { it.start() }
            workThread = thread
            val workHandler = Handler(thread.looper).also { handler = it }

            val manager = getSystemService(MediaProjectionManager::class.java)
            val mp = manager.getMediaProjection(resultCode, data)
            //Android 14 起，创建虚拟显示前必须先注册回调
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    finishRecording(showToast = true)
                    stopSelf()
                }
            }, workHandler)
            projection = mp

            val metrics = realMetrics()
            val scale = min(1f, MAX_EDGE.toFloat() / max(metrics.widthPixels, metrics.heightPixels))
            val width = evenSize(metrics.widthPixels * scale)
            val height = evenSize(metrics.heightPixels * scale)

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this)
            else @Suppress("DEPRECATION") MediaRecorder()
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            mr.setVideoSize(width, height)
            mr.setVideoFrameRate(FRAME_RATE)
            mr.setVideoEncodingBitRate(BIT_RATE)
            openOutput(mr)
            mr.prepare()
            recorder = mr

            display = mp.createVirtualDisplay(
                "NishRecorder",
                width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mr.surface, null, workHandler
            )
            mr.start()
            ScreenRecorderState.set(true)
            toast("Recording started")
            true
        }.getOrElse {
            cleanup(deleteOutput = true)
            toast("Could not start recording")
            false
        }
    }

    private fun finishRecording(showToast: Boolean) {
        if (recorder == null && projection == null) return
        val wasRecording = ScreenRecorderState.isRecording.value
        var saved = false
        if (wasRecording) {
            //没有录到任何画面时 stop() 会抛出异常，此时丢弃空文件
            saved = runCatching { recorder?.stop() }.isSuccess
        }
        cleanup(deleteOutput = !saved)
        if (showToast) toast(if (saved) "Saved to Movies/NishClient" else "Recording discarded")
    }

    private fun cleanup(deleteOutput: Boolean) {
        ScreenRecorderState.set(false)
        runCatching { display?.release() }
        display = null
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { projection?.stop() }
        projection = null
        runCatching { outputPfd?.close() }
        outputPfd = null

        val uri = outputUri
        if (uri != null) {
            if (deleteOutput) {
                runCatching { contentResolver.delete(uri, null, null) }
            } else {
                runCatching {
                    contentResolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                        null, null
                    )
                }
            }
        }
        outputUri = null
        outputFile?.let { if (deleteOutput) it.delete() }
        outputFile = null

        workThread?.quitSafely()
        workThread = null
        handler = null
    }

    /**
     * Android 10+ 写入公共相册目录 Movies/NishClient，更低版本写入应用的 Movies 目录
     */
    private fun openOutput(mr: MediaRecorder) {
        val name = "NishClient_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/NishClient")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Cannot create output file")
            outputUri = uri
            val pfd = contentResolver.openFileDescriptor(uri, "w") ?: error("Cannot open output file")
            outputPfd = pfd
            mr.setOutputFile(pfd.fileDescriptor)
        } else {
            val dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir
            dir.mkdirs()
            val file = File(dir, name)
            outputFile = file
            @Suppress("DEPRECATION")
            mr.setOutputFile(file.absolutePath)
        }
    }

    private fun realMetrics(): DisplayMetrics {
        val wm = getSystemService(WindowManager::class.java)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return metrics
    }

    /** 编码器要求宽高为偶数 */
    private fun evenSize(value: Float): Int = (value.roundToInt() / 2) * 2

    private fun toast(text: String) {
        Handler(mainLooper).post { Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show() }
    }
}

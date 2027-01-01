package com.example.stroboscope

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class StrobeService : Service() {

    companion object {
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
        const val ACTION_SOS = "sos"
        const val EXTRA_FREQ = "freq"
        const val EXTRA_DUR = "dur"
        const val CHANNEL_ID = "strobe_channel"
        const val NOTIF_ID = 101
    }

    private lateinit var cameraManager: CameraManager
    private var cameraId: String? = null
    private var thread: Thread? = null
    private var running = false
    private lateinit var wakeLock: PowerManager.WakeLock

    override fun onCreate() {
        super.onCreate()
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in cameraManager.cameraIdList) {
            val chars = cameraManager.getCameraCharacteristics(id)
            if (chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
                cameraId = id
                break
            }
        }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Strobe::lock")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startStrobe(
                intent.getIntExtra(EXTRA_FREQ, 200),
                intent.getIntExtra(EXTRA_DUR, 50)
            )
            ACTION_SOS -> startSOS()
            ACTION_STOP -> stopStrobe()
        }
        return START_STICKY
    }

    private fun startStrobe(freqMs: Int, durMs: Int) {
        stopStrobe()
        if (cameraId == null) return
        running = true
        wakeLock.acquire()
        startForeground(NOTIF_ID, buildNotification("Стробоскоп работает"))
        thread = Thread {
            try {
                while (running) {
                    setTorch(true)
                    Thread.sleep(durMs.toLong())
                    setTorch(false)
                    Thread.sleep((freqMs - durMs).coerceAtLeast(10).toLong())
                }
            } catch (_: InterruptedException) {}
        }.also { it.start() }
    }

    private fun startSOS() {
        stopStrobe()
        if (cameraId == null) return
        running = true
        wakeLock.acquire()
        startForeground(NOTIF_ID, buildNotification("SOS активен"))
        val pattern = intArrayOf(
            200,200,200,
            600,600,600,
            200,200,200,
            1400
        )
        thread = Thread {
            try {
                while (running) {
                    for (i in pattern.indices step 2) {
                        if (!running) break
                        setTorch(true); Thread.sleep(pattern[i].toLong())
                        setTorch(false)
                        if (i + 1 < pattern.size) Thread.sleep(pattern[i+1].toLong())
                    }
                }
            } catch (_: InterruptedException) {}
        }.also { it.start() }
    }

    private fun setTorch(on: Boolean) {
        try { cameraId?.let { cameraManager.setTorchMode(it, on) } } catch (_: Exception) {}
    }

    private fun stopStrobe() {
        running = false
        thread?.interrupt(); thread = null
        try { setTorch(false) } catch (_: Exception) {}
        if (wakeLock.isHeld) wakeLock.release()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else stopForeground(true)
    }

    override fun onDestroy() {
        stopStrobe()
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null

    private fun buildNotification(text: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Стробоскоп", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Стробоскоп")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.btn_star)
            .setOngoing(true)
            .build()
    }
}

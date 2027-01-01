package com.example.stroboscope

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var seekFreq: SeekBar
    private lateinit var seekDur: SeekBar
    private lateinit var txtFreq: TextView
    private lateinit var txtDur: TextView
    private lateinit var btnStart: Button
    private lateinit var btnSOS: Button

    private lateinit var cameraManager: CameraManager
    private var cameraId: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Инициализация камеры
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in cameraManager.cameraIdList) {
            val chars = cameraManager.getCameraCharacteristics(id)
            if (chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
                cameraId = id
                break
            }
        }

        // WakeLock — чтобы экран не гас
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "Strobe::wake")

        seekFreq = findViewById(R.id.seekFreq)
        seekDur = findViewById(R.id.seekDur)
        txtFreq = findViewById(R.id.txtFreq)
        txtDur = findViewById(R.id.txtDur)
        btnStart = findViewById(R.id.btnStart)
        btnSOS = findViewById(R.id.btnSOS)

        seekFreq.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                txtFreq.text = "${p + 10} мс"
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        seekDur.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                txtDur.text = "${p + 10} мс"
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        seekFreq.progress = 190
        seekDur.progress = 40

        btnStart.setOnClickListener {
            if (ensurePermissions()) toggleStrobe()
        }
        btnSOS.setOnClickListener {
            if (ensurePermissions()) startSOS()
        }
    }

    private fun toggleStrobe() {
        if (running) {
            stopStrobe()
        } else {
            startStrobe(seekFreq.progress + 10, seekDur.progress + 10)
        }
    }

    private fun startStrobe(freqMs: Int, durMs: Int) {
        if (cameraId == null) {
            Toast.makeText(this, "Вспышка не найдена", Toast.LENGTH_LONG).show()
            return
        }
        running = true
        btnStart.text = "СТОП"
        btnSOS.isEnabled = false
        wakeLock?.acquire()
        strobeLoop(freqMs, durMs)
    }

    private fun strobeLoop(freqMs: Int, durMs: Int) {
        if (!running) return
        try {
            setTorch(true)
        } catch (_: Exception) {}
        handler.postDelayed({
            try {
                setTorch(false)
            } catch (_: Exception) {}
            handler.postDelayed({
                strobeLoop(freqMs, durMs)
            }, (freqMs - durMs).coerceAtLeast(10).toLong())
        }, durMs.toLong())
    }

    private fun startSOS() {
        if (cameraId == null) {
            Toast.makeText(this, "Вспышка не найдена", Toast.LENGTH_LONG).show()
            return
        }
        running = true
        btnStart.text = "СТОП"
        btnSOS.isEnabled = false
        wakeLock?.acquire()
        sosLoop(0)
    }

    // SOS: · · · — — — · · ·
    // короткая=200мс, длинная=600мс, пауза между знаками=200мс, между буквами=600мс, между словами=1400мс
    private val sosPattern = listOf(
        200, 200, 200, 200, 200, 200,  // S: · · ·
        600, 200, 600, 200, 600, 200,  // O: — — —
        200, 200, 200, 200, 200, 1400  // S: · · · + пауза
    )

    private fun sosLoop(index: Int) {
        if (!running) return
        if (index >= sosPattern.size) {
            sosLoop(0)
            return
        }
        val duration = sosPattern[index]
        val isOn = index % 2 == 0
        try {
            setTorch(isOn)
        } catch (_: Exception) {}
        handler.postDelayed({
            sosLoop(index + 1)
        }, duration.toLong())
    }

    private fun stopStrobe() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try { setTorch(false) } catch (_: Exception) {}
        if (wakeLock?.isHeld == true) wakeLock?.release()
        btnStart.text = "СТАРТ"
        btnSOS.isEnabled = true
    }

    private fun setTorch(on: Boolean) {
        cameraId?.let { cameraManager.setTorchMode(it, on) }
    }

    private fun ensurePermissions(): Boolean {
        val perms = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        val needed = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        return if (needed.isEmpty()) true
        else {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 100)
            false
        }
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(rc, perms, res)
        if (res.all { it == PackageManager.PERMISSION_GRANTED }) {
            Toast.makeText(this, "Разрешения получены", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Нужны разрешения для вспышки", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        stopStrobe()
        super.onDestroy()
    }
}

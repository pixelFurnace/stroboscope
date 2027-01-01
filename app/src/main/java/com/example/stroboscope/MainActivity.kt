package com.example.stroboscope

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
    private var running = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        seekFreq = findViewById(R.id.seekFreq)
        seekDur = findViewById(R.id.seekDur)
        txtFreq = findViewById(R.id.txtFreq)
        txtDur = findViewById(R.id.txtDur)

        seekFreq.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                val v = (p + 10).coerceAtLeast(20)
                txtFreq.text = "$v мс"
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        seekDur.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {
                val v = (p + 10).coerceAtLeast(10)
                txtDur.text = "$v мс"
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        seekFreq.progress = 190
        seekDur.progress = 40

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (ensurePermissions()) toggleStrobe()
        }
        findViewById<Button>(R.id.btnSOS).setOnClickListener {
            if (ensurePermissions()) startSOS()
        }
    }

    private fun toggleStrobe() {
        val intent = Intent(this, StrobeService::class.java).apply {
            action = if (running) StrobeService.ACTION_STOP else StrobeService.ACTION_START
            putExtra(StrobeService.EXTRA_FREQ, seekFreq.progress + 10)
            putExtra(StrobeService.EXTRA_DUR, seekDur.progress + 10)
        }
        ContextCompat.startForegroundService(this, intent)
        running = !running
        (findViewById<Button>(R.id.btnStart)).text = if (running) "СТОП" else "СТАРТ"
    }

    private fun startSOS() {
        val intent = Intent(this, StrobeService::class.java).apply {
            action = StrobeService.ACTION_SOS
        }
        ContextCompat.startForegroundService(this, intent)
        running = true
        findViewById<Button>(R.id.btnStart).text = "СТОП"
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
        if (res.firstOrNull() != PackageManager.PERMISSION_GRANTED)
            Toast.makeText(this, "Нужны разрешения для вспышки", Toast.LENGTH_LONG).show()
    }
}

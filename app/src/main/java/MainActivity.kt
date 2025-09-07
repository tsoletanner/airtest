package com.thermasol.airtest

import android.content.Intent
import android.os.Bundle
import android.view.SurfaceView
import androidx.appcompat.app.AppCompatActivity
import com.thermasol.airtest.R

class MainActivity : AppCompatActivity() {
    private lateinit var surfaceView: SurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        surfaceView = findViewById(R.id.surface_view)

        // Start AirPlay service
        val intent = Intent(this, AirPlayService::class.java)
        startService(intent)
    }
}
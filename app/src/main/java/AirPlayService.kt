package com.thermasol.airtest

import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder

class AirPlayService : Service() {
    private lateinit var airPlayServer: AirPlayServer
    private lateinit var bonjourService: BonjourService

    override fun onCreate() {
        super.onCreate()
        setupAirPlayServer()
        startBonjourAdvertisement()
    }

    private fun setupAirPlayServer() {
        airPlayServer = AirPlayServer(7000, this, android.view.SurfaceView(this)) // port, context, surfaceView
        airPlayServer.start()
    }

    private fun startBonjourAdvertisement() {
        bonjourService = BonjourService(this)
        bonjourService.advertiseAirPlay(
            deviceName = Build.MODEL,
            port = 7000
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
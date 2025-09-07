package com.thermasol.airtest

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.provider.Settings
import android.util.Log
import java.security.MessageDigest

class BonjourService(private val context: Context) {
    private lateinit var nsdManager: NsdManager
    private lateinit var serviceInfo: NsdServiceInfo

    fun advertiseAirPlay(deviceName: String, port: Int) {
        nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager

        serviceInfo = NsdServiceInfo().apply {
            serviceName = deviceName
            serviceType = "_airplay._tcp"
            this.port = port

            // AirPlay TXT records
            setAttribute("deviceid", getDeviceId())
            setAttribute("features", "0x5A7FFFF7")
            setAttribute("model", "AppleTV3,2")
            setAttribute("srcvers", "220.68")
        }

        nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
    }

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            Log.e("Bonjour", "Registration failed: $errorCode")
        }

        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
            Log.e("Bonjour", "Unregistration failed: $errorCode")
        }

        override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
            Log.d("Bonjour", "Service registered: ${serviceInfo.serviceName}")
        }

        override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
            Log.d("Bonjour", "Service unregistered")
        }
    }

    private fun getDeviceId(): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        val digest = MessageDigest.getInstance("SHA-1")
        val hash = digest.digest(androidId.toByteArray())
        return hash.joinToString("") { "%02x".format(it) }.take(12)
    }
}
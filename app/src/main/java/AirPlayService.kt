class AirPlayService : Service() {
    private lateinit var airPlayServer: AirPlayServer
    private lateinit var bonjourService: BonjourService

    override fun onCreate() {
        super.onCreate()
        setupAirPlayServer()
        startBonjourAdvertisement()
    }

    private fun setupAirPlayServer() {
        airPlayServer = AirPlayServer(7000) // AirPlay typically uses port 7000
        airPlayServer.start()
    }

    private fun startBonjourAdvertisement() {
        bonjourService = BonjourService()
        bonjourService.advertiseAirPlay(
            deviceName = Build.MODEL,
            port = 7000
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
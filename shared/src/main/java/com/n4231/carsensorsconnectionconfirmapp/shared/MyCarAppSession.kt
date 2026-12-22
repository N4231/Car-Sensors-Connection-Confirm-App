package com.n4231.carsensorsconnectionconfirmapp.shared

import android.content.Intent
import androidx.car.app.Screen
import androidx.car.app.Session

class MyCarAppSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        return VehicleStatusScreen(carContext)
    }
}
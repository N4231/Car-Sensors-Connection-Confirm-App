package com.n4231.carsensorsconnectionconfirmapp.shared

import android.Manifest
import android.content.pm.PackageManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.annotations.ExperimentalCarApi
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.climate.CarClimateProfileCallback
import androidx.car.app.hardware.climate.ClimateProfileRequest
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.*
import androidx.car.app.model.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.Executor
import java.util.Locale

class VehicleStatusScreen(carContext: CarContext) : Screen(carContext) {

    private val executor: Executor = ContextCompat.getMainExecutor(carContext)
    private var isRegistered = false

    // リスナー定義
    private val speedListener = OnCarDataAvailableListener<Speed> { data ->
        val rawMps = data.rawSpeedMetersPerSecond.value
        val displayMps = data.displaySpeedMetersPerSecond.value
        
        val rawKmh = if (data.rawSpeedMetersPerSecond.status == CarValue.STATUS_SUCCESS && rawMps != null) rawMps * 3.6f else null
        val displayKmh = if (data.displaySpeedMetersPerSecond.status == CarValue.STATUS_SUCCESS && displayMps != null) displayMps * 3.6f else null
        
        VehicleDataManager.updateCarData { it.copy(
            rawSpeedKmh = rawKmh,
            rawSpeedStatus = data.rawSpeedMetersPerSecond.status,
            displaySpeedKmh = displayKmh,
            displaySpeedStatus = data.displaySpeedMetersPerSecond.status
        ) }
        invalidate()
    }

    private val energyListener = OnCarDataAvailableListener<EnergyLevel> { data ->
        val fuel = if (data.fuelPercent.status == CarValue.STATUS_SUCCESS) data.fuelPercent.value else null
        val range = if (data.rangeRemainingMeters.status == CarValue.STATUS_SUCCESS) data.rangeRemainingMeters.value else null
        VehicleDataManager.updateCarData { it.copy(
            fuelLevelPercent = fuel, 
            rangeMeters = range,
            fuelStatus = data.fuelPercent.status
        ) }
        invalidate()
    }

    private val mileageListener = OnCarDataAvailableListener<Mileage> { data ->
        val odometer = if (data.odometerMeters.status == CarValue.STATUS_SUCCESS) data.odometerMeters.value?.let { it / 1000f } else null
        VehicleDataManager.updateCarData { it.copy(
            odometerKm = odometer,
            odometerStatus = data.odometerMeters.status
        ) }
        invalidate()
    }

    private val locationListener = OnCarDataAvailableListener<CarHardwareLocation> { data ->
        val location = if (data.location.status == CarValue.STATUS_SUCCESS) data.location.value else null
        VehicleDataManager.updateCarData { 
            it.copy(
                latitude = location?.latitude,
                longitude = location?.longitude,
                altitude = if (location?.hasAltitude() == true) location.altitude else null,
                locationAccuracy = if (location?.hasAccuracy() == true) location.accuracy else null,
                locationStatus = data.location.status
            )
        }
        invalidate()
    }

    private val gyroListener = OnCarDataAvailableListener<Gyroscope> { data ->
        val rotations = if (data.rotations.status == CarValue.STATUS_SUCCESS) data.rotations.value else null
        VehicleDataManager.updateCarData { 
            it.copy(
                gyro = rotations?.let { r -> Triple(r[0], r[1], r[2]) },
                sensorStatus = data.rotations.status
            )
        }
        invalidate()
    }

    private val accelListener = OnCarDataAvailableListener<Accelerometer> { data ->
        val forces = if (data.forces.status == CarValue.STATUS_SUCCESS) data.forces.value else null
        VehicleDataManager.updateCarData { 
            it.copy(
                accel = forces?.let { f -> Triple(f[0], f[1], f[2]) }
            )
        }
        invalidate()
    }

    private val compassListener = OnCarDataAvailableListener<Compass> { data ->
        val orientations = if (data.orientations.status == CarValue.STATUS_SUCCESS) data.orientations.value else null
        VehicleDataManager.updateCarData { 
            it.copy(
                compass = orientations?.let { o -> Triple(o[0], o[1], o[2]) }
            )
        }
        invalidate()
    }

    private val tollListener = OnCarDataAvailableListener<TollCard> { data ->
        val state = if (data.cardState.status == CarValue.STATUS_SUCCESS) {
            when (data.cardState.value) {
                TollCard.TOLLCARD_STATE_VALID -> "挿入済み (有効)"
                TollCard.TOLLCARD_STATE_INVALID -> "挿入済み (無効)"
                TollCard.TOLLCARD_STATE_NOT_INSERTED -> "未挿入"
                else -> "不明"
            }
        } else "取得不可"
        VehicleDataManager.updateCarData { it.copy(
            tollCard = state,
            tollStatus = data.cardState.status
        ) }
        invalidate()
    }

    @OptIn(ExperimentalCarApi::class)
    private val evStatusListener = OnCarDataAvailableListener<EvStatus> { data ->
        val portOpen = if (data.evChargePortOpen.status == CarValue.STATUS_SUCCESS) {
            if (data.evChargePortOpen.value == true) "開" else "閉"
        } else "?"
        val portConnected = if (data.evChargePortConnected.status == CarValue.STATUS_SUCCESS) {
            if (data.evChargePortConnected.value == true) "接続中" else "未接続"
        } else "?"
        VehicleDataManager.updateCarData { it.copy(
            evStatus = "ポート:$portOpen / 接続:$portConnected",
            evStatusStatus = data.evChargePortOpen.status
        ) }
        invalidate()
    }

    @OptIn(ExperimentalCarApi::class)
    private val climateCallback = object : CarClimateProfileCallback {
        override fun onHvacPowerProfileAvailable(hvacPowerProfile: androidx.car.app.hardware.climate.HvacPowerProfile) {
            VehicleDataManager.updateCarData { it.copy(
                climateProfile = "空調電源制御: 対応",
                climateProfileStatus = CarValue.STATUS_SUCCESS
            ) }
            invalidate()
        }
    }

    init {
        VehicleDataManager.updateCarData { it.copy(
            apiLevel = carContext.carAppApiLevel,
            debugMessage = "Screen Initialized (Level ${carContext.carAppApiLevel})"
        ) }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                unregisterListeners()
            }
        })
        checkAndRequestPermissions()
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            "android.car.permission.CAR_SPEED",
            "android.car.permission.CAR_ENERGY",
            "android.car.permission.CAR_INFO",
            "com.google.android.gms.permission.CAR_SPEED",
            "com.google.android.gms.permission.CAR_FUEL",
            "com.google.android.gms.permission.CAR_MILEAGE"
        )
        
        if (carContext.carAppApiLevel >= 5) {
            permissions.add("android.car.permission.CONTROL_CAR_CLIMATE")
        }

        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(carContext, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            VehicleDataManager.updatePhoneData { it.copy(carPermissionGranted = true) }
            registerListeners()
        } else {
            VehicleDataManager.updatePhoneData { it.copy(carPermissionGranted = false) }
            carContext.requestPermissions(permissions) { granted, rejected ->
                if (granted.isNotEmpty()) {
                    VehicleDataManager.updatePhoneData { it.copy(carPermissionGranted = true) }
                    registerListeners()
                } else {
                    VehicleDataManager.updateCarData { it.copy(debugMessage = "Permissions Rejected: $rejected") }
                }
                invalidate()
            }
        }
    }

    @OptIn(ExperimentalCarApi::class)
    private fun registerListeners() {
        if (isRegistered) return
        try {
            VehicleDataManager.updateCarData { it.copy(debugMessage = "Registering Listeners...") }
            val hardwareManager = carContext.getCarService(CarHardwareManager::class.java)
            val carInfo = hardwareManager.carInfo
            val carSensors = hardwareManager.carSensors

            // API 3+
            carInfo.addSpeedListener(executor, speedListener)
            carInfo.addEnergyLevelListener(executor, energyListener)
            carInfo.addMileageListener(executor, mileageListener)
            carInfo.addTollListener(executor, tollListener)
            carSensors.addCarHardwareLocationListener(CarSensors.UPDATE_RATE_NORMAL, executor, locationListener)
            carSensors.addGyroscopeListener(CarSensors.UPDATE_RATE_NORMAL, executor, gyroListener)
            carSensors.addAccelerometerListener(CarSensors.UPDATE_RATE_NORMAL, executor, accelListener)
            carSensors.addCompassListener(CarSensors.UPDATE_RATE_NORMAL, executor, compassListener)

            carInfo.fetchModel(executor) { model ->
                val info = listOfNotNull(
                    if (model.manufacturer.status == CarValue.STATUS_SUCCESS) model.manufacturer.value else null,
                    if (model.name.status == CarValue.STATUS_SUCCESS) model.name.value else null,
                    if (model.year.status == CarValue.STATUS_SUCCESS) model.year.value?.toString() else null
                ).joinToString(" ")
                VehicleDataManager.updateCarData { it.copy(
                    carModel = if (info.isEmpty()) null else info,
                    modelStatus = model.manufacturer.status
                ) }
                invalidate()
            }

            carInfo.fetchEnergyProfile(executor) { profile ->
                val fuelTypes = if (profile.fuelTypes.status == CarValue.STATUS_SUCCESS) {
                    profile.fuelTypes.value?.joinToString(", ") { type ->
                        when (type) {
                            EnergyProfile.FUEL_TYPE_UNLEADED -> "無鉛ガソリン"
                            EnergyProfile.FUEL_TYPE_LEADED -> "有鉛ガソリン"
                            EnergyProfile.FUEL_TYPE_DIESEL_1 -> "軽油1"
                            EnergyProfile.FUEL_TYPE_DIESEL_2 -> "軽油2"
                            EnergyProfile.FUEL_TYPE_BIODIESEL -> "バイオディーゼル"
                            EnergyProfile.FUEL_TYPE_E85 -> "E85"
                            EnergyProfile.FUEL_TYPE_LPG -> "LPG"
                            EnergyProfile.FUEL_TYPE_CNG -> "CNG"
                            EnergyProfile.FUEL_TYPE_LNG -> "LNG"
                            EnergyProfile.FUEL_TYPE_ELECTRIC -> "電気"
                            EnergyProfile.FUEL_TYPE_HYDROGEN -> "水素"
                            else -> "その他"
                        }
                    }
                } else null
                VehicleDataManager.updateCarData { it.copy(
                    energyProfile = fuelTypes,
                    energyProfileStatus = profile.fuelTypes.status
                ) }
                invalidate()
            }

            // API 5+ (EV Status - Experimental)
            try {
                carInfo.addEvStatusListener(executor, evStatusListener)
            } catch (e: Exception) {
                VehicleDataManager.updateCarData { it.copy(evStatusStatus = CarDataStatus.UNIMPLEMENTED) }
            }

            // API 7+
            if (carContext.carAppApiLevel >= 7) {
                carInfo.fetchExteriorDimensions(executor) { dim ->
                    val values = dim.exteriorDimensions.value
                    val info = if (dim.exteriorDimensions.status == CarValue.STATUS_SUCCESS && values != null) {
                        val h = values.getOrNull(ExteriorDimensions.HEIGHT_INDEX)
                        val w = values.getOrNull(ExteriorDimensions.WIDTH_INDEX)
                        val l = values.getOrNull(ExteriorDimensions.LENGTH_INDEX)
                        "H:${h ?: "?"} W:${w ?: "?"} L:${l ?: "?"} (mm)"
                    } else null
                    VehicleDataManager.updateCarData { it.copy(
                        exteriorDimensions = info,
                        exteriorDimensionsStatus = dim.exteriorDimensions.status
                    ) }
                    invalidate()
                }
            }

            // API 5+ (Climate - Experimental)
            if (carContext.carAppApiLevel >= 5) {
                try {
                    val carClimate = hardwareManager.carClimate
                    carClimate.fetchClimateProfile(executor, ClimateProfileRequest.Builder().build(), climateCallback)
                } catch (e: Exception) {
                    VehicleDataManager.updateCarData { it.copy(climateProfileStatus = CarDataStatus.UNIMPLEMENTED) }
                }
            }

            isRegistered = true
            VehicleDataManager.updateCarData { it.copy(debugMessage = "Listeners Registered OK") }
        } catch (e: SecurityException) {
            VehicleDataManager.updateCarData { it.copy(debugMessage = "SecurityException: ${e.message}") }
        } catch (e: Exception) {
            VehicleDataManager.updateCarData { it.copy(debugMessage = "Error: ${e.javaClass.simpleName}: ${e.message}") }
            e.printStackTrace()
        }
    }

    private fun unregisterListeners() {
        if (!isRegistered) return
        try {
            val hardwareManager = carContext.getCarService(CarHardwareManager::class.java)
            val carInfo = hardwareManager.carInfo
            val carSensors = hardwareManager.carSensors

            carInfo.removeSpeedListener(speedListener)
            carInfo.removeEnergyLevelListener(energyListener)
            carInfo.removeMileageListener(mileageListener)
            carInfo.removeTollListener(tollListener)
            carSensors.removeCarHardwareLocationListener(locationListener)
            carSensors.removeGyroscopeListener(gyroListener)
            carSensors.removeAccelerometerListener(accelListener)
            carSensors.removeCompassListener(compassListener)
            
            try {
                carInfo.removeEvStatusListener(evStatusListener)
            } catch (e: Exception) {}

            isRegistered = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onGetTemplate(): Template {
        val carData = VehicleDataManager.carData.value
        
        // 昼夜モードの更新
        VehicleDataManager.updateCarData { it.copy(isDarkMode = carContext.isDarkMode) }

        val pane = Pane.Builder().apply {
            val rawSpeedStr = carData.rawSpeedKmh?.let { String.format(Locale.US, "%.1f", it) } ?: CarDataStatus.toString(carData.rawSpeedStatus)
            val dispSpeedStr = carData.displaySpeedKmh?.let { String.format(Locale.US, "%.1f", it) } ?: CarDataStatus.toString(carData.displaySpeedStatus)
            
            addRow(Row.Builder()
                .setTitle("車速 (Raw / Display)")
                .addText("$rawSpeedStr / $dispSpeedStr km/h")
                .build())
            
            addRow(Row.Builder()
                .setTitle("APIレベル")
                .addText("ホスト API Level: ${carData.apiLevel}")
                .build())

            addRow(Row.Builder()
                .setTitle("デバッグ情報")
                .addText(carData.debugMessage ?: "なし")
                .build())
        }.build()

        return PaneTemplate.Builder(pane)
            .setHeaderAction(Action.APP_ICON)
            .setTitle("車両ステータス診断")
            .build()
    }
}

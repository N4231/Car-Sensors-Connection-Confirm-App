package com.n4231.carsensorsconnectionconfirmapp.shared

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// 車両データのステータス定数
object CarDataStatus {
    const val UNKNOWN = 0
    const val SUCCESS = 1
    const val UNAVAILABLE = 2
    const val UNIMPLEMENTED = 3
    const val PERMISSION_DENIED = 4
    const val INITIALIZING = 5

    fun toString(status: Int): String = when (status) {
        SUCCESS -> "正常"
        UNAVAILABLE -> "車両未対応/データなし"
        UNIMPLEMENTED -> "ホスト未実装"
        PERMISSION_DENIED -> "権限エラー"
        INITIALIZING -> "接続待ち..."
        else -> "取得不可"
    }
}

data class CarData(
    val apiLevel: Int? = null,
    val rawSpeedKmh: Float? = null,
    val rawSpeedStatus: Int = CarDataStatus.INITIALIZING,
    val displaySpeedKmh: Float? = null,
    val displaySpeedStatus: Int = CarDataStatus.INITIALIZING,
    val gear: Int? = null,
    val gearStatus: Int = CarDataStatus.INITIALIZING,
    val fuelLevelPercent: Float? = null,
    val fuelStatus: Int = CarDataStatus.INITIALIZING,
    val rangeMeters: Float? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitude: Double? = null,
    val locationAccuracy: Float? = null,
    val locationStatus: Int = CarDataStatus.INITIALIZING,
    val odometerKm: Float? = null,
    val odometerStatus: Int = CarDataStatus.INITIALIZING,
    val carModel: String? = null,
    val modelStatus: Int = CarDataStatus.INITIALIZING,
    val gyro: Triple<Float, Float, Float>? = null,
    val accel: Triple<Float, Float, Float>? = null,
    val compass: Triple<Float, Float, Float>? = null,
    val sensorStatus: Int = CarDataStatus.INITIALIZING,
    val tollCard: String? = null,
    val tollStatus: Int = CarDataStatus.INITIALIZING,
    val energyProfile: String? = null,
    val energyProfileStatus: Int = CarDataStatus.INITIALIZING,
    val evStatus: String? = null,
    val evStatusStatus: Int = CarDataStatus.INITIALIZING,
    val exteriorDimensions: String? = null,
    val exteriorDimensionsStatus: Int = CarDataStatus.INITIALIZING,
    val climateProfile: String? = null,
    val climateProfileStatus: Int = CarDataStatus.INITIALIZING,
    val isDarkMode: Boolean? = null,
    val debugMessage: String? = null
)

data class PhoneData(
    val connectionStatus: String = "未接続",
    val satelliteCount: Int? = null,
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val gyro: Triple<Float, Float, Float>? = null,
    val accel: Triple<Float, Float, Float>? = null,
    val locationPermissionGranted: Boolean = false,
    val carPermissionGranted: Boolean = false
)

object VehicleDataManager {
    private val _carData = MutableStateFlow(CarData())
    val carData: StateFlow<CarData> = _carData.asStateFlow()

    private val _phoneData = MutableStateFlow(PhoneData())
    val phoneData: StateFlow<PhoneData> = _phoneData.asStateFlow()

    fun updateCarData(update: (CarData) -> CarData) {
        _carData.value = update(_carData.value)
    }

    fun updatePhoneData(update: (PhoneData) -> PhoneData) {
        _phoneData.value = update(_phoneData.value)
    }
}

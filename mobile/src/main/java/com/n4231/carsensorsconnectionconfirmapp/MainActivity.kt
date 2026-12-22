package com.n4231.carsensorsconnectionconfirmapp

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.car.app.connection.CarConnection
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.n4231.carsensorsconnectionconfirmapp.R
import com.n4231.carsensorsconnectionconfirmapp.shared.CarDataStatus
import com.n4231.carsensorsconnectionconfirmapp.shared.VehicleDataManager
import com.n4231.carsensorsconnectionconfirmapp.ui.theme.CarSensorsConnectionConfirmAppTheme
import java.util.Locale

class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var locationManager: LocationManager
    private lateinit var sensorManager: SensorManager
    private var gyroSensor: Sensor? = null
    private var accelSensor: Sensor? = null

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val count = status.satelliteCount
            var usedInFix = 0
            for (i in 0 until count) {
                if (status.usedInFix(i)) usedInFix++
            }
            VehicleDataManager.updatePhoneData { it.copy(satelliteCount = usedInFix) }
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val percent = if (scale > 0) (level * 100 / scale.toFloat()).toInt() else 0
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            
            VehicleDataManager.updatePhoneData { 
                it.copy(
                    batteryPercent = percent, 
                    isCharging = isCharging
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        
        // Android Auto 接続状態の監視
        CarConnection(this).type.observe(this) { type ->
            val statusRes = when (type) {
                CarConnection.CONNECTION_TYPE_NOT_CONNECTED -> R.string.status_disconnected
                CarConnection.CONNECTION_TYPE_NATIVE -> R.string.status_connected_native
                CarConnection.CONNECTION_TYPE_PROJECTION -> R.string.status_connected_projection
                else -> R.string.status_unknown
            }
            VehicleDataManager.updatePhoneData { it.copy(connectionStatus = getString(statusRes)) }
        }

        setContent {
            CarSensorsConnectionConfirmAppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                        DashboardScreen(Modifier.padding(innerPadding)) {
                            requestAppPermissions()
                        }
                    }
                }
            }
        }
    }

    private fun requestAppPermissions() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            100
        )
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        
        gyroSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        
        val locGranted = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        VehicleDataManager.updatePhoneData { 
            it.copy(locationPermissionGranted = locGranted)
        }

        if (locGranted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager.registerGnssStatusCallback(mainExecutor, gnssStatusCallback)
            } else {
                @Suppress("DEPRECATION")
                locationManager.registerGnssStatusCallback(gnssStatusCallback, Handler(Looper.getMainLooper()))
            }
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(batteryReceiver)
        sensorManager.unregisterListener(this)
        locationManager.unregisterGnssStatusCallback(gnssStatusCallback)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                VehicleDataManager.updatePhoneData { 
                    it.copy(gyro = Triple(event.values[0], event.values[1], event.values[2]))
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                VehicleDataManager.updatePhoneData { 
                    it.copy(accel = Triple(event.values[0], event.values[1], event.values[2]))
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

@Composable
fun DashboardScreen(modifier: Modifier = Modifier, onRequestPermission: () -> Unit) {
    val carData by VehicleDataManager.carData.collectAsStateWithLifecycle()
    val phoneData by VehicleDataManager.phoneData.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.connection_status, phoneData.connectionStatus),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (phoneData.connectionStatus.contains("中") || phoneData.connectionStatus.contains("Connected")) Color(0xFF4CAF50) else Color.Red
                )
                if (phoneData.connectionStatus.contains("中") || phoneData.connectionStatus.contains("Connected")) {
                    val apiInfo = carData.apiLevel?.let { " (${stringResource(R.string.host_api_level, it)})" } ?: ""
                    val connectionInfo = if (phoneData.isCharging) stringResource(R.string.wired_connection) else stringResource(R.string.wireless_connection)
                    Text(text = "$connectionInfo$apiInfo", fontSize = 20.sp, color = Color.Gray)
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Box(modifier = Modifier.fillMaxWidth().background(Color.LightGray.copy(alpha = 0.2f)).padding(8.dp)) {
                    Column {
                        Text(
                            text = if (phoneData.locationPermissionGranted) stringResource(R.string.permission_location_ok) else stringResource(R.string.permission_location_ng),
                            fontSize = 18.sp,
                            color = if (phoneData.locationPermissionGranted) Color(0xFF2E7D32) else Color.Red
                        )
                        if (!phoneData.locationPermissionGranted) {
                            Button(onClick = onRequestPermission, modifier = Modifier.padding(top = 8.dp)) {
                                Text(stringResource(R.string.button_request_permission))
                            }
                        }
                        carData.debugMessage?.let {
                            Text(text = stringResource(R.string.internal_log, it), fontSize = 14.sp, color = Color.Blue, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        }

        item { SectionHeader(stringResource(R.string.section_dhu_basic)) }
        
        item { 
            val rawStr = carData.rawSpeedKmh?.let { "%.1f".format(it) } ?: getStatusString(carData.rawSpeedStatus)
            val dispStr = carData.displaySpeedKmh?.let { "%.1f".format(it) } ?: getStatusString(carData.displaySpeedStatus)
            DataItem(stringResource(R.string.label_speed) + " (Raw/Disp)", "$rawStr / $dispStr km/h") 
        }

        item { DataItem(stringResource(R.string.label_location), if (carData.latitude != null) "Lat: %.4f\nLon: %.4f".format(carData.latitude, carData.longitude) else getStatusString(carData.locationStatus)) }
        item { DataItem(stringResource(R.string.label_altitude), carData.altitude?.let { "%.1f m".format(it) } ?: getStatusString(carData.locationStatus)) }
        item { DataItem(stringResource(R.string.label_accuracy), carData.locationAccuracy?.let { "%.1f m".format(it) } ?: getStatusString(carData.locationStatus)) }
        item { DataItem(stringResource(R.string.label_odometer), carData.odometerKm?.let { "%.1f km".format(it) } ?: getStatusString(carData.odometerStatus)) }
        item { DataItem(stringResource(R.string.label_etc), carData.tollCard?.let { translateEtc(it) } ?: getStatusString(carData.tollStatus)) }
        item { DataItem(stringResource(R.string.label_fuel_type), carData.energyProfile ?: stringResource(R.string.status_data_waiting)) }
        item { DataItem(stringResource(R.string.label_car_model), carData.carModel ?: getStatusString(carData.modelStatus)) }
        
        item { 
            val compass = carData.compass
            DataItem(stringResource(R.string.label_compass), compass?.let { "Az:%.0f° P:%.1f° R:%.1f°".format(Locale.US, it.first, it.second, it.third) } ?: getStatusString(carData.sensorStatus)) 
        }

        item {
            val isDark = carData.isDarkMode
            DataItem(stringResource(R.string.label_daynight), when(isDark) {
                true -> stringResource(R.string.night_mode_text)
                false -> stringResource(R.string.day_mode)
                null -> getStatusString(CarDataStatus.INITIALIZING)
            })
        }
        
        item { 
            val gyro = carData.gyro
            DataItem(stringResource(R.string.label_dhu_gyro), gyro?.let { "x:%.2f y:%.2f z:%.2f".format(Locale.US, it.first, it.second, it.third) } ?: getStatusString(carData.sensorStatus)) 
        }
        item { 
            val accel = carData.accel
            DataItem(stringResource(R.string.label_dhu_accel), accel?.let { "x:%.2f y:%.2f z:%.2f".format(Locale.US, it.first, it.second, it.third) } ?: getStatusString(carData.sensorStatus)) 
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            SectionHeader(stringResource(R.string.section_dhu_advanced))
        }
        item { DataItem(stringResource(R.string.label_exterior_dim), carData.exteriorDimensions ?: getStatusString(carData.exteriorDimensionsStatus)) }
        item { DataItem(stringResource(R.string.label_climate_profile), carData.climateProfile ?: getStatusString(carData.climateProfileStatus)) }
        item { DataItem(stringResource(R.string.label_fuel_level), carData.fuelLevelPercent?.let { "%.1f %%".format(it) } ?: getStatusString(carData.fuelStatus)) }
        item { DataItem(stringResource(R.string.label_range), carData.rangeMeters?.let { "%.0f m".format(it) } ?: getStatusString(carData.fuelStatus)) }
        item { DataItem(stringResource(R.string.label_ev_status), carData.evStatus?.let { translateEv(it) } ?: getStatusString(carData.evStatusStatus)) }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            SectionHeader(stringResource(R.string.section_phone))
        }

        item { DataItem(stringResource(R.string.label_satellites), phoneData.satelliteCount?.toString() ?: stringResource(R.string.status_data_waiting)) }
        item { 
            val gyro = phoneData.gyro
            DataItem(stringResource(R.string.label_phone_gyro), gyro?.let { "x:%.2f y:%.2f z:%.2f".format(Locale.US, it.first, it.second, it.third) } ?: stringResource(R.string.status_data_none)) 
        }
        item { 
            val accel = phoneData.accel
            DataItem(stringResource(R.string.label_phone_accel), accel?.let { "x:%.2f y:%.2f z:%.2f".format(Locale.US, it.first, it.second, it.third) } ?: stringResource(R.string.status_data_none)) 
        }
        item { DataItem(stringResource(R.string.label_phone_battery), phoneData.batteryPercent?.let { "$it %" } ?: getStatusString(CarDataStatus.UNKNOWN)) }
    }
}

@Composable
fun getStatusString(status: Int): String {
    return when (status) {
        CarDataStatus.SUCCESS -> stringResource(R.string.status_data_success)
        CarDataStatus.UNAVAILABLE -> stringResource(R.string.status_data_unavailable)
        CarDataStatus.UNIMPLEMENTED -> stringResource(R.string.status_data_unimplemented)
        CarDataStatus.PERMISSION_DENIED -> stringResource(R.string.status_data_denied)
        CarDataStatus.INITIALIZING -> stringResource(R.string.status_data_waiting)
        else -> stringResource(R.string.status_data_none)
    }
}

@Composable
fun translateEtc(status: String): String {
    return when (status) {
        "挿入済み (有効)" -> stringResource(R.string.etc_inserted)
        "挿入済み (無効)" -> stringResource(R.string.etc_invalid)
        "未挿入" -> stringResource(R.string.etc_not_inserted)
        else -> status
    }
}

@Composable
fun translateEv(status: String): String {
    return status.replace("ポート:開", "Port:" + stringResource(R.string.ev_port_open))
                 .replace("ポート:閉", "Port:" + stringResource(R.string.ev_port_closed))
                 .replace("接続:接続中", "Conn:" + stringResource(R.string.ev_connected))
                 .replace("接続:未接続", "Conn:" + stringResource(R.string.ev_disconnected))
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 24.sp,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp)
    )
    HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun DataItem(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(text = label, fontSize = 18.sp, color = Color.Gray)
        Text(
            text = value,
            fontSize = 32.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 38.sp
        )
    }
}

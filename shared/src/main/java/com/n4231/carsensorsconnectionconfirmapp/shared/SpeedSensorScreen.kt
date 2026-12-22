package com.n4231.carsensorsconnectionconfirmapp.shared

import android.Manifest
import android.content.pm.PackageManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Speed
import androidx.car.app.model.Action
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.Executor
import java.util.Locale

class SpeedSensorScreen(carContext: CarContext) : Screen(carContext) {

    private var currentSpeedKmh: Float? = null
    private var isSensorRegistered = false

    // 非同期処理用のメインスレッドExecutor
    private val executor: Executor = ContextCompat.getMainExecutor(carContext)

    // 速度データを受信した時のリスナー
    private val speedListener = OnCarDataAvailableListener<Speed> { speed ->
        // speed.rawSpeedMetersPerSecond は m/s（秒速メートル）で取得されます
        val mps = speed.rawSpeedMetersPerSecond.value
        currentSpeedKmh = if (mps != null && mps >= 0) {
            // 時速（km/h）に変換
            mps * 3.6f
        } else {
            null
        }
        // UIを再描画（invalidateするとonGetTemplateが再実行されます）
        invalidate()
    }

    init {
        // ライフサイクルを監視して onDestroy 時にリスナーを解除する
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (isSensorRegistered) {
                    try {
                        val hardwareManager = carContext.getCarService(CarHardwareManager::class.java)
                        hardwareManager.carInfo.removeSpeedListener(speedListener)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        })
        checkAndRequestPermissions()
    }

    private fun checkAndRequestPermissions() {
        val permissions = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            "android.car.permission.CAR_SPEED"
        )

        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(carContext, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            registerSpeedSensor()
        } else {
            carContext.requestPermissions(permissions) { grantedPermissions, _ ->
                if (grantedPermissions.contains("android.car.permission.CAR_SPEED") || 
                    grantedPermissions.contains(Manifest.permission.ACCESS_FINE_LOCATION)) {
                    registerSpeedSensor()
                } else {
                    currentSpeedKmh = -1f
                    invalidate()
                }
            }
        }
    }

    private fun registerSpeedSensor() {
        try {
            val hardwareManager = carContext.getCarService(CarHardwareManager::class.java)
            val carInfo = hardwareManager.carInfo
            
            // 車速センサーの変更を監視登録
            carInfo.addSpeedListener(executor, speedListener)
            isSensorRegistered = true
            currentSpeedKmh = null // 初期状態に戻す
        } catch (e: SecurityException) {
            // マニフェストにパーミッションがない、または権限が許可されていない場合
            currentSpeedKmh = -1f // エラーフラグ代わりに利用
        } catch (e: Exception) {
            e.printStackTrace()
        }
        invalidate()
    }

    override fun onGetTemplate(): Template {
        val speedText = when (currentSpeedKmh) {
            null -> "データを取得中..."
            -1f -> "エラー: 権限がありません"
            else -> String.format(Locale.US, "%.1f km/h", currentSpeedKmh)
        }

        // Android AutoのシンプルなUIコンポーネント（Pane）を作成
        val pane = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle("現在の車両速度")
                    .addText(speedText)
                    .build()
            )
            .build()

        return PaneTemplate.Builder(pane)
            .setHeaderAction(Action.APP_ICON)
            .setTitle("車両センサー情報検証")
            .build()
    }
}

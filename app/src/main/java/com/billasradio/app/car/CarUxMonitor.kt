package com.billasradio.app.car

import android.car.Car
import android.car.drivingstate.CarUxRestrictions
import android.car.drivingstate.CarUxRestrictionsManager
import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Safely monitors Android Automotive OS driving / UX distraction restrictions.
 * On phones, TVs, and non-automotive devices this stays false and never touches android.car classes.
 */
class CarUxMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val _isDistractionOptimizationRequired = MutableStateFlow(false)
    val isDistractionOptimizationRequired: StateFlow<Boolean> = _isDistractionOptimizationRequired

    private var car: Car? = null
    private var uxManager: CarUxRestrictionsManager? = null

    init {
        if (appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) {
            startAutomotiveMonitoring()
        }
    }

    private fun startAutomotiveMonitoring() {
        try {
            val carInstance = Car.createCar(appContext) ?: return
            car = carInstance
            val manager = carInstance.getCarManager(Car.CAR_UX_RESTRICTION_SERVICE) as? CarUxRestrictionsManager
                ?: return
            uxManager = manager
            _isDistractionOptimizationRequired.value =
                manager.currentCarUxRestrictions?.isRequiresDistractionOptimization == true
            manager.registerListener { restrictions: CarUxRestrictions? ->
                _isDistractionOptimizationRequired.value =
                    restrictions?.isRequiresDistractionOptimization == true
            }
        } catch (_: Throwable) {
            _isDistractionOptimizationRequired.value = false
        }
    }

    fun release() {
        try {
            uxManager?.unregisterListener()
        } catch (_: Throwable) {
        }
        try {
            car?.disconnect()
        } catch (_: Throwable) {
        }
        uxManager = null
        car = null
    }
}

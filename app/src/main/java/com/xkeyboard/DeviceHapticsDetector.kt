package com.xkeyboard

import android.os.Build

object DeviceHapticsDetector {

    fun isOnePlusOrOppo(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        return m.contains("oneplus") || m.contains("oppo")
    }

    fun isSamsung(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        return m.contains("samsung")
    }

    fun isGoogle(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        return m.contains("google")
    }

    fun isXiaomi(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
    }

    fun getDeviceBrandName(): String {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val model = Build.MODEL
        return when {
            manufacturer.contains("oneplus") -> "OnePlus ($model)"
            manufacturer.contains("oppo") -> "OPPO ($model)"
            manufacturer.contains("samsung") -> "Samsung Galaxy ($model)"
            manufacturer.contains("google") -> "Google Pixel ($model)"
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> "Xiaomi ($model)"
            manufacturer.contains("motorola") || manufacturer.contains("moto") -> "Motorola ($model)"
            manufacturer.contains("nothing") -> "Nothing Phone ($model)"
            manufacturer.contains("sony") -> "Sony Xperia ($model)"
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> "Vivo ($model)"
            manufacturer.contains("realme") -> "Realme ($model)"
            manufacturer.contains("asus") -> "ASUS ($model)"
            else -> "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ($model)"
        }
    }

    fun getHapticEngineTitle(): String {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return when {
            manufacturer.contains("oneplus") -> "OnePlus O-Haptics Engine"
            manufacturer.contains("oppo") -> "OPPO Breeno Touch Haptics"
            manufacturer.contains("samsung") -> "Samsung One UI RichTap Haptics"
            manufacturer.contains("google") -> "Google Pixel Tactile Engine"
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> "Xiaomi Mi-Haptic Engine"
            manufacturer.contains("nothing") -> "Nothing Glyph & Tactile Engine"
            manufacturer.contains("motorola") -> "Motorola Turbo Haptics"
            manufacturer.contains("sony") -> "Sony Dynamic Vibration System"
            else -> "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} Linear Haptic Engine"
        }
    }

    fun getHapticSubtitle(): String {
        val brand = getDeviceBrandName()
        return "$brand • X-Axis Linear Actuator Feedback"
    }

    fun getHapticDescription(): String {
        val model = Build.MODEL
        val manufacturer = Build.MANUFACTURER.lowercase()
        return when {
            manufacturer.contains("oneplus") -> "Detected $model: tuned for signature strong punchy OnePlus O-Haptics (255 max amplitude resonant pulse)."
            manufacturer.contains("samsung") -> "Detected $model: calibrated with Samsung One UI RichTap haptic motor profile."
            manufacturer.contains("google") -> "Detected $model: calibrated with Pixel Core Tactile Actuator profile."
            else -> "Detected $model: auto-detecting hardware motor for natural keystroke vibration."
        }
    }
}

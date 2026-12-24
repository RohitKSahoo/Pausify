package com.rohit.voicepause.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioOutputKind(val modelFile: String, val label: String) {
    NONE("sphere.glb", "Phone Speaker"),
    EARBUDS("earbuds.glb", "Earbuds"),
    HEADPHONES("headphones.glb", "Headphones"),
    WIRED("wired.glb", "Wired Audio"),
    SPEAKER("speaker.glb", "External Speaker")
}

data class DetectedAudioOutput(
    val kind: AudioOutputKind = AudioOutputKind.NONE,
    val deviceName: String? = null
)

/**
 * Observes connected audio output devices in real time via AudioDeviceCallback.
 * Works with zero extra permissions for Speaker/Wired/BLE; optionally inspects
 * BluetoothClass & device name when BLUETOOTH_CONNECT is granted on Android 12+.
 */
class AudioOutputMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private val _outputFlow = MutableStateFlow(detectCurrentOutput())
    val outputFlow: StateFlow<DetectedAudioOutput> = _outputFlow.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refresh()
        }
    }

    fun start() {
        refresh()
        audioManager.registerAudioDeviceCallback(callback, handler)
    }

    fun stop() {
        try {
            audioManager.unregisterAudioDeviceCallback(callback)
        } catch (_: Exception) {
        }
    }

    fun refresh() {
        _outputFlow.value = detectCurrentOutput()
    }

    private fun detectCurrentOutput(): DetectedAudioOutput {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

        // 1. Classic Bluetooth A2DP / SCO
        val btDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
        if (btDevice != null) {
            return classifyBluetooth(btDevice)
        }

        // 2. LE Audio speaker vs headset (Android 12+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val bleSpeaker = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER }
            if (bleSpeaker != null) {
                return DetectedAudioOutput(AudioOutputKind.SPEAKER, bleSpeaker.productName?.toString())
            }
            val bleHeadset = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
            if (bleHeadset != null) {
                return classifyByName(bleHeadset.productName?.toString(), defaultKind = AudioOutputKind.EARBUDS)
            }
        }

        // 3. Wired 3.5mm / USB-C headset or headphones
        val wired = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (wired != null) {
            return DetectedAudioOutput(AudioOutputKind.WIRED, wired.productName?.toString())
        }

        return DetectedAudioOutput(AudioOutputKind.NONE, null)
    }

    @SuppressLint("MissingPermission")
    private fun classifyBluetooth(deviceInfo: AudioDeviceInfo): DetectedAudioOutput {
        val fallbackName = deviceInfo.productName?.toString()
        val canReadBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (!canReadBt) {
            return classifyByName(fallbackName, defaultKind = AudioOutputKind.HEADPHONES)
        }

        return try {
            val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter? = btManager?.adapter
            val connected = adapter?.bondedDevices?.firstOrNull {
                it.name != null && fallbackName != null && it.name.equals(fallbackName, ignoreCase = true)
            }
            val btClass = connected?.bluetoothClass?.deviceClass
            val name = connected?.name ?: fallbackName

            // Prefer name keywords for TWS earbuds since many report generic HEADPHONES class.
            val byName = matchKindByName(name)
            val kind = when {
                byName != null -> byName
                btClass == BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER ||
                    btClass == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO ||
                    btClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO ||
                    btClass == BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> AudioOutputKind.SPEAKER
                btClass == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> AudioOutputKind.EARBUDS
                btClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> AudioOutputKind.HEADPHONES
                else -> AudioOutputKind.HEADPHONES
            }
            DetectedAudioOutput(kind, name)
        } catch (_: SecurityException) {
            classifyByName(fallbackName, defaultKind = AudioOutputKind.HEADPHONES)
        } catch (_: Exception) {
            classifyByName(fallbackName, defaultKind = AudioOutputKind.HEADPHONES)
        }
    }

    private fun classifyByName(name: String?, defaultKind: AudioOutputKind): DetectedAudioOutput =
        DetectedAudioOutput(matchKindByName(name) ?: defaultKind, name)

    private fun matchKindByName(rawName: String?): AudioOutputKind? {
        val n = rawName?.lowercase() ?: return null
        return when {
            listOf("speaker", "soundbar", "boom", "jbl", "flip", "charge", "bose soundlink", "marshall", "car", "audio system")
                .any { it in n } -> AudioOutputKind.SPEAKER
            listOf("bud", "pod", "earbud", "tws", "airpod", "freebud", "wf-", "nothing ear", "pixel bud", "galaxy bud", "oneplus bud", "linkbud", "ear ")
                .any { it in n } -> AudioOutputKind.EARBUDS
            listOf("headphone", "headset", "wh-", "quietcomfort", "qc", "xm", "major", "studio", "momentum", "arctis", "hyperx")
                .any { it in n } -> AudioOutputKind.HEADPHONES
            else -> null
        }
    }
}

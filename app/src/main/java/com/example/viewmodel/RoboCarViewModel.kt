package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hardware.CarHornSynth
import com.example.hardware.UsbArduinoBridge
import com.example.network.ArduinoPortInfo
import com.example.network.SocketIoClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val Context.dataStore by preferencesDataStore(name = "robocar_prefs")
private val KEY_SERVER_URL = stringPreferencesKey("server_url")

enum class HudTab {
  CAR_BRIDGE,
  DRIVER_HUD,
  ARDUINO_SETUP,
}

data class RoboCarUiState(
  val activeTab: HudTab = HudTab.DRIVER_HUD,
  val serverUrl: String = "http://192.168.1.100:3000",
  val serverConnected: Boolean = false,
  val carPeerOnline: Boolean = false,
  val laptopPeerOnline: Boolean = false,
  val cameraActive: Boolean = false,
  val usbConnected: Boolean = false,
  val usbStatusLabel: String = "DISCONNECTED",
  val usbDeviceName: String = "",
  val torchOn: Boolean = false,
  val hornActive: Boolean = false,
  val autoAvoidMode: Boolean = false,
  val camAngle: Int = 90,
  val speedPwm: Int = 190,
  val distanceCm: Int = 128,
  val lastCommand: String = "S",
  val pressedDriveKey: String? = null,
  val arduinoPorts: List<ArduinoPortInfo> = emptyList(),
  val selectedPort: String = "",
  val isFlashing: Boolean = false,
  val arduinoLogs: List<String> = listOf("Ready. Connect to Laptop server to scan COM ports."),
  val bridgeLogs: List<String> = listOf("RoboCar Bridge ready. Tap CONNECT or test controls."),
)

class RoboCarViewModel(application: Application) : AndroidViewModel(application) {
  private val _uiState = MutableStateFlow(RoboCarUiState())
  val uiState: StateFlow<RoboCarUiState> = _uiState.asStateFlow()

  private val hornSynth = CarHornSynth()

  private val usbBridge =
    UsbArduinoBridge(
      context = application,
      onStatusChanged = { connected, label, deviceName ->
        _uiState.update {
          it.copy(usbConnected = connected, usbStatusLabel = label, usbDeviceName = deviceName)
        }
      },
      onDistanceRead = { dist ->
        _uiState.update { it.copy(distanceCm = dist) }
        socketClient.emitDistanceTelemetry(dist)
      },
      onLog = { msg -> appendBridgeLog(msg) },
    )

  private val socketClient =
    SocketIoClient(
      onConnected = {
        _uiState.update { it.copy(serverConnected = true) }
        appendBridgeLog("Socket.io connected -> ${_uiState.value.serverUrl}")
      },
      onDisconnected = { reason ->
        _uiState.update {
          it.copy(serverConnected = false, carPeerOnline = false, laptopPeerOnline = false)
        }
        appendBridgeLog("Socket.io disconnected: $reason")
      },
      onCommand = { cmd -> handleIncomingCommand(cmd) },
      onTelemetry = { dist -> _uiState.update { it.copy(distanceCm = dist) } },
      onPeerStatus = { carOnline, laptopOnline ->
        _uiState.update {
          it.copy(carPeerOnline = carOnline, laptopPeerOnline = laptopOnline)
        }
      },
      onArduinoLog = { line ->
        _uiState.update { it.copy(arduinoLogs = (it.arduinoLogs + line).takeLast(80)) }
      },
    )

  init {
    viewModelScope.launch {
      val prefs = getApplication<Application>().dataStore.data.first()
      val saved = prefs[KEY_SERVER_URL]
      if (!saved.isNullOrBlank()) {
        _uiState.update { it.copy(serverUrl = saved) }
      }
    }
  }

  fun selectTab(tab: HudTab) {
    _uiState.update { it.copy(activeTab = tab) }
    if (_uiState.value.serverConnected) {
      val role = if (tab == HudTab.CAR_BRIDGE) "car" else "laptop"
      socketClient.registerRole(role)
    }
  }

  fun updateServerUrl(url: String) {
    _uiState.update { it.copy(serverUrl = url) }
  }

  fun toggleServerConnection() {
    if (_uiState.value.serverConnected) {
      socketClient.disconnect()
      _uiState.update { it.copy(serverConnected = false) }
      return
    }
    val url = _uiState.value.serverUrl.trim()
    if (url.isBlank()) return
    viewModelScope.launch {
      getApplication<Application>().dataStore.edit { it[KEY_SERVER_URL] = url }
    }
    val role = if (_uiState.value.activeTab == HudTab.CAR_BRIDGE) "car" else "laptop"
    appendBridgeLog("Connecting to $url as [$role]...")
    socketClient.connect(url, role)
  }

  fun setCameraActive(active: Boolean) {
    _uiState.update { it.copy(cameraActive = active) }
  }

  fun connectUsbArduino() {
    usbBridge.connect()
  }

  fun sendDriveCommand(keyLabel: String?, cmd: String) {
    _uiState.update { it.copy(pressedDriveKey = keyLabel, lastCommand = cmd) }
    dispatchCommand(cmd)
  }

  fun setCamAngle(angle: Int) {
    val clamped = angle.coerceIn(20, 160)
    if (clamped == _uiState.value.camAngle) return
    _uiState.update { it.copy(camAngle = clamped, lastCommand = "CAM:$clamped") }
    dispatchCommand("CAM:$clamped")
  }

  fun centerCamera() {
    _uiState.update { it.copy(camAngle = 90, lastCommand = "CAM:90") }
    dispatchCommand("CAM:90")
  }

  fun setSpeedPwm(pwm: Int) {
    val clamped = pwm.coerceIn(70, 255)
    _uiState.update { it.copy(speedPwm = clamped, lastCommand = "SPD:$clamped") }
    dispatchCommand("SPD:$clamped")
  }

  fun toggleAutoAvoid() {
    val next = !_uiState.value.autoAvoidMode
    val cmd = if (next) "O" else "M"
    _uiState.update { it.copy(autoAvoidMode = next, lastCommand = cmd) }
    dispatchCommand(cmd)
  }

  fun toggleTorch() {
    val next = !_uiState.value.torchOn
    val cmd = if (next) "TORCH_ON" else "TORCH_OFF"
    _uiState.update { it.copy(torchOn = next, lastCommand = cmd) }
    dispatchCommand(cmd)
  }

  /**
   * Horn triggered from Car Bridge TEST HORN or incoming remote HORN_ON.
   * When Driver HUD presses E remotely over Socket.io, laptop stays silent while phone sounds.
   */
  fun setHornFromDriverHud(active: Boolean) {
    val cmd = if (active) "HORN_ON" else "HORN_OFF"
    _uiState.update { it.copy(hornActive = active, lastCommand = cmd) }
    if (_uiState.value.serverConnected) {
      socketClient.emitCommand(cmd)
    } else {
      appendBridgeLog("Driver HUD -> $cmd (connect to server to ring Car Phone speaker)")
    }
  }

  fun setLocalBridgeHorn(active: Boolean) {
    if (active) {
      _uiState.update { it.copy(hornActive = true) }
      hornSynth.start(
        onAutoShutoff = {
          _uiState.update { it.copy(hornActive = false) }
          appendBridgeLog("Horn 2.5s safety auto-shutoff triggered.")
        }
      )
    } else {
      hornSynth.stop()
      _uiState.update { it.copy(hornActive = false) }
    }
  }

  private fun dispatchCommand(cmd: String) {
    if (_uiState.value.serverConnected) {
      socketClient.emitCommand(cmd)
    }
    if (_uiState.value.usbConnected) {
      usbBridge.writeCommand(cmd)
    }
  }

  private fun handleIncomingCommand(cmd: String) {
    val clean = cmd.trim()
    when {
      clean == "HORN_ON" -> {
        if (_uiState.value.activeTab == HudTab.CAR_BRIDGE) {
          setLocalBridgeHorn(true)
        } else {
          _uiState.update { it.copy(hornActive = true) }
        }
      }
      clean == "HORN_OFF" -> {
        setLocalBridgeHorn(false)
      }
      clean == "TORCH_ON" -> _uiState.update { it.copy(torchOn = true, lastCommand = clean) }
      clean == "TORCH_OFF" -> _uiState.update { it.copy(torchOn = false, lastCommand = clean) }
      clean == "O" -> _uiState.update { it.copy(autoAvoidMode = true, lastCommand = clean) }
      clean == "M" -> _uiState.update { it.copy(autoAvoidMode = false, lastCommand = clean) }
      clean.startsWith("CAM:") -> {
        val angle = clean.removePrefix("CAM:").toIntOrNull()?.coerceIn(20, 160)
        if (angle != null) {
          _uiState.update { it.copy(camAngle = angle, lastCommand = clean) }
        }
      }
      clean.startsWith("SPD:") -> {
        val pwm = clean.removePrefix("SPD:").toIntOrNull()?.coerceIn(70, 255)
        if (pwm != null) {
          _uiState.update { it.copy(speedPwm = pwm, lastCommand = clean) }
        }
      }
      else -> _uiState.update { it.copy(lastCommand = clean) }
    }

    if (_uiState.value.usbConnected && clean != "HORN_ON" && clean != "HORN_OFF" && clean != "TORCH_ON" && clean != "TORCH_OFF") {
      usbBridge.writeCommand(clean)
    }
  }

  fun refreshArduinoPorts() {
    val url = _uiState.value.serverUrl.trim()
    appendArduinoLog("> Scanning COM/USB ports on $url...")
    viewModelScope.launch {
      socketClient.fetchArduinoPorts(url)
        .onSuccess { ports ->
          _uiState.update {
            it.copy(
              arduinoPorts = ports,
              selectedPort = ports.firstOrNull()?.address.orEmpty(),
            )
          }
          appendArduinoLog(
            if (ports.isEmpty()) "! No Arduino Uno ports detected."
            else "> Found ${ports.size} port(s)."
          )
        }
        .onFailure { err ->
          appendArduinoLog("! ${err.message}")
        }
    }
  }

  fun selectArduinoPort(address: String) {
    _uiState.update { it.copy(selectedPort = address) }
  }

  fun uploadArduinoFirmware() {
    val port = _uiState.value.selectedPort
    if (port.isBlank()) {
      appendArduinoLog("! Select a valid COM/USB port first.")
      return
    }
    _uiState.update { it.copy(isFlashing = true) }
    appendArduinoLog("> Compiling & uploading robocar_firmware.ino to $port...")
    viewModelScope.launch {
      socketClient.uploadArduinoFirmware(_uiState.value.serverUrl, port)
        .onSuccess { logs ->
          logs.forEach { appendArduinoLog(it) }
          _uiState.update { it.copy(isFlashing = false) }
        }
        .onFailure { err ->
          appendArduinoLog("! ${err.message}")
          _uiState.update { it.copy(isFlashing = false) }
        }
    }
  }

  private fun appendArduinoLog(line: String) {
    _uiState.update { it.copy(arduinoLogs = (it.arduinoLogs + line).takeLast(80)) }
  }

  private fun appendBridgeLog(msg: String) {
    val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    _uiState.update { it.copy(bridgeLogs = (it.bridgeLogs + "[$time] $msg").takeLast(40)) }
  }

  override fun onCleared() {
    super.onCleared()
    hornSynth.stop()
    usbBridge.dispose()
    socketClient.disconnect()
  }
}

package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.ArduinoSetupScreen
import com.example.ui.screens.CarBridgeScreen
import com.example.ui.screens.DriverHudScreen
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudCyanContainer
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.RoboCarHudTheme
import com.example.viewmodel.HudTab
import com.example.viewmodel.RoboCarViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      RoboCarHudTheme {
        val viewModel: RoboCarViewModel = viewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = HudObsidian,
          contentWindowInsets = WindowInsets.safeDrawing,
          bottomBar = {
            NavigationBar(
              containerColor = HudSurface,
              windowInsets = WindowInsets.navigationBars,
            ) {
              NavigationBarItem(
                selected = state.activeTab == HudTab.DRIVER_HUD,
                onClick = { viewModel.selectTab(HudTab.DRIVER_HUD) },
                icon = { Icon(Icons.Default.Gamepad, contentDescription = "GTA 5 Driver HUD") },
                label = { Text("Driver HUD") },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = HudCyan,
                    selectedTextColor = HudCyan,
                    indicatorColor = HudCyanContainer,
                    unselectedIconColor = HudTextMuted,
                    unselectedTextColor = HudTextMuted,
                  ),
                modifier = Modifier.testTag("nav_driver_hud"),
              )
              NavigationBarItem(
                selected = state.activeTab == HudTab.CAR_BRIDGE,
                onClick = { viewModel.selectTab(HudTab.CAR_BRIDGE) },
                icon = { Icon(Icons.Default.DirectionsCar, contentDescription = "Car Phone Bridge") },
                label = { Text("Car Bridge") },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = HudCyan,
                    selectedTextColor = HudCyan,
                    indicatorColor = HudCyanContainer,
                    unselectedIconColor = HudTextMuted,
                    unselectedTextColor = HudTextMuted,
                  ),
                modifier = Modifier.testTag("nav_car_bridge"),
              )
              NavigationBarItem(
                selected = state.activeTab == HudTab.ARDUINO_SETUP,
                onClick = { viewModel.selectTab(HudTab.ARDUINO_SETUP) },
                icon = { Icon(Icons.Default.Build, contentDescription = "Arduino Setup & Flasher") },
                label = { Text("Arduino") },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = HudCyan,
                    selectedTextColor = HudCyan,
                    indicatorColor = HudCyanContainer,
                    unselectedIconColor = HudTextMuted,
                    unselectedTextColor = HudTextMuted,
                  ),
                modifier = Modifier.testTag("nav_arduino"),
              )
            }
          },
        ) { innerPadding ->
          Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (state.activeTab) {
              HudTab.DRIVER_HUD ->
                DriverHudScreen(
                  state = state,
                  onDriveCommand = viewModel::sendDriveCommand,
                  onCamAngleChange = viewModel::setCamAngle,
                  onCenterCamera = viewModel::centerCamera,
                  onSpeedChange = viewModel::setSpeedPwm,
                  onToggleAutoAvoid = viewModel::toggleAutoAvoid,
                  onToggleTorch = viewModel::toggleTorch,
                  onHornHold = viewModel::setHornFromDriverHud,
                  onToggleServer = viewModel::toggleServerConnection,
                )

              HudTab.CAR_BRIDGE ->
                CarBridgeScreen(
                  state = state,
                  onServerUrlChange = viewModel::updateServerUrl,
                  onToggleConnect = viewModel::toggleServerConnection,
                  onTestHornPress = viewModel::setLocalBridgeHorn,
                  onConnectUsb = viewModel::connectUsbArduino,
                  onToggleTorch = viewModel::toggleTorch,
                  onCameraActiveChange = viewModel::setCameraActive,
                )

              HudTab.ARDUINO_SETUP ->
                ArduinoSetupScreen(
                  state = state,
                  onRefreshPorts = viewModel::refreshArduinoPorts,
                  onSelectPort = viewModel::selectArduinoPort,
                  onUploadFirmware = viewModel::uploadArduinoFirmware,
                )
            }
          }
        }
      }
    }
  }
}

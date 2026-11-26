package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudOutline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.viewmodel.ROBOCAR_ARDUINO_SKETCH
import com.example.viewmodel.RoboCarUiState

@Composable
fun ArduinoSetupScreen(
  state: RoboCarUiState,
  onRefreshPorts: () -> Unit,
  onSelectPort: (String) -> Unit,
  onUploadFirmware: () -> Unit,
  modifier: Modifier = Modifier,
) {
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current
  var copiedBanner by remember { mutableStateOf(false) }
  var portMenuExpanded by remember { mutableStateOf(false) }

  Box(
    modifier = modifier.fillMaxSize().background(HudObsidian),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 720.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // 1-Click Remote Arduino Flasher Card
      Card(
        colors = CardDefaults.cardColors(containerColor = HudSurface),
        border = BorderStroke(1.dp, HudAmber.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Bolt,
              contentDescription = "Flash Arduino Uno",
              tint = HudAmber,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = "1-CLICK ARDUINO UNO FLASHER",
              style = MaterialTheme.typography.titleMedium,
              color = HudAmber,
            )
          }

          Text(
            text = "Triggers arduino-cli (arduino:avr:uno) on your Laptop Node.js server (${state.serverUrl}).",
            style = MaterialTheme.typography.bodyMedium,
            color = HudTextMuted,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(modifier = Modifier.weight(1f)) {
              Surface(
                color = HudSurfaceElevated,
                border = BorderStroke(1.dp, HudOutline),
                shape = RoundedCornerShape(10.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { portMenuExpanded = true }
                    .testTag("port_dropdown"),
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                  contentAlignment = Alignment.CenterStart,
                ) {
                  val selectedLabel =
                    state.arduinoPorts.firstOrNull { it.address == state.selectedPort }?.label
                      ?: "Tap SCAN PORTS to detect Uno"
                  Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = HudTextPrimary,
                  )
                }
              }

              DropdownMenu(
                expanded = portMenuExpanded,
                onDismissRequest = { portMenuExpanded = false },
              ) {
                if (state.arduinoPorts.isEmpty()) {
                  DropdownMenuItem(
                    text = { Text("No ports scanned yet") },
                    onClick = { portMenuExpanded = false },
                  )
                } else {
                  state.arduinoPorts.forEach { port ->
                    DropdownMenuItem(
                      text = { Text(port.label) },
                      onClick = {
                        onSelectPort(port.address)
                        portMenuExpanded = false
                      },
                    )
                  }
                }
              }
            }

            OutlinedButton(
              onClick = onRefreshPorts,
              border = BorderStroke(1.dp, HudCyan),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("scan_ports_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Scan COM ports",
                tint = HudCyan,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text("SCAN", style = MaterialTheme.typography.labelMedium, color = HudCyan)
            }
          }

          Button(
            onClick = onUploadFirmware,
            enabled = !state.isFlashing,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = HudAmber,
                contentColor = HudObsidian,
              ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("upload_firmware_button"),
          ) {
            Text(
              text = if (state.isFlashing) "FLASHING ARDUINO UNO..." else "UPLOAD FIRMWARE TO UNO",
              style = MaterialTheme.typography.labelMedium,
            )
          }

          Surface(
            color = HudObsidian,
            border = BorderStroke(1.dp, HudOutline),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = state.arduinoLogs.takeLast(8).joinToString("\n"),
              style = MaterialTheme.typography.labelSmall,
              color = HudGreen,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }

      // Pinout Wiring Summary Card
      Card(
        colors = CardDefaults.cardColors(containerColor = HudSurface),
        border = BorderStroke(1.dp, HudOutline),
        shape = RoundedCornerShape(14.dp),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "ARDUINO UNO HARDWARE PINOUT (115200 BAUD)",
            style = MaterialTheme.typography.titleMedium,
            color = HudCyan,
          )
          PinoutRow("L298N Left Motors", "ENA = D5 (PWM), IN1 = D2, IN2 = D3")
          PinoutRow("L298N Right Motors", "ENB = D6 (PWM), IN3 = D4, IN4 = D7")
          PinoutRow("HC-SR04 Ultrasonic", "TRIG = D8, ECHO = D9")
          PinoutRow("SG90 Pan Servo", "SERVO_PIN = D10 (20° R .. 160° L)")
        }
      }

      // Sketch Code Card
      Card(
        colors = CardDefaults.cardColors(containerColor = HudSurface),
        border = BorderStroke(1.dp, HudOutline),
        shape = RoundedCornerShape(14.dp),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "robocar_firmware.ino",
              style = MaterialTheme.typography.titleMedium,
              color = HudTextPrimary,
            )
            OutlinedButton(
              onClick = {
                clipboard.setText(AnnotatedString(ROBOCAR_ARDUINO_SKETCH))
                copiedBanner = true
              },
              border = BorderStroke(1.dp, HudCyan),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("copy_ino_button"),
            ) {
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy Arduino sketch",
                tint = HudCyan,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = if (copiedBanner) "COPIED!" else "COPY .INO",
                style = MaterialTheme.typography.labelMedium,
                color = HudCyan,
              )
            }
          }

          Surface(
            color = HudObsidian,
            border = BorderStroke(1.dp, HudOutline),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = ROBOCAR_ARDUINO_SKETCH,
              style = MaterialTheme.typography.labelSmall,
              color = HudTextMuted,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PinoutRow(subsystem: String, pins: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(text = subsystem, style = MaterialTheme.typography.bodyMedium, color = HudTextPrimary)
    Text(text = pins, style = MaterialTheme.typography.labelSmall, color = HudCyan)
  }
}

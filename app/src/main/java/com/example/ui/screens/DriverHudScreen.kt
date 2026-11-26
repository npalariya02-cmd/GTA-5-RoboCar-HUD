package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudOutline
import com.example.ui.theme.HudRed
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.HudTextMuted
import com.example.ui.theme.HudTextPrimary
import com.example.viewmodel.RoboCarUiState
import kotlin.math.roundToInt

@Composable
fun DriverHudScreen(
  state: RoboCarUiState,
  onDriveCommand: (keyLabel: String?, cmd: String) -> Unit,
  onCamAngleChange: (Int) -> Unit,
  onCenterCamera: () -> Unit,
  onSpeedChange: (Int) -> Unit,
  onToggleAutoAvoid: () -> Unit,
  onToggleTorch: () -> Unit,
  onHornHold: (Boolean) -> Unit,
  onToggleServer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val distColor =
    when {
      state.distanceCm <= 25 -> HudRed
      state.distanceCm <= 60 -> HudAmber
      else -> HudGreen
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(listOf(HudSurface, HudObsidian, HudObsidian))
        ),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 760.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // TOP TELEMETRY CLUSTER (Server/Car Status + Ultrasonic Bar + Mode Badge)
      Surface(
        color = HudSurface,
        border = BorderStroke(1.dp, HudCyan.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(12.dp),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              StatusDotBadge(
                label = if (state.serverConnected) "SERVER ONLINE" else "LOCAL HUD",
                online = state.serverConnected,
                onClick = onToggleServer,
                tag = "driver_server_badge",
              )
              StatusDotBadge(
                label = if (state.carPeerOnline) "CAR ONLINE" else "CAR OFFLINE",
                online = state.carPeerOnline,
                onClick = {},
                tag = "driver_car_badge",
              )
            }

            Surface(
              color = if (state.autoAvoidMode) HudAmber.copy(alpha = 0.18f) else HudCyan.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, if (state.autoAvoidMode) HudAmber else HudCyan),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.clickable(onClick = onToggleAutoAvoid).testTag("mode_toggle_badge"),
            ) {
              Text(
                text = if (state.autoAvoidMode) "AUTO-AVOID [O]" else "MANUAL [M]",
                style = MaterialTheme.typography.labelMedium,
                color = if (state.autoAvoidMode) HudAmber else HudCyan,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "FRONT ULTRASONIC RADAR",
              style = MaterialTheme.typography.labelSmall,
              color = HudTextMuted,
            )
            Text(
              text = "DIST: ${state.distanceCm} cm",
              style = MaterialTheme.typography.labelMedium,
              color = distColor,
            )
          }

          LinearProgressIndicator(
            progress = { (state.distanceCm / 200f).coerceIn(0.05f, 1f) },
            color = distColor,
            trackColor = HudSurfaceElevated,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
          )
        }
      }

      // TOP-CENTER SG90 CAMERA COMPASS / GIMBAL BAR (20° Right to 160° Left, 90° Center)
      Surface(
        color = HudSurface,
        border = BorderStroke(1.dp, HudOutline),
        shape = RoundedCornerShape(12.dp),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("20° RIGHT", style = MaterialTheme.typography.labelSmall, color = HudTextMuted)
            Text(
              text =
                "SG90 GIMBAL: ${state.camAngle}°" +
                  when {
                    state.camAngle == 90 -> " (CENTER)"
                    state.camAngle > 90 -> " (LEFT)"
                    else -> " (RIGHT)"
                  },
              style = MaterialTheme.typography.labelMedium,
              color = HudCyan,
            )
            Text("160° LEFT", style = MaterialTheme.typography.labelSmall, color = HudTextMuted)
          }

          Slider(
            value = state.camAngle.toFloat(),
            onValueChange = { onCamAngleChange(it.roundToInt()) },
            valueRange = 20f..160f,
            colors =
              SliderDefaults.colors(
                thumbColor = HudCyan,
                activeTrackColor = HudCyan,
                inactiveTrackColor = HudSurfaceElevated,
              ),
            modifier = Modifier.fillMaxWidth().testTag("gimbal_slider"),
          )
        }
      }

      // GTA MINIMAP RADAR + THROTTLE PWM GAUGE
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          color = HudSurface,
          border = BorderStroke(1.5.dp, HudCyan.copy(alpha = 0.4f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Radar,
                contentDescription = "Tactical ultrasonic radar",
                tint = HudCyan,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "MINIMAP RADAR",
                style = MaterialTheme.typography.labelSmall,
                color = HudCyan,
              )
            }
            Spacer(Modifier.height(6.dp))
            GtaRadarCanvas(
              distanceCm = state.distanceCm,
              camAngle = state.camAngle,
              distColor = distColor,
              modifier = Modifier.fillMaxWidth().height(132.dp),
            )
          }
        }

        Surface(
          color = HudSurface,
          border = BorderStroke(1.dp, HudOutline),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "THROTTLE PWM",
              style = MaterialTheme.typography.labelSmall,
              color = HudTextMuted,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = "${state.speedPwm} / 255",
              style = MaterialTheme.typography.titleLarge,
              color = HudGreen,
            )
            Slider(
              value = state.speedPwm.toFloat(),
              onValueChange = { onSpeedChange(it.roundToInt()) },
              valueRange = 70f..255f,
              colors =
                SliderDefaults.colors(
                  thumbColor = HudGreen,
                  activeTrackColor = HudGreen,
                  inactiveTrackColor = HudSurfaceElevated,
                ),
              modifier = Modifier.testTag("speed_slider"),
            )
            Text(
              text = "LAST CMD: ${state.lastCommand}",
              style = MaterialTheme.typography.labelSmall,
              color = HudCyan,
            )
          }
        }
      }

      // INTERACTIVE TACTICAL KEYCAP HUD (W/A/S/D + E HORN + H TORCH + C CENTER)
      Surface(
        color = HudSurface,
        border = BorderStroke(1.dp, HudOutline),
        shape = RoundedCornerShape(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // WASD Cluster
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            DriveKeycap(
              keyText = "W",
              subText = "FWD",
              active = state.pressedDriveKey == "W",
              onPress = { onDriveCommand("W", "F") },
              onRelease = { onDriveCommand(null, "S") },
              tag = "keycap_w",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              DriveKeycap(
                keyText = "A",
                subText = "LEFT",
                active = state.pressedDriveKey == "A",
                onPress = { onDriveCommand("A", "L") },
                onRelease = { onDriveCommand(null, "S") },
                tag = "keycap_a",
              )
              DriveKeycap(
                keyText = "S",
                subText = "REV",
                active = state.pressedDriveKey == "S",
                onPress = { onDriveCommand("S", "B") },
                onRelease = { onDriveCommand(null, "S") },
                tag = "keycap_s",
              )
              DriveKeycap(
                keyText = "D",
                subText = "RIGHT",
                active = state.pressedDriveKey == "D",
                onPress = { onDriveCommand("D", "R") },
                onRelease = { onDriveCommand(null, "S") },
                tag = "keycap_d",
              )
            }
          }

          // Aux Cluster (E Horn, H Torch, C 90° Center)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
              color = if (state.hornActive) HudAmber else HudSurfaceElevated,
              contentColor = if (state.hornActive) HudObsidian else HudAmber,
              border = BorderStroke(1.5.dp, HudAmber),
              shape = RoundedCornerShape(10.dp),
              modifier =
                Modifier.width(126.dp)
                  .height(48.dp)
                  .pointerInput(Unit) {
                    detectTapGestures(
                      onPress = {
                        onHornHold(true)
                        tryAwaitRelease()
                        onHornHold(false)
                      }
                    )
                  }
                  .testTag("keycap_e_horn"),
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.NotificationsActive,
                  contentDescription = "Hold for Car Horn",
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("[E] HORN", style = MaterialTheme.typography.labelMedium)
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Surface(
                color = if (state.torchOn) HudGreen.copy(alpha = 0.25f) else HudSurfaceElevated,
                contentColor = if (state.torchOn) HudGreen else HudTextPrimary,
                border = BorderStroke(1.dp, if (state.torchOn) HudGreen else HudOutline),
                shape = RoundedCornerShape(10.dp),
                modifier =
                  Modifier.width(59.dp)
                    .height(48.dp)
                    .clickable(onClick = onToggleTorch)
                    .testTag("keycap_h_torch"),
              ) {
                Column(
                  modifier = Modifier.fillMaxSize(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.FlashlightOn,
                    contentDescription = "Toggle Phone Torch",
                    modifier = Modifier.size(16.dp),
                  )
                  Text("[H]", style = MaterialTheme.typography.labelSmall)
                }
              }

              Surface(
                color = HudSurfaceElevated,
                contentColor = HudCyan,
                border = BorderStroke(1.dp, HudCyan.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(10.dp),
                modifier =
                  Modifier.width(59.dp)
                    .height(48.dp)
                    .clickable(onClick = onCenterCamera)
                    .testTag("keycap_c_center"),
              ) {
                Column(
                  modifier = Modifier.fillMaxSize(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.CenterFocusStrong,
                    contentDescription = "Center Camera 90 degrees",
                    modifier = Modifier.size(16.dp),
                  )
                  Text("[C] 90°", style = MaterialTheme.typography.labelSmall)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatusDotBadge(
  label: String,
  online: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  Surface(
    color = HudSurfaceElevated,
    border = BorderStroke(1.dp, if (online) HudGreen.copy(alpha = 0.5f) else HudOutline),
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier.clickable(onClick = onClick).testTag(tag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier.size(8.dp)
            .clip(CircleShape)
            .background(if (online) HudGreen else HudRed)
      )
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = HudTextPrimary)
    }
  }
}

@Composable
private fun DriveKeycap(
  keyText: String,
  subText: String,
  active: Boolean,
  onPress: () -> Unit,
  onRelease: () -> Unit,
  tag: String,
) {
  Surface(
    color = if (active) HudCyan.copy(alpha = 0.28f) else HudSurfaceElevated,
    border = BorderStroke(1.5.dp, if (active) HudCyan else HudOutline),
    shape = RoundedCornerShape(10.dp),
    modifier =
      Modifier.size(52.dp)
        .pointerInput(Unit) {
          detectTapGestures(
            onPress = {
              onPress()
              tryAwaitRelease()
              onRelease()
            }
          )
        }
        .testTag(tag),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = keyText,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = if (active) HudCyan else HudTextPrimary,
      )
      Text(
        text = subText,
        style = MaterialTheme.typography.labelSmall,
        color = HudTextMuted,
      )
    }
  }
}

@Composable
private fun GtaRadarCanvas(
  distanceCm: Int,
  camAngle: Int,
  distColor: Color,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "radar_sweep")
  val sweepFraction by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1800, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "sweep_progress",
    )

  Canvas(modifier = modifier.clip(RoundedCornerShape(8.dp)).background(HudObsidian)) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h - 18.dp.toPx()
    val maxRadius = (h - 26.dp.toPx()).coerceAtLeast(36f)

    // Tactical grid
    val step = 28.dp.toPx()
    var x = 0f
    while (x <= w) {
      drawLine(HudCyan.copy(alpha = 0.08f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
      x += step
    }
    var y = 0f
    while (y <= h) {
      drawLine(HudCyan.copy(alpha = 0.08f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
      y += step
    }

    // Concentric range arcs
    listOf(0.35f, 0.68f, 1.0f).forEach { f ->
      val r = maxRadius * f
      drawArc(
        color = HudCyan.copy(alpha = 0.25f),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = 1.5f),
      )
    }

    // Camera FOV cone rotated by SG90 angle (20° Right to 160° Left, 90° straight up = 270°)
    val lookOffsetDeg = 90f - camAngle.toFloat()
    drawArc(
      color = HudCyan.copy(alpha = 0.16f),
      startAngle = 270f + lookOffsetDeg - 18f,
      sweepAngle = 36f,
      useCenter = true,
      topLeft = Offset(cx - maxRadius, cy - maxRadius),
      size = Size(maxRadius * 2f, maxRadius * 2f),
    )

    // Animated radar sweep arc
    val sweepR = maxRadius * sweepFraction
    drawArc(
      color = HudCyan.copy(alpha = 0.5f * (1f - sweepFraction)),
      startAngle = 180f,
      sweepAngle = 180f,
      useCenter = false,
      topLeft = Offset(cx - sweepR, cy - sweepR),
      size = Size(sweepR * 2f, sweepR * 2f),
      style = Stroke(width = 2f),
    )

    // Obstacle blip at measured HC-SR04 distance
    val blipR = (distanceCm / 200f).coerceIn(0.14f, 1.0f) * maxRadius
    drawArc(
      color = distColor,
      startAngle = 255f,
      sweepAngle = 30f,
      useCenter = false,
      topLeft = Offset(cx - blipR, cy - blipR),
      size = Size(blipR * 2f, blipR * 2f),
      style = Stroke(width = 5.dp.toPx()),
    )

    // Rover arrow at origin
    val rover =
      Path().apply {
        moveTo(cx, cy - 9.dp.toPx())
        lineTo(cx - 7.dp.toPx(), cy + 6.dp.toPx())
        lineTo(cx + 7.dp.toPx(), cy + 6.dp.toPx())
        close()
      }
    drawPath(rover, color = HudCyan)
  }
}

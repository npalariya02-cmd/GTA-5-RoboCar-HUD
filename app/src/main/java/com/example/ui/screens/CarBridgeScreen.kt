package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudOutline
import com.example.ui.theme.HudRed
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.HudTextMuted
import com.example.viewmodel.RoboCarUiState

@Composable
fun CarBridgeScreen(
  state: RoboCarUiState,
  onServerUrlChange: (String) -> Unit,
  onToggleConnect: () -> Unit,
  onTestHornPress: (Boolean) -> Unit,
  onConnectUsb: () -> Unit,
  onToggleTorch: () -> Unit,
  onCameraActiveChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var hasPermissions by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
          PackageManager.PERMISSION_GRANTED
    )
  }

  var boundCamera by remember { mutableStateOf<Camera?>(null) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
      val camGranted = result[Manifest.permission.CAMERA] == true
      val audioGranted = result[Manifest.permission.RECORD_AUDIO] == true
      hasPermissions = camGranted && audioGranted
      onCameraActiveChange(camGranted)
    }

  LaunchedEffect(state.torchOn, boundCamera) {
    runCatching { boundCamera?.cameraControl?.enableTorch(state.torchOn) }
  }

  Box(
    modifier = modifier.fillMaxSize().background(HudObsidian),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 680.dp)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top Connection & Actions Card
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
              text = "ROBOCAR MOBILE BRIDGE",
              style = MaterialTheme.typography.titleMedium,
              color = HudCyan,
            )
            Text(
              text = "115200 BAUD // OTG",
              style = MaterialTheme.typography.labelSmall,
              color = HudTextMuted,
            )
          }

          OutlinedTextField(
            value = state.serverUrl,
            onValueChange = onServerUrlChange,
            label = { Text("Laptop Server URL / IP") },
            placeholder = { Text("http://192.168.1.100:3000") },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelMedium,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HudCyan,
                unfocusedBorderColor = HudOutline,
                focusedLabelColor = HudCyan,
              ),
            modifier = Modifier.fillMaxWidth().testTag("bridge_server_url_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                if (!hasPermissions) {
                  permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                  )
                }
                onToggleConnect()
              },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (state.serverConnected) HudGreen else HudCyan,
                  contentColor = HudObsidian,
                ),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
              modifier = Modifier.weight(1f).testTag("bridge_connect_button"),
            ) {
              Icon(
                imageVector = if (state.serverConnected) Icons.Default.Link else Icons.Default.LinkOff,
                contentDescription = "Server link status",
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.size(6.dp))
              Text(
                text = if (state.serverConnected) "CONNECTED" else "CONNECT & CAM",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }

            // Hold-to-horn Test Horn button (also triggers short beep on tap)
            Surface(
              color = if (state.hornActive) HudAmber else HudAmber.copy(alpha = 0.16f),
              contentColor = if (state.hornActive) HudObsidian else HudAmber,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, HudAmber.copy(alpha = 0.65f)),
              modifier =
                Modifier.height(48.dp)
                  .pointerInput(Unit) {
                    detectTapGestures(
                      onPress = {
                        onTestHornPress(true)
                        tryAwaitRelease()
                        onTestHornPress(false)
                      }
                    )
                  }
                  .testTag("test_horn_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                  contentDescription = "Test Car Horn",
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = if (state.hornActive) "HONKING" else "TEST HORN",
                  style = MaterialTheme.typography.labelMedium,
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onConnectUsb,
              border = BorderStroke(1.dp, if (state.usbConnected) HudGreen else HudCyan.copy(alpha = 0.5f)),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("connect_usb_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Usb,
                contentDescription = "Connect USB OTG Arduino",
                tint = if (state.usbConnected) HudGreen else HudCyan,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.size(6.dp))
              Text(
                text = if (state.usbConnected) "USB OTG ONLINE" else "USB ARDUINO (115200)",
                style = MaterialTheme.typography.labelMedium,
                color = if (state.usbConnected) HudGreen else HudCyan,
              )
            }

            OutlinedButton(
              onClick = onToggleTorch,
              border = BorderStroke(1.dp, if (state.torchOn) HudGreen else HudOutline),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("bridge_torch_button"),
            ) {
              Icon(
                imageVector = if (state.torchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                contentDescription = "Toggle Rear LED Torch",
                tint = if (state.torchOn) HudGreen else HudTextMuted,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.size(6.dp))
              Text(
                text = if (state.torchOn) "TORCH ON" else "TORCH",
                style = MaterialTheme.typography.labelMedium,
                color = if (state.torchOn) HudGreen else HudTextMuted,
              )
            }
          }
        }
      }

      // Live CameraX Preview Card
      Card(
        colors = CardDefaults.cardColors(containerColor = Color.Black),
        border = BorderStroke(1.dp, HudCyan.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          if (hasPermissions) {
            AndroidView(
              factory = { ctx ->
                val previewView =
                  PreviewView(ctx).apply {
                    layoutParams =
                      ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                      )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                  }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener(
                  {
                    runCatching {
                      val provider = cameraProviderFuture.get()
                      val preview =
                        Preview.Builder().build().also {
                          it.surfaceProvider = previewView.surfaceProvider
                        }
                      val selector =
                        if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                          CameraSelector.DEFAULT_BACK_CAMERA
                        } else {
                          CameraSelector.DEFAULT_FRONT_CAMERA
                        }
                      provider.unbindAll()
                      boundCamera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
                      onCameraActiveChange(true)
                    }
                  },
                  ContextCompat.getMainExecutor(ctx),
                )
                previewView
              },
              modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
            )

            DisposableEffect(Unit) {
              onDispose {
                runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
                onCameraActiveChange(false)
              }
            }
          } else {
            Column(
              modifier = Modifier.fillMaxSize().padding(20.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = "Camera permission required",
                tint = HudCyan,
                modifier = Modifier.size(36.dp),
              )
              Spacer(Modifier.height(8.dp))
              Text(
                text = "Grant Camera & Mic permissions to activate live rear camera bridge & LED torch.",
                style = MaterialTheme.typography.bodyMedium,
                color = HudTextMuted,
              )
              Spacer(Modifier.height(10.dp))
              Button(
                onClick = {
                  permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                  )
                },
                modifier = Modifier.testTag("grant_camera_button"),
              ) {
                Text("ENABLE CAMERA & MIC")
              }
            }
          }

          // Top Preview Telemetry Chips
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            StatusChip(
              text = if (state.cameraActive) "CAM: LIVE" else "CAM: STANDBY",
              color = if (state.cameraActive) HudGreen else HudAmber,
            )
            StatusChip(
              text = "DIST: ${state.distanceCm} cm",
              color =
                when {
                  state.distanceCm <= 25 -> HudRed
                  state.distanceCm <= 60 -> HudAmber
                  else -> HudGreen
                },
            )
          }
        }
      }

      // 5-Pill Hardware Telemetry Grid
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill(
          label = "SERVER",
          value = if (state.serverConnected) "ONLINE" else "OFFLINE",
          valueColor = if (state.serverConnected) HudGreen else HudRed,
          modifier = Modifier.weight(1f),
        )
        StatusPill(
          label = "USB ARDUINO (115200)",
          value = state.usbStatusLabel,
          valueColor = if (state.usbConnected) HudGreen else HudAmber,
          modifier = Modifier.weight(1f),
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill(
          label = "SPEAKER",
          value = if (state.hornActive) "HORN ACTIVE!" else "420/520Hz READY",
          valueColor = if (state.hornActive) HudAmber else HudGreen,
          modifier = Modifier.weight(1f),
        )
        StatusPill(
          label = "TORCH",
          value = if (state.torchOn) "ON" else "OFF",
          valueColor = if (state.torchOn) HudGreen else HudTextMuted,
          modifier = Modifier.weight(1f),
        )
      }

      StatusPill(
        label = "SERVO ANGLE // LAST CMD",
        value = "${state.camAngle}° // ${state.lastCommand}",
        valueColor = HudCyan,
        modifier = Modifier.fillMaxWidth(),
      )

      // Bridge Console
      Surface(
        color = HudSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HudOutline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Text(
            text = "BRIDGE LOG",
            style = MaterialTheme.typography.labelSmall,
            color = HudTextMuted,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = state.bridgeLogs.takeLast(6).joinToString("\n"),
            style = MaterialTheme.typography.labelSmall,
            color = HudGreen.copy(alpha = 0.9f),
          )
        }
      }
    }
  }
}

@Composable
private fun StatusChip(text: String, color: Color) {
  Surface(
    color = HudObsidian.copy(alpha = 0.8f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
    shape = RoundedCornerShape(999.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun StatusPill(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = HudSurface,
    border = BorderStroke(1.dp, HudOutline),
    shape = RoundedCornerShape(10.dp),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = HudTextMuted)
      Spacer(Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium,
        color = valueColor,
        maxLines = 1,
      )
    }
  }
}

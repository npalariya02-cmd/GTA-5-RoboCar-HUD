package com.example.hardware

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Android USB OTG Serial bridge for Arduino Uno (CDC ACM / CH340 / CP210x / FTDI) at 115200 baud.
 */
class UsbArduinoBridge(
  private val context: Context,
  private val onStatusChanged: (connected: Boolean, label: String, deviceName: String) -> Unit,
  private val onDistanceRead: (Int) -> Unit,
  private val onLog: (String) -> Unit,
) {
  companion object {
    private const val ACTION_USB_PERMISSION = "com.example.ROBOCAR_USB_PERMISSION"
    private val KNOWN_ARDUINO_VIDS = setOf(0x2341, 0x2A03, 0x1A86, 0x10C4, 0x0403)
  }

  private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private var connection: UsbDeviceConnection? = null
  private var usbInterface: UsbInterface? = null
  private var epIn: UsbEndpoint? = null
  private var epOut: UsbEndpoint? = null
  private var readerJob: Job? = null
  private var receiverRegistered = false

  private val permissionReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        if (intent?.action != ACTION_USB_PERMISSION) return
        val device =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
          } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
          }
        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
        if (granted && device != null) {
          openDevice(device)
        } else {
          onStatusChanged(false, "PERMISSION DENIED", device?.deviceName ?: "USB")
          onLog("USB OTG permission denied.")
        }
      }
    }

  fun connect() {
    val manager = usbManager
    if (manager == null) {
      onStatusChanged(false, "USB HOST UNAVAILABLE", "")
      onLog("UsbManager unavailable on this device.")
      return
    }

    val devices = manager.deviceList.values.toList()
    if (devices.isEmpty()) {
      onStatusChanged(false, "NO USB OTG DEVICE", "")
      onLog("No USB OTG Arduino detected. Connect Uno via OTG cable.")
      return
    }

    val target =
      devices.firstOrNull { it.vendorId in KNOWN_ARDUINO_VIDS } ?: devices.first()

    if (!manager.hasPermission(target)) {
      registerPermissionReceiverIfNeeded()
      val flags =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
      val pi = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION), flags)
      onStatusChanged(false, "REQUESTING USB PERM", target.productName ?: target.deviceName)
      manager.requestPermission(target, pi)
      return
    }

    openDevice(target)
  }

  private fun registerPermissionReceiverIfNeeded() {
    if (receiverRegistered) return
    val filter = IntentFilter(ACTION_USB_PERMISSION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    } else {
      @Suppress("UnspecifiedRegisterReceiverFlag")
      context.registerReceiver(permissionReceiver, filter)
    }
    receiverRegistered = true
  }

  private fun openDevice(device: UsbDevice) {
    disconnect()
    val manager = usbManager ?: return
    val conn = manager.openDevice(device)
    if (conn == null) {
      onStatusChanged(false, "OPEN FAILED", device.deviceName)
      onLog("Failed to open USB device ${device.deviceName}")
      return
    }

    var selectedIf: UsbInterface? = null
    var inEp: UsbEndpoint? = null
    var outEp: UsbEndpoint? = null

    for (i in 0 until device.interfaceCount) {
      val iface = device.getInterface(i)
      var foundIn: UsbEndpoint? = null
      var foundOut: UsbEndpoint? = null
      for (e in 0 until iface.endpointCount) {
        val ep = iface.getEndpoint(e)
        if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
          if (ep.direction == UsbConstants.USB_DIR_IN) foundIn = ep
          else if (ep.direction == UsbConstants.USB_DIR_OUT) foundOut = ep
        }
      }
      if (foundIn != null && foundOut != null) {
        selectedIf = iface
        inEp = foundIn
        outEp = foundOut
        break
      }
    }

    if (selectedIf == null || inEp == null || outEp == null || !conn.claimInterface(selectedIf, true)) {
      conn.close()
      onStatusChanged(false, "UNSUPPORTED SERIAL", device.deviceName)
      onLog("No bulk serial endpoints found on ${device.deviceName}")
      return
    }

    connection = conn
    usbInterface = selectedIf
    epIn = inEp
    epOut = outEp

    // Configure 115200 8N1 for CDC ACM / CH340
    configure115200(conn, device.vendorId)

    val label = device.productName ?: "Arduino Uno"
    onStatusChanged(true, "CONNECTED (115200)", label)
    onLog("USB Serial connected to $label @ 115200 baud.")

    readerJob =
      scope.launch {
        val buf = ByteArray(128)
        val lineBuf = StringBuilder()
        while (isActive && connection != null) {
          val n = conn.bulkTransfer(inEp, buf, buf.size, 250)
          if (n > 0) {
            val chunk = String(buf, 0, n, Charsets.UTF_8)
            for (ch in chunk) {
              if (ch == '\r') continue
              if (ch == '\n') {
                val line = lineBuf.toString().trim()
                lineBuf.setLength(0)
                if (line.startsWith("DIST:")) {
                  line.removePrefix("DIST:").toIntOrNull()?.let { onDistanceRead(it) }
                }
              } else if (lineBuf.length < 64) {
                lineBuf.append(ch)
              }
            }
          }
        }
      }
  }

  private fun configure115200(conn: UsbDeviceConnection, vendorId: Int) {
    if (vendorId == 0x1A86) {
      // CH340 115200 baud init
      conn.controlTransfer(0x40, 0xA1, 0x0000, 0, null, 0, 500)
      conn.controlTransfer(0x40, 0x9A, 0x1312, 0xCC03, null, 0, 500)
      conn.controlTransfer(0x40, 0xA4, 0x0000, 0, null, 0, 500)
    } else {
      // CDC ACM SET_LINE_CODING (115200, 1 stop, no parity, 8 data bits)
      val lineCoding =
        byteArrayOf(
          0x00, 0xC2.toByte(), 0x01, 0x00, // 115200 little-endian
          0x00, // 1 stop bit
          0x00, // no parity
          0x08, // 8 data bits
        )
      conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, lineCoding.size, 500)
      conn.controlTransfer(0x21, 0x22, 0x03, 0, null, 0, 500) // DTR+RTS
    }
  }

  fun writeCommand(command: String) {
    val conn = connection ?: return
    val out = epOut ?: return
    val bytes = (command.trim() + "\n").toByteArray(Charsets.UTF_8)
    scope.launch {
      conn.bulkTransfer(out, bytes, bytes.size, 150)
    }
  }

  fun disconnect() {
    readerJob?.cancel()
    readerJob = null
    usbInterface?.let { iface -> runCatching { connection?.releaseInterface(iface) } }
    runCatching { connection?.close() }
    connection = null
    usbInterface = null
    epIn = null
    epOut = null
  }

  fun dispose() {
    disconnect()
    if (receiverRegistered) {
      runCatching { context.unregisterReceiver(permissionReceiver) }
      receiverRegistered = false
    }
  }
}

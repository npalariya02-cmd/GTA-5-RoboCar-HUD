package com.example.network

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

data class ArduinoPortInfo(val address: String, val label: String)

/**
 * Lightweight Socket.IO v4 (Engine.IO v4 WebSocket) & Arduino REST client backed by OkHttp.
 */
class SocketIoClient(
  private val onConnected: () -> Unit,
  private val onDisconnected: (String) -> Unit,
  private val onCommand: (String) -> Unit,
  private val onTelemetry: (Int) -> Unit,
  private val onPeerStatus: (carOnline: Boolean, laptopOnline: Boolean) -> Unit,
  private val onArduinoLog: (String) -> Unit,
) {
  private val client =
    OkHttpClient.Builder()
      .connectTimeout(5, TimeUnit.SECONDS)
      .readTimeout(0, TimeUnit.MILLISECONDS)
      .build()

  private val httpClient =
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .build()

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var webSocket: WebSocket? = null
  private var activeRole: String = "car"
  @Volatile private var namespaceReady = false

  fun connect(serverHttpUrl: String, role: String) {
    disconnect()
    activeRole = role
    namespaceReady = false

    val cleanHttp = serverHttpUrl.trim().trimEnd('/')
    val wsBase =
      when {
        cleanHttp.startsWith("https://") -> "wss://" + cleanHttp.removePrefix("https://")
        cleanHttp.startsWith("http://") -> "ws://" + cleanHttp.removePrefix("http://")
        cleanHttp.startsWith("ws://") || cleanHttp.startsWith("wss://") -> cleanHttp
        else -> "ws://$cleanHttp"
      }

    val wsUrl = "$wsBase/socket.io/?EIO=4&transport=websocket"
    val request = Request.Builder().url(wsUrl).build()

    webSocket =
      client.newWebSocket(
        request,
        object : WebSocketListener() {
          override fun onMessage(ws: WebSocket, text: String) {
            when {
              text.startsWith("0") -> {
                // Engine.IO open -> connect Socket.IO default namespace
                ws.send("40")
              }
              text == "2" -> {
                // Engine.IO ping -> pong
                ws.send("3")
              }
              text.startsWith("40") -> {
                namespaceReady = true
                registerRole(activeRole)
                scope.launch(Dispatchers.Main) { onConnected() }
              }
              text.startsWith("42") -> {
                handleEventPacket(text.substring(2))
              }
            }
          }

          override fun onClosed(ws: WebSocket, code: Int, reason: String) {
            namespaceReady = false
            scope.launch(Dispatchers.Main) { onDisconnected(reason.ifBlank { "Closed" }) }
          }

          override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
            namespaceReady = false
            scope.launch(Dispatchers.Main) {
              onDisconnected(t.message ?: "Connection failed")
            }
          }
        },
      )
  }

  fun registerRole(role: String) {
    activeRole = role
    if (!namespaceReady) return
    val payload = JSONArray().put("register").put(role).toString()
    webSocket?.send("42$payload")
  }

  fun emitCommand(cmd: String) {
    if (!namespaceReady) return
    val payload = JSONArray().put("cmd").put(cmd).toString()
    webSocket?.send("42$payload")
  }

  fun emitDistanceTelemetry(distCm: Int) {
    if (!namespaceReady) return
    val obj = JSONObject().put("dist", distCm)
    val payload = JSONArray().put("telemetry").put(obj).toString()
    webSocket?.send("42$payload")
  }

  private fun handleEventPacket(jsonStr: String) {
    runCatching {
      val arr = JSONArray(jsonStr)
      val eventName = arr.optString(0)
      when (eventName) {
        "cmd" -> {
          val cmd = arr.optString(1)
          if (cmd.isNotBlank()) {
            scope.launch(Dispatchers.Main) { onCommand(cmd) }
          }
        }
        "telemetry" -> {
          val obj = arr.optJSONObject(1)
          if (obj != null && obj.has("dist")) {
            val dist = obj.optInt("dist", -1)
            if (dist >= 0) scope.launch(Dispatchers.Main) { onTelemetry(dist) }
          }
        }
        "peer-status" -> {
          val obj = arr.optJSONObject(1)
          if (obj != null) {
            val car = obj.optBoolean("carOnline", false)
            val laptop = obj.optBoolean("laptopOnline", false)
            scope.launch(Dispatchers.Main) { onPeerStatus(car, laptop) }
          }
        }
        "arduino-log" -> {
          val line = arr.optString(1)
          if (line.isNotBlank()) {
            scope.launch(Dispatchers.Main) { onArduinoLog(line) }
          }
        }
      }
    }
  }

  suspend fun fetchArduinoPorts(serverHttpUrl: String): Result<List<ArduinoPortInfo>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val base = serverHttpUrl.trim().trimEnd('/')
        val req = Request.Builder().url("$base/api/arduino/ports").get().build()
        httpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          val json = JSONObject(body)
          if (!json.optBoolean("ok", false)) {
            error(json.optString("error", "Unable to list ports"))
          }
          val arr = json.optJSONArray("ports") ?: JSONArray()
          buildList {
            for (i in 0 until arr.length()) {
              val item = arr.getJSONObject(i)
              add(
                ArduinoPortInfo(
                  address = item.optString("address"),
                  label = item.optString("label", item.optString("address")),
                )
              )
            }
          }
        }
      }
    }

  suspend fun uploadArduinoFirmware(serverHttpUrl: String, port: String): Result<List<String>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val base = serverHttpUrl.trim().trimEnd('/')
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val bodyStr = JSONObject().put("port", port).toString()
        val req =
          Request.Builder()
            .url("$base/api/arduino/upload")
            .post(bodyStr.toRequestBody(mediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          val json = JSONObject(body)
          val logsArr = json.optJSONArray("logs") ?: JSONArray()
          val logs = buildList {
            for (i in 0 until logsArr.length()) add(logsArr.optString(i))
          }
          if (!json.optBoolean("ok", false)) {
            error(json.optString("error", "Firmware upload failed"))
          }
          logs
        }
      }
    }

  fun disconnect() {
    namespaceReady = false
    webSocket?.close(1000, "Client closed")
    webSocket = null
  }
}

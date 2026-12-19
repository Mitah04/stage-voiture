package com.toycar.controller.car

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID

/**
 * Real HC-05 / HC-06 link over Classic Bluetooth SPP (RFCOMM).
 *
 * The module must already be paired in the phone's Bluetooth settings
 * (PIN 1234 or 0000). We only list bonded devices and connect, so no
 * location permission or discovery is needed.
 */
class BluetoothCarLink(private val context: Context) : CarLink {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _telemetry = MutableStateFlow<CarTelemetry?>(null)
    override val telemetry: StateFlow<CarTelemetry?> = _telemetry.asStateFlow()

    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    override val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

    private val adapter: BluetoothAdapter?
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val writeMutex = Mutex()
    private var connectJob: Job? = null
    private var readJob: Job? = null
    @Volatile
    private var socket: BluetoothSocket? = null

    private fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override fun pairedDevices(): List<CarDevice> {
        if (!hasConnectPermission()) return emptyList()
        val adapter = adapter ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty()
                .map { device ->
                    CarDevice(
                        name = device.name?.takeIf { it.isNotBlank() }
                            ?: context.getString(com.toycar.controller.R.string.bt_unknown_device),
                        address = device.address,
                    )
                }
                .sortedBy { it.name.lowercase() }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    override fun connect(device: CarDevice) {
        closeInternal()
        _telemetry.value = null
        _connection.value = ConnectionState.Connecting(device)
        _log.addLog(LogDirection.INFO, "Connexion à ${device.name}…")

        connectJob = scope.launch {
            val adapter = adapter
            if (adapter == null) {
                fail(device, "Bluetooth non disponible sur ce téléphone")
                return@launch
            }
            if (!hasConnectPermission()) {
                fail(device, "Permission Bluetooth manquante")
                return@launch
            }
            if (!adapter.isEnabled) {
                fail(device, "Bluetooth désactivé — activez-le dans les réglages")
                return@launch
            }

            val btDevice = try {
                adapter.getRemoteDevice(device.address)
            } catch (_: IllegalArgumentException) {
                fail(device, "Adresse Bluetooth invalide")
                return@launch
            }

            val sock: BluetoothSocket = try {
                openSocket(btDevice)
            } catch (e: SecurityException) {
                closeInternal()
                fail(device, "Permission Bluetooth refusée")
                return@launch
            } catch (e: IOException) {
                closeInternal()
                if (!currentCoroutineContext().isActive) return@launch
                val detail = e.message ?: "erreur"
                val hint = if (detail.contains("refused", ignoreCase = true) ||
                    detail.contains("read failed", ignoreCase = true)
                ) {
                    "Le module est peut-être déjà connecté à un autre appareil, en mode AT, " +
                        "ou son alimentation est insuffisante."
                } else {
                    "Vérifiez que le HC-05/HC-06 est appairé, alimenté et à portée."
                }
                fail(device, "Connexion impossible ($detail). $hint")
                return@launch
            }

            if (!currentCoroutineContext().isActive) {
                closeSocket(sock)
                return@launch
            }

            _connection.value = ConnectionState.Connected(device)
            _log.addLog(LogDirection.INFO, "Connecté à ${device.name}")
            readJob = scope.launch { readLoop(sock) }
        }
    }

    override fun disconnect() {
        val wasActive = _connection.value is ConnectionState.Connected ||
            _connection.value is ConnectionState.Connecting
        closeInternal()
        _telemetry.value = null
        _connection.value = ConnectionState.Disconnected
        if (wasActive) _log.addLog(LogDirection.INFO, "Déconnecté")
    }

    override fun send(command: CarCommand) {
        if (_connection.value !is ConnectionState.Connected) return
        // Heartbeats are not written to the on-screen journal to avoid flooding it.
        if (command !is CarCommand.Ping) _log.addLog(LogDirection.SENT, command.wire)
        scope.launch {
            writeMutex.withLock {
                val sock = socket ?: return@withLock
                try {
                    val out = sock.outputStream
                    out.write((command.wire + "\n").toByteArray(Charsets.US_ASCII))
                    out.flush()
                } catch (e: IOException) {
                    if (!currentCoroutineContext().isActive) return@withLock
                    _log.addLog(
                        LogDirection.ERROR,
                        "Écriture impossible (${e.message ?: "erreur"})",
                    )
                    closeInternal()
                    _telemetry.value = null
                    _connection.value = ConnectionState.Failed("Connexion perdue")
                }
            }
        }
    }

    override fun shutdown() {
        closeInternal()
        scope.cancel()
    }

    /**
     * Opens the RFCOMM socket to the paired module.
     *
     * Tries the standard secure SPP socket first, then an insecure SPP socket (some
     * HC-05/HC-06 clones refuse the secure variant). Discovery is never started by this
     * app, so `cancelDiscovery()` is not called: it requires BLUETOOTH_SCAN on Android 12+,
     * which this app intentionally does not request.
     */
    @SuppressLint("MissingPermission")
    private suspend fun openSocket(btDevice: android.bluetooth.BluetoothDevice): BluetoothSocket {
        val secure = btDevice.createRfcommSocketToServiceRecord(SPP_UUID)
        socket = secure
        try {
            _log.addLog(LogDirection.INFO, "Tentative SPP sécurisée…")
            secure.connect()
            return secure
        } catch (e: IOException) {
            closeSocket(secure)
            if (socket === secure) socket = null
            if (!currentCoroutineContext().isActive) throw e
            _log.addLog(
                LogDirection.INFO,
                "Échec sécurisé (${e.message ?: "erreur"}), tentative non sécurisée…",
            )
        }

        val insecure = btDevice.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
        socket = insecure
        _log.addLog(LogDirection.INFO, "Tentative SPP non sécurisée…")
        insecure.connect()
        return insecure
    }

    private suspend fun readLoop(sock: BluetoothSocket) {
        try {
            BufferedReader(InputStreamReader(sock.inputStream, Charsets.US_ASCII)).use { reader ->
                while (currentCoroutineContext().isActive) {
                    val line = reader.readLine() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) continue
                    _log.addLog(LogDirection.RECEIVED, trimmed)
                    CarTelemetry.parse(trimmed)?.let { _telemetry.value = it }
                }
            }
            if (!currentCoroutineContext().isActive) return
            closeSocket(sock)
            if (socket === sock) socket = null
            _telemetry.value = null
            _connection.value = ConnectionState.Disconnected
            _log.addLog(LogDirection.INFO, "Connexion perdue (module déconnecté)")
        } catch (e: IOException) {
            if (!currentCoroutineContext().isActive) return
            closeSocket(sock)
            if (socket === sock) socket = null
            _telemetry.value = null
            _connection.value = ConnectionState.Failed("Connexion perdue")
            _log.addLog(LogDirection.ERROR, "Connexion perdue (${e.message ?: "erreur"})")
        }
    }

    private fun fail(device: CarDevice, message: String) {
        if (_connection.value !is ConnectionState.Connecting) return
        _connection.value = ConnectionState.Failed(message)
        _log.addLog(LogDirection.ERROR, "Échec : $message")
    }

    private fun closeInternal() {
        connectJob?.cancel()
        connectJob = null
        readJob?.cancel()
        readJob = null
        closeSocket(socket)
        socket = null
    }

    private fun closeSocket(sock: BluetoothSocket?) {
        try {
            sock?.close()
        } catch (_: IOException) {
            // Already closed.
        }
    }

    companion object {
        /** Standard Serial Port Profile (SPP) UUID used by HC-05 / HC-06 modules. */
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}

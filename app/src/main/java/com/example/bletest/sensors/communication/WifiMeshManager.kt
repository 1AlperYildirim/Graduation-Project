package com.example.bletest.sensors.communication

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.*
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import java.io.*
import java.net.ServerSocket
import java.net.Socket

/**
 * WiFiMeshManager — Phone-to-phone local mesh via Wi-Fi Direct (P2P)
 *
 * If the Kensai Hub is damaged, phones create a daisy-chain mesh network.
 * Range: ~100 m. Passes messages to the nearest working Hub.
 * Mirrors iOS MultipeerConnectivity logic.
 *
 * Requires permissions: ACCESS_WIFI_STATE, CHANGE_WIFI_STATE, ACCESS_FINE_LOCATION,
 *                        NEARBY_WIFI_DEVICES (API 33+)
 */
class WiFiMeshManager(private val context: Context) {

    private val p2pManager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null

    var isAvailable       by mutableStateOf(p2pManager != null)
        private set
    var isDiscovering     by mutableStateOf(false)
        private set
    var isGroupOwner      by mutableStateOf(false)
        private set
    var connectedPeerCount by mutableStateOf(0)
        private set
    var statusDetail      by mutableStateOf("Idle")
        private set
    var lastReceivedMessage by mutableStateOf<String?>(null)
        private set

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var serverSocket: ServerSocket? = null
    private val peers      = mutableListOf<WifiP2pDevice>()
    private val connectedSockets = mutableListOf<Socket>()

    private val SERVICE_TYPE = "_kensai._tcp"
    private val PORT          = 8988

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------

    /**
     * Initialise the Wi-Fi P2P channel and register the broadcast receiver.
     * Call once from your Activity / ViewModel.
     */
    fun initialize() {
        val mgr = p2pManager ?: run { statusDetail = "Wi-Fi P2P not available"; return }
        channel = mgr.initialize(context, android.os.Looper.getMainLooper(), null)
        context.registerReceiver(wifiDirectReceiver, intentFilter)
        Log.i(TAG, "Wi-Fi Direct initialized")
    }

    /** Unregister receiver & close sockets. Call from onDestroy. */
    fun destroy() {
        try { context.unregisterReceiver(wifiDirectReceiver) } catch (_: Exception) {}
        scope.cancel()
        serverSocket?.close()
        connectedSockets.forEach { it.close() }
        channel?.close()
        Log.i(TAG, "Wi-Fi Direct destroyed")
    }

    // -----------------------------------------------------------------------
    // Discovery
    // -----------------------------------------------------------------------

    fun startDiscovery() {
        val mgr = p2pManager ?: return
        val ch  = channel    ?: return
        mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                isDiscovering = true
                statusDetail  = "Discovering nearby Kensai phones…"
                Log.i(TAG, "Peer discovery started")
            }
            override fun onFailure(reason: Int) {
                statusDetail = "Discovery failed: reason=$reason"
                Log.w(TAG, "discoverPeers failed reason=$reason")
            }
        })
    }

    fun stopDiscovery() {
        val mgr = p2pManager ?: return
        val ch  = channel    ?: return
        mgr.stopPeerDiscovery(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { isDiscovering = false; statusDetail = "Discovery stopped" }
            override fun onFailure(reason: Int) {}
        })
    }

    // -----------------------------------------------------------------------
    // Connect to a discovered peer
    // -----------------------------------------------------------------------

    fun connectToPeer(device: WifiP2pDevice) {
        val mgr = p2pManager ?: return
        val ch  = channel    ?: return
        val config = WifiP2pConfig().apply { deviceAddress = device.deviceAddress }
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                statusDetail = "Connecting to ${device.deviceName}…"
                Log.i(TAG, "P2P connect initiated to ${device.deviceName}")
            }
            override fun onFailure(reason: Int) {
                statusDetail = "Connect failed: reason=$reason"
                Log.w(TAG, "P2P connect failed reason=$reason")
            }
        })
    }

    // -----------------------------------------------------------------------
    // Messaging
    // -----------------------------------------------------------------------

    /** Start a TCP server socket (group owner) to accept incoming messages. */
    fun startServer() {
        scope.launch {
            try {
                serverSocket = ServerSocket(PORT)
                Log.i(TAG, "TCP server listening on port $PORT")
                while (isActive) {
                    val client = serverSocket?.accept() ?: break
                    connectedSockets.add(client)
                    connectedPeerCount = connectedSockets.size
                    launch { handleIncomingConnection(client) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Server socket closed: ${e.message}")
            }
        }
    }

    /** Send a text message to all connected peers. */
    fun broadcastMessage(message: String) {
        scope.launch {
            val bytes = (message + "\n").toByteArray(Charsets.UTF_8)
            val toRemove = mutableListOf<Socket>()
            connectedSockets.forEach { socket ->
                try {
                    socket.getOutputStream().write(bytes)
                    socket.getOutputStream().flush()
                    Log.i(TAG, "Sent mesh message: $message")
                } catch (e: Exception) {
                    Log.w(TAG, "Socket dead, removing: ${e.message}")
                    toRemove.add(socket)
                }
            }
            connectedSockets.removeAll(toRemove)
            connectedPeerCount = connectedSockets.size
        }
    }

    /** Connect to group owner and send a single message. */
    fun sendMessage(hostAddress: String, message: String) {
        scope.launch {
            try {
                val socket = Socket(hostAddress, PORT)
                val writer = PrintWriter(BufferedWriter(OutputStreamWriter(socket.getOutputStream())), true)
                writer.println(message)
                socket.close()
                Log.i(TAG, "Sent message to $hostAddress: $message")
            } catch (e: Exception) {
                Log.e(TAG, "Send failed to $hostAddress: ${e.message}")
            }
        }
    }

    // -----------------------------------------------------------------------
    // Broadcast receiver — Wi-Fi P2P state changes
    // -----------------------------------------------------------------------

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
    }

    private val wifiDirectReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    isAvailable = (state == WifiP2pManager.WIFI_P2P_STATE_ENABLED)
                    Log.i(TAG, "P2P state: $state")
                }
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    p2pManager?.requestPeers(channel) { peerList ->
                        peers.clear()
                        peers.addAll(peerList.deviceList)
                        statusDetail = "${peers.size} Kensai phone(s) nearby"
                        Log.i(TAG, "Peers updated: ${peers.size}")
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val networkInfo = intent.getParcelableExtra<android.net.NetworkInfo>(
                        WifiP2pManager.EXTRA_NETWORK_INFO
                    )
                    if (networkInfo?.isConnected == true) {
                        p2pManager?.requestConnectionInfo(channel) { info ->
                            isGroupOwner = info.isGroupOwner
                            statusDetail = if (info.isGroupOwner) "Group Owner — server ready" else "Peer connected"
                            if (info.isGroupOwner) startServer()
                            Log.i(TAG, "P2P connected — groupOwner=$isGroupOwner host=${info.groupOwnerAddress?.hostAddress}")
                        }
                    } else {
                        statusDetail = "Disconnected from mesh"
                        connectedPeerCount = 0
                        Log.i(TAG, "P2P disconnected")
                    }
                }
                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                    val device = intent.getParcelableExtra<WifiP2pDevice>(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
                    Log.i(TAG, "This device: ${device?.deviceName}")
                }
            }
        }
    }

    // -----------------------------------------------------------------------
    // Private helpers
    // -----------------------------------------------------------------------

    private suspend fun handleIncomingConnection(socket: Socket) {
        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val msg = line ?: continue
                Log.i(TAG, "Mesh message received: $msg")
                lastReceivedMessage = msg
            }
        } catch (e: Exception) {
            Log.w(TAG, "Connection handler error: ${e.message}")
        } finally {
            connectedSockets.remove(socket)
            connectedPeerCount = connectedSockets.size
            socket.close()
        }
    }

    /** All discovered peers (updated by broadcast receiver). */
    fun getPeers(): List<WifiP2pDevice> = peers.toList()

    private companion object { const val TAG = "WiFiMeshManager" }
}
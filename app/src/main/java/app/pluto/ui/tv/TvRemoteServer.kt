package app.pluto.ui.tv

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Listens for the Pluto Remote phone app on the local Wi-Fi.
 * Discovery is a UDP broadcast; keys arrive on a TCP line protocol with a pairing token.
 */
internal class TvRemoteServer(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val deviceId: String = prefs.getString(KEY_DEVICE_ID, null)
        ?: UUID.randomUUID().toString().also { id -> prefs.edit { putString(KEY_DEVICE_ID, id) } }
    private val tokens = ConcurrentHashMap.newKeySet<String>()
    private var running = false
    private var udpSocket: DatagramSocket? = null
    private var tcpSocket: ServerSocket? = null
    private var keyHandler: ((String) -> Unit)? = null

    @Synchronized
    fun start(onKey: (String) -> Unit) {
        if (running) return
        keyHandler = onKey
        tokens.clear()
        tokens.addAll(prefs.getStringSet(KEY_TOKENS, emptySet()).orEmpty())
        val pairing = (1000..9999).random().toString()
        code.value = pairing
        running = openSockets() && launchLoops(pairing)
        if (!running) {
            closeSockets()
            code.value = ""
        }
    }

    @Synchronized
    fun stop() {
        running = false
        closeSockets()
        code.value = ""
    }

    private fun openSockets(): Boolean {
        return runCatching {
            udpSocket = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                bind(InetSocketAddress(DISCOVERY_PORT))
            }
            tcpSocket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(CONTROL_PORT))
            }
            true
        }.getOrDefault(false)
    }

    private fun launchLoops(pairing: String): Boolean {
        val udp = udpSocket ?: return false
        val tcp = tcpSocket ?: return false
        thread(isDaemon = true, name = "pluto-tv-remote-udp") { udpLoop(udp) }
        thread(isDaemon = true, name = "pluto-tv-remote-tcp") { tcpLoop(tcp, pairing) }
        return true
    }

    private fun udpLoop(socket: DatagramSocket) {
        val buffer = ByteArray(256)
        while (running) {
            val packet = DatagramPacket(buffer, buffer.size)
            val received = runCatching { socket.receive(packet); true }.getOrDefault(false)
            if (!received) continue
            val message = String(packet.data, 0, packet.length).trim()
            if (message == DISCOVER_MESSAGE) sendDiscoveryReply(socket, packet)
        }
    }

    private fun sendDiscoveryReply(socket: DatagramSocket, packet: DatagramPacket) {
        val reply = "$DISCOVER_REPLY{\"id\":\"$deviceId\",\"name\":\"Pluto TV\",\"port\":$CONTROL_PORT}"
        val bytes = reply.toByteArray()
        runCatching { socket.send(DatagramPacket(bytes, bytes.size, packet.address, packet.port)) }
    }

    private fun tcpLoop(server: ServerSocket, pairing: String) {
        while (running) {
            val client = runCatching { server.accept() }.getOrNull() ?: continue
            thread(isDaemon = true, name = "pluto-tv-remote-client") { serve(client, pairing) }
        }
    }

    private fun serve(client: Socket, pairing: String) {
        runCatching {
            client.use { socket ->
                socket.soTimeout = CLIENT_TIMEOUT_MS
                val line = BufferedReader(InputStreamReader(socket.getInputStream())).readLine()
                val reply = line?.let { respond(it, pairing) }
                if (reply != null) {
                    OutputStreamWriter(socket.getOutputStream()).run {
                        write(reply)
                        write("\n")
                        flush()
                    }
                }
            }
        }
    }

    private fun respond(line: String, pairing: String): String {
        if (line.startsWith("$CMD_PAIR ")) {
            return if (line.removePrefix("$CMD_PAIR ").trim() == pairing) issueToken() else NO
        }
        if (line.startsWith("$CMD_KEY ")) {
            val parts = line.split(" ", limit = 3)
            if (parts.size == 3 && tokens.contains(parts[1])) {
                keyHandler?.invoke(parts[2].trim())
                return OK
            }
        }
        return NO
    }

    private fun issueToken(): String {
        val token = UUID.randomUUID().toString()
        tokens.add(token)
        prefs.edit { putStringSet(KEY_TOKENS, tokens.toSet()) }
        return "$OK $token"
    }

    private fun closeSockets() {
        runCatching { udpSocket?.close() }
        runCatching { tcpSocket?.close() }
        udpSocket = null
        tcpSocket = null
    }

    companion object {
        const val DISCOVERY_PORT = 47821
        const val CONTROL_PORT = 47820
        const val DISCOVER_MESSAGE = "PLUTO_REMOTE_DISCOVER"
        const val DISCOVER_REPLY = "PLUTO_TV "
        private const val CMD_PAIR = "PAIR"
        private const val CMD_KEY = "KEY"
        private const val OK = "OK"
        private const val NO = "NO"
        private const val CLIENT_TIMEOUT_MS = 2500
        private const val PREFS = "tv_remote"
        private const val KEY_TOKENS = "tokens"
        private const val KEY_DEVICE_ID = "device_id"

        /** The current 4-digit pairing code, shown in TV settings while the TV app is open. */
        val code = MutableStateFlow("")
    }
}

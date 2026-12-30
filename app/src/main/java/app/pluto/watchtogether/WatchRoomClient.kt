package app.pluto.watchtogether

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

enum class RoomRole {
    HOST, ADMIN, GUEST;

    /** Host and admins can change playback and answer seek requests. */
    val canControl: Boolean get() = this == HOST || this == ADMIN
}

/** One connected person, as the relay lists them. */
data class RoomMember(val label: String, val role: RoomRole)

enum class ConnectionPhase { IDLE, CONNECTING, CONNECTED, CLOSED }

@Serializable
data class RoomPlaybackState(
    val videoId: String,
    val positionMs: Long = 0L,
    val speed: Float = 1f,
    val playing: Boolean = false,
    val updatedAt: Long = 0L,
)

sealed interface RoomEvent {
    data class Welcome(
        val code: String,
        val role: RoomRole,
        val members: Int,
        val state: RoomPlaybackState,
        val serverTimeMs: Long? = null,
        val label: String? = null,
        val roster: List<RoomMember> = emptyList(),
    ) : RoomEvent

    data class Members(val count: Int, val roster: List<RoomMember> = emptyList()) : RoomEvent
    data class Role(val role: RoomRole) : RoomEvent
    data class State(val state: RoomPlaybackState) : RoomEvent
    data class SeekRequest(val requestId: String, val from: String, val positionMs: Long) : RoomEvent
    data class SeekQueued(val requestId: String, val positionMs: Long) : RoomEvent
    data class SeekResult(val requestId: String, val accepted: Boolean, val positionMs: Long) : RoomEvent
    /** Playback is held (state paused) until every label in [pending] has its video ready. */
    data class Hold(val pending: List<String>, val state: RoomPlaybackState) : RoomEvent
    data class RoomClosed(val reason: String) : RoomEvent
    data class ServerError(val code: String) : RoomEvent
    data class Disconnected(val code: Int, val reason: String, val serverError: String? = null) : RoomEvent
}

@Serializable
private data class WireEnvelope(
    val type: String = "",
    val code: String? = null,
    val role: String? = null,
    val label: String? = null,
    val roster: List<WireMember>? = null,
    val members: Int? = null,
    val count: Int? = null,
    val state: RoomPlaybackState? = null,
    val serverTime: Long? = null,
    val requestId: String? = null,
    val from: String? = null,
    val positionMs: Long? = null,
    val accepted: Boolean? = null,
    val reason: String? = null,
    val pending: List<String>? = null,
)

@Serializable
private data class WireMember(val label: String = "", val role: String = "guest")

@Serializable
private data class WireError(val error: String? = null)

@Serializable
private data class ClientStateMessage(
    val type: String = "state",
    val videoId: String,
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
)

@Serializable
private data class ClientSeekRequestMessage(
    val type: String = "seek_request",
    val requestId: String,
    val positionMs: Long,
)

@Serializable
private data class ClientSeekResponseMessage(
    val type: String = "seek_response",
    val requestId: String,
    val accepted: Boolean,
    val positionMs: Long,
)

@Serializable
private data class ClientAdminMessage(
    val type: String = "set_admin",
    val label: String,
    val admin: Boolean,
)

@Serializable
private data class ClientReadyMessage(
    val type: String = "ready",
    val videoId: String,
)

@Serializable
private data class ClientEndRoomMessage(
    val type: String = "end_room",
)

class WatchRoomClient(
    private val http: OkHttpClient = defaultHttpClient(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
    private val _phase = MutableStateFlow(ConnectionPhase.IDLE)
    val phase: StateFlow<ConnectionPhase> = _phase.asStateFlow()
    private val _events = MutableSharedFlow<RoomEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RoomEvent> = _events.asSharedFlow()

    @Volatile
    private var socket: WebSocket? = null

    fun create(
        relayUrl: String,
        videoId: String,
        positionMs: Long,
        speed: Float,
        playing: Boolean,
    ): Boolean {
        val base = normalizeRelayUrl(relayUrl) ?: return false
        if (!VIDEO_ID_REGEX.matches(videoId)) return false
        val url = base.newBuilder()
            .addPathSegment("create")
            .addQueryParameter("videoId", videoId)
            .addQueryParameter("pos", positionMs.coerceIn(0L, MAX_POSITION_MS).toString())
            .addQueryParameter("speed", speed.coerceIn(MIN_SPEED, MAX_SPEED).toString())
            .addQueryParameter("playing", if (playing) "1" else "0")
            .build()
        openSocket(url.toString())
        return true
    }

    fun join(relayUrl: String, roomCode: String): Boolean {
        val base = normalizeRelayUrl(relayUrl) ?: return false
        val code = normalizeCode(roomCode) ?: return false
        val url = base.newBuilder()
            .addPathSegment("room")
            .addPathSegment(code)
            .build()
        openSocket(url.toString())
        return true
    }

    fun sendState(videoId: String, positionMs: Long, playing: Boolean, speed: Float): Boolean {
        if (!VIDEO_ID_REGEX.matches(videoId)) return false
        val payload = json.encodeToString(
            ClientStateMessage.serializer(),
            ClientStateMessage(
                videoId = videoId,
                positionMs = positionMs.coerceIn(0L, MAX_POSITION_MS),
                playing = playing,
                speed = speed.coerceIn(MIN_SPEED, MAX_SPEED),
            ),
        )
        return sendRaw(payload)
    }

    fun sendSeekRequest(requestId: String, positionMs: Long): Boolean {
        if (requestId.isBlank() || requestId.length > 64) return false
        val payload = json.encodeToString(
            ClientSeekRequestMessage.serializer(),
            ClientSeekRequestMessage(
                requestId = requestId,
                positionMs = positionMs.coerceIn(0L, MAX_POSITION_MS),
            ),
        )
        return sendRaw(payload)
    }

    fun sendSeekResponse(requestId: String, accepted: Boolean, positionMs: Long): Boolean {
        if (requestId.isBlank() || requestId.length > 64) return false
        val payload = json.encodeToString(
            ClientSeekResponseMessage.serializer(),
            ClientSeekResponseMessage(
                requestId = requestId,
                accepted = accepted,
                positionMs = positionMs.coerceIn(0L, MAX_POSITION_MS),
            ),
        )
        return sendRaw(payload)
    }

    /** Host only: makes a guest an admin, or removes admin from them. */
    fun sendSetAdmin(label: String, admin: Boolean): Boolean {
        if (label.isBlank() || label == "host") return false
        return sendRaw(json.encodeToString(ClientAdminMessage.serializer(), ClientAdminMessage(label = label, admin = admin)))
    }

    /** Tells the room this device has its video loaded and ready to play. */
    fun sendReady(videoId: String): Boolean {
        if (!VIDEO_ID_REGEX.matches(videoId)) return false
        return sendRaw(json.encodeToString(ClientReadyMessage.serializer(), ClientReadyMessage(videoId = videoId)))
    }

    /** Host only: closes the room for everyone. */
    fun sendEndRoom(): Boolean = sendRaw(json.encodeToString(ClientEndRoomMessage.serializer(), ClientEndRoomMessage()))

    fun close() {
        val active = socket
        socket = null
        active?.close(CLOSE_NORMAL, "left")
        _phase.value = ConnectionPhase.IDLE
    }

    private fun openSocket(wsUrl: String) {
        socket?.cancel()
        socket = null
        _phase.value = ConnectionPhase.CONNECTING
        val request = Request.Builder().url(wsUrl).build()
        socket = http.newWebSocket(request, Listener())
    }

    private fun sendRaw(payload: String): Boolean {
        val active = socket ?: return false
        if (payload.toByteArray(Charsets.UTF_8).size > MAX_MESSAGE_BYTES) return false
        return active.send(payload)
    }

    private fun parseHttpError(response: Response?): String? {
        response ?: return null
        val raw = runCatching { response.peekBody(MAX_ERROR_BYTES).string() }.getOrNull()
        val fromBody = raw?.let {
            runCatching { json.decodeFromString(WireError.serializer(), it).error }.getOrNull()
        }?.takeIf { it.isNotBlank() }
        if (fromBody != null) return fromBody
        return when (response.code) {
            400 -> "invalid_request"
            403 -> "room_full"
            404 -> "room_not_found"
            409 -> "room_exists"
            426 -> "upgrade_required"
            429 -> "rate_limited"
            503 -> "code_collision"
            else -> null
        }
    }

    private fun parseEvent(text: String): RoomEvent? {
        val envelope = runCatching { json.decodeFromString(WireEnvelope.serializer(), text) }.getOrNull() ?: return null
        return when (envelope.type) {
            "welcome" -> parseWelcome(envelope)
            "members" -> RoomEvent.Members(envelope.count ?: envelope.members ?: 1, roster(envelope))
            "role" -> roleOf(envelope.role)?.let(RoomEvent::Role)
            "state" -> envelope.state?.let(RoomEvent::State)
            "seek_request" -> parseSeekRequest(envelope)
            "seek_queued" -> parseSeekQueued(envelope)
            "seek_result" -> parseSeekResult(envelope)
            "hold" -> envelope.state?.let { RoomEvent.Hold(envelope.pending.orEmpty(), it) }
            "room_closed" -> RoomEvent.RoomClosed(envelope.reason ?: "closed")
            "error" -> RoomEvent.ServerError(envelope.code ?: "unknown")
            else -> null
        }
    }

    private fun parseWelcome(envelope: WireEnvelope): RoomEvent.Welcome? {
        val code = envelope.code ?: return null
        val role = roleOf(envelope.role) ?: return null
        val state = envelope.state ?: return null
        return RoomEvent.Welcome(code, role, envelope.members ?: 1, state, envelope.serverTime, envelope.label, roster(envelope))
    }

    private fun roleOf(raw: String?): RoomRole? = when (raw) {
        "host" -> RoomRole.HOST
        "admin" -> RoomRole.ADMIN
        "guest" -> RoomRole.GUEST
        else -> null
    }

    private fun roster(envelope: WireEnvelope): List<RoomMember> =
        envelope.roster.orEmpty().mapNotNull { member ->
            val role = roleOf(member.role) ?: return@mapNotNull null
            member.label.takeIf { it.isNotBlank() }?.let { RoomMember(it, role) }
        }

    private fun parseSeekRequest(envelope: WireEnvelope): RoomEvent.SeekRequest? {
        val id = envelope.requestId ?: return null
        val pos = (envelope.positionMs ?: return null).coerceIn(0L, MAX_POSITION_MS)
        return RoomEvent.SeekRequest(id, envelope.from.orEmpty(), pos)
    }

    private fun parseSeekQueued(envelope: WireEnvelope): RoomEvent.SeekQueued? {
        val id = envelope.requestId ?: return null
        val pos = (envelope.positionMs ?: return null).coerceIn(0L, MAX_POSITION_MS)
        return RoomEvent.SeekQueued(id, pos)
    }

    private fun parseSeekResult(envelope: WireEnvelope): RoomEvent.SeekResult? {
        val id = envelope.requestId ?: return null
        val accepted = envelope.accepted ?: return null
        val pos = (envelope.positionMs ?: return null).coerceIn(0L, MAX_POSITION_MS)
        return RoomEvent.SeekResult(id, accepted, pos)
    }

    private inner class Listener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (socket !== webSocket) {
                webSocket.cancel()
                return
            }
            _phase.value = ConnectionPhase.CONNECTED
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (socket !== webSocket) return
            if (text.toByteArray(Charsets.UTF_8).size > MAX_MESSAGE_BYTES * 2) return
            parseEvent(text)?.let { _events.tryEmit(it) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, reason)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (socket !== webSocket) return
            socket = null
            _phase.value = ConnectionPhase.CLOSED
            _events.tryEmit(RoomEvent.Disconnected(code, reason))
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (socket !== webSocket) return
            socket = null
            val serverError = parseHttpError(response)
            _phase.value = ConnectionPhase.CLOSED
            _events.tryEmit(RoomEvent.Disconnected(response?.code ?: -1, t.message.orEmpty(), serverError))
        }
    }

    companion object {
        /** Set to your deployed Cloudflare Worker wss:// URL. */
        const val DEFAULT_RELAY_URL = "wss://pluto-watch-together.monkey453qw.workers.dev"
        const val ROOM_CODE_LENGTH = 6
        const val MAX_POSITION_MS = 86_400_000L
        const val MIN_SPEED = 0.25f
        const val MAX_SPEED = 2.0f
        private const val MAX_MESSAGE_BYTES = 2048
        private const val MAX_ERROR_BYTES = 1024L
        private const val CLOSE_NORMAL = 1000
        private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        private val ROOM_CODE_REGEX = Regex("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$")

        fun normalizeCode(raw: String): String? {
            val cleaned = raw.trim().uppercase()
            return cleaned.takeIf { ROOM_CODE_REGEX.matches(it) }
        }

        fun normalizeRelayUrl(raw: String): HttpUrl? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val httpEquivalent = when {
                trimmed.startsWith("wss://", ignoreCase = true) -> "https://" + trimmed.substring(6)
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                else -> return null
            }
            val parsed = httpEquivalent.toHttpUrlOrNull() ?: return null
            return if (parsed.isHttps && parsed.host.isNotBlank()) parsed else null
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

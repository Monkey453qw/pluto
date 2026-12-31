package app.pluto.watchtogether

import android.os.SystemClock
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import app.pluto.AppGraph
import app.pluto.playback.PlayerConnection
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingSeekRequest(
    val requestId: String,
    val from: String,
    val positionMs: Long,
)

data class WatchRoomUiState(
    val phase: ConnectionPhase = ConnectionPhase.IDLE,
    val roomCode: String? = null,
    val role: RoomRole? = null,
    val selfLabel: String? = null,
    val roster: List<RoomMember> = emptyList(),
    val members: Int = 0,
    val videoId: String? = null,
    val pendingSeeks: List<PendingSeekRequest> = emptyList(),
    val outgoingSeekId: String? = null,
    val status: String? = null,
    val error: String? = null,
    val loadingVideo: Boolean = false,
    /** Members whose first frame is still loading; playback is held until they are ready. */
    val waitingFor: List<String> = emptyList(),
) {
    val inRoom: Boolean get() = roomCode != null && role != null && phase == ConnectionPhase.CONNECTED
    val canControl: Boolean get() = role?.canControl == true
}

class WatchRoomState(
    private val graph: AppGraph,
    private val connection: PlayerConnection,
    private val client: WatchRoomClient = WatchRoomClient(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(WatchRoomUiState())
    val state: StateFlow<WatchRoomUiState> = _state.asStateFlow()
    private var eventJob: Job? = null
    private var phaseJob: Job? = null
    private var hostSyncJob: Job? = null
    private var attachedPlayer: Player? = null
    private var lastLoadedVideoId: String? = null
    private var loadingVideoId: String? = null
    private var suppressLocalUntilMs: Long = 0L
    private var serverOffsetMs: Long = 0L
    private var lastSentKey: String? = null
    private var userLeft = false

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            pushHostStateIfActive(force = true)
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            pushHostStateIfActive(force = true)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                pushHostStateIfActive(force = true)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) sendReadyForCurrent()
        }
    }

    init {
        phaseJob = scope.launch {
            client.phase.collect { phase -> _state.update { it.copy(phase = phase) } }
        }
        eventJob = scope.launch {
            client.events.collect(::handleEvent)
        }
    }

    fun createRoom(relayUrl: String, initialVideoId: String?) {
        val videoId = initialVideoId ?: connection.current.value?.id
        if (videoId.isNullOrBlank()) {
            _state.update { it.copy(error = "Open a video first to create a room.") }
            return
        }
        if (WatchRoomClient.normalizeRelayUrl(relayUrl) == null) {
            _state.update { it.copy(error = "Enter a valid wss:// relay URL.") }
            return
        }
        leaveInternal(resetMessages = true)
        userLeft = false
        val pos = connection.position().coerceAtLeast(0L)
        val speed = connection.speed.value
        val playing = connection.playWhenReady.value
        _state.update { it.copy(phase = ConnectionPhase.CONNECTING, error = null, status = "Creating room…") }
        val started = client.create(relayUrl, videoId, pos, speed, playing)
        if (!started) {
            _state.update { it.copy(phase = ConnectionPhase.IDLE, error = "Enter a valid wss:// relay URL.", status = null) }
        }
    }

    fun joinRoom(relayUrl: String, rawCode: String) {
        if (WatchRoomClient.normalizeRelayUrl(relayUrl) == null) {
            _state.update { it.copy(error = "Enter a valid wss:// relay URL.") }
            return
        }
        val code = WatchRoomClient.normalizeCode(rawCode)
        if (code == null) {
            _state.update { it.copy(error = "Enter a valid 6-character code (no O, 0, I, or 1).") }
            return
        }
        leaveInternal(resetMessages = true)
        userLeft = false
        _state.update { it.copy(phase = ConnectionPhase.CONNECTING, error = null, status = "Joining room…") }
        val started = client.join(relayUrl, code)
        if (!started) {
            _state.update {
                it.copy(phase = ConnectionPhase.IDLE, error = "Enter a valid 6-character code (no O, 0, I, or 1).", status = null)
            }
        }
    }

    fun respondToSeek(requestId: String, accepted: Boolean) {
        val current = _state.value
        if (!current.canControl) return
        val req = current.pendingSeeks.firstOrNull { it.requestId == requestId } ?: return
        _state.update { it.copy(pendingSeeks = it.pendingSeeks.filterNot { item -> item.requestId == requestId }) }
        val targetPos = if (accepted) req.positionMs else connection.position().coerceAtLeast(0L)
        if (accepted) {
            suppressLocalUntilMs = SystemClock.elapsedRealtime() + REMOTE_SUPPRESS_MS
            connection.seekTo(targetPos)
        }
        client.sendSeekResponse(requestId, accepted, targetPos)
        if (accepted) pushHostStateIfActive(force = true)
    }

    fun requestSeekTo(positionMs: Long) {
        val current = _state.value
        if (current.role != RoomRole.GUEST || !current.inRoom) return
        val requestId = UUID.randomUUID().toString()
        val clamped = positionMs.coerceIn(0L, WatchRoomClient.MAX_POSITION_MS)
        if (client.sendSeekRequest(requestId, clamped)) {
            _state.update { it.copy(outgoingSeekId = requestId, status = "Seek request sent to host.", error = null) }
        }
    }

    fun requestSeekBy(deltaMs: Long) {
        val target = (connection.position() + deltaMs).coerceAtLeast(0L)
        requestSeekTo(target)
    }

    /** Host only: lets a guest control playback, or removes that right. */
    fun setAdmin(label: String, admin: Boolean) {
        val current = _state.value
        if (current.role != RoomRole.HOST || !current.inRoom) return
        client.sendSetAdmin(label, admin)
    }

    /** Host only: ends the room for everyone. */
    fun endRoom() {
        val current = _state.value
        if (current.role != RoomRole.HOST || !current.inRoom) return
        client.sendEndRoom()
    }

    fun leave() {
        userLeft = true
        leaveInternal(resetMessages = true)
    }

    fun dispose() {
        leave()
        eventJob?.cancel()
        phaseJob?.cancel()
        scope.cancel()
    }

    private fun leaveInternal(resetMessages: Boolean) {
        hostSyncJob?.cancel()
        hostSyncJob = null
        detachPlayer()
        client.close()
        lastLoadedVideoId = null
        loadingVideoId = null
        lastSentKey = null
        serverOffsetMs = 0L
        _state.update {
            WatchRoomUiState(
                phase = ConnectionPhase.IDLE,
                status = if (resetMessages) null else it.status,
                error = if (resetMessages) null else it.error,
            )
        }
    }

    private fun handleEvent(event: RoomEvent) {
        when (event) {
            is RoomEvent.Welcome -> onWelcome(event)
            is RoomEvent.Members -> _state.update { it.copy(members = event.count, roster = event.roster.ifEmpty { it.roster }) }
            is RoomEvent.Role -> onRole(event.role)
            is RoomEvent.State -> applyRemoteState(event.state)
            is RoomEvent.SeekRequest -> onSeekRequest(event)
            is RoomEvent.SeekQueued -> _state.update {
                it.copy(outgoingSeekId = event.requestId, status = "Seek request sent to host.")
            }
            is RoomEvent.SeekResult -> onSeekResult(event)
            is RoomEvent.Hold -> onHold(event)
            is RoomEvent.RoomClosed -> onRoomClosed(event)
            is RoomEvent.ServerError -> _state.update { it.copy(error = errorMessageFor(event.code)) }
            is RoomEvent.Disconnected -> onDisconnected(event)
        }
    }

    private fun onWelcome(event: RoomEvent.Welcome) {
        serverOffsetMs = event.serverTimeMs?.let { it - System.currentTimeMillis() } ?: 0L
        _state.update {
            it.copy(
                phase = ConnectionPhase.CONNECTED,
                roomCode = event.code,
                role = event.role,
                selfLabel = event.label,
                roster = event.roster,
                members = event.members,
                videoId = event.state.videoId,
                pendingSeeks = emptyList(),
                outgoingSeekId = null,
                waitingFor = emptyList(),
                error = null,
                status = when (event.role) {
                    RoomRole.HOST -> "Hosting. Playback changes sync to everyone."
                    RoomRole.ADMIN -> "Co-host. You can control playback for the room."
                    RoomRole.GUEST -> "Synced to host."
                },
            )
        }
        if (event.role.canControl) lastLoadedVideoId = connection.current.value?.id ?: event.state.videoId
        attachPlayerIfReady()
        when (event.role) {
            RoomRole.HOST -> startHostSync()
            RoomRole.ADMIN -> {
                stopHostSync()
                applyRemoteState(event.state)
            }
            RoomRole.GUEST -> {
                stopHostSync()
                applyRemoteState(event.state)
            }
        }
        sendReadyForCurrent()
    }

    private fun onHold(event: RoomEvent.Hold) {
        _state.update { it.copy(waitingFor = event.pending) }
        applyRemoteState(event.state)
        // When this device's video is already loaded, tell the room at once.
        sendReadyForCurrent()
    }

    private fun sendReadyForCurrent() {
        val room = _state.value
        if (!room.inRoom) return
        val videoId = connection.current.value?.id ?: return
        if (videoId != room.videoId) return
        if (connection.player?.playbackState != Player.STATE_READY) return
        client.sendReady(videoId)
    }

    private fun onRole(role: RoomRole) {
        _state.update {
            it.copy(
                role = role,
                status = when (role) {
                    RoomRole.HOST -> "Hosting. Playback changes sync to everyone."
                    RoomRole.ADMIN -> "You are now a co-host. You can control playback."
                    RoomRole.GUEST -> "Co-host removed. You can ask the host to seek."
                },
            )
        }
        attachPlayerIfReady()
        when (role) {
            RoomRole.HOST -> startHostSync()
            RoomRole.ADMIN -> stopHostSync()
            RoomRole.GUEST -> stopHostSync()
        }
    }

    private fun onSeekRequest(event: RoomEvent.SeekRequest) {
        if (_state.value.role != RoomRole.HOST) return
        _state.update { state ->
            val updated = (state.pendingSeeks.filterNot { it.requestId == event.requestId } +
                PendingSeekRequest(event.requestId, event.from, event.positionMs)).takeLast(MAX_PENDING_SEEKS)
            state.copy(pendingSeeks = updated)
        }
    }

    private fun onSeekResult(event: RoomEvent.SeekResult) {
        _state.update { state ->
            val status = when {
                state.role == RoomRole.HOST -> state.status
                event.accepted -> "Host accepted the seek request."
                else -> "Host declined the seek request."
            }
            val cleared = if (state.outgoingSeekId == event.requestId) null else state.outgoingSeekId
            state.copy(outgoingSeekId = cleared, status = status)
        }
    }

    private fun onRoomClosed(event: RoomEvent.RoomClosed) {
        val wasHost = _state.value.role == RoomRole.HOST
        val message = when (event.reason) {
            "expired" -> "This room expired."
            "ended" -> if (wasHost) "You ended the room." else "The host ended the room."
            else -> "The host left and closed the room."
        }
        leaveInternal(resetMessages = false)
        _state.update { it.copy(error = message, status = null) }
    }

    private fun onDisconnected(event: RoomEvent.Disconnected) {
        if (userLeft) return
        val current = _state.value
        val shouldShowError = event.serverError != null || current.roomCode != null || current.phase == ConnectionPhase.CONNECTING
        val message = event.serverError?.let(::errorMessageFor)
            ?: if (shouldShowError) "Disconnected from the relay server." else current.error
        hostSyncJob?.cancel()
        hostSyncJob = null
        detachPlayer()
        loadingVideoId = null
        serverOffsetMs = 0L
        _state.update { WatchRoomUiState(phase = ConnectionPhase.IDLE, error = message) }
    }

    private fun errorMessageFor(code: String): String = when (code) {
        "rate_limited" -> "Too many updates. Slow down and try again."
        "room_full" -> "This room is full."
        "room_not_found" -> "Room not found or expired."
        "room_exists", "code_collision" -> "Couldn't allocate a room code. Try again."
        "invalid_code" -> "Enter a valid 6-character code (no O, 0, I, or 1)."
        "invalid_video_id" -> "Open a valid video first."
        "forbidden" -> "Only the host or a co-host can do that."
        "member_not_found" -> "That person is no longer in the room."
        else -> "Disconnected from the relay server."
    }

    private fun startHostSync() {
        stopHostSync()
        attachPlayerIfReady()
        hostSyncJob = scope.launch {
            while (isActive) {
                attachPlayerIfReady()
                pushHostStateIfActive(force = false)
                delay(HOST_SYNC_INTERVAL_MS)
            }
        }
    }

    private fun stopHostSync() {
        hostSyncJob?.cancel()
        hostSyncJob = null
    }

    private fun attachPlayerIfReady() {
        val current = connection.player
        if (current === attachedPlayer) return
        attachedPlayer?.removeListener(playerListener)
        attachedPlayer = current
        current?.addListener(playerListener)
    }

    private fun detachPlayer() {
        attachedPlayer?.removeListener(playerListener)
        attachedPlayer = null
    }

    private fun pushHostStateIfActive(force: Boolean) {
        val room = _state.value
        if (!room.canControl || !room.inRoom) return
        if (room.waitingFor.isNotEmpty()) return
        if (SystemClock.elapsedRealtime() < suppressLocalUntilMs) return
        val videoId = connection.current.value?.id ?: room.videoId ?: return
        val pos = connection.position().coerceAtLeast(0L)
        val playing = connection.playWhenReady.value
        val speed = connection.speed.value
        val key = "$videoId|$playing|$speed"
        if (!force && key == lastSentKey && pos < DRIFT_TOLERANCE_MS) return
        lastSentKey = key
        if (room.videoId != videoId) _state.update { it.copy(videoId = videoId) }
        client.sendState(videoId, pos, playing, speed)
    }

    private fun applyRemoteState(remote: RoomPlaybackState) {
        val serverNowMs = System.currentTimeMillis() + serverOffsetMs
        val elapsed = if (remote.playing && remote.updatedAt > 0L) {
            ((serverNowMs - remote.updatedAt).coerceIn(0L, 10_000L) * remote.speed).toLong()
        } else {
            0L
        }
        val targetPos = (remote.positionMs + elapsed).coerceIn(0L, WatchRoomClient.MAX_POSITION_MS)
        val currentVideoId = connection.current.value?.id
        _state.update { it.copy(videoId = remote.videoId) }
        if (currentVideoId != remote.videoId) {
            lastLoadedVideoId = remote.videoId
            loadAndPlayRemoteVideo(remote.videoId, targetPos, remote.playing, remote.speed)
            return
        }
        lastLoadedVideoId = remote.videoId
        suppressLocalUntilMs = SystemClock.elapsedRealtime() + REMOTE_SUPPRESS_MS
        if (abs(connection.speed.value - remote.speed) > SPEED_TOLERANCE) {
            connection.setSpeed(remote.speed)
        }
        val localPos = connection.position()
        if (abs(localPos - targetPos) > DRIFT_TOLERANCE_MS) {
            connection.seekTo(targetPos)
        }
        if (connection.playWhenReady.value != remote.playing) {
            if (remote.playing) connection.play() else connection.pause()
        }
    }

    private fun loadAndPlayRemoteVideo(videoId: String, positionMs: Long, playing: Boolean, speed: Float) {
        if (loadingVideoId == videoId) return
        loadingVideoId = videoId
        scope.launch {
            _state.update { it.copy(loadingVideo = true, error = null) }
            val page = withContext(Dispatchers.IO) { runCatching { graph.yt.watch(videoId) }.getOrNull() }
            loadingVideoId = null
            if (_state.value.role == null || _state.value.videoId != videoId) {
                _state.update { it.copy(loadingVideo = false) }
                return@launch
            }
            if (page == null) {
                _state.update { it.copy(loadingVideo = false, error = "Couldn't load the host's video.") }
                return@launch
            }
            suppressLocalUntilMs = SystemClock.elapsedRealtime() + REMOTE_SUPPRESS_MS
            connection.playVideo(page.video, positionMs = positionMs)
            connection.setSpeed(speed)
            if (playing) connection.play() else connection.pause()
            _state.update { it.copy(loadingVideo = false) }
        }
    }

    private companion object {
        const val HOST_SYNC_INTERVAL_MS = 2_000L
        const val DRIFT_TOLERANCE_MS = 1_500L
        const val SPEED_TOLERANCE = 0.01f
        const val REMOTE_SUPPRESS_MS = 750L
        const val MAX_PENDING_SEEKS = 5
    }
}

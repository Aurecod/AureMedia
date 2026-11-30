package com.auremedia.bass_player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.PluginRegistry.Registrar
import io.flutter.embedding.engine.plugins.FlutterPlugin

/**
 * ExoPlayer 版后端，替换 BASS（bass_player 插件）。
 *
 * 与 [BassPlayerPlugin] 提供完全相同的 MethodChannel/EventChannel 契约：
 *   - methods:  com.auremedia.music/bass_player/methods
 *   - events:   com.auremedia.music/bass_player/events
 *
 * Dart 层（bass_player.dart / player_audio_handler / player_controller）零改动。
 * 差异（相对 BASS 版）：
 *   - GrooveShift 智能过渡：降级为普通顺序切歌（方法空操作），阶段 2 再补
 *   - 均衡器：先存配置（阶段 2 接 ExoPlayer AudioProcessor）
 *   - 播放/网络/错误恢复：ExoPlayer 监听器驱动，语义等价
 */
class ExoBassPlayerPlugin : FlutterPlugin, MethodChannel.MethodCallHandler, EventChannel.StreamHandler {

    private lateinit var applicationContext: Context
    private lateinit var methods: MethodChannel
    private lateinit var events: EventChannel
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var eventSink: EventChannel.EventSink? = null

    private var player: ExoPlayer? = null
    private var initialized = false
    private var playing = false
    private var completed = false
    private var processingState = STATE_IDLE
    private var durationMs: Long? = null
    private var channelVolume = 1f
    private var networkAvailable: Boolean? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var snapshotSequence = 0L

    // 均衡器配置（阶段 2 接 AudioProcessor；先保存）
    private var equalizerEnabled = false
    private var inputGainDb = 0f
    private var outputGainDb = 0f

    companion object {
        private const val CHANNEL_METHODS = "com.auremedia.music/bass_player/methods"
        private const val CHANNEL_EVENTS = "com.auremedia.music/bass_player/events"
        private const val STATE_IDLE = "idle"
        private const val STATE_LOADING = "loading"
        private const val STATE_BUFFERING = "buffering"
        private const val STATE_READY = "ready"
        private const val STATE_COMPLETED = "completed"
        private const val STATE_ERROR = "error"
        private const val POSITION_UPDATE_MS = 200L

        @JvmStatic
        fun registerWith(registrar: Registrar) {
            val plugin = ExoBassPlayerPlugin()
            plugin.onAttachedToEngine(registrar.context(), registrar.messenger())
        }
    }

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        onAttachedToEngine(binding.applicationContext, binding.binaryMessenger)
    }

    private fun onAttachedToEngine(context: Context, messenger: io.flutter.plugin.common.BinaryMessenger) {
        applicationContext = context.applicationContext
        methods = MethodChannel(messenger, CHANNEL_METHODS)
        events = EventChannel(messenger, CHANNEL_EVENTS)
        methods.setMethodCallHandler(this)
        events.setStreamHandler(this)
        registerNetworkCallback()
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        methods.setMethodCallHandler(null)
        events.setStreamHandler(null)
        eventSink = null
        unregisterNetworkCallback()
        releasePlayer()
    }

    override fun onListen(arguments: Any?, sink: EventChannel.EventSink) {
        eventSink = sink
        emitSnapshot()
    }

    override fun onCancel(arguments: Any?) {
        eventSink = null
    }

    // ---------- 通道辅助 ----------
    private fun postResult(result: MethodChannel.Result, operation: () -> Map<String, Any?>) {
        mainHandler.post {
            try {
                result.success(operation())
            } catch (e: Throwable) {
                result.error("EXO_PLAYER", e.message ?: e.javaClass.simpleName, null)
            }
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val p = ExoPlayer.Builder(applicationContext)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .build()
        p.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) completed = false
                emitSnapshot()
            }

            override fun onPlaybackStateChanged(state: Int) {
                processingState = when (state) {
                    Player.STATE_BUFFERING -> STATE_BUFFERING
                    Player.STATE_READY -> {
                        durationMs = p.duration.takeIf { it != C.TIME_UNSET }?.let { it }
                        if (playing) STATE_READY else STATE_READY
                    }
                    Player.STATE_ENDED -> {
                        completed = true
                        STATE_COMPLETED
                    }
                    else -> STATE_LOADING
                }
                emitSnapshot()
            }

            override fun onPlayerError(error: PlaybackException) {
                processingState = STATE_ERROR
                val map = snapshot()
                map["event"] = "error"
                map["errorCode"] = error.errorCode
                map["errorMessage"] = error.message ?: "ExoPlayer error"
                map["operation"] = "playback"
                eventSink?.success(map)
                emitSnapshot()
            }
        })
        player = p
        initialized = true
        return p
    }

    private fun releasePlayer() {
        player?.release()
        player = null
        initialized = false
    }

    // ---------- 方法实现 ----------
    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "initialize" -> postResult(result) {
                ensurePlayer()
                mapOf(
                    "version" to "exo-1.11.0-fongmi",
                    "fxVersion" to "",
                    "plugins" to emptyMap<String, String>(),
                )
            }
            "load" -> {
                val uri = call.argument<String>("uri")
                if (uri.isNullOrBlank()) {
                    result.error("EXO_ARGUMENT", "uri is required", null)
                    return
                }
                val headers = (call.argument<Map<*, *>>("headers") ?: emptyMap<Any, Any>())
                    .entries.associate { it.key.toString() to it.value.toString() }
                val formatHint = call.argument<String>("formatHint")
                postResult(result) { load(uri, headers, formatHint) }
            }
            "play" -> postResult(result) {
                ensurePlayer()
                player?.play()
                playing = true
                completed = false
                emitSnapshot()
                snapshot()
            }
            "pause" -> postResult(result) {
                player?.pause()
                playing = false
                emitSnapshot()
                snapshot()
            }
            "stop" -> postResult(result) {
                player?.stop()
                playing = false
                completed = false
                processingState = STATE_IDLE
                emitSnapshot()
                snapshot()
            }
            "seek" -> {
                val positionMs = call.argument<Number>("positionMs")?.toLong() ?: 0L
                postResult(result) {
                    player?.seekTo(positionMs)
                    emitSnapshot()
                    snapshot()
                }
            }
            "setVolume" -> {
                val volume = call.argument<Number>("volume")?.toFloat() ?: 1f
                postResult(result) {
                    channelVolume = volume.coerceIn(0f, 1f)
                    player?.volume = channelVolume
                    emitSnapshot()
                    snapshot()
                }
            }
            "setEqualizer" -> {
                postResult(result) {
                    readEqualizerConfiguration(call.arguments)
                    emitSnapshot()
                    snapshot()
                }
            }
            // GrooveShift（阶段 2 完整实现；当前降级为空操作）
            "setGrooveShift", "setGrooveShiftNext", "confirmGrooveShift", "cancelGrooveShift" -> {
                postResult(result) { snapshot() }
            }
            "setDiagnosticRecording" -> postResult(result) { emptyMap<String, Any?>() }
            "getDiagnostics" -> postResult(result) { mapOf("lines" to emptyList<String>()) }
            "dispose" -> postResult(result) {
                releasePlayer()
                emptyMap<String, Any?>()
            }
            else -> result.notImplemented()
        }
    }

    private fun load(uri: String, headers: Map<String, String>, formatHint: String?): Map<String, Any?> {
        ensurePlayer()
        processingState = STATE_LOADING
        playing = false
        completed = false
        durationMs = null
        emitSnapshot()

        try {
            // ★ headers 必须传给 ExoPlayer（lx 音源 URL 需要 Referer/UA，否则 403）
            val httpFactory = DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(headers)
            val mediaSource = DefaultMediaSourceFactory(httpFactory)
                .createMediaSource(MediaItem.fromUri(uri))
            player?.setMediaSource(mediaSource)
            player?.prepare()
            processingState = STATE_BUFFERING
            emitSnapshot()
            return snapshot()
        } catch (e: Throwable) {
            processingState = STATE_ERROR
            emitSnapshot()
            throw e
        }
    }

    private fun readEqualizerConfiguration(args: Any?) {
        val map = args as? Map<*, *>
        equalizerEnabled = map?.get("enabled") as? Boolean ?: false
        inputGainDb = (map?.get("inputGainDb") as? Number)?.toFloat() ?: 0f
        outputGainDb = (map?.get("outputGainDb") as? Number)?.toFloat() ?: 0f
        // bands 暂存，阶段 2 接 AudioProcessor
    }

    // ---------- 网络 ----------
    private fun registerNetworkCallback() {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        try {
            networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { onNetworkChanged(true) }
                override fun onLost(network: Network) { onNetworkChanged(false) }
            }
            cm.registerNetworkCallback(NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build(), networkCallback!!)
            onNetworkChanged(isNetworkAvailable(cm))
        } catch (_: Throwable) {}
    }

    private fun unregisterNetworkCallback() {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        try { networkCallback?.let { cm.unregisterNetworkCallback(it) } } catch (_: Throwable) {}
        networkCallback = null
    }

    private fun onNetworkChanged(available: Boolean) {
        if (networkAvailable == available) return
        networkAvailable = available
        val map = mapOf("event" to "network", "available" to available)
        eventSink?.success(map)
    }

    private fun isNetworkAvailable(cm: ConnectivityManager): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // ---------- snapshot ----------
    private fun snapshot(): Map<String, Any?> {
        val p = player
        val posMs = p?.currentPosition?.takeIf { it > 0 } ?: 0L
        val bufMs = p?.bufferedPosition?.takeIf { it > 0 } ?: 0L
        return mapOf(
            "processingState" to processingState,
            "positionMs" to posMs,
            "durationMs" to (p?.duration?.takeIf { it > 0 && it != C.TIME_UNSET } ?: durationMs),
            "bufferedPositionMs" to bufMs,
            "playing" to playing,
            "networkAvailable" to networkAvailable,
            "networkError" to null,
            "snapshotSeq" to snapshotSequence,
            "sourceId" to null,
        )
    }

    private fun emitSnapshot() {
        eventSink?.success(snapshot())
    }
}

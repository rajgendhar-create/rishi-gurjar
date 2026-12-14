package com.example.util

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lunora Theme Song Player
 * Plays the theme song strictly ONCE per trigger and STOPS AUTOMATICALLY upon completion.
 * Looping is strictly disabled and guarded by OnCompletionListener, playback watchdog, and
 * lifecycle-aware DefaultLifecycleObserver (onStop / onDestroy) so audio never repeats or leaks.
 */
object LunoraThemeSongPlayer {
    private const val TAG = "LunoraAudio"
    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var watchdogJob: Job? = null
    private var hasPlayedOnce = false
    private var boundLifecycle: Lifecycle? = null

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            stop()
        }

        override fun onDestroy(owner: LifecycleOwner) {
            stop()
            if (boundLifecycle === owner.lifecycle) {
                owner.lifecycle.removeObserver(this)
                boundLifecycle = null
            }
        }
    }

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    @Synchronized
    fun bindToLifecycle(lifecycle: Lifecycle) {
        if (boundLifecycle === lifecycle) return
        boundLifecycle?.removeObserver(lifecycleObserver)
        boundLifecycle = lifecycle
        lifecycle.addObserver(lifecycleObserver)
    }

    @Synchronized
    fun startPlaying(context: Context, forceManualPlay: Boolean = false) {
        if (hasPlayedOnce && !forceManualPlay) {
            Log.d(TAG, "Theme song already played once this session. Skipping repeat.")
            return
        }
        if (mediaPlayer?.isPlaying == true) {
            return
        }

        // Always release any previous instance before creating a fresh one
        releaseInternal()

        try {
            val appContext = context.applicationContext
            val player = MediaPlayer.create(appContext, R.raw.lunora_theme_song)
            if (player == null) {
                Log.w(TAG, "Could not create MediaPlayer for lunora_theme_song")
                _isPlaying.value = false
                return
            }

            hasPlayedOnce = true
            player.isLooping = false
            player.setVolume(0.80f, 0.80f)

            player.setOnCompletionListener { mp ->
                Log.d(TAG, "Theme song finished playing once. Stopping and releasing MediaPlayer.")
                synchronized(this) {
                    if (mediaPlayer === mp) {
                        runCatching {
                            mp.isLooping = false
                            if (mp.isPlaying) {
                                mp.pause()
                            }
                            mp.seekTo(0)
                        }
                        releaseInternal()
                    }
                }
            }

            player.setOnErrorListener { mp, what, extra ->
                Log.e(TAG, "MediaPlayer error: what=$what extra=$extra. Stopping.")
                synchronized(this) {
                    if (mediaPlayer === mp) {
                        releaseInternal()
                    }
                }
                true
            }

            mediaPlayer = player
            player.start()
            // Re-assert non-looping after start() for OEM MediaPlayer implementations
            player.isLooping = false
            _isPlaying.value = true

            // Watchdog coroutine: ensures playback stops after a single pass even if OEM completion callback is delayed
            val totalDurationMs = runCatching { player.duration }.getOrDefault(0)
            watchdogJob = playerScope.launch {
                val maxPlayTimeMs = if (totalDurationMs > 1000) totalDurationMs.toLong() + 400L else 45_000L
                val startTime = System.currentTimeMillis()
                while (isActive && _isPlaying.value) {
                    delay(250L)
                    val mp = synchronized(this@LunoraThemeSongPlayer) { mediaPlayer } ?: break
                    if (mp !== player) break
                    val elapsed = System.currentTimeMillis() - startTime
                    val pos = runCatching { if (mp.isPlaying) mp.currentPosition else -1 }.getOrDefault(-1)
                    val dur = runCatching { mp.duration }.getOrDefault(totalDurationMs)

                    if (elapsed >= maxPlayTimeMs || (dur > 1000 && pos >= dur - 120)) {
                        Log.d(TAG, "Watchdog reached end of single playthrough ($pos / $dur ms). Stopping.")
                        synchronized(this@LunoraThemeSongPlayer) {
                            if (mediaPlayer === player) {
                                releaseInternal()
                            }
                        }
                        break
                    }
                    if (!runCatching { mp.isPlaying }.getOrDefault(false) && elapsed > 800L) {
                        synchronized(this@LunoraThemeSongPlayer) {
                            if (mediaPlayer === player) {
                                releaseInternal()
                            }
                        }
                        break
                    }
                }
            }
            Log.d(TAG, "Lunora theme song started (single play, looping=false, duration=${totalDurationMs}ms).")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start theme song: ${e.message}")
            stop()
        }
    }

    @Synchronized
    fun stop() {
        releaseInternal()
    }

    @Synchronized
    private fun releaseInternal() {
        watchdogJob?.cancel()
        watchdogJob = null
        val player = mediaPlayer
        mediaPlayer = null
        _isPlaying.value = false
        if (player != null) {
            try {
                player.setOnCompletionListener(null)
                player.setOnErrorListener(null)
                player.isLooping = false
                if (player.isPlaying) {
                    player.pause()
                    player.stop()
                }
            } catch (_: Exception) {
            } finally {
                runCatching { player.reset() }
                runCatching { player.release() }
            }
        }
    }

    @Synchronized
    fun toggle(context: Context) {
        if (_isPlaying.value) {
            stop()
        } else {
            startPlaying(context, forceManualPlay = true)
        }
    }
}

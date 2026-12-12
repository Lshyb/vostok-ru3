package com.vostok.ru3.core.audio

import android.content.Context
import androidx.annotation.MainThread
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.Closeable

/** Create, use and release on the main thread. Only packaged lesson audio is accepted. */
@MainThread
class OfflineAudioPlayer(context: Context) : Closeable {
    private val player = ExoPlayer.Builder(context.applicationContext).build()
    private var closed = false

    fun play(audioPath: String?): Boolean {
        if (closed) return false
        val uri = lessonAudioUri(audioPath) ?: return false
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        return true
    }

    fun addListener(listener: Player.Listener) = player.addListener(listener)
    fun removeListener(listener: Player.Listener) = player.removeListener(listener)

    fun stop() {
        if (!closed) player.stop()
    }

    override fun close() {
        if (!closed) {
            closed = true
            player.release()
        }
    }
}

private val lessonAudioPath = Regex("audio/(words|phrases|examples|drills)/[a-z0-9_]+\\.mp3")

internal fun lessonAudioUri(path: String?): String? =
    path?.takeIf(lessonAudioPath::matches)?.let { "asset:///$it" }

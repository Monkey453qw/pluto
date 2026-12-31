package app.pluto.playback

import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import app.pluto.R
import com.google.common.collect.ImmutableList

/** The player notification's own buttons: audio only and like. */
internal object NotificationButtons {
    const val ACTION_LIKE = "oriel.LIKE"
    const val ACTION_AUDIO_ONLY = "oriel.AUDIO_ONLY"

    /** Lets system surfaces, the notification included, send these commands. */
    fun addTo(commands: SessionCommands.Builder): SessionCommands.Builder =
        commands
            .add(SessionCommand(ACTION_LIKE, Bundle.EMPTY))
            .add(SessionCommand(ACTION_AUDIO_ONLY, Bundle.EMPTY))

    /** The buttons shown on the notification, in order. */
    fun buttons(liked: Boolean, audioOnly: Boolean): ImmutableList<CommandButton> {
        val like = CommandButton.Builder(if (liked) CommandButton.ICON_THUMB_UP_FILLED else CommandButton.ICON_THUMB_UP_UNFILLED)
            .setDisplayName(if (liked) "Remove like" else "Like")
            .setSessionCommand(SessionCommand(ACTION_LIKE, Bundle.EMPTY))
            .build()
        val headphones = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(if (audioOnly) R.drawable.ic_audio_only_on else R.drawable.ic_audio_only)
            .setDisplayName(if (audioOnly) "Audio only on" else "Audio only")
            .setSessionCommand(SessionCommand(ACTION_AUDIO_ONLY, Bundle.EMPTY))
            .build()
        return ImmutableList.of(headphones, like)
    }
}

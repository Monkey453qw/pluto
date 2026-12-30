package app.pluto.ui.icons

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Turns one launcher alias on and the other aliases off. Android launchers only read icons fixed in
 * the manifest, so every cute style and colour mood has a ready alias ([CUTE_ALIASES]).
 */
object AppIconSwitcher {
    private const val DEFAULT_ALIAS = "IconDefault"

    /** Index is style ordinal * 6 + mood index; the order matches the manifest aliases. */
    val CUTE_ALIASES: List<String> = PlutoCuteIconStyle.entries.flatMapIndexed { styleIndex, _ ->
        PlutoCuratedMoods.indices.map { moodIndex -> "IconCuteS${styleIndex}M$moodIndex" }
    }

    /** Shows [style] with [moodIndex] on the home screen; a null style brings back the classic sphere. */
    fun apply(context: Context, style: PlutoCuteIconStyle?, moodIndex: Int) {
        val chosen = if (style == null) DEFAULT_ALIAS else {
            val slot = style.ordinal * PlutoCuratedMoods.size + moodIndex.coerceIn(0, PlutoCuratedMoods.lastIndex)
            CUTE_ALIASES[slot]
        }
        val pm = context.packageManager
        val pkg = context.packageName
        (listOf(DEFAULT_ALIAS) + CUTE_ALIASES).forEach { alias ->
            val state = if (alias == chosen) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            runCatching { pm.setComponentEnabledSetting(ComponentName(pkg, "$pkg.$alias"), state, PackageManager.DONT_KILL_APP) }
        }
    }
}

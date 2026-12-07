package com.echoes.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.echoes.app.core.model.Palette

object PaletteIconManager {
    private val aliases = mapOf(
        Palette.LAVENDER to "IconLavender",
        Palette.MINT to "IconMint",
        Palette.SUNSET to "IconSunset",
        Palette.GRAPHITE to "IconGraphite",
    )

    fun apply(context: Context, palette: Palette) {
        val packageManager = context.packageManager
        aliases.forEach { (value, alias) ->
            runCatching {
                packageManager.setComponentEnabledSetting(
                    ComponentName(context.packageName, "${context.packageName}.$alias"),
                    if (value == palette) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}

package com.makd.afinity.ui.settings.servers

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.makd.afinity.ui.theme.isDarkSurface

internal val SaveColor: Color
    @Composable
    get() =
        if (isDarkSurface()) {
            Color(0xFF81C784)
        } else {
            Color(0xFF2E7D32)
        }

internal val CancelColor: Color
    @Composable
    get() =
        if (isDarkSurface()) {
            Color(0xFFE57373)
        } else {
            Color(0xFFC62828)
        }

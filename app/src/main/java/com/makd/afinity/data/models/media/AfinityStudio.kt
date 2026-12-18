package com.makd.afinity.data.models.media

import androidx.compose.runtime.Immutable
import java.util.UUID

@Immutable
data class AfinityStudio(
    val id: UUID,
    val name: String,
    val primaryImageUrl: String?,
    val itemCount: Int = 0,
)

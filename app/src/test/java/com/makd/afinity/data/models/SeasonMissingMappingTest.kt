package com.makd.afinity.data.models

import android.app.Application
import com.makd.afinity.data.models.extensions.toAfinitySeason as extToAfinitySeason
import com.makd.afinity.data.models.media.toAfinitySeason as mediaToAfinitySeason
import com.makd.afinity.data.repository.FieldSets
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.PlayAccess
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SeasonMissingMappingTest {

    @Test
    fun seasonCardsFieldSetRequestsRecursiveItemCount() {
        assertTrue(ItemFields.RECURSIVE_ITEM_COUNT in FieldSets.SEASON_CARDS)
    }

    @Test
    fun bothToAfinitySeasonMappersMarkMissingOnlyWhenVirtualAndZeroRecursiveCount() {
        val virtualEmpty = seasonDto(LocationType.VIRTUAL, recursiveItemCount = 0)
        val virtualPopulated = seasonDto(LocationType.VIRTUAL, recursiveItemCount = 5)
        val virtualUnknownCount = seasonDto(LocationType.VIRTUAL, recursiveItemCount = null)
        val fileSystemEmpty = seasonDto(LocationType.FILE_SYSTEM, recursiveItemCount = 0)

        assertTrue(virtualEmpty.extToAfinitySeason("https://jf").missing)
        assertTrue(virtualEmpty.mediaToAfinitySeason("https://jf").missing)

        assertFalse(virtualPopulated.extToAfinitySeason("https://jf").missing)
        assertFalse(virtualPopulated.mediaToAfinitySeason("https://jf").missing)

        assertFalse(virtualUnknownCount.extToAfinitySeason("https://jf").missing)
        assertFalse(virtualUnknownCount.mediaToAfinitySeason("https://jf").missing)

        assertFalse(fileSystemEmpty.extToAfinitySeason("https://jf").missing)
        assertFalse(fileSystemEmpty.mediaToAfinitySeason("https://jf").missing)
    }

    private fun seasonDto(locationType: LocationType, recursiveItemCount: Int?): BaseItemDto =
        BaseItemDto(
            id = testUuid(200),
            type = BaseItemKind.SEASON,
            seriesId = testUuid(100),
            name = "Season 1",
            seriesName = "Show",
            playAccess = PlayAccess.FULL,
            locationType = locationType,
            recursiveItemCount = recursiveItemCount,
        )
}

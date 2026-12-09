package com.makd.afinity.ui.library

import com.makd.afinity.data.models.media.AfinityFolder
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityPhoto
import com.makd.afinity.data.models.media.AfinityPhotoAlbum
import com.makd.afinity.data.models.media.AfinityPhotoExif
import com.makd.afinity.testutil.TestMediaFixtures.testEpisode
import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.testutil.TestMediaFixtures.testVideo
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryItemClickTest {

    @Test
    fun `dispatchLibraryGridClick routes videos and movies to item detail`() {
        val video = testVideo(id = testUuid(1))
        val movie = testMovie(id = testUuid(2))
        val clickedItems = mutableListOf<AfinityItem>()

        dispatchLibraryGridClick(
            item = video,
            onEpisodeClick = { error("Unexpected episode click") },
            onFolderClick = { _, _ -> error("Unexpected folder click") },
            onItemClick = { clickedItems += it },
        )
        dispatchLibraryGridClick(
            item = movie,
            onEpisodeClick = { error("Unexpected episode click") },
            onFolderClick = { _, _ -> error("Unexpected folder click") },
            onItemClick = { clickedItems += it },
        )

        assertEquals(listOf<AfinityItem>(video, movie), clickedItems)
    }

    @Test
    fun `dispatchLibraryGridClick routes episodes to overlay and folders as non-gallery`() {
        val episode = testEpisode(id = testUuid(3))
        val folder = testFolder(id = testUuid(4))
        var episodeClickedId = ""
        val folderClicks = mutableListOf<Pair<AfinityItem, Boolean>>()

        dispatchLibraryGridClick(
            item = episode,
            onEpisodeClick = { episodeClickedId = it.id.toString() },
            onFolderClick = { _, _ -> error("Unexpected folder click") },
            onItemClick = { error("Unexpected item click") },
        )
        dispatchLibraryGridClick(
            item = folder,
            onEpisodeClick = { error("Unexpected episode click") },
            onFolderClick = { item, gallery -> folderClicks += item to gallery },
            onItemClick = { error("Unexpected item click") },
        )

        assertEquals(episode.id.toString(), episodeClickedId)
        assertEquals(listOf<Pair<AfinityItem, Boolean>>(folder to false), folderClicks)
    }

    @Test
    fun `dispatchGalleryItemClick routes videos to item detail`() {
        val video = testVideo(id = testUuid(5))
        val clickedItems = mutableListOf<AfinityItem>()

        dispatchGalleryItemClick(
            item = video,
            onPhotoClick = { error("Unexpected photo click") },
            onFolderClick = { _, _ -> error("Unexpected folder click") },
            onItemClick = { clickedItems += it },
        )

        assertEquals(listOf<AfinityItem>(video), clickedItems)
    }

    @Test
    fun `dispatchGalleryItemClick routes photos to viewer and albums or folders as gallery`() {
        val photo = testPhoto(id = testUuid(6))
        val album = testPhotoAlbum(id = testUuid(7))
        val folder = testFolder(id = testUuid(8))
        val photosClicked = mutableListOf<AfinityPhoto>()
        val folderClicks = mutableListOf<Pair<AfinityItem, Boolean>>()

        dispatchGalleryItemClick(
            item = photo,
            onPhotoClick = { photosClicked += it },
            onFolderClick = { _, _ -> error("Unexpected folder click") },
            onItemClick = { error("Unexpected item click") },
        )
        dispatchGalleryItemClick(
            item = album,
            onPhotoClick = { error("Unexpected photo click") },
            onFolderClick = { item, gallery -> folderClicks += item to gallery },
            onItemClick = { error("Unexpected item click") },
        )
        dispatchGalleryItemClick(
            item = folder,
            onPhotoClick = { error("Unexpected photo click") },
            onFolderClick = { item, gallery -> folderClicks += item to gallery },
            onItemClick = { error("Unexpected item click") },
        )

        assertEquals(listOf(photo), photosClicked)
        assertEquals(
            listOf<Pair<AfinityItem, Boolean>>(album to true, folder to true),
            folderClicks,
        )
    }

    private fun testFolder(id: UUID) =
        AfinityFolder(
            id = id,
            name = "Folder",
            played = false,
            favorite = false,
            liked = false,
            unplayedItemCount = null,
            images = AfinityImages(),
            providerIds = null,
            externalUrls = null,
        )

    private fun testPhotoAlbum(id: UUID) =
        AfinityPhotoAlbum(
            id = id,
            name = "Album",
            overview = "",
            played = false,
            favorite = false,
            liked = false,
            canPlay = false,
            images = AfinityImages(),
            providerIds = null,
            externalUrls = null,
            parentId = null,
            childCount = 1,
            aspectRatio = null,
            dateCreated = null,
        )

    private fun testPhoto(id: UUID) =
        AfinityPhoto(
            id = id,
            name = "Photo",
            overview = "",
            played = false,
            favorite = false,
            liked = false,
            canPlay = false,
            canDownload = true,
            images = AfinityImages(),
            providerIds = null,
            externalUrls = null,
            parentId = null,
            albumId = null,
            album = null,
            width = 100,
            height = 100,
            orientation = null,
            aspectRatio = 1f,
            dateTaken = null,
            dateCreated = null,
            productionYear = null,
            genres = emptyList(),
            tags = emptyList(),
            communityRating = null,
            exif =
                AfinityPhotoExif(
                    cameraMake = null,
                    cameraModel = null,
                    software = null,
                    exposureTime = null,
                    focalLength = null,
                    aperture = null,
                    shutterSpeed = null,
                    isoSpeedRating = null,
                    latitude = null,
                    longitude = null,
                    altitude = null,
                ),
        )
}

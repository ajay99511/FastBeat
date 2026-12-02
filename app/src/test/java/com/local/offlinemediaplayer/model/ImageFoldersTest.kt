package com.local.offlinemediaplayer.model

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImageFoldersTest {
    private fun photo(
        id: Long,
        bucketId: String,
        bucketName: String,
        dateAdded: Long,
    ): MediaFile =
        MediaFile(
            id = id,
            uri = Uri.parse("content://media/external/images/media/$id"),
            title = "img_$id.jpg",
            duration = 0L,
            isVideo = false,
            isImage = true,
            dateAdded = dateAdded,
            bucketId = bucketId,
            bucketName = bucketName,
        )

    @Test
    fun groupsByBucketUsesNewestPhotoAsThumbnailAndSortsAlphabetically() {
        val photos =
            listOf(
                photo(id = 1L, bucketId = "b_wall", bucketName = "Wallpapers", dateAdded = 100L),
                photo(id = 2L, bucketId = "b_cam", bucketName = "camera", dateAdded = 200L),
                photo(id = 3L, bucketId = "b_cam", bucketName = "camera", dateAdded = 500L),
                photo(id = 4L, bucketId = "b_down", bucketName = "Downloads", dateAdded = 300L),
            )

        val folders = buildImageFolders(photos)

        assertEquals(listOf("camera", "Downloads", "Wallpapers"), folders.map { it.name })
        assertEquals(2, folders.first().imageCount)
        assertEquals(Uri.parse("content://media/external/images/media/3"), folders.first().thumbnailUri)
        assertEquals(1, folders[1].imageCount)
        assertEquals(1, folders[2].imageCount)
    }

    @Test
    fun emptyImageListProducesNoFolders() {
        assertEquals(emptyList<ImageFolder>(), buildImageFolders(emptyList()))
    }
}

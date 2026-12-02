package com.local.offlinemediaplayer.model

import android.net.Uri

data class ImageFolder(
    val id: String,
    val name: String,
    val imageCount: Int,
    val thumbnailUri: Uri,
)

/**
 * Groups [images] by `bucketId`, picking the newest photo in each bucket as the folder's
 * representative thumbnail and sorting folders alphabetically by name.
 */
internal fun buildImageFolders(images: List<MediaFile>): List<ImageFolder> =
    images
        .groupBy { it.bucketId }
        .map { (bucketId, bucketImages) ->
            val representative = bucketImages.maxByOrNull { it.dateAdded } ?: bucketImages.first()
            ImageFolder(
                id = bucketId,
                name = bucketImages.firstOrNull()?.bucketName ?: "Unknown",
                imageCount = bucketImages.size,
                thumbnailUri = representative.uri,
            )
        }.sortedBy { it.name.lowercase() }

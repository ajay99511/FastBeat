package com.local.offlinemediaplayer.model

import android.net.Uri

data class VideoFolder(
    val id: String,
    val name: String,
    val videoCount: Int,
    val thumbnailUri: Uri,
    // Cached thumbnail file path of a representative video (preferred over decoding the raw video uri)
    val thumbnailPath: String? = null,
)

internal fun buildVideoFolders(videos: List<MediaFile>): List<VideoFolder> =
    videos
        .groupBy { it.bucketId }
        .map { (bucketId, bucketVideos) ->
            val representative =
                bucketVideos.firstOrNull { it.thumbnailPath != null }
                    ?: bucketVideos.firstOrNull()
            VideoFolder(
                id = bucketId,
                name = bucketVideos.firstOrNull()?.bucketName ?: "Unknown",
                videoCount = bucketVideos.size,
                thumbnailUri = representative?.uri ?: Uri.EMPTY,
                thumbnailPath = representative?.thumbnailPath,
            )
        }.sortedBy { it.name }

package com.guillermonegrete.gallery.data.files.dto

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonUnwrapped
import com.guillermonegrete.gallery.data.Folder
import com.guillermonegrete.gallery.tags.data.BaseTag
import jakarta.validation.constraints.PastOrPresent
import java.time.Instant

sealed class FileDTO(
    @get:JsonProperty("file_type")
    val type: FileType
)

data class BaseFile(
    val url: String,
    val filename: String,
    val width: Int,
    val height: Int,
    val creationDate: Instant,
    val lastModified: Instant,
    val tags: Set<BaseTag>,
    val id: Long,
)

data class ImageFileDTO(
    @get:JsonUnwrapped
    val base: BaseFile,
): FileDTO(FileType.Image)

data class VideoFileDTO(
    val duration: Int,
    @get:JsonUnwrapped
    val base: BaseFile,
): FileDTO(FileType.Video)

data class SingleImageFile(
    val folder: Folder,
    @JsonIgnoreProperties("file_type") // avoid duplicating the field
    @get:JsonUnwrapped
    val dto: ImageFileDTO,
): FileDTO(FileType.Image)

data class SingleVideoFile(
    val folder: Folder,
    @JsonIgnoreProperties("file_type")
    @get:JsonUnwrapped
    val dto: VideoFileDTO,
): FileDTO(FileType.Video)

enum class FileType{
    Image,
    Video
}

data class UpdateMediaFileRequest(
    @field:PastOrPresent(message = "Creation date cannot be in the future")
    val creationDate: Instant? = null,
) {
    fun hasUpdates(): Boolean {
        return creationDate != null
    }
}

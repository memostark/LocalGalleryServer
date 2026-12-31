package com.guillermonegrete.gallery

import com.guillermonegrete.gallery.data.MediaFile
import com.guillermonegrete.gallery.data.files.ImageEntity
import com.guillermonegrete.gallery.data.files.VideoEntity
import com.guillermonegrete.gallery.services.GetFileInfoService
import org.springframework.stereotype.Component
import java.io.File
import java.io.IOException
import java.nio.file.Paths
import java.time.Clock
import java.time.Instant


@Component
class DefaultFolderRepository(
    private val infoService: GetFileInfoService,
    private val clock: Clock = Clock.systemDefaultZone(),
): FoldersRepository {

    override fun getFolders(path: String): List<String> {
        return File(path).listFiles(File::isDirectory)?.map { it.name } ?: emptyList()
    }

    override fun getImageNames(folder: String): Set<String> {
        return File(folder).listFiles(File::isFile)?.map { it.name }?.toSet() ?: emptySet()
    }


    override fun getMediaInfo(path: String): MediaFile? {
        val file = File(path)
        return getMediaFile(file)
    }

    override fun getMedia(folder: String): List<MediaFile> {
        return File(folder).listFiles(File::isFile)?.mapNotNull { file -> getMediaFile(file) } ?: emptyList()
    }

    override fun createFolder(path: String): Boolean {
        val folder = File(path)
        return !folder.exists() && folder.mkdir()
    }

    private fun getMediaFile(file: File): MediaFile? {
        val suffix = file.extension.lowercase()
        if (suffix !in ALLOWED_FORMATS) {
            println("Not allowed format file for ${file.name}")
            return null
        }

        // First handle the supported video
        if (suffix in VIDEO_FORMATS) {
            val videoInfo = infoService.getVideoDimensions(file, suffix) ?: return null
            val creationDate = infoService.getCreationDate(Paths.get(file.absolutePath)) ?: Instant.now()
            return VideoEntity(file.name, videoInfo.width, videoInfo.height, creationDate, duration = videoInfo.duration, lastModified = clock.instant())
        }

        // Otherwise assume it's an image
        return getImageInfo(file)
    }

    /**
     * Gets image dimensions for given file
     * @param imgFile image file
     * @return dimensions of image
     */
    @Throws(IOException::class)
    private fun getImageInfo(imgFile: File): ImageEntity? {
        val creationDate = infoService.getCreationDate(Paths.get(imgFile.absolutePath)) ?: Instant.now()
        val size = infoService.getImageSize(imgFile)

        return if(size != null) ImageEntity(imgFile.name, size.width, size.height, creationDate, lastModified = clock.instant()) else null
    }

    companion object {
        private val ALLOWED_FORMATS = setOf("jpg", "jpeg", "png", "webp", "heif", "heic", "mp4", "webm")
        private val VIDEO_FORMATS = setOf("mp4", "webm")
    }
}

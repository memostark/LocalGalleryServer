package com.guillermonegrete.gallery.services

import com.guillermonegrete.gallery.FileProvider
import com.guillermonegrete.gallery.FoldersRepository
import com.guillermonegrete.gallery.data.MediaFolder
import com.guillermonegrete.gallery.data.files.ImageEntity
import com.guillermonegrete.gallery.data.files.VideoEntity
import com.guillermonegrete.gallery.repository.MediaFolderRepository
import com.guillermonegrete.gallery.thumbnails.THUMBNAILS_FOLDER
import org.hibernate.Hibernate
import org.springframework.beans.factory.annotation.Value
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Service that saves the media files in the database of the folders in the folder path.
 */
@Service
class FolderProcessingService(
    private val folderRepository: FoldersRepository,
    private val folderEntityRepo: MediaFolderRepository,
    private val fileProvider: FileProvider,
    private val redisTemplate: StringRedisTemplate,
    @Value("\${app.processing.log-stats:false}")
    private val logStats: Boolean = false,
) {

    @Transactional
    fun processFolder(basePath: String) {

        val folders = folderRepository.getFolders(basePath)
        if (folders.isEmpty()) {
            println("Empty base folder")
            return
        }

        var foldersChanged = false
        var filesChanged = false
        val mediaFoldersByName = folderEntityRepo.findByNameIn(folders).associateBy { it.name }

        for (folder in folders) {
            var mediaFolder = mediaFoldersByName[folder]
            createThumbnailFolder(folder)
            var addedCount = 0

            if (mediaFolder == null) {
                mediaFolder = MediaFolder(folder)
                foldersChanged = true
                println("Found new folder: $folder")

                folderRepository.getMedia("$basePath/$folder").forEach { file ->
                    mediaFolder.addFile(file)
                    filesChanged = true
                }
                val savedFolder = folderEntityRepo.save(mediaFolder)
                redisTemplate.opsForValue().increment("cache:version:files:folder:${savedFolder.id}")
            } else {
                val databaseFileNames = mediaFolder.files.mapTo(mutableSetOf()) { it.filename }

                val filenames = folderRepository.getImageNames("$basePath/$folder")

                for (filename in filenames) {
                    if (databaseFileNames.contains(filename)) continue

                    val mediaFile = folderRepository.getMediaInfo("$basePath/$folder/$filename") ?: continue
                    mediaFolder.addFile(mediaFile)
                    filesChanged = true
                    addedCount++
                }
                // If file count changed
                if (databaseFileNames.size != filenames.size) foldersChanged = true
                if (addedCount > 0) redisTemplate.opsForValue()
                    .increment("cache:version:files:folder:${mediaFolder.id}")
            }
            if (logStats) {
                logSummary(mediaFolder, addedCount)
            } else {
                println("Processed $folder...")
            }
        }
        if (foldersChanged) redisTemplate.opsForValue().increment("cache:version:folders")
        if (filesChanged) redisTemplate.opsForValue().increment("cache:version:files")
        println("All folders processed")
    }

    fun createThumbnailFolder(folder: String) {
        val currentFolder = fileProvider.createFromBase(folder)
        val success = folderRepository.createFolder(fileProvider.getFile(currentFolder, THUMBNAILS_FOLDER).absolutePath)
        if (success) println("Created thumbnail folder for $folder")
    }

    private fun logSummary(mediaFolder: MediaFolder, addedCount: Int) {
        val parts = buildList {

            if (mediaFolder.files.isNotEmpty()) {
                val countsByType = mediaFolder.files
                    .groupingBy { child ->
                        val realClass = Hibernate.getClass(child)
                        typeLabels[realClass] ?: realClass.simpleName
                    }
                    .eachCount()
                    .entries
                    .joinToString(", ") { (type, count) -> "$type: $count" }

                add(countsByType)
            }

            if (addedCount > 0) {
                add("Added $addedCount ${if (addedCount == 1) "file" else "files"}, total: ${mediaFolder.files.size}")
            }
        }

        val stats = if (parts.isNotEmpty()) " -> ${parts.joinToString(". ")}" else ""
        println("Processed ${mediaFolder.name}$stats")
    }
}

private val typeLabels = mapOf(
    ImageEntity::class.java to "Image",
    VideoEntity::class.java to "Video",
)

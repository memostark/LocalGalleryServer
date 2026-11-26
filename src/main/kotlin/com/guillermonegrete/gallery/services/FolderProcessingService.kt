package com.guillermonegrete.gallery.services

import com.guillermonegrete.gallery.FileProvider
import com.guillermonegrete.gallery.FoldersRepository
import com.guillermonegrete.gallery.data.MediaFolder
import com.guillermonegrete.gallery.repository.MediaFileRepository
import com.guillermonegrete.gallery.repository.MediaFolderRepository
import com.guillermonegrete.gallery.thumbnails.THUMBNAILS_FOLDER
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Service that saves the media files in the database of the folders in the folder path.
 */
@Service
class FolderProcessingService(
    private val folderRepository: FoldersRepository,
    private val fileEntityRepo: MediaFileRepository,
    private val folderEntityRepo: MediaFolderRepository,
    private val fileProvider: FileProvider,
    private val service: FolderFetchingService,
    private val redisTemplate: StringRedisTemplate,
) {

    @Transactional
    fun processFolder(basePath: String){

        val folders = folderRepository.getFolders(basePath)
        if(folders.isEmpty()) {
            println("Empty base folder")
            return
        }

        var foldersChanged = false
        var filesChanged = false
        for(folder in folders) {
            var mediaFolder = service.getMediaFolder(folder)
            createThumbnailFolder(folder)
            var addedCount = 0

            if (mediaFolder == null) {
                mediaFolder = MediaFolder(folder)
                val savedFolder = folderEntityRepo.save(mediaFolder)
                foldersChanged = true
                println("Found new folder: $folder")

                val files = folderRepository.getMedia("$basePath/$folder")

                for(file in files){
                    file.folder = savedFolder
                    try {
                        fileEntityRepo.save(file)
                        filesChanged = true
                    } catch (e: DataIntegrityViolationException){
                        println("Duplicate file in database ${file.filename}. Message: ${e.message}")
                    }
                }
                redisTemplate.opsForValue().increment("cache:version:files:folder:${mediaFolder.id}")
            } else {
                val databaseFileNames = mediaFolder.files.map { it.filename }.toSet()

                val filenames = folderRepository.getImageNames("$basePath/$folder")

                for(filename in filenames){
                    if(databaseFileNames.contains(filename)) continue

                    val imageFile = folderRepository.getMediaInfo("$basePath/$folder/$filename") ?: continue
                    imageFile.folder = mediaFolder
                    try {
                        fileEntityRepo.save(imageFile)
                        filesChanged = true
                        addedCount++
                    } catch (e: DataIntegrityViolationException){
                        println("Duplicate file in database $filename. Message: ${e.message}")
                    }
                }
                // If file count changed
                if (databaseFileNames.size != filenames.size) foldersChanged = true
                if (addedCount > 0) redisTemplate.opsForValue().increment("cache:version:files:folder:${mediaFolder.id}")
            }
            println("Processed $folder...")
            if (addedCount > 0) println("Added $addedCount ${if (addedCount == 1) "file" else "files"}, total: ${mediaFolder.files.size + addedCount}")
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
}

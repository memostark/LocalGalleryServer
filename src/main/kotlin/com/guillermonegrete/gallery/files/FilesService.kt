package com.guillermonegrete.gallery.files

import com.guillermonegrete.gallery.data.MediaFile
import com.guillermonegrete.gallery.data.files.dto.UpdateMediaFileRequest
import com.guillermonegrete.gallery.repository.MediaFileRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class FilesService(
    private val mediaFileRepository: MediaFileRepository,
) {

    @Transactional
    fun updateMediaFile(id: Long, request: UpdateMediaFileRequest): MediaFile {
        val mediaFile = mediaFileRepository.findById(id)
            .orElseThrow { NoSuchElementException("Entity not found with id: $id")  }

        if (!request.hasUpdates()) return mediaFile

        request.creationDate?.let { mediaFile.creationDate = it }

        return mediaFileRepository.save(mediaFile)
    }

}

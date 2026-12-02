package com.guillermonegrete.gallery.services

import com.guillermonegrete.gallery.FileProvider
import com.guillermonegrete.gallery.FoldersRepository
import com.guillermonegrete.gallery.data.MediaFile
import com.guillermonegrete.gallery.data.MediaFolder
import com.guillermonegrete.gallery.data.files.ImageEntity
import com.guillermonegrete.gallery.data.files.VideoEntity
import com.guillermonegrete.gallery.repository.MediaFolderRepository
import com.guillermonegrete.gallery.thumbnails.THUMBNAILS_FOLDER
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.data.redis.core.StringRedisTemplate
import java.io.File

@ExtendWith(MockKExtension::class)
class FolderProcessingServiceTest{

    private lateinit var service: FolderProcessingService

    @MockK private lateinit var folderRepository: FoldersRepository
    @MockK private lateinit var folderEntityRepo: MediaFolderRepository
    @MockK private lateinit var fileProvider: FileProvider
    @MockK private lateinit var redisTemplate: StringRedisTemplate

    @BeforeEach
    fun setUp(){
        service = FolderProcessingService(folderRepository, folderEntityRepo, fileProvider, redisTemplate)

        // Mocks for the thumbnails
        val mockFolder = mockk<File>()
        val mockThumbnailFolder = mockk<File>()
        val thumbnailPath = "/thumbnail"
        every { mockThumbnailFolder.absolutePath } returns thumbnailPath
        every { fileProvider.createFromBase(any()) } returns mockFolder
        every { fileProvider.getFile(mockFolder, THUMBNAILS_FOLDER) } returns mockThumbnailFolder
        every { folderRepository.createFolder(thumbnailPath) } returns false
        every { redisTemplate.opsForValue().increment(any()) } returns 0L
    }

    @Test
    fun `Given a non-saved folder, when recalculate, then new folder and files saved`(){
        val path = "path"
        // Two folders in the path, one already in db and the other is not
        val folderList = listOf("folder", "new_folder")
        every { folderRepository.getFolders(path) } returns folderList
        every { folderEntityRepo.findByNameIn(folderList) } returns listOf(MediaFolder("folder", mutableListOf(MediaFile("saved", id=1))))

        // Return contents of folder already in db
        every { folderRepository.getImageNames("$path/folder") } returns setOf("saved")

        // Files of the new folder
        val newImage = ImageEntity("new_image")
        val newVideo = VideoEntity("new_video", duration = 10)
        every { folderRepository.getMedia("$path/new_folder") } returns listOf(newImage, newVideo)

        // Create new folder in db
        val newFolder = MediaFolder("new_folder", mutableListOf(newImage, newVideo))
        every { folderEntityRepo.save(newFolder) } returns newFolder

        service.processFolder(path)

        // Assert the folder was created first and then the files
        verify { folderEntityRepo.save(newFolder) }
    }

    @Test
    fun `Given a saved folder, when recalculate, new files saved`(){
        val path = "path"
        val folderName = "my_folder"
        // One folder in the filesystem and also in the db
        val folderList = listOf(folderName)
        every { folderRepository.getFolders(path) } returns listOf(folderName)
        val spyFolder = spyk(MediaFolder(folderName, mutableListOf(MediaFile("saved", id=1))))
        every { folderEntityRepo.findByNameIn(folderList) } returns listOf(spyFolder)

        // Return filesystem contents of the folder already in db
        every { folderRepository.getImageNames("$path/$folderName") } returns setOf("saved", "not_saved.jpg")

        val newImage = ImageEntity("not saved")
        every { folderRepository.getMediaInfo("$path/$folderName/not_saved.jpg") } returns newImage

        service.processFolder(path)

        verify { spyFolder.addFile(newImage) }
    }
}

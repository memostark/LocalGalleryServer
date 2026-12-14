package com.guillermonegrete.gallery

import com.guillermonegrete.gallery.config.MockRedisTestConfig
import com.guillermonegrete.gallery.config.NetworkConfig
import com.guillermonegrete.gallery.data.*
import com.guillermonegrete.gallery.data.files.dto.ImageFileDTO
import com.guillermonegrete.gallery.data.files.toDto
import com.guillermonegrete.gallery.repository.MediaFileRepository
import com.guillermonegrete.gallery.repository.MediaFolderRepository
import com.guillermonegrete.gallery.tags.TagsControllerTest.Companion.DEFAULT_PAGEABLE
import com.guillermonegrete.gallery.tags.TagsRepository
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.collection.IsCollectionWithSize.hasSize
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.CommandLineRunner
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultHandlers.print
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.util.Optional


@WebMvcTest(controllers = [FoldersController::class])
@Import(MockRedisTestConfig::class)
@TestPropertySource(properties = [
    "base.path=dummy"
])
class FoldersControllerTest(
    @param:Autowired val mockMvc: MockMvc,
    @param:Autowired val objectMapper: JsonMapper,
    @param:Autowired val redisTemplate: StringRedisTemplate,
) {

    // For the bean in the application class, don't want to run it in these tests
    @MockkBean(relaxed = true)
    private lateinit var commandLineRunner: CommandLineRunner

    @MockkBean private lateinit var mediaFolderRepository: MediaFolderRepository
    @MockkBean private lateinit var mediaFileRepository: MediaFileRepository
    @MockkBean private lateinit var tagsRepository: TagsRepository
    @MockkBean private lateinit var networkConfig: NetworkConfig

    @Value("\${base.path}")
    private lateinit var path: String

    private val ipAddress = "dummy-address"

    @BeforeEach
    fun setUp() {
        every { networkConfig.getLocalIpAddress() } returns ipAddress
    }

    @Throws(Exception::class)
    @Test
    fun `Folders endpoint returns paged response model`(){
        val filename = "image.jpg"
        val content = List(21) { MediaFolder("name$it", mutableListOf(MediaFile(filename)), id = 100L + it) }
        val subList = content.subList(0, 20)
        val pageable = PageRequest.of(0, 20)
        every { mediaFolderRepository.findAll(pageable) } returns PageImpl(subList, pageable, content.size.toLong())

        val expected = PagedFolderResponse(
            path,
            SimplePage(
                subList.map { Folder(it.name, "http://$ipAddress/images/${it.name}/$filename", filename, 1, it.id) },
                2, content.size, 1
            ),
        )
        val result = mockMvc.perform(get("/folders")).andDo(print())
            .andExpect(status().isOk)
            .andReturn()

        val resultResponse = objectMapper.readValue(result.response.contentAsString, PagedFolderResponse::class.java)
        assertEquals(expected, resultResponse)
    }

    @Test
    fun `Sub folder returns list of image files`(){
        val subFolder = "subFolder"

        every { mediaFolderRepository.findByName(subFolder) } returns MediaFolder(subFolder, mutableListOf(MediaFile("image1", 100, 100)))

        mockMvc.perform(get("/folders/$subFolder")).andDo(print()).andExpect(status().isOk)
                .andExpect(jsonPath("$", hasSize<Array<Any>>(1)))
                .andExpect(jsonPath("$[0].url").value("http://$ipAddress/images/$subFolder/image1"))
                .andExpect(jsonPath("$[0].width").value(100))
                .andExpect(jsonPath("$[0].height").value(100))
    }

    @Test
    fun `Sub folder returns page of image files`(){
        val subFolder = "subFolder"
        val mediaFolder = MediaFolder(subFolder)

        every { mediaFolderRepository.findByName(subFolder) } returns mediaFolder

        val pageable = PageRequest.of(0, 20)
        val content = List(21) { MediaFile("image$it", 100 + it, 100 + it, folder = mediaFolder) }
        val subList = content.subList(0, 20)

        every { mediaFileRepository.findAllByFolder(mediaFolder, pageable) } returns PageImpl(subList, pageable, content.size.toLong())

        val expected = SimplePage(subList.map { it.toDto(ipAddress) }, 2, content.size)
        // First check the items then total pages and total items
        val result = mockMvc.perform(get("/folders/$subFolder").param("size", "20").param("page", "0")).andDo(print())
            .andExpect(status().isOk)
            .andReturn()

        val resultResponse: SimplePage<ImageFileDTO> = objectMapper.readValue(result.response.contentAsString)
        assertEquals(expected, resultResponse)
    }

    @Test
    fun `Given valid tag id, when get folders by tags endpoint called, then files returned`(){
        every { tagsRepository.existsById(0) } returns true
        val folder = MediaFolder("my_folder")
        every { mediaFolderRepository.findFoldersByTagsId(0, DEFAULT_PAGEABLE) } returns PageImpl(listOf(folder), DEFAULT_PAGEABLE, 1)

        val result = mockMvc.perform(post("/folders")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""[0]"""))
            .andExpect(status().isOk)
            .andReturn()

        val resultResponse = objectMapper.readValue(result.response.contentAsString, PagedFolderResponse::class.java)
        val expected = PagedFolderResponse(path, SimplePage(listOf(folder.toDto(ipAddress)), 1, 1))
        assertThat(resultResponse).isEqualTo(expected)
    }

    @Test
    fun `Given tag cache version changed, when get folder files by tag with old ETag, then files returned`(){
        val folderId = 7L
        val tagId = 3L
        val folder = MediaFolder("my_folder", id = folderId)
        every { mediaFolderRepository.findById(folderId) } returns Optional.of(folder)
        every { tagsRepository.existsById(tagId) } returns true
        val files = listOf(MediaFile("image.jpg", folder = folder))
        every { mediaFileRepository.findFilesByTagsIdAndFolderId(tagId, folderId, DEFAULT_PAGEABLE) } returns PageImpl(files, DEFAULT_PAGEABLE, 1)

        var tagVersion = "1"
        val valueOps = redisTemplate.opsForValue()
        every { valueOps.get("cache:version:tag:$tagId") } answers { tagVersion }

        val etag = mockMvc.perform(get("/folders/{folderId}/files", folderId).param("tagIds", tagId.toString()))
            .andExpect(status().isOk)
            .andReturn().response.getHeader(HttpHeaders.ETAG)!!

        // Nothing changed, the client copy is still valid
        mockMvc.perform(get("/folders/{folderId}/files", folderId).param("tagIds", tagId.toString())
            .header(HttpHeaders.IF_NONE_MATCH, etag))
            .andExpect(status().isNotModified)

        // The tag was added to or removed from a file, so the stored ETag must not match anymore
        tagVersion = "2"
        mockMvc.perform(get("/folders/{folderId}/files", folderId).param("tagIds", tagId.toString())
            .header(HttpHeaders.IF_NONE_MATCH, etag))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items", hasSize<Array<Any>>(1)))
    }
}

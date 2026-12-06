package com.guillermonegrete.gallery.files

import com.guillermonegrete.gallery.config.NetworkConfig
import com.guillermonegrete.gallery.data.files.dto.FileDTO
import com.guillermonegrete.gallery.data.files.dto.UpdateMediaFileRequest
import com.guillermonegrete.gallery.data.files.toSingleDto
import jakarta.validation.Valid
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/files")
class FilesController(
    private val filesService: FilesService,
) {

    @Autowired
    private lateinit var networkConfig: NetworkConfig
    private val ipAddress: String by lazy { networkConfig.getLocalIpAddress() }

    @PatchMapping("/{id}")
    fun updateMediaFile(
        @PathVariable id: Long,
        @Valid @RequestBody request: UpdateMediaFileRequest
    ): ResponseEntity<FileDTO> {
        val updatedMediaFile = filesService.updateMediaFile(id, request)
        return ResponseEntity.ok(updatedMediaFile.toSingleDto(ipAddress))

    }
}

package com.guillermonegrete.gallery.services

import com.drew.imaging.ImageMetadataReader
import com.drew.imaging.ImageProcessingException
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.mp4.Mp4Directory
import com.drew.metadata.mp4.media.Mp4VideoDirectory
import net.bramp.ffmpeg.FFprobe
import net.bramp.ffmpeg.probe.FFmpegStream
import org.springframework.stereotype.Service
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.time.Instant
import kotlin.math.abs

@Service
class GetFileInfoService(private val ffprobe: FFprobe) {

    fun getCreationDate(path: Path): Instant? {
        return try {
            val  attr = Files.readAttributes(path, BasicFileAttributes::class.java)
            val creationTime = attr.creationTime().toInstant()
            val modifiedTime = attr.lastModifiedTime().toInstant()

            if(creationTime.isBefore(modifiedTime)) creationTime else modifiedTime
        } catch (ex: IOException) {
            println("Error when getting image creation time: ${ex.message}")
            ex.printStackTrace()
            null
        }
    }

    fun getImageSize(imgFile: File): Size? {
        return try {
            // Use metadata-extractor to get the dimension
            val metadata = imgFile.inputStream().buffered().use { ImageMetadataReader.readMetadata(it) }

            var width: Int? = null
            var height: Int? = null

            // 1. Scan all auto-detected directories dynamically
            for (directory in metadata.directories) {
                // Skip thumbnail/EXIF sub-directories so we don't grab thumbnail dimensions
                if (directory.name.contains("Thumbnail", ignoreCase = true)) continue

                for (tag in directory.tags) {
                    when (tag.tagName) {
                        "Image Width", "Width" -> if (width == null) width = directory.getInteger(tag.tagType)
                        "Image Height", "Height" -> if (height == null) height = directory.getInteger(tag.tagType)
                    }
                }
                if (width != null && height != null) break
            }

            if (width == null || height == null) return getImageSizeFromFfprobe(imgFile)

            // 2. Apply rotation (handles both image EXIF and MP4 video rotation)
            val exifOrientation = metadata.getFirstDirectoryOfType(ExifIFD0Directory::class.java)
                ?.getInteger(ExifIFD0Directory.TAG_ORIENTATION) ?: 1

            // These orientations represent 90 o 270 rotations
            if (exifOrientation in 5..8) Size(height, width) else Size(width, height)
        } catch (_: ImageProcessingException) {
            // If metadata-extractor couldn't get the dimensions fallback to ffprobe
            getImageSizeFromFfprobe(imgFile)
        }
    }

    fun getVideoDimensions(file: File, extension: String) = when (extension) {
        MP4_FORMAT -> handleMp4(file)
        else -> getVideoInfoFromFfprobe(file)
    }

    private fun getImageSizeFromFfprobe(imgFile: File): Size? = try {
        val probeResult = ffprobe.probe(imgFile.absolutePath)
        val stream = probeResult?.streams?.firstOrNull()
        if (stream == null) {
            println("Not a known image file: ${imgFile.absolutePath}")
            return null
        }
        Size(stream.width, stream.height)
    } catch (e: IOException){
        println(e.message)
        null
    } catch (e: RuntimeException){
        println(e.message)
        null
    }

    private fun handleMp4(file: File): VideoInfo? {
        return try {
            // Metadata-extractor has mp4 support, give it preference over ffprobe
            val metadata = file.inputStream().buffered().use { ImageMetadataReader.readMetadata(it) }

            val mp4VideoDir = metadata.getFirstDirectoryOfType(Mp4VideoDirectory::class.java)
            val mp4Dir = metadata.getFirstDirectoryOfType(Mp4Directory::class.java)
            if (mp4VideoDir != null && mp4Dir != null) {
                var width = mp4VideoDir.getInteger(Mp4VideoDirectory.TAG_WIDTH)
                var height = mp4VideoDir.getInteger(Mp4VideoDirectory.TAG_HEIGHT)

                val duration = mp4Dir.getInteger(Mp4Directory.TAG_DURATION_SECONDS)
                if (width != null && height != null && duration != null) {
                    // Handle vertical videos shot on phones (rotation is usually 90, 270, or -90)
                    val rotation = mp4Dir.getInteger(Mp4Directory.TAG_ROTATION)
                        ?: mp4VideoDir.getInteger(Mp4VideoDirectory.TAG_ROTATION) ?: 0
                    if (abs(rotation) == 90 || abs(rotation) == 270) {
                        val temp = width
                        width = height
                        height = temp
                    }
                    return VideoInfo(width, height, duration)
                }
            }

            // If metadata-extractor couldn't get the video info fallback to ffprobe
            return getVideoInfoFromFfprobe(file)
        } catch (_: ImageProcessingException) {
            // If metadata-extractor couldn't get the dimensions fallback to ffprobe
            getVideoInfoFromFfprobe(file)
        }
    }

    private fun getVideoInfoFromFfprobe(videoFile: File): VideoInfo? {
        return try {
            val probeResult = ffprobe.probe(videoFile.absolutePath)
            probeResult.streams?.forEach { stream ->
                // Add only the file name, not the full path
                if(stream.codec_type == FFmpegStream.CodecType.VIDEO)
                    return VideoInfo(stream.width, stream.height, probeResult.format.duration.toInt())
            }
            null
        } catch (e: IOException){
            println(e.message)
            null
        } catch (e: RuntimeException){
            println(e.message)
            null
        }
    }

    data class Size(val width: Int, val height: Int)

    data class VideoInfo(val width: Int, val height: Int, val duration: Int)

    companion object {
        const val MP4_FORMAT = "mp4"
    }
}

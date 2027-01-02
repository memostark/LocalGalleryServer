package com.guillermonegrete.gallery

import com.guillermonegrete.gallery.services.FolderProcessingService
import net.bramp.ffmpeg.FFmpegExecutor
import net.bramp.ffmpeg.FFprobe
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.CommandLineRunner
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Profile
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.util.StopWatch
import kotlin.system.exitProcess

@EnableAsync
@SpringBootApplication
class GalleryApplication{
    @Value("\${final.path}")
    private lateinit var basePath: String

    @Value("\${checkfolder}")
    private var folderCheck: Boolean = false

    private val logger = LoggerFactory.getLogger(javaClass)

    @Bean
    @Profile("!benchmark")
    fun checkFolders(processingService: FolderProcessingService): CommandLineRunner {
        return CommandLineRunner {
            println("Check folders: $folderCheck")
            if(!folderCheck) return@CommandLineRunner

            processingService.processFolder(basePath)
        }
    }

    @Bean
    @Profile("benchmark")
    fun benchmarkFoldersProcessor(
        context: ConfigurableApplicationContext,
        processingService: FolderProcessingService,
        @Value("\${benchmark.engine:ffprobe}") engine: String,
    ): CommandLineRunner {
        return CommandLineRunner {
            val stopWatch = StopWatch("StartupMetadata")
            stopWatch.start("default_folder_processor")
            processingService.processFolder(basePath)
            stopWatch.stop()
            logger.info("Engine [$engine] processed folders in ${stopWatch.totalTimeMillis} ms")

            val exitCode = SpringApplication.exit(context, { 0 })
            exitProcess(exitCode)
        }
    }

    @Bean
    fun ffprobe() = FFprobe()

    @Bean
    fun fileProvider() = DefaultFileProvider(basePath)

    @Bean
    fun ffExecutor() = FFmpegExecutor()
}
    
fun main(args: Array<String>) {
    runApplication<GalleryApplication>(*args)
}

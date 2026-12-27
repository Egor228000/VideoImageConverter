package org.example.project

import androidx.lifecycle.ViewModel
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import io.github.vinceglb.filekit.path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.bytedeco.javacv.Frame
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.deleteAll
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.imageio.ImageIO

private object FolderSettings : Table("folder_settings") {
    val id = varchar("id", 32)
    val path = text("path")

    override val primaryKey = PrimaryKey(id)
}

enum class ConversionState { Pending, Converting, Success, Failed }

data class ConversionStatus(
    val fileName: String,
    val state: ConversionState,
    val message: String? = null,
)

class AppViewModel : ViewModel() {

    data class FolderData(val id: String, val path: String)

    private val _selectedFolder = MutableStateFlow<FolderData?>(null)
    val selectedFolder: StateFlow<FolderData?> = _selectedFolder.asStateFlow()

    private val _listImage = MutableStateFlow<List<File>>(emptyList())
    val listImage: StateFlow<List<File>> = _listImage.asStateFlow()

    private val _listVideo = MutableStateFlow<List<File>>(emptyList())
    val listVideo: StateFlow<List<File>> = _listVideo.asStateFlow()

    private val _conversionStatuses = MutableStateFlow<List<ConversionStatus>>(emptyList())
    val conversionStatuses: StateFlow<List<ConversionStatus>> = _conversionStatuses.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _isConverting = MutableStateFlow(false)
    val isConverting: StateFlow<Boolean> = _isConverting.asStateFlow()

    init {
        ImageIO.scanForPlugins()
        val settingsDir = appDataDir()
        Database.connect(
            url = "jdbc:sqlite:${File(settingsDir, "settings.db").absolutePath}",
            driver = "org.sqlite.JDBC",
        )
        transaction {
            SchemaUtils.create(FolderSettings)
        }
        loadLastFolder()
    }

    private fun appDataDir(): File {
        val base = System.getenv("XDG_DATA_HOME")
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?: File(System.getProperty("user.home"), ".local/share")
        return File(base, "VideoImageConverter").apply {
            if (!exists() && !mkdirs()) {
                throw IOException("Не удалось создать папку настроек: $absolutePath")
            }
        }
    }

    private fun loadLastFolder() {
        _selectedFolder.value = transaction {
            FolderSettings.selectAll().firstOrNull()?.let { row ->
                FolderData(
                    id = row[FolderSettings.id],
                    path = row[FolderSettings.path],
                )
            }
        }
    }

    suspend fun saveFolder(path: String) = withContext(Dispatchers.IO) {
        transaction {
            FolderSettings.deleteAll()
            FolderSettings.insert {
                it[id] = LAST_FOLDER_ID
                it[FolderSettings.path] = path
            }
        }
        loadLastFolder()
    }

    fun addImage(files: List<File>) {
        _listImage.update { current -> (current + files).distinctBy { it.absolutePath }.filter(File::isFile) }
    }

    fun addVideo(files: List<File>) {
        _listVideo.update { current -> (current + files).distinctBy { it.absolutePath }.filter(File::isFile) }
    }

    fun clearList() {
        if (_isConverting.value) return
        _listImage.value = emptyList()
        _listVideo.value = emptyList()
        _conversionStatuses.value = emptyList()
        _progress.value = 0f
    }

    suspend fun openFolderPicker(dialogSettings: FileKitDialogSettings): File? {
        val home = File(System.getProperty("user.home"))
        val initialDir = listOf(File(home, "Downloads"), home)
            .firstOrNull { it.isDirectory }
            ?: home

        val picked = FileKit.openDirectoryPicker(
            directory = PlatformFile(initialDir),
            dialogSettings = dialogSettings,
        )
        return picked?.path?.let(::File)
    }

    suspend fun convertAll(outputDir: File, imageFormat: String, videoFormat: String) {
        if (_isConverting.value) return
        val images = _listImage.value
        val videos = _listVideo.value
        if (images.isEmpty() && videos.isEmpty()) return

        val imageExt = imageFormat.lowercase()
        val videoExt = videoFormat.lowercase()
        require(imageExt in SUPPORTED_IMAGE_FORMATS) { "Неподдерживаемый формат изображения: $imageFormat" }
        require(videoExt in SUPPORTED_VIDEO_FORMATS) { "Неподдерживаемый формат видео: $videoFormat" }

        val usedNames = mutableSetOf<String>()
        val imageOutputs = buildOutputFiles(outputDir, images, imageExt, usedNames)
        val videoOutputs = buildOutputFiles(outputDir, videos, videoExt, usedNames)

        val tasks = images.mapIndexed { i, input ->
            ConversionTask(input, imageOutputs[i], TaskKind.Image)
        } + videos.mapIndexed { i, input ->
            ConversionTask(input, videoOutputs[i], TaskKind.Video)
        }

        _isConverting.value = true

        _progress.value = 0f
        val statuses = MutableList(tasks.size) { i ->
            ConversionStatus(tasks[i].input.name, ConversionState.Pending)
        }
        _conversionStatuses.value = statuses.toList()
        val statusLock = Any()

        fun updateStatus(index: Int, status: ConversionStatus) {
            synchronized(statusLock) {
                statuses[index] = status
                _conversionStatuses.value = statuses.toList()
                val completed = statuses.count {
                    it.state == ConversionState.Success || it.state == ConversionState.Failed
                }
                _progress.value = completed.toFloat() / tasks.size
            }
        }

        suspend fun runTask(index: Int) {
            val task = tasks[index]
            updateStatus(index, ConversionStatus(task.input.name, ConversionState.Converting))
            try {
                when (task.kind) {
                    TaskKind.Image -> convertImage(task.input, task.output)
                    TaskKind.Video -> convertVideo(task.input, task.output)
                }
                updateStatus(index, ConversionStatus(task.input.name, ConversionState.Success))
            } catch (e: CancellationException) {
                updateStatus(index, ConversionStatus(task.input.name, ConversionState.Failed, e.message))
                throw e
            } catch (e: Exception) {
                updateStatus(
                    index,
                    ConversionStatus(
                        task.input.name,
                        ConversionState.Failed,
                        e.message ?: e.javaClass.simpleName,
                    ),
                )
            }
        }

        try {
            withContext(Dispatchers.IO) {
                if (!outputDir.isDirectory && !outputDir.mkdirs()) {
                    throw IOException("Не удалось создать папку для сохранения: ${outputDir.absolutePath}")
                }

                val imageIndices = tasks.indices.filter { tasks[it].kind == TaskKind.Image }
                if (imageIndices.isNotEmpty()) {
                    val parallelism = minOf(4, Runtime.getRuntime().availableProcessors().coerceAtLeast(1))
                    val semaphore = Semaphore(parallelism)
                    coroutineScope {
                        imageIndices.map { index ->
                            async(Dispatchers.IO) {
                                semaphore.withPermit { runTask(index) }
                            }
                        }.awaitAll()
                    }
                }

                tasks.indices
                    .filter { tasks[it].kind == TaskKind.Video }
                    .forEach { index -> runTask(index) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            synchronized(statusLock) {
                for (i in statuses.indices) {
                    if (statuses[i].state == ConversionState.Pending || statuses[i].state == ConversionState.Converting) {
                        statuses[i] = statuses[i].copy(
                            state = ConversionState.Failed,
                            message = e.message ?: e.javaClass.simpleName,
                        )
                    }
                }
                _conversionStatuses.value = statuses.toList()
                _progress.value = statuses.count {
                    it.state == ConversionState.Success || it.state == ConversionState.Failed
                }.toFloat() / tasks.size
            }
        } finally {
            _isConverting.value = false
        }
    }

    private fun buildOutputFiles(
        outputDir: File,
        inputs: List<File>,
        extension: String,
        usedNames: MutableSet<String>,
    ): List<File> = inputs.map { input ->
        val baseName = "${input.nameWithoutExtension}_videoImageConverter"
        var candidate = File(outputDir, "$baseName.$extension")
        var counter = 2
        while (!usedNames.add(candidate.name.lowercase())) {
            candidate = File(outputDir, "${baseName}_$counter.$extension")
            counter++
        }
        candidate
    }

    private fun convertImage(inputFile: File, outputFile: File) {
        val ext = outputFile.extension.lowercase()
        require(ext in SUPPORTED_IMAGE_FORMATS) { "Неподдерживаемый формат: $ext" }
        if (!inputFile.isFile) throw IOException("Файл не найден: ${inputFile.name}")
        outputFile.parentFile?.mkdirs()

        val image = ImageIO.read(inputFile)
            ?: throw IOException("Не удалось прочитать изображение: ${inputFile.name}")

        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        try {
            val written = when (ext) {
                "jpg" -> ImageIO.write(toOpaqueRgb(image), "JPEG", tempFile)
                "png" -> ImageIO.write(image, "PNG", tempFile)
                "webp" -> writeWebp(image, tempFile)
                else -> false
            }
            if (!written || !tempFile.isFile || tempFile.length() == 0L) {
                throw IOException("Не удалось записать файл: ${outputFile.name}")
            }
            replaceFile(tempFile, outputFile)
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    /**
     * JPEG has no alpha channel, so transparent pixels must be flattened onto a
     * solid background first; otherwise ImageIO either fails or writes artifacts.
     */
    private fun toOpaqueRgb(image: BufferedImage): BufferedImage {
        if (image.type == BufferedImage.TYPE_INT_RGB) return image
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        val graphics = rgb.createGraphics()
        try {
            graphics.color = Color.WHITE
            graphics.fillRect(0, 0, image.width, image.height)
            graphics.drawImage(image, 0, 0, null)
        } finally {
            graphics.dispose()
        }
        return rgb
    }

    private fun writeWebp(image: BufferedImage, outputFile: File): Boolean {
        val writer = ImageIO.getImageWritersByMIMEType("image/webp").asSequence().firstOrNull()
            ?: ImageIO.getImageWritersByFormatName("webp").asSequence().firstOrNull()
            ?: throw IOException("WebP writer не найден")
        ImageIO.createImageOutputStream(outputFile).use { output ->
            writer.output = output
            try {
                writer.write(image)
            } finally {
                writer.dispose()
            }
        }
        return true
    }

    private fun convertVideo(inputFile: File, outputFile: File) {
        val ext = outputFile.extension.lowercase()
        require(ext in SUPPORTED_VIDEO_FORMATS) { "Неподдерживаемый формат: $ext" }
        if (!inputFile.isFile) throw IOException("Файл не найден: ${inputFile.name}")
        outputFile.parentFile?.mkdirs()

        avutil.av_log_set_level(avutil.AV_LOG_ERROR)
        val tempFile = File(outputFile.parentFile, "${outputFile.nameWithoutExtension}.tmp.${outputFile.extension}")

        try {
            FFmpegFrameGrabber(inputFile.absolutePath).use { grabber ->

                grabber.pixelFormat = avutil.AV_PIX_FMT_BGR24
                grabber.start()

                val sourceWidth = grabber.imageWidth
                val sourceHeight = grabber.imageHeight
                if (sourceWidth <= 0 || sourceHeight <= 0) {
                    throw IOException("Не удалось определить размеры видео: ${inputFile.name}")
                }

                val isGif = ext == "gif"
                val targetWidth = if (isGif) sourceWidth else sourceWidth and 1.inv()
                val targetHeight = if (isGif) sourceHeight else sourceHeight and 1.inv()
                val sourceFrameRate = grabber.frameRate.takeIf { it > 0.0 && it.isFinite() }
                val frameRate = sourceFrameRate ?: 25.0
                val hasAudio = !isGif && grabber.audioChannels > 0

                FFmpegFrameRecorder(
                    tempFile.absolutePath,
                    targetWidth,
                    targetHeight,
                    if (hasAudio) grabber.audioChannels else 0,
                ).use { recorder ->
                    recorder.format = ext
                    recorder.frameRate = if (isGif) minOf(frameRate, 15.0) else frameRate
                    if (grabber.videoBitrate > 0) {
                        recorder.videoBitrate = grabber.videoBitrate
                    }

                    when (ext) {
                        "mp4", "mov" -> {
                            recorder.videoCodec = avcodec.AV_CODEC_ID_H264
                            recorder.pixelFormat = avutil.AV_PIX_FMT_YUV420P
                            if (hasAudio) {
                                recorder.audioCodec = avcodec.AV_CODEC_ID_AAC
                                recorder.sampleRate = grabber.sampleRate.takeIf { it > 0 } ?: 44_100
                                recorder.audioBitrate = maxOf(grabber.audioBitrate, 128_000)
                            }
                        }

                        "avi" -> {
                            recorder.videoCodec = avcodec.AV_CODEC_ID_MPEG4
                            recorder.pixelFormat = avutil.AV_PIX_FMT_YUV420P
                            if (hasAudio) {
                                recorder.audioCodec = avcodec.AV_CODEC_ID_PCM_S16LE
                                recorder.sampleRate = grabber.sampleRate.takeIf { it > 0 } ?: 44_100
                            }
                        }

                        "gif" -> {
                            recorder.videoCodec = avcodec.AV_CODEC_ID_GIF
                            recorder.pixelFormat = avutil.AV_PIX_FMT_RGB8
                        }
                    }

                    recorder.start()
                    try {
                        while (true) {
                            val frame = grabber.grab() ?: break
                            val timestamp = grabber.timestamp
                            when {
                                frame.image != null -> {
                                    val normalized = normalizeImageFrame(
                                        frame = frame,
                                        targetWidth = targetWidth,
                                        targetHeight = targetHeight,
                                    )
                                    try {
                                        normalized.timestamp = frame.timestamp
                                        recorder.timestamp = timestamp
                                        recorder.record(normalized)
                                    } finally {
                                        normalized.close()
                                    }
                                }

                                frame.samples != null && hasAudio -> {
                                    recorder.timestamp = timestamp
                                    recorder.record(frame)
                                }
                            }
                        }
                    } finally {
                        recorder.stop()
                    }
                }
            }
            replaceFile(tempFile, outputFile)
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }


    private fun normalizeImageFrame(frame: Frame, targetWidth: Int, targetHeight: Int): Frame {
        if (frame.imageWidth < targetWidth || frame.imageHeight < targetHeight) {
            throw IOException("Некорректный размер кадра: ${frame.imageWidth}x${frame.imageHeight}")
        }
        val src = frame.image.firstOrNull() as? ByteBuffer
            ?: throw IOException("Неподдерживаемый формат видеокадра")
        val srcRowBytes = frame.imageWidth * 3
        val srcStride = frame.imageStride.takeIf { it >= srcRowBytes } ?: srcRowBytes
        val targetRowBytes = targetWidth * 3
        val targetStride = (targetRowBytes + 7) and 7.inv()

        val normalized = Frame(targetWidth, targetHeight, Frame.DEPTH_UBYTE, 3, targetStride)
        val dst = normalized.image[0] as ByteBuffer
        val srcView = src.duplicate()
        val dstView = dst.duplicate()
        for (row in 0 until targetHeight) {
            val srcPos = row * srcStride
            if (srcPos + targetRowBytes > src.limit()) {
                throw IOException("Кадр видео повреждён или имеет неверный размер строки")
            }
            srcView.limit(srcPos + targetRowBytes)
            srcView.position(srcPos)
            dstView.position(row * targetStride)
            dstView.put(srcView)
        }
        return normalized
    }

    private fun replaceFile(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private data class ConversionTask(
        val input: File,
        val output: File,
        val kind: TaskKind,
    )

    private enum class TaskKind { Image, Video }

    companion object {
        private const val LAST_FOLDER_ID = "last_output"
        val SUPPORTED_IMAGE_FORMATS = setOf("png", "jpg", "webp")
        val SUPPORTED_VIDEO_FORMATS = setOf("mp4", "avi", "mov", "gif")
    }
}

package dev.personal.sovago.mapengine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

sealed class PmTilesDownloadState {
    data object Idle : PmTilesDownloadState()
    data class Downloading(val percent: Int, val downloadedMb: Float, val totalMb: Float?) : PmTilesDownloadState()
    data class Completed(val file: File, val sizeMb: Float) : PmTilesDownloadState()
    data class Error(val messageVi: String) : PmTilesDownloadState()
}

/**
 * Tải/cập nhật file bản đồ offline `vietnam.pmtiles` từ GitHub Release `pmtiles-latest`
 * hoặc nhập file `.pmtiles` người dùng tự chọn từ bộ nhớ máy.
 */
class PmTilesManager(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _downloadState = MutableStateFlow<PmTilesDownloadState>(PmTilesDownloadState.Idle)
    val downloadState: StateFlow<PmTilesDownloadState> = _downloadState.asStateFlow()

    val mapsDir: File
        get() = File(appContext.filesDir, "maps").apply { mkdirs() }

    val defaultLocalFile: File
        get() = File(mapsDir, "vietnam.pmtiles")

    fun hasValidLocalMap(): Boolean {
        val f = defaultLocalFile
        if (!f.exists() || f.length() < 128L) return false
        return hasPmTilesMagic(f)
    }

    suspend fun downloadFromUrl(url: String): Boolean = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://")) {
            _downloadState.value = PmTilesDownloadState.Error("URL phải bắt đầu bằng https://")
            return@withContext false
        }
        val partFile = File(mapsDir, "vietnam.pmtiles.part")
        try {
            _downloadState.value = PmTilesDownloadState.Downloading(0, 0f, null)
            val request = Request.Builder()
                .url(trimmed)
                .header("User-Agent", "SovaGo-Android/1.0")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    _downloadState.value = PmTilesDownloadState.Error("Tải thất bại (HTTP ${resp.code}). Kiểm tra URL hoặc GitHub Release.")
                    return@withContext false
                }
                val body = resp.body ?: run {
                    _downloadState.value = PmTilesDownloadState.Error("Máy chủ trả dữ liệu rỗng.")
                    return@withContext false
                }
                val totalBytes = body.contentLength().takeIf { it > 0L }
                var copied = 0L
                var lastPct = -1
                body.byteStream().use { input ->
                    partFile.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            copied += read
                            val pct = if (totalBytes != null) ((copied * 100L) / totalBytes).toInt().coerceIn(0, 99) else 0
                            if (pct != lastPct) {
                                lastPct = pct
                                _downloadState.value = PmTilesDownloadState.Downloading(
                                    percent = pct,
                                    downloadedMb = copied / (1024f * 1024f),
                                    totalMb = totalBytes?.let { it / (1024f * 1024f) },
                                )
                            }
                        }
                    }
                }
            }
            if (!hasPmTilesMagic(partFile)) {
                partFile.delete()
                _downloadState.value = PmTilesDownloadState.Error("File tải về không đúng định dạng PMTiles.")
                return@withContext false
            }
            if (defaultLocalFile.exists()) defaultLocalFile.delete()
            if (!partFile.renameTo(defaultLocalFile)) {
                partFile.copyTo(defaultLocalFile, overwrite = true)
                partFile.delete()
            }
            val sizeMb = defaultLocalFile.length() / (1024f * 1024f)
            _downloadState.value = PmTilesDownloadState.Completed(defaultLocalFile, sizeMb)
            true
        } catch (t: Throwable) {
            partFile.delete()
            _downloadState.value = PmTilesDownloadState.Error("Lỗi tải bản đồ: ${t.message ?: t.javaClass.simpleName}")
            false
        }
    }

    suspend fun importFromUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val partFile = File(mapsDir, "vietnam.pmtiles.part")
        try {
            val stream = appContext.contentResolver.openInputStream(uri) ?: run {
                _downloadState.value = PmTilesDownloadState.Error("Không mở được file đã chọn.")
                return@withContext false
            }
            stream.use { input ->
                partFile.outputStream().use { output -> input.copyTo(output) }
            }
            if (!hasPmTilesMagic(partFile)) {
                partFile.delete()
                _downloadState.value = PmTilesDownloadState.Error("File không đúng định dạng PMTiles.")
                return@withContext false
            }
            if (defaultLocalFile.exists()) defaultLocalFile.delete()
            partFile.renameTo(defaultLocalFile)
            val sizeMb = defaultLocalFile.length() / (1024f * 1024f)
            _downloadState.value = PmTilesDownloadState.Completed(defaultLocalFile, sizeMb)
            true
        } catch (t: Throwable) {
            partFile.delete()
            _downloadState.value = PmTilesDownloadState.Error("Lỗi nhập file: ${t.message ?: t.javaClass.simpleName}")
            false
        }
    }

    fun deleteLocalMap() {
        if (defaultLocalFile.exists()) defaultLocalFile.delete()
        _downloadState.value = PmTilesDownloadState.Idle
    }

    private fun hasPmTilesMagic(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val magic = ByteArray(7)
            val read = input.read(magic)
            read == 7 && String(magic, Charsets.US_ASCII) == "PMTiles"
        }
    }.getOrDefault(false)
}

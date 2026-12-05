package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import com.example.cad.geometry.GeometryEngine
import com.example.cad.io.CadExportEngine
import com.example.cad.io.CadMasterCodec
import com.example.cad.io.DwgEngine
import com.example.cad.io.DwgOperationResult
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.io.ExportConfig
import com.example.cad.io.ExportFormat
import com.example.cad.io.SampleDrawings
import com.example.cad.model.CadDocument
import com.example.cad.model.CadSourceFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

import java.util.UUID

data class LocalStorageStats(
    val drawingCount: Int,
    val drawingsBytes: Long,
    val backupCount: Int,
    val backupsBytes: Long,
    val thumbnailsBytes: Long,
    val cacheBytes: Long
) {
    val totalManagedBytes: Long get() = drawingsBytes + backupsBytes + thumbnailsBytes + cacheBytes
    val cleanableBytes: Long get() = backupsBytes + cacheBytes
}

sealed class CadImportOutcome {
    data class Success(val document: CadDocument) : CadImportOutcome()
    data class Error(val title: String, val message: String) : CadImportOutcome()
}

/**
 * Process-wide LRU handoff cache so opening a recently imported, created, or edited drawing
 * skips redundant disk DXF re-parsing on Workspace entry.
 */
object CadDocumentMemoryCache {
    private val cache = object : LruCache<String, CadDocument>(4) {}

    fun put(doc: CadDocument) {
        cache.put(doc.id, doc)
    }

    fun get(id: String): CadDocument? = cache.get(id)

    fun remove(id: String) {
        cache.remove(id)
    }
}

class CadFileRepository(
    private val context: Context,
    private val dao: RecentDrawingDao
) {
    private val drawingsDir: File
        get() = File(context.filesDir, "drawings").apply { mkdirs() }

    private val backupsDir: File
        get() = File(context.filesDir, "backups").apply { mkdirs() }

    private val thumbsDir: File
        get() = File(context.filesDir, "thumbnails").apply { mkdirs() }

    val recentDrawings: Flow<List<RecentDrawingEntity>> = dao.observeAll()

    suspend fun seedInitialSamplesIfEmpty() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            val existing = drawingsDir.listFiles()
            if (existing != null && existing.isNotEmpty()) return@withLock
            for (sample in SampleDrawings.allSampleTemplates()) {
                saveDrawingInternal(sample, clearRecovery = true)
            }
        }
    }

    suspend fun getPendingRecovery(): RecentDrawingEntity? = withContext(Dispatchers.IO) {
        dao.getLatestPendingRecovery()
    }

    suspend fun loadDrawingById(id: String, preferRecovery: Boolean = false): CadDocument? = withContext(Dispatchers.IO) {
        if (!preferRecovery) {
            CadDocumentMemoryCache.get(id)?.let { return@withContext it }
        }
        val entry = dao.getById(id) ?: return@withContext null
        val resolvedFormat = CadSourceFormat.entries.firstOrNull {
            it.name.equals(entry.format, ignoreCase = true) || it.label.equals(entry.format, ignoreCase = true)
        } ?: CadSourceFormat.DXF

        val recoverySidecar = File(drawingsDir, "autosave_${entry.id}.cadmaster")
        val recoveryDxf = File(entry.autosavePath)
        val mainSidecar = File(drawingsDir, "${entry.id}.cadmaster")
        val mainDxf = File(entry.filePath)

        val useRecovery = preferRecovery && entry.hasUnsavedRecovery && (recoverySidecar.exists() || recoveryDxf.exists())
        val parsed: CadDocument? = when {
            useRecovery && recoverySidecar.exists() -> runCatching {
                FileInputStream(recoverySidecar).use { CadMasterCodec.read(it, entry.name) }
            }.getOrNull()
            useRecovery && recoveryDxf.exists() -> runCatching {
                FileInputStream(recoveryDxf).use { DxfParser.parse(it, entry.name) }
            }.getOrNull()
            mainSidecar.exists() -> runCatching {
                FileInputStream(mainSidecar).use { CadMasterCodec.read(it, entry.name) }
            }.getOrNull()
            mainDxf.exists() -> runCatching {
                FileInputStream(mainDxf).use { DxfParser.parse(it, entry.name) }
            }.getOrNull()
            else -> null
        }

        parsed?.let { doc ->
            val result = doc.copy(
                id = entry.id,
                name = entry.name,
                projectGroup = entry.projectGroup,
                sourceFormat = resolvedFormat,
                lastModifiedMs = entry.lastModifiedMs,
                isDirty = useRecovery
            )
            CadDocumentMemoryCache.put(result)
            result
        }
    }

    suspend fun saveDrawingInternal(doc: CadDocument, clearRecovery: Boolean = true): CadDocument = withContext(Dispatchers.IO) {
        val mainFile = File(drawingsDir, "${doc.id}.dxf")
        val sidecarFile = File(drawingsDir, "${doc.id}.cadmaster")
        val autosaveFile = File(drawingsDir, "autosave_${doc.id}.dxf")
        val autosaveSidecar = File(drawingsDir, "autosave_${doc.id}.cadmaster")
        val thumbFile = File(thumbsDir, "${doc.id}.png")

        // Create backup snapshots before overwriting existing drawing
        if (mainFile.exists()) {
            val backupFile = File(backupsDir, "${doc.id}.bak.dxf")
            mainFile.copyTo(backupFile, overwrite = true)
        }
        if (sidecarFile.exists()) {
            val backupSidecar = File(backupsDir, "${doc.id}.bak.cadmaster")
            sidecarFile.copyTo(backupSidecar, overwrite = true)
        }

        val bounds = GeometryEngine.boundsOfAll(doc.entities, doc.blocks)
        FileOutputStream(mainFile).use { fos ->
            DxfWriter.write(doc, fos, precomputedBounds = bounds)
        }
        FileOutputStream(sidecarFile).use { fos ->
            CadMasterCodec.write(doc, fos)
        }
        if (doc.sourceFormat == CadSourceFormat.DWG) {
            val dwgMirrorFile = File(drawingsDir, "${doc.id}.dwg")
            runCatching {
                FileOutputStream(dwgMirrorFile).use { fos ->
                    DwgEngine.writeDwg(doc, fos)
                }
            }
        }
        if (clearRecovery) {
            if (autosaveFile.exists()) autosaveFile.delete()
            if (autosaveSidecar.exists()) autosaveSidecar.delete()
        }

        val thumbBmp = CadExportEngine.renderThumbnailBitmap(
            doc = doc,
            widthPx = 420,
            heightPx = 280,
            precomputedBounds = bounds
        )
        FileOutputStream(thumbFile).use { fos ->
            thumbBmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
        }
        thumbBmp.recycle()

        val now = System.currentTimeMillis()
        dao.upsert(
            RecentDrawingEntity(
                id = doc.id,
                name = doc.name,
                projectGroup = doc.projectGroup,
                format = doc.sourceFormat.label,
                entityCount = doc.entities.size,
                filePath = mainFile.absolutePath,
                autosavePath = autosaveFile.absolutePath,
                thumbnailPath = thumbFile.absolutePath,
                hasUnsavedRecovery = !clearRecovery,
                lastModifiedMs = now
            )
        )
        val savedDoc = doc.copy(lastModifiedMs = now, isDirty = !clearRecovery)
        CadDocumentMemoryCache.put(savedDoc)
        savedDoc
    }

    suspend fun writeAutoSave(doc: CadDocument) = withContext(Dispatchers.IO) {
        val mainFile = File(drawingsDir, "${doc.id}.dxf")
        val sidecarFile = File(drawingsDir, "${doc.id}.cadmaster")
        val autosaveFile = File(drawingsDir, "autosave_${doc.id}.dxf")
        val autosaveSidecar = File(drawingsDir, "autosave_${doc.id}.cadmaster")
        val thumbFile = File(thumbsDir, "${doc.id}.png")
        FileOutputStream(autosaveFile).use { fos ->
            DxfWriter.write(doc, fos)
        }
        FileOutputStream(autosaveSidecar).use { fos ->
            CadMasterCodec.write(doc, fos)
        }
        val existing = dao.getById(doc.id)
        if (existing == null) {
            FileOutputStream(mainFile).use { fos -> DxfWriter.write(doc, fos) }
            FileOutputStream(sidecarFile).use { fos -> CadMasterCodec.write(doc, fos) }
        }
        dao.upsert(
            RecentDrawingEntity(
                id = doc.id,
                name = doc.name,
                projectGroup = doc.projectGroup,
                format = doc.sourceFormat.label,
                entityCount = doc.entities.size,
                filePath = mainFile.absolutePath,
                autosavePath = autosaveFile.absolutePath,
                thumbnailPath = thumbFile.absolutePath,
                hasUnsavedRecovery = true,
                lastModifiedMs = System.currentTimeMillis()
            )
        )
        CadDocumentMemoryCache.put(doc)
    }

    suspend fun discardRecovery(id: String) = withContext(Dispatchers.IO) {
        val entry = dao.getById(id)
        entry?.let {
            File(it.autosavePath).delete()
            File(drawingsDir, "autosave_${id}.cadmaster").delete()
            dao.setRecoveryFlag(id, false)
        }
    }

    suspend fun renameDrawing(id: String, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        dao.rename(id, trimmed, System.currentTimeMillis())
        CadDocumentMemoryCache.get(id)?.let { cached ->
            CadDocumentMemoryCache.put(cached.copy(name = trimmed))
        }
    }

    suspend fun deleteDrawing(id: String) = withContext(Dispatchers.IO) {
        CadDocumentMemoryCache.remove(id)
        val entry = dao.getById(id)
        entry?.let {
            File(it.filePath).delete()
            File(it.autosavePath).delete()
            File(it.thumbnailPath).delete()
            File(drawingsDir, "$id.dwg").delete()
            File(drawingsDir, "$id.cadmaster").delete()
            File(drawingsDir, "autosave_$id.cadmaster").delete()
            File(backupsDir, "$id.bak.dxf").delete()
            File(backupsDir, "$id.bak.cadmaster").delete()
        }
        dao.deleteById(id)
    }

    suspend fun listBackupIds(): Set<String> = withContext(Dispatchers.IO) {
        val files = backupsDir.listFiles() ?: return@withContext emptySet()
        files.mapNotNull { file ->
            when {
                file.name.endsWith(".bak.cadmaster") -> file.name.removeSuffix(".bak.cadmaster")
                file.name.endsWith(".bak.dxf") -> file.name.removeSuffix(".bak.dxf")
                else -> null
            }
        }.toSet()
    }

    suspend fun restoreFromBackup(id: String): CadDocument? = withContext(Dispatchers.IO) {
        val entry = dao.getById(id) ?: return@withContext null
        val bakSidecar = File(backupsDir, "$id.bak.cadmaster")
        val bakDxf = File(backupsDir, "$id.bak.dxf")
        val resolvedFormat = CadSourceFormat.entries.firstOrNull {
            it.name.equals(entry.format, ignoreCase = true) || it.label.equals(entry.format, ignoreCase = true)
        } ?: CadSourceFormat.DXF

        val restoredDoc = when {
            bakSidecar.exists() -> runCatching {
                FileInputStream(bakSidecar).use { CadMasterCodec.read(it, entry.name) }
            }.getOrNull()
            bakDxf.exists() -> runCatching {
                FileInputStream(bakDxf).use { DxfParser.parse(it, entry.name) }
            }.getOrNull()
            else -> null
        } ?: return@withContext null

        val prepared = restoredDoc.copy(
            id = entry.id,
            name = entry.name,
            projectGroup = entry.projectGroup,
            sourceFormat = resolvedFormat
        )
        CadDocumentMemoryCache.remove(id)
        saveDrawingInternal(prepared, clearRecovery = true)
    }

    suspend fun duplicateDrawing(id: String): CadDocument? = withContext(Dispatchers.IO) {
        val orig = loadDrawingById(id, preferRecovery = false) ?: return@withContext null
        val copyDoc = orig.copy(
            id = UUID.randomUUID().toString(),
            name = "${orig.name}_Copy",
            lastModifiedMs = System.currentTimeMillis(),
            isDirty = false
        )
        saveDrawingInternal(copyDoc, clearRecovery = true)
    }

    suspend fun getLocalStorageStats(): LocalStorageStats = withContext(Dispatchers.IO) {
        val drawings = drawingsDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val drawingCount = drawings.count { it.name.endsWith(".dxf") && !it.name.startsWith("autosave_") }
        val drawingsBytes = drawings.sumOf { it.length() }
        val backups = backupsDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val backupsBytes = backups.sumOf { it.length() }
        val backupCount = listBackupIds().size
        val thumbsBytes = folderBytes(thumbsDir)
        val cacheBytes = folderBytes(context.cacheDir)
        LocalStorageStats(
            drawingCount = drawingCount,
            drawingsBytes = drawingsBytes,
            backupCount = backupCount,
            backupsBytes = backupsBytes,
            thumbnailsBytes = thumbsBytes,
            cacheBytes = cacheBytes
        )
    }

    suspend fun clearBackupsAndCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        backupsDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                freed += file.length()
                file.delete()
            }
        }
        freed += deleteChildren(context.cacheDir)
        freed
    }

    private fun folderBytes(dir: File): Long {
        val children = dir.listFiles() ?: return 0L
        var total = 0L
        for (c in children) {
            total += if (c.isDirectory) folderBytes(c) else c.length()
        }
        return total
    }

    private fun deleteChildren(dir: File): Long {
        val children = dir.listFiles() ?: return 0L
        var freed = 0L
        for (c in children) {
            freed += if (c.isDirectory) {
                val sub = deleteChildren(c)
                c.delete()
                sub
            } else {
                val len = c.length()
                c.delete()
                len
            }
        }
        return freed
    }

    suspend fun importFromUri(uri: Uri): CadImportOutcome = withContext(Dispatchers.IO) {
        val displayName = resolveFileName(uri) ?: "Imported_Drawing"
        val cleanName = displayName.substringAfterLast("/").substringAfterLast(":")
        val baseName = cleanName.substringBeforeLast(".").ifBlank { cleanName.ifBlank { "Imported_Drawing" } }
        val ext = cleanName.substringAfterLast(".", "").lowercase()

        return@withContext try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext CadImportOutcome.Error("Import Failed", "Could not open file stream.")

            BufferedInputStream(stream, 65536).use { bis ->
                bis.mark(16384)
                val headerBuf = ByteArray(4096)
                var headerRead = 0
                while (headerRead < headerBuf.size) {
                    val n = bis.read(headerBuf, headerRead, headerBuf.size - headerRead)
                    if (n <= 0) break
                    headerRead += n
                }
                if (headerRead == 0) {
                    return@withContext CadImportOutcome.Error("Import Failed", "Selected CAD file is empty.")
                }
                bis.reset()

                val headerSample = if (headerRead == headerBuf.size) headerBuf else headerBuf.copyOf(headerRead)
                val hasDwgSignature = headerSample.size >= 6 &&
                    headerSample[0] == 'A'.code.toByte() &&
                    headerSample[1] == 'C'.code.toByte() &&
                    headerSample[2] == '1'.code.toByte() &&
                    headerSample[3] == '0'.code.toByte()

                val isCadMaster = ext == "cadmaster" || ext == "mcad" || CadMasterCodec.isCadMasterPayload(headerSample)
                val isAsciiDxf = DwgEngine.isAsciiDxfPayload(headerSample)
                val isDwgFile = (ext == "dwg" || hasDwgSignature) && !isAsciiDxf && !isCadMaster

                when {
                    isCadMaster -> {
                        val parsed = CadMasterCodec.read(bis, baseName, uri.toString())
                        val saved = saveDrawingInternal(parsed, clearRecovery = true)
                        CadImportOutcome.Success(saved)
                    }
                    isDwgFile -> {
                        val bytes = bis.readBytes()
                        when (val res = DwgEngine.readDwg(ByteArrayInputStream(bytes), baseName, uri.toString())) {
                            is DwgOperationResult.Success -> {
                                val saved = saveDrawingInternal(res.document, clearRecovery = true)
                                CadImportOutcome.Success(saved)
                            }
                            is DwgOperationResult.UnsupportedBinaryDwg -> {
                                CadImportOutcome.Error(
                                    title = "DWG Compatibility (${res.detectedVersion})",
                                    message = res.diagnosticMessage
                                )
                            }
                        }
                    }
                    else -> {
                        val parsed = DxfParser.parse(bis, baseName, uri.toString())
                        val saved = saveDrawingInternal(parsed, clearRecovery = true)
                        CadImportOutcome.Success(saved)
                    }
                }
            }
        } catch (e: Exception) {
            CadImportOutcome.Error("CAD Parse Error", e.message ?: "Malformed CAD file.")
        }
    }

    suspend fun exportToUri(doc: CadDocument, uri: Uri, format: ExportFormat): Result<String> =
        exportToUri(doc, uri, ExportConfig(format = format))

    suspend fun exportToUri(doc: CadDocument, uri: Uri, config: ExportConfig): Result<String> = withContext(Dispatchers.IO) {
        return@withContext runCatching {
            val out = context.contentResolver.openOutputStream(uri)
                ?: error("Unable to open destination file for writing.")
            out.use { os ->
                CadExportEngine.exportDocument(doc, os, config)
            }
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    companion object {
        private val seedMutex = Mutex()
    }
}

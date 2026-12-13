package com.example.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.models.AiAttachment
import com.example.models.StudyFileCategory
import com.example.models.StudyFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

object AiAttachmentLoader {

    fun createCameraPhotoUri(context: Context): Uri {
        val dir = File(context.cacheDir, "ai_camera_photos").apply { mkdirs() }
        val file = File(dir, "study_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    suspend fun loadFromStudyFile(
        context: Context,
        file: StudyFileItem,
    ): Result<AiAttachment> = withContext(Dispatchers.IO) {
        val categoryLabel = "${StudyFileCategory.fromName(file.category).label} • ${file.folderName}"
        val cleanNotes = file.notes?.trim().orEmpty()

        // Study Vault text-only notes
        if (file.uriString.isBlank()) {
            if (cleanNotes.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("\"${file.name}\" has no file or note text attached yet.")
                )
            }
            return@withContext Result.success(
                AiAttachment(
                    id = "vault_${file.id}_${UUID.randomUUID()}",
                    name = file.name,
                    mimeType = "text/plain",
                    sourceLabel = categoryLabel,
                    uriString = "",
                    textContent = cleanNotes,
                    sizeBytes = cleanNotes.toByteArray(Charsets.UTF_8).size.toLong(),
                    isImage = false,
                )
            )
        }

        val uri = runCatching { Uri.parse(file.uriString) }.getOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid file URI for \"${file.name}\"."))

        val resolvedMime = (context.contentResolver.getType(uri) ?: file.mimeType).lowercase()
        val lowerName = file.name.lowercase()
        val isImage = resolvedMime.startsWith("image/") ||
            lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
            lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")
        val isText = resolvedMime.startsWith("text/") ||
            lowerName.endsWith(".txt") || lowerName.endsWith(".md") || lowerName.endsWith(".csv")

        return@withContext when {
            isImage -> loadFromImageUri(
                context = context,
                uri = uri,
                sourceLabel = categoryLabel,
                displayNameHint = file.name,
            )
            isText -> loadTextDocument(
                context = context,
                uri = uri,
                name = file.name,
                mimeType = "text/plain",
                sourceLabel = categoryLabel,
                extraNotes = cleanNotes,
            )
            else -> loadBinaryInlineDocument(
                context = context,
                uri = uri,
                name = file.name,
                mimeType = if (resolvedMime.isBlank() || resolvedMime == "*/*") "application/pdf" else resolvedMime,
                sourceLabel = categoryLabel,
            )
        }
    }

    suspend fun loadFromImageUri(
        context: Context,
        uri: Uri,
        sourceLabel: String,
        displayNameHint: String = "Study Photo",
    ): Result<AiAttachment> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val resolvedName = queryDisplayName(context, uri) ?: displayNameHint

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext Result.failure(
                IllegalStateException("Unable to open image \"$resolvedName\".")
            )

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext Result.failure(
                    IllegalStateException("Selected file \"$resolvedName\" is not a readable image.")
                )
            }

            val maxDim = 1600
            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDim || (bounds.outHeight / sampleSize) > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(
                IllegalStateException("Could not decode image \"$resolvedName\".")
            )

            val orientation = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val orientedBitmap = rotateBitmapIfNeeded(rawBitmap, orientation)
            val baos = ByteArrayOutputStream()
            orientedBitmap.compress(Bitmap.CompressFormat.JPEG, 86, baos)
            if (orientedBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }
            orientedBitmap.recycle()

            val bytes = baos.toByteArray()
            if (bytes.size.toLong() > GeminiApiService.MAX_INLINE_FILE_BYTES) {
                return@withContext Result.failure(
                    IllegalStateException("Image \"$resolvedName\" is too large even after compression.")
                )
            }

            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Result.success(
                AiAttachment(
                    id = "img_${UUID.randomUUID()}",
                    name = resolvedName,
                    mimeType = "image/jpeg",
                    sourceLabel = sourceLabel,
                    uriString = uri.toString(),
                    base64Data = base64,
                    sizeBytes = bytes.size.toLong(),
                    isImage = true,
                )
            )
        } catch (_: SecurityException) {
            Result.failure(
                IllegalStateException("Permission to read this image expired. Please pick or capture the photo again.")
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Failed to prepare image attachment.", e)
            )
        }
    }

    private fun loadTextDocument(
        context: Context,
        uri: Uri,
        name: String,
        mimeType: String,
        sourceLabel: String,
        extraNotes: String,
    ): Result<AiAttachment> {
        return try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                readBoundedBytes(stream, maxBytes = 256L * 1024L)
            } ?: return Result.failure(IllegalStateException("Could not read \"$name\"."))

            val decoded = String(rawBytes, Charsets.UTF_8).trim()
            val combined = buildString {
                if (extraNotes.isNotBlank()) {
                    append("Saved Summary Notes:\n")
                    append(extraNotes)
                    append("\n\n")
                }
                append(decoded)
            }.trim().take(GeminiApiService.MAX_TEXT_ATTACHMENT_CHARS)

            if (combined.isBlank()) {
                return Result.failure(IllegalStateException("\"$name\" appears to be empty."))
            }

            Result.success(
                AiAttachment(
                    id = "txt_${UUID.randomUUID()}",
                    name = name,
                    mimeType = mimeType,
                    sourceLabel = sourceLabel,
                    uriString = uri.toString(),
                    textContent = combined,
                    sizeBytes = rawBytes.size.toLong(),
                    isImage = false,
                )
            )
        } catch (_: SecurityException) {
            Result.failure(
                IllegalStateException("File access permission expired for \"$name\". Re-import it in Study Vault.")
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to read \"$name\".", e))
        }
    }

    private fun loadBinaryInlineDocument(
        context: Context,
        uri: Uri,
        name: String,
        mimeType: String,
        sourceLabel: String,
    ): Result<AiAttachment> {
        return try {
            val declaredSize = querySizeBytes(context, uri)
            if (declaredSize > GeminiApiService.MAX_INLINE_FILE_BYTES) {
                return Result.failure(
                    IllegalStateException(
                        "\"$name\" (${formatMb(declaredSize)}) exceeds the 12 MB inline PDF limit. " +
                            "Snap a photo of the specific page or attach a smaller file."
                    )
                )
            }

            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                readBoundedBytes(stream, GeminiApiService.MAX_INLINE_FILE_BYTES + 1L)
            } ?: return Result.failure(
                IllegalStateException("Unable to read \"$name\". Re-import it in Study Vault if moved.")
            )

            if (bytes.size.toLong() > GeminiApiService.MAX_INLINE_FILE_BYTES) {
                return Result.failure(
                    IllegalStateException(
                        "\"$name\" exceeds the 12 MB inline PDF limit. " +
                            "Try snapping a photo of the specific past-paper question instead."
                    )
                )
            }

            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Result.success(
                AiAttachment(
                    id = "doc_${UUID.randomUUID()}",
                    name = name,
                    mimeType = mimeType,
                    sourceLabel = sourceLabel,
                    uriString = uri.toString(),
                    base64Data = base64,
                    sizeBytes = bytes.size.toLong(),
                    isImage = false,
                )
            )
        } catch (_: SecurityException) {
            Result.failure(
                IllegalStateException(
                    "Access permission expired for \"$name\". Re-import it in Study Vault or upload a page photo."
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to load \"$name\".", e))
        }
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Long): ByteArray {
        val baos = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                baos.write(buffer, 0, (read - (total - maxBytes)).toInt().coerceAtLeast(0))
                break
            }
            baos.write(buffer, 0, read)
        }
        return baos.toByteArray()
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun querySizeBytes(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst() && idx >= 0) cursor.getLong(idx) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun formatMb(bytes: Long): String = "%.1f MB".format(bytes / (1024f * 1024f))
}

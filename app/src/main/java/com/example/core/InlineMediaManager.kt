package com.example.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.ImageEditTransform
import com.example.data.model.InlineMediaAsset
import com.example.data.model.MediaAssetKind
import com.example.data.model.MediaCreation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.UUID

/**
 * Universal media manager handling:
 * - Image/video URL extraction from text, Markdown, or JSON
 * - Immediate local auto-caching into `filesDir/creations/` so temporary signed URLs never expire
 * - Zero-permission MediaStore gallery export (Pictures/AetherRouter & Movies/AetherRouter)
 * - Zero-permission Photo Picker import into Media Creations
 * - Zero-permission FileProvider share URI creation
 * - Native on-device Quick Visual Image Editor (crop, rotate, flip, color sliders)
 */
class InlineMediaManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    companion object {
        private const val MAX_MEDIA_DOWNLOAD_BYTES = 120L * 1024L * 1024L // 120 MB safety cap

        private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "avif")
        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "mkv", "mpeg", "mpg")

        private val URL_REGEX = Regex(
            """https?://[^\s<>"'`\)\]\},]+""",
            RegexOption.IGNORE_CASE,
        )

        private val MARKDOWN_IMAGE_REGEX = Regex(
            """!\[([^\]]*)\]\((https?://[^\s\)]+)\)""",
            RegexOption.IGNORE_CASE,
        )

        fun extractMediaUrlsFromText(
            rawText: String,
            sourceToolName: String = "",
        ): List<InlineMediaAsset> {
            if (rawText.isBlank()) return emptyList()
            val seen = LinkedHashSet<String>()
            val results = mutableListOf<InlineMediaAsset>()

            for (match in MARKDOWN_IMAGE_REGEX.findAll(rawText)) {
                val alt = match.groupValues[1].trim()
                val url = cleanTrailingPunctuation(match.groupValues[2])
                if (isSafeHttpUrl(url) && seen.add(url)) {
                    val kind = classifyUrlKind(url) ?: MediaAssetKind.IMAGE
                    results.add(
                        InlineMediaAsset(
                            id = UUID.randomUUID().toString(),
                            url = url,
                            kind = kind,
                            mimeType = inferMimeType(url, kind),
                            title = alt.ifBlank { inferFileName(url, kind) },
                            sourceToolName = sourceToolName,
                        ),
                    )
                }
            }

            for (match in URL_REGEX.findAll(rawText)) {
                val url = cleanTrailingPunctuation(match.value)
                if (!isSafeHttpUrl(url) || url in seen) continue
                val kind = classifyUrlKind(url) ?: continue
                seen.add(url)
                results.add(
                    InlineMediaAsset(
                        id = UUID.randomUUID().toString(),
                        url = url,
                        kind = kind,
                        mimeType = inferMimeType(url, kind),
                        title = inferFileName(url, kind),
                        sourceToolName = sourceToolName,
                    ),
                )
            }

            return results
        }

        fun classifyUrlKind(url: String, mimeHint: String = ""): MediaAssetKind? {
            val lowerMime = mimeHint.lowercase(Locale.US)
            if (lowerMime.startsWith("video/")) return MediaAssetKind.VIDEO
            if (lowerMime.startsWith("image/")) return MediaAssetKind.IMAGE

            val uri = runCatching { URI(url) }.getOrNull() ?: return null
            val path = uri.path.orEmpty().lowercase(Locale.US)
            val ext = path.substringAfterLast('/', "").substringAfterLast('.', "")
            if (ext in VIDEO_EXTENSIONS) return MediaAssetKind.VIDEO
            if (ext in IMAGE_EXTENSIONS) return MediaAssetKind.IMAGE

            val query = uri.query.orEmpty().lowercase(Locale.US)
            if (VIDEO_EXTENSIONS.any { query.contains(".$it") || query.contains("format=$it") || query.contains("type=video") || query.contains("mime=video") }) {
                return MediaAssetKind.VIDEO
            }
            if (IMAGE_EXTENSIONS.any { query.contains(".$it") || query.contains("format=$it") || query.contains("type=image") || query.contains("mime=image") }) {
                return MediaAssetKind.IMAGE
            }
            if (path.contains("streaming-blobs") || path.contains("/blobs/") || path.contains("/media/")) {
                return if (query.contains("video")) MediaAssetKind.VIDEO else MediaAssetKind.IMAGE
            }
            return null
        }

        fun inferMimeType(url: String, kind: MediaAssetKind): String {
            val path = runCatching { URI(url).path.orEmpty().lowercase(Locale.US) }.getOrDefault("")
            val ext = path.substringAfterLast('/', "").substringAfterLast('.', "")
            return when (ext) {
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "avif" -> "image/avif"
                "mp4", "m4v" -> "video/mp4"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                "mkv" -> "video/x-matroska"
                else -> if (kind == MediaAssetKind.VIDEO) "video/mp4" else "image/png"
            }
        }

        fun inferExtension(mimeType: String, url: String, kind: MediaAssetKind): String {
            return when (mimeType.lowercase(Locale.US).substringBefore(';').trim()) {
                "image/jpeg", "image/jpg" -> "jpg"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                "image/avif" -> "avif"
                "image/png" -> "png"
                "video/webm" -> "webm"
                "video/quicktime" -> "mov"
                "video/x-matroska" -> "mkv"
                "video/mp4" -> "mp4"
                else -> {
                    val pathExt = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
                        .substringAfterLast('/', "").substringAfterLast('.', "").lowercase(Locale.US)
                    if (pathExt in IMAGE_EXTENSIONS || pathExt in VIDEO_EXTENSIONS) pathExt
                    else if (kind == MediaAssetKind.VIDEO) "mp4" else "png"
                }
            }
        }

        fun inferFileName(url: String, kind: MediaAssetKind): String {
            val path = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
            val lastSeg = path.substringAfterLast('/').takeIf { it.isNotBlank() && it.contains('.') }
            if (lastSeg != null) {
                val safe = lastSeg.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
                if (safe.isNotBlank()) return safe
            }
            val stamp = System.currentTimeMillis()
            return if (kind == MediaAssetKind.VIDEO) {
                "AetherRouter_Video_$stamp.mp4"
            } else {
                "AetherRouter_Image_$stamp.png"
            }
        }

        fun isSafeHttpUrl(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            return (scheme == "https" || scheme == "http") && host.isNotBlank()
        }

        fun validateRemoteNetworkUrl(rawUrl: String, allowHttpLocalhost: Boolean = false): Result<String> = runCatching {
            val clean = rawUrl.trim()
            val uri = URI(clean)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: throw IllegalArgumentException("Missing URL scheme")
            val host = uri.host?.lowercase(Locale.US) ?: throw IllegalArgumentException("Missing host")
            val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "::1"
            if (scheme != "https" && !(allowHttpLocalhost && scheme == "http" && isLoopback)) {
                throw IllegalArgumentException("URL must use HTTPS")
            }
            if (!isLoopback) {
                val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
                if (addresses != null && addresses.any {
                        it.isLinkLocalAddress ||
                            it.isMulticastAddress ||
                            it.isAnyLocalAddress ||
                            it.isLoopbackAddress ||
                            it.isSiteLocalAddress
                    }
                ) {
                    throw IllegalArgumentException("Blocked private, loopback, or link-local address")
                }
            }
            clean
        }

        private fun cleanTrailingPunctuation(raw: String): String {
            var s = raw.trim()
            while (s.isNotEmpty() && (s.endsWith('.') || s.endsWith(',') || s.endsWith(';') || s.endsWith(')') || s.endsWith(']') || s.endsWith('"'))) {
                s = s.dropLast(1)
            }
            return s
        }
    }

    private fun creationsDir(): File = File(context.filesDir, "creations").apply { mkdirs() }

    /**
     * Persists a base64-encoded image/video into `filesDir/creations/` immediately.
     */
    fun cacheBase64Media(base64Data: String, mimeType: String, sourceToolName: String): InlineMediaAsset? {
        return runCatching {
            val cleaned = base64Data.substringAfter("base64,", base64Data).trim()
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val kind = if (mimeType.lowercase(Locale.US).startsWith("video/")) {
                MediaAssetKind.VIDEO
            } else {
                MediaAssetKind.IMAGE
            }
            val ext = inferExtension(mimeType, "", kind)
            val id = UUID.randomUUID().toString()
            val outFile = File(creationsDir(), "creation_${id.take(10)}.$ext")
            FileOutputStream(outFile).use { it.write(bytes) }
            InlineMediaAsset(
                id = id,
                url = "",
                kind = kind,
                mimeType = mimeType.ifBlank { if (kind == MediaAssetKind.VIDEO) "video/mp4" else "image/png" },
                title = outFile.name,
                sourceToolName = sourceToolName,
                localFilePath = outFile.absolutePath,
            )
        }.getOrNull()
    }

    /**
     * Immediately downloads and auto-caches remote signed image/video URLs into app-private
     * `filesDir/creations/` so temporary signed URLs (Civitai, fal.ai, Replicate, etc.) never expire.
     */
    suspend fun autoCacheAssetLocally(
        asset: InlineMediaAsset,
        authHeader: Pair<String, String>? = null,
    ): InlineMediaAsset = withContext(Dispatchers.IO) {
        val existing = asset.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (existing != null && existing.exists() && existing.length() > 0L) {
            return@withContext asset
        }
        if (asset.url.isBlank()) return@withContext asset

        runCatching {
            val safeUrl = validateRemoteMediaUrl(asset.url).getOrThrow()
            val reqBuilder = Request.Builder().url(safeUrl).get()
            if (authHeader != null) {
                reqBuilder.header(authHeader.first, authHeader.second)
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) return@withContext asset
                val contentLength = res.body?.contentLength() ?: -1L
                if (contentLength > MAX_MEDIA_DOWNLOAD_BYTES) return@withContext asset

                val responseMime = res.header("Content-Type").orEmpty().substringBefore(';').trim()
                val resolvedKind = when {
                    responseMime.startsWith("video/", ignoreCase = true) -> MediaAssetKind.VIDEO
                    responseMime.startsWith("image/", ignoreCase = true) -> MediaAssetKind.IMAGE
                    else -> asset.kind
                }
                val resolvedMime = responseMime.takeIf {
                    it.startsWith("image/", ignoreCase = true) || it.startsWith("video/", ignoreCase = true)
                } ?: asset.mimeType.ifBlank { inferMimeType(asset.url, resolvedKind) }

                val ext = inferExtension(resolvedMime, asset.url, resolvedKind)
                val outFile = File(creationsDir(), "creation_${asset.id.take(10)}_${System.currentTimeMillis() % 10000}.$ext")
                val input = res.body?.byteStream() ?: return@withContext asset
                var total = 0L
                val buf = ByteArray(16 * 1024)
                FileOutputStream(outFile).use { out ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_MEDIA_DOWNLOAD_BYTES) {
                            outFile.delete()
                            return@withContext asset
                        }
                        out.write(buf, 0, read)
                    }
                }
                if (total <= 0L) {
                    outFile.delete()
                    return@withContext asset
                }
                asset.copy(
                    kind = resolvedKind,
                    mimeType = resolvedMime,
                    localFilePath = outFile.absolutePath,
                )
            }
        }.getOrDefault(asset)
    }

    fun probeImageDimensions(localFilePath: String): Pair<Int, Int> {
        if (localFilePath.isBlank()) return 0 to 0
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(localFilePath, opts)
            opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
        }.getOrDefault(0 to 0)
    }

    /**
     * Imports a user-picked local photo or video (via zero-permission Photo Picker) into Creations.
     */
    suspend fun importLocalMediaUri(uri: Uri): Result<MediaCreation> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri).orEmpty().ifBlank { "image/jpeg" }
            val kind = if (mime.startsWith("video/", ignoreCase = true)) MediaAssetKind.VIDEO else MediaAssetKind.IMAGE
            var displayName = ""
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx).orEmpty()
                }
            }
            val id = UUID.randomUUID().toString()
            val ext = inferExtension(mime, displayName, kind)
            val outFile = File(creationsDir(), "import_${id.take(10)}.$ext")
            var total = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_MEDIA_DOWNLOAD_BYTES) {
                            outFile.delete()
                            throw IllegalStateException("File exceeds 120 MB safety limit")
                        }
                        out.write(buf, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Could not read selected media")

            val (w, h) = if (kind == MediaAssetKind.IMAGE) probeImageDimensions(outFile.absolutePath) else (0 to 0)
            val now = System.currentTimeMillis()
            MediaCreation(
                id = id,
                kind = kind,
                title = displayName.substringBeforeLast('.').ifBlank {
                    if (kind == MediaAssetKind.VIDEO) "Imported Video" else "Imported Photo"
                },
                prompt = "",
                notes = "",
                collectionTag = "Imported",
                isFavorite = false,
                localFilePath = outFile.absolutePath,
                remoteUrl = "",
                mimeType = mime,
                sourceLabel = "Device Import",
                width = w,
                height = h,
                createdAt = now,
                updatedAt = now,
            )
        }
    }

    /**
     * Prepares a zero-permission FileProvider content URI ready for Android's native Share sheet.
     */
    suspend fun prepareShareUri(creation: MediaCreation): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cached = if (creation.hasLocalCache) {
                File(creation.localFilePath)
            } else {
                val downloaded = autoCacheAssetLocally(
                    InlineMediaAsset(
                        id = creation.id,
                        url = creation.remoteUrl,
                        kind = creation.kind,
                        mimeType = creation.mimeType,
                        title = creation.title,
                    ),
                )
                val f = downloaded.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }
                if (f != null && f.exists()) f else throw IllegalStateException("Could not cache media for sharing")
            }
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, cached)
            val mime = creation.mimeType.ifBlank { inferMimeType(cached.name, creation.kind) }
            contentUri to mime
        }
    }

    /**
     * Native on-device Quick Visual Image Editor: applies rotation, horizontal/vertical flip,
     * aspect-ratio crop, and Brightness/Contrast/Saturation/Warmth adjustments to a crisp PNG copy.
     */
    suspend fun applyVisualEditAndSave(
        creation: MediaCreation,
        transform: ImageEditTransform,
    ): Result<MediaCreation> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceFile = if (creation.hasLocalCache) {
                File(creation.localFilePath)
            } else {
                val cached = autoCacheAssetLocally(
                    InlineMediaAsset(
                        id = creation.id,
                        url = creation.remoteUrl,
                        kind = MediaAssetKind.IMAGE,
                        mimeType = creation.mimeType,
                        title = creation.title,
                    ),
                )
                File(cached.localFilePath).takeIf { it.exists() }
                    ?: throw IllegalStateException("Image must be cached locally before editing")
            }

            // Decode safely with downsampling only if gigantic (> 4096px)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 3072 || bounds.outHeight / sampleSize > 3072) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val original = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
                ?: throw IllegalStateException("Unable to decode image for editing")

            // 1) Rotate & Flip
            val matrix = Matrix().apply {
                if (transform.rotationDegrees != 0) {
                    postRotate(transform.rotationDegrees.toFloat())
                }
                val sx = if (transform.flipHorizontal) -1f else 1f
                val sy = if (transform.flipVertical) -1f else 1f
                if (sx != 1f || sy != 1f) {
                    postScale(sx, sy)
                }
            }
            val transformed = Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
            if (transformed != original) original.recycle()

            // 2) Aspect-ratio center crop
            val targetRatio = when (transform.aspectRatioPreset) {
                "1:1" -> 1f
                "4:5" -> 4f / 5f
                "16:9" -> 16f / 9f
                "9:16" -> 9f / 16f
                else -> null
            }
            val cropped = if (targetRatio != null) {
                val curW = transformed.width
                val curH = transformed.height
                val curRatio = curW.toFloat() / curH.toFloat()
                val (cropW, cropH) = if (curRatio > targetRatio) {
                    (curH * targetRatio).toInt().coerceIn(1, curW) to curH
                } else {
                    curW to (curW / targetRatio).toInt().coerceIn(1, curH)
                }
                val x = ((curW - cropW) / 2).coerceAtLeast(0)
                val y = ((curH - cropH) / 2).coerceAtLeast(0)
                Bitmap.createBitmap(transformed, x, y, cropW, cropH).also {
                    if (it != transformed) transformed.recycle()
                }
            } else {
                transformed
            }

            // 3) Color adjustments (Saturation, Contrast, Brightness, Warmth)
            val outputBitmap = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outputBitmap)
            val cm = buildColorMatrix(transform)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(cm)
            }
            canvas.drawBitmap(cropped, 0f, 0f, paint)
            cropped.recycle()

            val newId = UUID.randomUUID().toString()
            val outFile = File(creationsDir(), "edited_${newId.take(10)}.png")
            FileOutputStream(outFile).use { out ->
                outputBitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
            }
            val outW = outputBitmap.width
            val outH = outputBitmap.height
            outputBitmap.recycle()

            val now = System.currentTimeMillis()
            creation.copy(
                id = newId,
                title = "${creation.title.removeSuffix(" (Edited)").take(42)} (Edited)",
                localFilePath = outFile.absolutePath,
                remoteUrl = "",
                mimeType = "image/png",
                sourceLabel = "Edited • ${creation.sourceLabel.ifBlank { "Studio" }}",
                width = outW,
                height = outH,
                createdAt = now,
                updatedAt = now,
            )
        }
    }

    fun buildColorMatrix(transform: ImageEditTransform): ColorMatrix {
        val result = ColorMatrix()

        // Saturation
        if (transform.saturation != 1f) {
            val sat = ColorMatrix().apply { setSaturation(transform.saturation.coerceIn(0f, 2f)) }
            result.postConcat(sat)
        }

        // Contrast + Brightness
        val c = transform.contrast.coerceIn(0.5f, 1.8f)
        val b = transform.brightness.coerceIn(-100f, 100f)
        val translate = (-0.5f * c + 0.5f) * 255f + b
        val cb = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        result.postConcat(cb)

        // Warmth (shift R/B balance subtly)
        val w = transform.warmth.coerceIn(-1f, 1f)
        if (w != 0f) {
            val warmMatrix = ColorMatrix(
                floatArrayOf(
                    1f + (w * 0.16f), 0f, 0f, 0f, w * 12f,
                    0f, 1f + (w * 0.03f), 0f, 0f, 0f,
                    0f, 0f, 1f - (w * 0.16f), 0f, -w * 12f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
            result.postConcat(warmMatrix)
        }

        return result
    }

    /**
     * Zero-permission MediaStore save to Pictures/AetherRouter or Movies/AetherRouter.
     */
    suspend fun saveToDeviceGallery(asset: InlineMediaAsset): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = asset.title.takeIf { it.contains('.') }
                ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                ?.take(72)
                ?: inferFileName(asset.url, asset.kind)
            val mimeType = asset.mimeType.ifBlank { inferMimeType(asset.url, asset.kind) }

            val localFile = asset.localFilePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
            val bytesProvider: (java.io.OutputStream) -> Unit = if (localFile != null) {
                { out -> localFile.inputStream().use { it.copyTo(out) } }
            } else {
                val safeUrl = validateRemoteMediaUrl(asset.url).getOrThrow()
                val req = Request.Builder().url(safeUrl).get().build()
                val response = okHttpClient.newCall(req).execute()
                if (!response.isSuccessful) {
                    val code = response.code
                    response.close()
                    throw IllegalStateException("Download failed (HTTP $code)")
                }
                val contentLength = response.body?.contentLength() ?: -1L
                if (contentLength > MAX_MEDIA_DOWNLOAD_BYTES) {
                    response.close()
                    throw IllegalStateException("Media file exceeds 120 MB safety limit")
                }
                { out ->
                    response.use { res ->
                        val input = res.body?.byteStream()
                            ?: throw IllegalStateException("Empty media response")
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_MEDIA_DOWNLOAD_BYTES) {
                                throw IllegalStateException("Media file exceeds 120 MB safety limit")
                            }
                            out.write(buf, 0, read)
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (asset.kind == MediaAssetKind.VIDEO) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relPath = if (asset.kind == MediaAssetKind.VIDEO) {
                    "${Environment.DIRECTORY_MOVIES}/AetherRouter"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/AetherRouter"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        bytesProvider(out)
                    } ?: throw IllegalStateException("Could not open MediaStore stream")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                val folderLabel = if (asset.kind == MediaAssetKind.VIDEO) "Movies/AetherRouter" else "Pictures/AetherRouter"
                "Saved to $folderLabel/$fileName"
            } else {
                val baseDir = context.getExternalFilesDir(
                    if (asset.kind == MediaAssetKind.VIDEO) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES,
                ) ?: context.filesDir
                val targetDir = File(baseDir, "AetherRouter").apply { mkdirs() }
                val outFile = File(targetDir, fileName)
                FileOutputStream(outFile).use { out -> bytesProvider(out) }
                "Saved to ${outFile.name}"
            }
        }
    }

    private fun validateRemoteMediaUrl(rawUrl: String): Result<String> = runCatching {
        val clean = rawUrl.trim()
        val uri = URI(clean)
        val scheme = uri.scheme?.lowercase(Locale.US) ?: throw IllegalArgumentException("Missing URL scheme")
        val host = uri.host?.lowercase(Locale.US) ?: throw IllegalArgumentException("Missing host")
        if (scheme != "https" && scheme != "http") {
            throw IllegalArgumentException("Only HTTP/HTTPS media URLs are supported")
        }
        val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "::1"
        if (!isLoopback) {
            val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            if (addresses != null && addresses.any { it.isLinkLocalAddress || it.isMulticastAddress || it.isAnyLocalAddress }) {
                throw IllegalArgumentException("Blocked restricted link-local host")
            }
        }
        clean
    }
}

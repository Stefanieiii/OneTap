package tech.huangsh.onetap.utils

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 戏曲剧照（缩略图）提取器。
 *
 * ============ 为什么需要这个 ============
 *
 * 奶奶不认字。列表里只显示"朝阳沟 上集"这几个字，她看不出是啥。
 * 但如果左边有一张**剧照**（视频画面），她一眼就知道"这是那个唱戏的"。
 *
 * 这就是适老化设计里的"图像优先于文字"原则。
 *
 * ============ 技术方案 ============
 *
 * 用 `MediaMetadataRetriever` 从视频里抽一帧：
 *   1. 优先取**第 30 秒**的画面
 *      —— 为什么不是第 0 秒？片头常常是黑屏或字幕，抽出来是黑的
 *      —— 30 秒通常已经进入正片，画面有内容
 *   2. 抽不到就退到第 1 秒
 *   3. 再抽不到就用中间位置
 *
 * ============ 性能设计 ============
 *
 * 1. **缓存到文件**：抽帧很慢（几百毫秒/个），抽过一次就存成 PNG，
 *    下次直接读文件。缓存放在 app 私有目录，不污染用户的戏曲文件夹。
 *
 * 2. **内存 LruCache**：列表滚动时反复请求同一张图，
 *    用 LruCache 避免反复解码。
 *
 * 3. **异步抽取**：全部在 IO 线程，不卡 UI。
 */
class OperaThumbnailLoader(private val context: Context) {

    companion object {
        private const val TAG = "OperaThumb"

        /** 缩略图尺寸（px）。列表里显示 72dp，2x 屏就是 144px，取 256 留余量 */
        private const val THUMB_SIZE = 256

        /** 优先抽帧的时间点（微秒）：30 秒 */
        private const val PRIMARY_US = 30_000_000L

        /** 备选时间点：1 秒 */
        private const val FALLBACK_US = 1_000_000L

        /** 内存缓存大小：约 4MB（256×256×4字节×16张） */
        private const val MEM_CACHE_SIZE = 16
    }

    /** 缓存目录：app 私有，卸载时自动清理 */
    private val cacheDir: File by lazy {
        File(context.cacheDir, "opera_thumbs").apply { if (!exists()) mkdirs() }
    }

    /** 内存缓存 */
    private val memCache = object : LruCache<String, Bitmap>(MEM_CACHE_SIZE) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /**
     * 同步取缩略图（必须在后台线程调用）。
     *
     * @param filePath 视频文件路径
     * @param operaId 用于缓存文件名
     * @return 缩略图；抽不到返回 null（比如纯音频文件）
     */
    suspend fun load(filePath: String, operaId: Long): Bitmap? = withContext(Dispatchers.IO) {
        val key = operaId.toString()

        // 1. 查内存缓存
        memCache.get(key)?.let { return@withContext it }

        // 2. 查文件缓存
        val cacheFile = File(cacheDir, "$key.png")
        if (cacheFile.exists()) {
            val bmp = runCatching {
                android.graphics.BitmapFactory.decodeFile(cacheFile.absolutePath)
            }.getOrNull()
            if (bmp != null) {
                memCache.put(key, bmp)
                return@withContext bmp
            }
        }

        // 3. 真的去抽帧
        val bmp = extractFrame(filePath) ?: return@withContext null

        // 4. 写文件缓存
        runCatching {
            FileOutputStream(cacheFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }.onFailure { Log.w(TAG, "写缩略图缓存失败", it) }

        memCache.put(key, bmp)
        bmp
    }

    /**
     * 从视频里抽一帧。
     *
     * 纯音频文件会返回 null（MediaMetadataRetriever 对音频抽不出画面）。
     */
    private fun extractFrame(filePath: String): Bitmap? {
        val file = File(filePath)
        if (!file.exists()) {
            Log.w(TAG, "文件不存在: $filePath")
            return null
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)

            // 先看有没有视频轨（纯音频直接放弃）
            val hasVideo = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO
            ) == "yes"
            if (!hasVideo) {
                Log.d(TAG, "纯音频，无剧照: ${file.name}")
                return null
            }

            // 按优先级尝试三个时间点
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L

            val timePoints = buildList {
                add(PRIMARY_US)
                add(FALLBACK_US)
                if (durationMs > 0) {
                    add(durationMs * 1000 / 2)  // 中间
                }
                add(0L)  // 实在不行抽第一帧
            }

            for (us in timePoints) {
                val frame = retriever.getFrameAtTime(
                    us,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (frame != null) {
                    val scaled = scaleAndCrop(frame)
                    if (scaled != frame) frame.recycle()
                    return scaled
                }
            }

            Log.d(TAG, "所有时间点都抽不到帧: ${file.name}")
            null
        } catch (e: Exception) {
            // 常见原因：格式不支持、文件损坏、权限不足
            Log.w(TAG, "抽帧失败: ${file.name}", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * 缩放并裁成正方形（居中裁）。
     *
     * 为什么裁正方形：列表里图标位置是正方形，
     * 直接缩放会导致长宽比失真，人脸变形。
     */
    private fun scaleAndCrop(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w == 0 || h == 0) return src

        val side = minOf(w, h)
        val left = (w - side) / 2
        val top = (h - side) / 2

        val cropped = Bitmap.createBitmap(src, left, top, side, side)
        val scaled = Bitmap.createScaledBitmap(cropped, THUMB_SIZE, THUMB_SIZE, true)
        if (cropped != src && cropped != scaled) cropped.recycle()
        return scaled
    }

    /** 清空缓存（戏曲文件被删除时调用） */
    fun clear() {
        memCache.evictAll()
        cacheDir.listFiles()?.forEach { it.delete() }
    }
}

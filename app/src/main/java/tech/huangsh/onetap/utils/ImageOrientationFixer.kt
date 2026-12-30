package tech.huangsh.onetap.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * 图片方向修正工具。
 *
 * ============================================================
 * 【为什么需要这个工具 —— 拍完照头像会转 90°】
 * ============================================================
 *
 * 现象：在「联系人管理」里用「拍照」设置头像，拍出来的照片
 *      存进去后是顺时针转了 90° 的（人脸朝左躺着）。
 *
 * 根因：**手机拍照时，传感器方向是固定的**。
 *
 *   手机横着拿、竖着拿、倒着拿，相机传感器的物理方向都不变。
 *   所以拍出来的**像素数据永远是"横着"的**（宽 > 高）。
 *
 *   那为什么在相册里看是正的？
 *   因为相机会在照片文件里写一个 **EXIF Orientation 标记**，
 *   告诉看图软件"这张图要转 90° 再显示"。
 *   相册 App 会读这个标记并自动旋转，所以你看是正的。
 *
 *   但是！**直接读文件字节并解码的代码不会自动转**。
 *   我们原来就是这样：拿到 URI → 存起来 → 显示时直接 decodeFile，
 *   于是显示的是"没转过的原始像素"→ 看起来就是躺着的。
 *
 * 【类比】
 *   这就像示波器采集到的原始波形数据里带了一个"探头衰减倍数"的标记，
 *   显示软件要乘上这个倍数才是真实电压。如果你直接画原始数据，
 *   波形幅度就是错的 —— 数据没错，是"少应用了一个标记"。
 *
 * 【解决办法】
 *   读 EXIF 的 TAG_ORIENTATION，按它的值对 Bitmap 做对应旋转，
 *   然后把旋转后的结果**重新保存成新文件**（覆盖掉原来的）。
 *   这样后续所有读取都是正的，不用每次都转。
 *
 * ============================================================
 */
object ImageOrientationFixer {

    private const val TAG = "ImageOrientationFixer"

    /**
     * 修正图片文件的旋转方向（原地覆盖）。
     *
     * 会读 EXIF → 按需旋转 → 重新写入同一个文件。
     *
     * ⚠️ 只对**真实文件路径**有效。如果是 content:// URI，
     *    需要先转成文件路径（或复制到缓存）。
     *
     * @param filePath 图片文件绝对路径
     * @return 是否执行了旋转（true = 原图方向是歪的，已修正）
     */
    fun fixFile(filePath: String): Boolean {
        val file = File(filePath)
        if (!file.exists()) {
            Log.w(TAG, "文件不存在: $filePath")
            return false
        }

        val orientation = try {
            ExifInterface(filePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            Log.w(TAG, "读 EXIF 失败: ${e.message}")
            return false
        }

        if (orientation == ExifInterface.ORIENTATION_NORMAL ||
            orientation == ExifInterface.ORIENTATION_UNDEFINED
        ) {
            Log.d(TAG, "方向正常，无需旋转")
            return false
        }

        Log.d(TAG, "检测到方向标记 = $orientation，开始旋转")

        // 解码原图
        val original = try {
            BitmapFactory.decodeFile(filePath)
        } catch (e: Exception) {
            Log.e(TAG, "解码失败", e)
            return false
        } ?: return false

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> {
                Log.d(TAG, "未知方向 $orientation，不处理")
                return false
            }
        }

        val rotated = try {
            Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
        } catch (e: Exception) {
            Log.e(TAG, "旋转失败", e)
            return false
        }

        if (rotated == original) {
            // createBitmap 有时会返回原对象（无需变换时）
            return false
        }

        // 覆盖写回
        return try {
            FileOutputStream(file).use { out ->
                rotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            original.recycle()
            if (rotated != original) rotated.recycle()

            // 写回后要把 EXIF 方向标记重置为 NORMAL，
            // 否则下次读取还会被要求旋转一次（导致转两次 = 转 180°）
            try {
                ExifInterface(filePath).apply {
                    setAttribute(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL.toString()
                    )
                    saveAttributes()
                }
            } catch (e: Exception) {
                Log.w(TAG, "重置 EXIF 失败（不影响显示）: ${e.message}")
            }

            Log.i(TAG, "✅ 旋转完成: $filePath")
            true
        } catch (e: Exception) {
            Log.e(TAG, "写回失败", e)
            false
        }
    }

    /**
     * 修正 content:// URI 指向的图片。
     *
     * 做法：先把内容复制到临时文件 → 修正 → 返回新文件路径。
     *
     * @param context 上下文
     * @param uri 图片 URI
     * @return 修正后的文件绝对路径，失败返回 null
     */
    fun fixUri(context: Context, uri: Uri): String? {
        return try {
            val tempFile = File(
                context.cacheDir,
                "avatar_fixed_${System.currentTimeMillis()}.jpg"
            )
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            fixFile(tempFile.absolutePath)
            tempFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "处理 URI 失败", e)
            null
        }
    }

    /**
     * 把 Bitmap 按 EXIF 方向旋转好，供 Compose 显示用（不写文件）。
     *
     * 适用于"只想显示正确，不想改文件"的场景。
     */
    fun loadWithCorrectOrientation(filePath: String): Bitmap? {
        return try {
            val bitmap = BitmapFactory.decodeFile(filePath) ?: return null

            val orientation = ExifInterface(filePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )

            if (orientation == ExifInterface.ORIENTATION_NORMAL ||
                orientation == ExifInterface.ORIENTATION_UNDEFINED
            ) {
                return bitmap
            }

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            }

            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: Exception) {
            Log.e(TAG, "加载失败", e)
            null
        }
    }
}

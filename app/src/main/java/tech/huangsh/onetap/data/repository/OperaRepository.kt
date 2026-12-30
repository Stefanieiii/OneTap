package tech.huangsh.onetap.data.repository

import android.content.Context
import android.os.Environment
import android.util.Log
import tech.huangsh.onetap.data.model.Opera
import java.io.File
import java.util.Locale

/**
 * 戏曲文件扫描器。
 *
 * ============ 扫描策略 ============
 *
 * 不依赖 MediaStore，直接遍历文件系统。原因：
 *
 * 1. **MediaStore 有延迟**：刚拷进去的文件可能还没被索引，
 *    MediaStore 查不到，奶奶点开发现"空的"。
 *
 * 2. **SD 卡兼容性**：外置 SD 卡在某些 ROM 上 MediaStore 索引不全。
 *
 * 3. **目录约定更可控**：我们规定"放在 OneTap/戏曲 目录下的都是戏曲"，
 *    比"扫描全盘所有视频"更精准，也不会把她的自拍视频混进来。
 *
 * ============ 扫描哪些位置 ============
 *
 * 按优先级：
 *   1. 内置存储 /storage/emulated/0/OneTap/戏曲/
 *   2. 内置存储 /storage/emulated/0/Movies/OneTap/
 *   3. 外置 SD 卡 /storage/XXXX-XXXX/OneTap/戏曲/   （如果有）
 *
 * 这样无论她把文件放哪、有没有插 SD 卡，都能找到。
 */
class OperaRepository(private val context: Context) {

    companion object {
        private const val TAG = "OperaRepo"

        /** 约定的目录名。用户把戏曲文件放这里就行。 */
        const val OPERA_DIR_NAME = "戏曲"

        /** 父目录名。 */
        const val APP_DIR_NAME = "OneTap"

        /** 支持的音视频扩展名。 */
        private val VIDEO_EXT = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "ts", "webm", "3gp")
        private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "wma", "ape")

        /**
         * 戏曲关键词 —— 用于在"非约定目录"里也识别出戏曲。
         *
         * 为什么需要：如果奶奶（或者家里人）直接把文件拷到手机根目录，
         * 没放进 OneTap/戏曲，我们也要能找出来，而不是让她对着空列表发呆。
         */
        private val OPERA_KEYWORDS = listOf(
            "豫剧", "京剧", "越剧", "黄梅", "评剧", "昆曲", "秦腔", "梆子",
            "曲剧", "川剧", "晋剧", "吕剧", "沪剧", "淮剧", "粤剧",
            "朝阳沟", "花木兰", "穆桂英", "七品芝麻官", "卷席筒", "打金枝",
            "铡美案", "秦香莲", "三哭殿", "下陈州", "穆桂英挂帅"
        )
    }

    /**
     * 扫描所有戏曲文件。
     *
     * @return 按"最近播放"倒序排列（没播过的排后面）
     */
    fun scanAll(): List<Opera> {
        val roots = getScanRoots()
        Log.i(TAG, "开始扫描，共 ${roots.size} 个根目录：${roots.joinToString()}")

        val found = mutableListOf<Opera>()
        val seenPaths = mutableSetOf<String>()

        roots.forEach { root ->
            if (!root.exists() || !root.isDirectory) {
                Log.d(TAG, "跳过不存在的目录：${root.absolutePath}")
                return@forEach
            }
            scanDirectory(root, found, seenPaths, depth = 0)
        }

        // 补充：如果约定目录里一个都没有，再扫一遍公共目录里的戏曲关键词文件
        if (found.isEmpty()) {
            Log.i(TAG, "约定目录为空，尝试在公共目录里按关键词查找")
            scanPublicDirsByKeyword(found, seenPaths)
        }

        val sorted = found.sortedWith(
            compareByDescending<Opera> { it.lastPlayedAt }
                .thenBy { it.title }
        )
        Log.i(TAG, "扫描完成，共找到 ${sorted.size} 个戏曲文件")
        return sorted
    }

    /**
     * 递归扫描目录。
     *
     * @param depth 当前深度，限制最多 3 层，避免扫描太慢
     */
    private fun scanDirectory(
        dir: File,
        out: MutableList<Opera>,
        seen: MutableSet<String>,
        depth: Int
    ) {
        if (depth > 3) return

        val children = try {
            dir.listFiles()
        } catch (e: SecurityException) {
            Log.w(TAG, "无权访问 ${dir.absolutePath}", e)
            null
        } ?: return

        children.forEach { file ->
            if (file.isDirectory) {
                // 跳过隐藏目录和缓存目录
                if (!file.name.startsWith(".") && file.name != "Android") {
                    scanDirectory(file, out, seen, depth + 1)
                }
            } else {
                addIfOpera(file, out, seen)
            }
        }
    }

    /**
     * 在公共目录（Download、Movies、Music、根目录）里按关键词找。
     * 只在约定目录为空时才调用，避免全盘扫描太慢。
     */
    private fun scanPublicDirsByKeyword(out: MutableList<Opera>, seen: MutableSet<String>) {
        val publicDirs = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            Environment.getExternalStorageDirectory()
        )

        publicDirs.forEach { dir ->
            if (dir == null || !dir.exists()) return@forEach
            val files = try {
                dir.listFiles()
            } catch (e: Exception) {
                null
            } ?: return@forEach

            files.forEach { file ->
                if (file.isFile && isOperaByKeyword(file.name)) {
                    addIfOpera(file, out, seen)
                }
            }
        }
    }

    /** 文件名是否包含戏曲关键词 */
    private fun isOperaByKeyword(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.ROOT)
        return OPERA_KEYWORDS.any { lower.contains(it) }
    }

    /**
     * 如果是合法的音视频文件，就加入列表。
     */
    private fun addIfOpera(file: File, out: MutableList<Opera>, seen: MutableSet<String>) {
        val name = file.name
        if (name.startsWith(".")) return  // 跳过隐藏文件

        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val isVideo = ext in VIDEO_EXT
        val isAudio = ext in AUDIO_EXT
        if (!isVideo && !isAudio) return

        // 跳过太小的文件（可能是缩略图、损坏文件）
        if (file.length() < 1024 * 100) return  // < 100KB

        val path = file.absolutePath
        if (!seen.add(path)) return

        out.add(
            Opera(
                id = path.hashCode().toLong(),
                title = cleanTitle(name),
                filePath = path,
                isVideo = isVideo
            )
        )
    }

    /**
     * 从文件名清洗出好看的标题。
     *
     * 例：
     *   "朝阳沟.上下集.1963.1080p.mp4" → "朝阳沟 上下集"
     *   "【豫剧】花木兰-常香玉.mp3"    → "花木兰 常香玉"
     *   "七品芝麻官_高清.mp4"          → "七品芝麻官"
     */
    private fun cleanTitle(fileName: String): String {
        var t = fileName.substringBeforeLast('.')

        // 去掉常见的画质/来源标记
        val junkPatterns = listOf(
            Regex("""\b(1080p|720p|480p|2160p|4k|hd|fullhd)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(x264|x265|h264|h265|hevc|aac|mp3)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(web-?dl|bluray|bdrip|hdtv|dvdrip)\b""", RegexOption.IGNORE_CASE),
            Regex("""【[^】]*】"""),   // 【豫剧】
            Regex("""\[[^\]]*]"""),   // [高清]
            Regex("""_高清|_完整版|_全集""")
        )
        junkPatterns.forEach { t = t.replace(it, " ") }

        // 分隔符统一成空格
        t = t.replace(Regex("""[._\-]+"""), " ")

        // 压缩多余空格
        t = t.replace(Regex("""\s+"""), " ").trim()

        return t.ifBlank { fileName.substringBeforeLast('.') }
    }

    /**
     * 获取所有要扫描的根目录。
     *
     * 包含内置存储和所有外置存储（SD 卡、U 盘）。
     */
    private fun getScanRoots(): List<File> {
        val roots = mutableListOf<File>()

        // ===== 内置存储 =====
        val internal = Environment.getExternalStorageDirectory()
        roots.add(File(internal, "$APP_DIR_NAME/$OPERA_DIR_NAME"))
        roots.add(File(internal, "Movies/$APP_DIR_NAME"))
        roots.add(File(internal, "Music/$APP_DIR_NAME"))

        // ===== 外置存储（SD 卡）=====
        // Android 4.4+ 的外置卡在 /storage/XXXX-XXXX/
        // 用 getExternalFilesDirs 能拿到所有存储卷的路径，再从里面推出根目录
        try {
            val externalDirs = context.getExternalFilesDirs(null)
            externalDirs.forEach { dir ->
                if (dir == null) return@forEach
                // dir 形如 /storage/XXXX-XXXX/Android/data/<pkg>/files
                // 往上退 5 层就是存储根目录
                var root: File? = dir
                repeat(5) { root = root?.parentFile }
                if (root != null && root!!.absolutePath != internal.absolutePath) {
                    val operaDir = File(root, "$APP_DIR_NAME/$OPERA_DIR_NAME")
                    if (!roots.contains(operaDir)) {
                        roots.add(operaDir)
                        Log.i(TAG, "发现外置存储：${root!!.absolutePath}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "枚举外置存储失败", e)
        }

        return roots
    }

    /**
     * 返回约定目录的路径字符串，用于在设置页提示用户"把文件放这里"。
     */
    fun getOperaDirPath(): String {
        val internal = Environment.getExternalStorageDirectory()
        return File(internal, "$APP_DIR_NAME/$OPERA_DIR_NAME").absolutePath
    }

    /**
     * 确保约定目录存在（用户第一次进来就能看到目录，知道往哪放）。
     */
    fun ensureOperaDir(): Boolean {
        return try {
            val dir = File(getOperaDirPath())
            if (!dir.exists()) dir.mkdirs() else true
        } catch (e: Exception) {
            Log.e(TAG, "创建戏曲目录失败", e)
            false
        }
    }
}

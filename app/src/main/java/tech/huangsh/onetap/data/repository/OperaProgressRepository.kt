package tech.huangsh.onetap.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * 戏曲播放进度存储（断点续播）。
 *
 * ============ 为什么这个功能对老人特别重要 ============
 *
 * 一部豫剧全剧 2 小时左右。奶奶不可能一口气看完：
 *   - 看 40 分钟困了，关掉睡觉
 *   - 第二天想看，**必须从 40 分钟接着看**
 *
 * 如果每次都从头开始，她永远只能看前 40 分钟。
 *
 * 年轻人可以自己拖进度条，但她：
 *   1. 不识字，找不到进度条
 *   2. 手指抖，拖不准
 *   3. 不知道"40 分钟"在哪
 *
 * 所以**必须自动记住**，她只要点开就接着放。
 *
 * ============ 存储设计 ============
 *
 * 用 DataStore 存 key-value：
 *   key   = "pos_<文件路径hash>"
 *   value = 上次播放位置（毫秒）
 *
 * 为什么用文件路径 hash 而不是文件名：
 *   同一部戏可能有"上集"和"下集"两个文件，文件名不同但都叫"朝阳沟"。
 *   用路径 hash 能精确区分。
 *
 * 为什么不用数据库：
 *   进度只是简单的 key-value，DataStore 足够且更轻量。
 *   而且它天然异步，不会卡主线程。
 */
private val Context.progressDataStore: DataStore<Preferences> by
preferencesDataStore(name = "opera_progress")

class OperaProgressRepository(private val context: Context) {

    companion object {
        private const val TAG = "OperaProgress"
        private const val KEY_PREFIX = "pos_"
        private const val KEY_TIME_PREFIX = "time_"

        /**
         * 进度保存的最小间隔（毫秒）。
         *
         * 每 5 秒存一次：太频繁会耗电（每秒写磁盘），太稀疏会丢进度
         * （看到 39 分钟突然关机，只存到 35 分钟）。
         */
        const val SAVE_INTERVAL_MS = 5_000L

        /**
         * 播放到末尾多少毫秒内，认为"看完了"，把进度清零。
         *
         * 否则下次点开会"接着播最后 3 秒"，然后立刻结束，
         * 她会以为坏了。
         */
        private const val FINISH_THRESHOLD_MS = 10_000L
    }

    /**
     * 读取某个戏曲的上次播放位置。
     *
     * @return 毫秒；没记录过返回 0
     */
    suspend fun getPosition(operaId: Long): Long {
        return try {
            context.progressDataStore.data.map { prefs ->
                prefs[longPreferencesKey("$KEY_PREFIX$operaId")] ?: 0L
            }.first()
        } catch (e: Exception) {
            Log.e(TAG, "读取进度失败 operaId=$operaId", e)
            0L
        }
    }

    /**
     * 保存播放位置。
     *
     * @param positionMs 当前位置
     * @param durationMs 总时长（用于判断是否看完）
     */
    suspend fun savePosition(operaId: Long, positionMs: Long, durationMs: Long) {
        try {
            // 快看完了 → 清零，下次从头开始（而不是停在最后 3 秒）
            val shouldReset = durationMs > 0 &&
                    positionMs >= durationMs - FINISH_THRESHOLD_MS

            context.progressDataStore.edit { prefs ->
                if (shouldReset) {
                    prefs.remove(longPreferencesKey("$KEY_PREFIX$operaId"))
                    Log.d(TAG, "已看完，清除进度 operaId=$operaId")
                } else {
                    prefs[longPreferencesKey("$KEY_PREFIX$operaId")] = positionMs
                    prefs[longPreferencesKey("$KEY_TIME_PREFIX$operaId")] =
                        System.currentTimeMillis()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "保存进度失败 operaId=$operaId pos=$positionMs", e)
        }
    }

    /**
     * 读取某个戏曲的最后播放时间戳。
     * 用于"最近播放"排序。
     */
    suspend fun getLastPlayedAt(operaId: Long): Long {
        return try {
            context.progressDataStore.data.map { prefs ->
                prefs[longPreferencesKey("$KEY_TIME_PREFIX$operaId")] ?: 0L
            }.first()
        } catch (e: Exception) {
            0L
        }
    }

    /**
     * 批量读取所有进度，用于扫描后一次性填充。
     *
     * @return Map<operaId, 位置毫秒>
     */
    suspend fun getAllPositions(): Map<Long, Long> {
        return try {
            context.progressDataStore.data.map { prefs ->
                prefs.asMap()
                    .filterKeys { it.name.startsWith(KEY_PREFIX) }
                    .mapNotNull { (key, value) ->
                        val id = key.name.removePrefix(KEY_PREFIX).toLongOrNull()
                        val pos = value as? Long
                        if (id != null && pos != null) id to pos else null
                    }
                    .toMap()
            }.first()
        } catch (e: Exception) {
            Log.e(TAG, "批量读取进度失败", e)
            emptyMap()
        }
    }

    /**
     * 批量读取所有最后播放时间。
     */
    suspend fun getAllLastPlayedTimes(): Map<Long, Long> {
        return try {
            context.progressDataStore.data.map { prefs ->
                prefs.asMap()
                    .filterKeys { it.name.startsWith(KEY_TIME_PREFIX) }
                    .mapNotNull { (key, value) ->
                        val id = key.name.removePrefix(KEY_TIME_PREFIX).toLongOrNull()
                        val t = value as? Long
                        if (id != null && t != null) id to t else null
                    }
                    .toMap()
            }.first()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /**
     * 清空所有进度（调试或用户主动重置用）。
     */
    suspend fun clearAll() {
        try {
            context.progressDataStore.edit { it.clear() }
            Log.i(TAG, "已清空所有播放进度")
        } catch (e: Exception) {
            Log.e(TAG, "清空进度失败", e)
        }
    }
}

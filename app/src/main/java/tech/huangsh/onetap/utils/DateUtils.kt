package tech.huangsh.onetap.utils

import com.nlf.calendar.Solar
import java.text.SimpleDateFormat
import java.util.*

/**
 * @author huangshihai
 */
object DateUtils {

    // ==================== 农历缓存 ====================
    //
    // ⚡ 性能优化（2026-12-14）：这是冷启动慢的主要元凶。
    //
    // 实测：Solar.fromYmd().lunar 单次要 100ms 量级（要加载并遍历农历数据表）。
    // 而 MainViewModel.updateTime() 每秒调用一次 getLunar() —— 等于每秒烧一次 CPU。
    // 启动时 CPU 100% 忙了约 3 秒，界面 5 秒才出来。
    //
    // 但农历一天只变一次！所以按"年月日"缓存，跨天才重算。
    // 优化后：一天最多算一次，每秒的刷新只是读缓存（纳秒级）。

    private var cachedLunarDayKey: String = ""
    private var cachedLunarFull: String = ""       // 丙午年冬月初六
    private var cachedLunarMonthDay: String = ""   // 冬月初六

    /** 取"年月日"作为缓存 key，同时算出农历（仅当跨天时才真正计算） */
    private fun ensureLunarCache(date: Date) {
        val calendar = Calendar.getInstance()
        calendar.time = date
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1 // Calendar 月份从 0 开始
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        val key = "$year-$month-$day"
        if (key == cachedLunarDayKey) return

        // 关键：先构造"公历"日期，再转成农历。
        // 不能用 Lunar.fromYmd(year, month, day) —— 那是"直接构造一个农历日期"，
        // 会把公历 12月14日 当成"农历腊月十四"，日期就全错了。
        val lunar = Solar.fromYmd(year, month, day).lunar
        cachedLunarFull = "${lunar.yearInGanZhi}年${lunar.monthInChinese}月${lunar.dayInChinese}"
        cachedLunarMonthDay = "${lunar.monthInChinese}月${lunar.dayInChinese}"
        cachedLunarDayKey = key
    }

    // ==================== 格式化 ====================

    /** 获取格式化的时间，如 "13:08" */
    fun formatTime(date: Date): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    }

    /** 获取格式化的日期，如 "2026年12月14日" */
    fun formatDate(date: Date): String {
        return SimpleDateFormat("yyyy年MM月dd日", Locale.getDefault()).format(date)
    }

    /** 获取星期，如 "星期一" */
    fun getWeekDay(date: Date): String {
        val calendar = Calendar.getInstance()
        calendar.time = date
        return when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> "星期日"
            Calendar.MONDAY -> "星期一"
            Calendar.TUESDAY -> "星期二"
            Calendar.WEDNESDAY -> "星期三"
            Calendar.THURSDAY -> "星期四"
            Calendar.FRIDAY -> "星期五"
            Calendar.SATURDAY -> "星期六"
            else -> ""
        }
    }

    /** 完整农历，如 "丙午年冬月初六"（走缓存） */
    fun getLunar(date: Date): String {
        ensureLunarCache(date)
        return cachedLunarFull
    }

    /**
     * 只返回农历月日（不带年），用于语音播报。
     * 例：冬月初六、正月十五。（走缓存）
     */
    fun getLunarMonthDay(date: Date): String {
        ensureLunarCache(date)
        return cachedLunarMonthDay
    }
}

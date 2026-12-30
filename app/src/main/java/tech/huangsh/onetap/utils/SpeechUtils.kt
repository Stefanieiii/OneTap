package tech.huangsh.onetap.utils

/**
 * 播报文案工具：把数字转成汉字、把时间/温度转成口语。
 *
 * 目的：TTS 直接念 "9:20" 会念成 "九冒号二十"，念 "-2℃" 会念成 "减二摄氏"。
 * 老人要听的是 "上午九点二十"、"零下二度" 这种口语。
 */
object SpeechUtils {

    private val CN_DIGITS = arrayOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")

    /**
     * 0～999 的整数转中文。
     * 例：0→零，5→五，10→十，15→十五，20→二十，25→二十五，100→一百，100→一百。
     */
    fun numberToChinese(n: Int): String {
        if (n < 0) return "负" + numberToChinese(-n)
        if (n < 10) return CN_DIGITS[n]
        if (n == 100) return "一百"
        if (n > 100) {
            // 100~999：一百二十三 / 二百零五
            val hundreds = n / 100
            val rest = n % 100
            val head = CN_DIGITS[hundreds] + "百"
            if (rest == 0) return head
            // 十位为 0 时要补"零"，如 105 → 一百零五
            return if (rest < 10) head + "零" + CN_DIGITS[rest] else head + numberToChinese(rest)
        }
        val tens = n / 10
        val ones = n % 10
        return when {
            tens == 1 -> "十" + if (ones == 0) "" else CN_DIGITS[ones] // 10=十 15=十五
            ones == 0 -> CN_DIGITS[tens] + "十"                          // 20=二十
            else -> CN_DIGITS[tens] + "十" + CN_DIGITS[ones]             // 25=二十五
        }
    }

    /**
     * 24 小时制时间转口语。
     * 例：(9, 20) → "上午九点二十"；(13, 5) → "下午一点零五"；(12, 0) → "中午十二点"。
     */
    fun formatTime(hour: Int, minute: Int): String {
        val period = when (hour) {
            in 0..5 -> "凌晨"
            in 6..8 -> "早上"
            in 9..11 -> "上午"
            12 -> "中午"
            in 13..17 -> "下午"
            else -> "晚上"
        }
        val hour12 = when {
            hour == 0 || hour == 12 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val minuteText = when {
            minute == 0 -> ""                                    // 九点
            minute < 10 -> "零" + numberToChinese(minute)        // 九点零五
            else -> numberToChinese(minute)                      // 九点二十
        }
        return period + numberToChinese(hour12) + "点" + minuteText
    }

    /**
     * 摄氏温度转口语。
     * 例：25 → "二十五度"；-2 → "零下二度"；0 → "零度"。
     */
    fun formatTemperature(celsius: Int): String {
        return when {
            celsius < 0 -> "零下" + numberToChinese(-celsius) + "度"
            celsius == 0 -> "零度"
            else -> numberToChinese(celsius) + "度"
        }
    }
}

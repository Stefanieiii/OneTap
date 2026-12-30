package tech.huangsh.onetap.data.model

/**
 * 天气信息数据模型
 *
 * @param isValid false 表示这是"兜底占位数据"（断网/接口失败），不是真实天气。
 *                界面应据此显示"暂无"而不是编一个假温度，避免误导用户。
 */
data class WeatherInfo(
    val temperature: Int = 25,
    val weather: String = "晴",
    val weatherIcon: String = "☀️",
    val humidity: Int = 50,
    val windSpeed: Float = 3.0f,
    val city: String = "北京",
    val updateTime: Long = System.currentTimeMillis(),
    val isValid: Boolean = true
)

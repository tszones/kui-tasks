package dev.kui.tasks

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickAddParserTest {
    private val zone = TimeZone.of("Asia/Shanghai")
    private fun at(local: String) = LocalDateTime.parse(local).toInstant(zone).toEpochMilliseconds()
    private val now = at("2025-12-31T18:30") // Wednesday
    private fun parse(input: String) = QuickAddParser.parse(input, now, zone)

    @Test fun rent() {
        assertEquals(Parsed("交房租", at("2026-01-01T09:00"), 3, listOf("家")), parse("明天 9:00 交房租 !高 #家"))
    }

    @Test fun plainText() = assertEquals(Parsed("买 牛奶"), parse("  买   牛奶  "))
    @Test fun dateOnly() = assertEquals(Parsed("跑步", at("2025-12-31T00:00")), parse("今天跑步"))
    @Test fun timeOnly() = assertEquals(Parsed("散步", at("2025-12-31T20:30")), parse("晚上 8点半 散步"))
    @Test fun noon() = assertEquals(at("2026-01-02T12:00"), parse("后天下午12点 开会").dueAt)
    @Test fun midnight() = assertEquals(at("2026-01-03T00:00"), parse("大后天上午12点 出发").dueAt)
    @Test fun afternoon() = assertEquals(at("2025-12-31T15:00"), parse("下午 3点 喝茶").dueAt)
    @Test fun fullWidthColon() = assertEquals(at("2025-12-31T07:15"), parse("上午7：15 早餐").dueAt)
    @Test fun sameWeekday() = assertEquals(at("2025-12-31T00:00"), parse("周三 健身").dueAt)
    @Test fun nextWeekday() = assertEquals(at("2026-01-05T00:00"), parse("星期一 计划").dueAt)
    @Test fun sunday() = assertEquals(at("2026-01-04T00:00"), parse("礼拜天 看书").dueAt)
    @Test fun monthDayRollsOver() = assertEquals(at("2026-02-01T00:00"), parse("2月1日 还款").dueAt)
    @Test fun sameDate() = assertEquals(at("2025-12-31T00:00"), parse("12月31日 还款").dueAt)
    @Test fun leapDay() = assertEquals(at("2028-02-29T00:00"), parse("2月29日 生日").dueAt)
    @Test fun isoInPast() = assertEquals(at("2024-01-05T22:09"), parse("2024-01-05 22:09 记录").dueAt)
    @Test fun invalidDate() = assertEquals(Parsed("2025-02-29 复查"), parse("2025-02-29 复查"))
    @Test fun invalidMonthDay() = assertEquals(Parsed("4月31日 复查"), parse("4月31日 复查"))
    @Test fun invalidTime() = assertEquals(Parsed("25:99 复查"), parse("25:99 复查"))
    @Test fun noPartialTime() = assertNull(parse("编号 123:45").dueAt)
    @Test fun empty() = assertEquals(Parsed(""), parse("  "))
    @Test fun tags() = assertEquals(Parsed("C# #", tags = listOf("甲", "乙")), parse("C# # #甲 #乙 #甲"))
    @Test fun metadata() = assertEquals(Parsed("项目", priority = 2, listNameHint = "工作"), parse("!1 项目 !中 @工作"))
    @Test fun priorities() {
        listOf("!低", "!中", "!高").forEachIndexed { index, token ->
            assertEquals(index + 1, parse("$token 测试").priority)
            assertEquals(index + 1, parse("!${index + 1} 测试").priority)
        }
    }
}

package io.github.julardepick.scheduler.data.transcode.csv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* CSV 解析: 引号转义、字段内换行、分隔符识别、空行跳过与未闭合报错 */
class CsvParserTest {

    @Test
    fun parsesQuotedFieldsAndEscapedQuotes() {
        val text = "课程名,星期\n\"高数, 上\",周一\n\"他说\"\"好\"\"\",周二"

        val result = CsvParser.parse(text)

        assertNull(result.error)
        assertEquals(3, result.records.size)
        assertEquals(listOf("课程名", "星期"), result.records[0].fields)
        assertEquals(listOf("高数, 上", "周一"), result.records[1].fields)
        assertEquals(listOf("他说\"好\"", "周二"), result.records[2].fields)
        assertEquals(2, result.records[1].line)
        assertEquals(3, result.records[2].line)
    }

    @Test
    fun keepsNewlineInsideQuotedField() {
        val text = "a,b\n\"第一行\n第二行\",2\nc,d"

        val result = CsvParser.parse(text)

        assertNull(result.error)
        assertEquals(3, result.records.size)
        assertEquals(listOf("第一行\n第二行", "2"), result.records[1].fields)
        assertEquals(listOf("c", "d"), result.records[2].fields)
        assertEquals(4, result.records[2].line)
    }

    @Test
    fun detectsSemicolonAndTabDelimiters() {
        val semicolon = CsvParser.parse("a;b;c\n1;2;3")
        val tab = CsvParser.parse("a\tb\n1\t2")

        assertNull(semicolon.error)
        assertEquals(listOf("a", "b", "c"), semicolon.records[0].fields)
        assertNull(tab.error)
        assertEquals(listOf("1", "2"), tab.records[1].fields)
    }

    @Test
    fun unclosedQuoteReportsErrorWithRecordLine() {
        val result = CsvParser.parse("a,b\n\"未闭合,1")

        val error = result.error
        assertNotNull(error)
        assertTrue(error!!.contains("引号未闭合"))
        assertEquals(1, result.records.size)
    }

    @Test
    fun skipsBlankLinesAndBom() {
        val result = CsvParser.parse("\uFEFF\n\n课程名,星期\n\n高数,周一\n")

        assertNull(result.error)
        assertEquals(2, result.records.size)
        assertEquals(3, result.records[0].line)
        assertEquals(5, result.records[1].line)
        assertEquals(listOf("高数", "周一"), result.records[1].fields)
    }

    @Test
    fun blankInputReportsError() {
        val result = CsvParser.parse(" \n\t")

        assertNotNull(result.error)
        assertTrue(result.records.isEmpty())
    }
}

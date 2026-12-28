package io.github.julardepick.scheduler.data.transcode.csv

/* CSV 导入的诊断码与中间记录 */
object CsvCodes {
    const val HEADER: String = "csv.header"
    const val COLUMN: String = "csv.column"
    const val FIELD: String = "csv.field"
    const val WEEK: String = "csv.week"
    const val EMPTY: String = "csv.empty"
    const val TERM: String = "csv.term"
}

/* 单行 CSV 记录,line 为记录起始行号 */
data class CsvRecord(
    val line: Int,
    val fields: List<String>,
)

/* 解析结论,存在语法错误时带上原因 */
data class CsvParseResult(
    val records: List<CsvRecord>,
    val error: String? = null,
)

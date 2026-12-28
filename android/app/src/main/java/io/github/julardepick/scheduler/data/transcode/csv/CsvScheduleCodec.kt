package io.github.julardepick.scheduler.data.transcode.csv

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.model.Diagnostic
import io.github.julardepick.scheduler.data.model.DiagnosticLevel
import io.github.julardepick.scheduler.data.transcode.CodecRead
import io.github.julardepick.scheduler.data.transcode.CodecText
import io.github.julardepick.scheduler.data.transcode.CodecWrite
import io.github.julardepick.scheduler.data.transcode.ScheduleCodec
import java.time.LocalDate
import java.time.OffsetDateTime

/* CSV 模板组件: 只支持导入,复用统一草稿、预览与撤销链路 */
class CsvScheduleCodec(
    private val today: () -> LocalDate = { LocalDate.now() },
) : ScheduleCodec {

    override val id: String = ID

    override val displayName: String = "CSV 模板"

    override val canImport: Boolean = true

    override val canExport: Boolean = false

    override fun detect(bytes: ByteArray, fileName: String?): Boolean {
        if (bytes.isEmpty()) return false
        val name = fileName?.lowercase().orEmpty()
        if (name.endsWith(EXTENSION) || name.endsWith(TSV_EXTENSION)) return true
        val first = CodecText.sniff(bytes).lineSequence().firstOrNull { it.isNotBlank() } ?: return false
        val record = CsvParser.parse(first).records.firstOrNull() ?: return false
        return CsvMapper.looksLikeHeader(record.fields)
    }

    override suspend fun read(bytes: ByteArray, fileName: String?): CodecRead {
        val payload = CodecText.decode(bytes)
        val text = payload.text
        if (text == null) return CodecRead(id, displayName, null, payload.diagnostics, true)
        val parsed = CsvParser.parse(text)
        val diagnostics = payload.diagnostics.toMutableList()
        if (parsed.error != null) {
            diagnostics += Diagnostic(DiagnosticLevel.ERROR, CsvCodes.FIELD, parsed.error.orEmpty(), null)
        }
        val data = if (diagnostics.none { it.isBlocking }) {
            CsvMapper.toDraft(parsed.records, today(), diagnostics)
        } else {
            null
        }
        return CodecRead(id, displayName, data, diagnostics, data == null || diagnostics.any { it.isBlocking })
    }

    override fun write(data: AppData, timetableId: String?, at: OffsetDateTime): CodecWrite =
        throw UnsupportedOperationException("CSV 模板不支持导出")

    companion object {
        const val ID: String = "csv"

        const val EXTENSION: String = ".csv"

        const val TSV_EXTENSION: String = ".tsv"
    }
}

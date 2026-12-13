package io.github.julardepick.scheduler.data.transcode

/* 转码组件注册表,唯一装配点;注册顺序即识别顺序 */
class CodecRegistry(val codecs: List<ScheduleCodec>) {

    init {
        require(codecs.isNotEmpty()) { "注册表至少需要一个组件" }
    }

    /* 默认格式取首个既支持导入又支持导出的组件 */
    val default: ScheduleCodec = codecs.firstOrNull { it.canImport && it.canExport } ?: codecs.first()

    val importable: List<ScheduleCodec> = codecs.filter { it.canImport }

    val exportable: List<ScheduleCodec> = codecs.filter { it.canExport }

    /* 按注册顺序识别来源,没有匹配时返回空 */
    fun detect(bytes: ByteArray, fileName: String?): ScheduleCodec? =
        importable.firstOrNull { it.detect(bytes, fileName) }
}

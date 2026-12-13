package io.github.julardepick.scheduler.di

import io.github.julardepick.scheduler.data.model.AppData
import io.github.julardepick.scheduler.data.portable.PortableCodec
import io.github.julardepick.scheduler.data.portable.PortableMapper
import io.github.julardepick.scheduler.data.store.ContentCodec
import io.github.julardepick.scheduler.data.store.ContentDecode

/*
 * 内容区编解码的便携格式实现。主文件与导出文件共用同一份内容区结构,
 * 备份即导出、导出即备份只维护一条通路。
 */
class PortableContentCodec : ContentCodec {

    override fun encode(data: AppData): String =
        PortableCodec.encodeContent(PortableMapper.toContent(data))

    override fun decode(text: String): ContentDecode {
        val result = PortableCodec.decodeContent(text)
        val content = result.content ?: return ContentDecode(null, result.diagnostics)
        return ContentDecode(PortableMapper.toAppData(content), result.diagnostics)
    }
}
package io.github.julardepick.scheduler.data.store

import io.github.julardepick.scheduler.data.model.AppData
import kotlinx.serialization.json.Json
import java.io.File

/* 以单文件 JSON 承载全部数据,写入先落临时文件再改名,避免中途中断留下半截内容 */
class JsonFileStore(private val file: File) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /* 读取数据,文件缺失或内容损坏时返回空 */
    fun read(): AppData? {
        if (!file.exists()) return null
        return runCatching { json.decodeFromString<AppData>(file.readText()) }.getOrNull()
    }

    /* 写入数据,失败时保留原文件 */
    fun write(data: AppData) {
        val text = json.encodeToString(AppData.serializer(), data)
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val temp = File(parent, file.name + ".tmp")
        temp.writeText(text)
        if (file.exists() && !file.delete()) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
            return
        }
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }
}
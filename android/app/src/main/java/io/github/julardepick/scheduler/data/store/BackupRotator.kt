package io.github.julardepick.scheduler.data.store

import java.io.File
import java.io.IOException

/* 备份副本的创建、命名与保留数量裁剪,只作用于备份目录 */
class BackupRotator(
    private val dir: File,
    private val keep: Int = DEFAULT_KEEP,
    private val stamp: () -> String = { System.currentTimeMillis().toString() },
) {

    /* 复制源文件为备份副本;源不存在或复制失败时返回空,由调用方决定是否继续 */
    fun backup(source: File, version: Int): File? {
        if (!source.isFile) return null
        return runCatching {
            ensureDir()
            val target = nextTarget(version)
            source.copyTo(target, overwrite = false)
            prune()
            target
        }.getOrNull()
    }

    /* 直接以文本落备份,供只有内容没有源文件的迁移使用 */
    fun backupText(text: String, version: Int): File? = runCatching {
        ensureDir()
        val target = nextTarget(version)
        target.writeText(text)
        prune()
        target
    }.getOrNull()

    /* 备份副本按时间倒序排列,首项为最近一份 */
    fun list(): List<File> = dir.listFiles()
        ?.filter { it.isFile }
        ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
        ?: emptyList()

    fun newest(count: Int = 1): List<File> = list().take(count.coerceAtLeast(0))

    /* 只保留最近 keep 份,删除范围限于备份目录 */
    fun prune() {
        val files = list()
        if (files.size <= keep) return
        files.drop(keep).forEach { it.delete() }
    }

    private fun ensureDir() {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("backup dir unavailable")
    }

    private fun nextTarget(version: Int): File {
        var target = File(dir, "${StorageLayout.MAIN_BASE}.$version-${stamp()}.json")
        var attempt = 1
        while (target.exists()) {
            target = File(dir, "${StorageLayout.MAIN_BASE}.$version-${stamp()}-$attempt.json")
            attempt++
        }
        return target
    }

    companion object {
        /* 按时间倒序保留的份数 */
        const val DEFAULT_KEEP: Int = 5
    }
}

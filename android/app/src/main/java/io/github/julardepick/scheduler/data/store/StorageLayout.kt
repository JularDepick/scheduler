package io.github.julardepick.scheduler.data.store

import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/* 内部存储的文件名与目录约定,路径拼装集中于此,界面与领域层不得自行拼路径 */
class StorageLayout(val root: File) {

    /* 主文件,只含内容区,不含信封 */
    val mainFile: File
        get() = File(root, MAIN_FILE_NAME)

    /* 原子写的临时文件,与主文件同目录,避免重命名跨文件系统失效 */
    val tempFile: File
        get() = File(root, MAIN_FILE_NAME + TEMP_SUFFIX)

    /* 备份副本目录,只由备份轮转读写 */
    val backupDir: File
        get() = File(root, BACKUP_DIR_NAME)

    /* 读取失败时另存的原文件目录 */
    val corruptDir: File
        get() = File(root, CORRUPT_DIR_NAME)

    /* 附件根目录,本里程碑不写入,只预留路径 */
    val attachmentsDir: File
        get() = File(root, ATTACHMENTS_DIR_NAME)

    /* 备份命名含源版本号与时间戳,便于人工辨认与手工恢复 */
    fun backupFile(version: Int, stamp: String): File = File(backupDir, "$MAIN_BASE.$version-$stamp.json")

    fun corruptFile(stamp: String): File = File(corruptDir, "$MAIN_BASE.$stamp.json")

    /* 版本过高被拒收时的另存命名,含源版本号便于辨认来源 */
    fun rejectedFile(version: Int, stamp: String): File =
        File(corruptDir, "$MAIN_BASE.v$version-$stamp.json")

    /* 目录按需创建,已存在视为成功 */
    fun ensureDirectories(): Boolean {
        val dirs = listOf(root, backupDir, corruptDir, attachmentsDir)
        return dirs.all { it.isDirectory || it.mkdirs() }
    }

    /* 时间戳按字典序即时序,精确到毫秒,避免同秒内多次备份互相覆盖 */
    fun timestamp(millis: Long): String =
        STAMP_FORMAT.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

    companion object {
        const val MAIN_FILE_NAME: String = "scheduler-data.json"
        const val MAIN_BASE: String = "scheduler-data"
        const val TEMP_SUFFIX: String = ".tmp"
        const val BACKUP_DIR_NAME: String = "backup"
        const val CORRUPT_DIR_NAME: String = "corrupt"
        const val ATTACHMENTS_DIR_NAME: String = "attachments"

        private val STAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
    }
}

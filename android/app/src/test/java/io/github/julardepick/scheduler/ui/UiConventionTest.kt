package io.github.julardepick.scheduler.ui

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/* 界面规范守卫: 用源码扫描守住自绘控件、字号下限与噪声清理三条约定 */
class UiConventionTest {

    private val uiDir: File = sequenceOf(
        File("src/main/java/io/github/julardepick/scheduler/ui"),
        File("android/app/src/main/java/io/github/julardepick/scheduler/ui"),
    ).firstOrNull { it.isDirectory } ?: File("src/main/java/io/github/julardepick/scheduler/ui")

    private val widgetDir: File = File(uiDir.parentFile, "widget")

    private fun sources(): List<File> =
        uiDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun widgetSources(): List<File> =
        if (widgetDir.isDirectory) {
            widgetDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        } else {
            emptyList()
        }

    private fun violations(pattern: Regex, predicate: (File) -> Boolean = { true }): List<String> =
        sources().filter(predicate).flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (pattern.containsMatchIn(line)) "${file.name}:${index + 1} ${line.trim()}" else null
            }
        }

    @Test
    fun uiSourcesArePresent() {
        assumeTrue("源码目录不可定位时跳过", uiDir.isDirectory)
        assertTrue("界面源码为空", sources().isNotEmpty())
    }

    @Test
    fun screensDoNotUseMaterialDefaultWidgets() {
        assumeTrue("源码目录不可定位时跳过", uiDir.isDirectory)
        val forbidden = Regex(
            "import androidx\\.compose\\.material3\\.(AlertDialog|OutlinedTextField|Switch|FilterChip|Snackbar|ModalBottomSheet|DatePicker|TimePicker|NavigationBar|NavigationBarItem|HorizontalDivider|Button|TextButton|IconButton|Checkbox|RadioButton)\\b",
        )
        val found = violations(forbidden)
        assertTrue("发现 Material 默认组件:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun noFontBelowTwelveSp() {
        assumeTrue("源码目录不可定位时跳过", uiDir.isDirectory)
        val tooSmall = violations(Regex("\\b(9|10|11)\\.sp\\b"))
        val widgetTooSmall = widgetSources().flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (Regex("\\b(9|10|11)\\.sp\\b").containsMatchIn(line)) "${file.name}:${index + 1} ${line.trim()}" else null
            }
        }
        val found = tooSmall + widgetTooSmall
        assertTrue("发现小于 12sp 的字号:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun authorFooterIsGone() {
        assumeTrue("源码目录不可定位时跳过", uiDir.isDirectory)
        val found = violations(Regex("AuthorFooter"))
        assertTrue("页面底部作者信息应已移除:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun colorLiteralsLiveOnlyInTheme() {
        assumeTrue("源码目录不可定位时跳过", uiDir.isDirectory)
        val themeDir = File(uiDir, "theme").absolutePath
        val found = violations(Regex("Color\\(0x")) { !it.absolutePath.startsWith(themeDir) }
        assertTrue("界面中不得写死颜色值:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
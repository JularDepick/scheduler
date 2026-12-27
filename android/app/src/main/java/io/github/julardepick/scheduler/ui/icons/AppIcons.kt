package io.github.julardepick.scheduler.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/*
 * 自绘线性图标集。统一 24dp 画布、1.5dp 线宽、圆头圆角,
 * 全部以描边表达,颜色由 Icon 的 tint 覆盖,页面内不直接引用色值。
 */
object AppIcons {

    val Add: ImageVector = strokeIcon("Add") {
        moveTo(12f, 5f)
        lineTo(12f, 19f)
        moveTo(5f, 12f)
        lineTo(19f, 12f)
    }

    val Check: ImageVector = strokeIcon("Check") {
        moveTo(5f, 12.5f)
        lineTo(9.5f, 17f)
        lineTo(19f, 7.5f)
    }

    val Close: ImageVector = strokeIcon("Close") {
        moveTo(6f, 6f)
        lineTo(18f, 18f)
        moveTo(18f, 6f)
        lineTo(6f, 18f)
    }

    val ArrowBack: ImageVector = strokeIcon("ArrowBack") {
        moveTo(19f, 12f)
        lineTo(5f, 12f)
        moveTo(11f, 6f)
        lineTo(5f, 12f)
        lineTo(11f, 18f)
    }

    val ArrowRight: ImageVector = strokeIcon("ArrowRight") {
        moveTo(5f, 12f)
        lineTo(19f, 12f)
        moveTo(13f, 6f)
        lineTo(19f, 12f)
        lineTo(13f, 18f)
    }

    val ChevronLeft: ImageVector = strokeIcon("ChevronLeft") {
        moveTo(14.5f, 6.5f)
        lineTo(9f, 12f)
        lineTo(14.5f, 17.5f)
    }

    val ChevronRight: ImageVector = strokeIcon("ChevronRight") {
        moveTo(9.5f, 6.5f)
        lineTo(15f, 12f)
        lineTo(9.5f, 17.5f)
    }

    val ChevronDown: ImageVector = strokeIcon("ChevronDown") {
        moveTo(6.5f, 9.5f)
        lineTo(12f, 15f)
        lineTo(17.5f, 9.5f)
    }

    val MoreVert: ImageVector = strokeIcon(
        name = "MoreVert",
        extraPath = {
            dot(12f, 6f)
            dot(12f, 12f)
            dot(12f, 18f)
        },
    )

    val List: ImageVector = strokeIcon("List") {
        moveTo(8.5f, 6.5f)
        lineTo(20f, 6.5f)
        moveTo(8.5f, 12f)
        lineTo(20f, 12f)
        moveTo(8.5f, 17.5f)
        lineTo(20f, 17.5f)
        moveTo(4f, 6.5f)
        lineTo(4.4f, 6.5f)
        moveTo(4f, 12f)
        lineTo(4.4f, 12f)
        moveTo(4f, 17.5f)
        lineTo(4.4f, 17.5f)
    }

    val Search: ImageVector = strokeIcon("Search") {
        circle(10.5f, 10.5f, 6.2f)
        moveTo(15.2f, 15.2f)
        lineTo(20f, 20f)
    }

    val Filter: ImageVector = strokeIcon("Filter") {
        moveTo(4f, 6.5f)
        lineTo(20f, 6.5f)
        moveTo(7f, 12f)
        lineTo(17f, 12f)
        moveTo(10f, 17.5f)
        lineTo(14f, 17.5f)
    }

    val Sort: ImageVector = strokeIcon("Sort") {
        moveTo(4f, 7f)
        lineTo(13f, 7f)
        moveTo(4f, 12f)
        lineTo(10f, 12f)
        moveTo(4f, 17f)
        lineTo(8f, 17f)
        moveTo(17f, 5f)
        lineTo(17f, 19f)
        moveTo(14f, 16f)
        lineTo(17f, 19f)
        lineTo(20f, 16f)
    }

    val Edit: ImageVector = strokeIcon("Edit") {
        moveTo(4.5f, 19.5f)
        lineTo(5f, 15.5f)
        lineTo(15.5f, 5f)
        lineTo(19f, 8.5f)
        lineTo(8.5f, 19f)
        close()
        moveTo(13.2f, 7.3f)
        lineTo(16.7f, 10.8f)
    }

    val Delete: ImageVector = strokeIcon("Delete") {
        moveTo(4f, 7f)
        lineTo(20f, 7f)
        moveTo(9.5f, 7f)
        lineTo(9.5f, 4.5f)
        lineTo(14.5f, 4.5f)
        lineTo(14.5f, 7f)
        moveTo(6.5f, 7f)
        lineTo(7.5f, 19.5f)
        lineTo(16.5f, 19.5f)
        lineTo(17.5f, 7f)
        moveTo(10f, 10.5f)
        lineTo(10f, 16f)
        moveTo(14f, 10.5f)
        lineTo(14f, 16f)
    }

    val Copy: ImageVector = strokeIcon("Copy") {
        moveTo(9f, 9f)
        lineTo(20f, 9f)
        lineTo(20f, 20f)
        lineTo(9f, 20f)
        close()
        moveTo(5f, 15f)
        lineTo(4f, 15f)
        lineTo(4f, 4f)
        lineTo(15f, 4f)
        lineTo(15f, 5f)
    }

    val Calendar: ImageVector = strokeIcon("Calendar") {
        moveTo(4f, 6f)
        lineTo(20f, 6f)
        lineTo(20f, 20f)
        lineTo(4f, 20f)
        close()
        moveTo(4f, 10.5f)
        lineTo(20f, 10.5f)
        moveTo(8f, 3.5f)
        lineTo(8f, 7.5f)
        moveTo(16f, 3.5f)
        lineTo(16f, 7.5f)
    }

    val Clock: ImageVector = strokeIcon("Clock") {
        circle(12f, 12f, 8.2f)
        moveTo(12f, 7.5f)
        lineTo(12f, 12f)
        lineTo(15.5f, 14f)
    }

    val Today: ImageVector = strokeIcon("Today", extraPath = {
        dot(12f, 15f)
    }) {
        moveTo(4f, 6f)
        lineTo(20f, 6f)
        lineTo(20f, 20f)
        lineTo(4f, 20f)
        close()
        moveTo(4f, 10.5f)
        lineTo(20f, 10.5f)
        moveTo(8f, 3.5f)
        lineTo(8f, 7.5f)
        moveTo(16f, 3.5f)
        lineTo(16f, 7.5f)
    }

    val Timetable: ImageVector = strokeIcon("Timetable") {
        moveTo(4f, 5.5f)
        lineTo(20f, 5.5f)
        lineTo(20f, 18.5f)
        lineTo(4f, 18.5f)
        close()
        moveTo(4f, 9.8f)
        lineTo(20f, 9.8f)
        moveTo(4f, 14.2f)
        lineTo(20f, 14.2f)
        moveTo(9.2f, 5.5f)
        lineTo(9.2f, 18.5f)
        moveTo(14.8f, 5.5f)
        lineTo(14.8f, 18.5f)
    }

    val Agenda: ImageVector = strokeIcon("Agenda") {
        moveTo(4f, 5.5f)
        lineTo(20f, 5.5f)
        lineTo(20f, 20f)
        lineTo(4f, 20f)
        close()
        moveTo(4f, 10f)
        lineTo(20f, 10f)
        moveTo(8f, 3f)
        lineTo(8f, 7f)
        moveTo(16f, 3f)
        lineTo(16f, 7f)
        moveTo(8f, 13.8f)
        lineTo(13f, 13.8f)
        moveTo(8f, 17f)
        lineTo(11f, 17f)
    }

    val Settings: ImageVector = strokeIcon("Settings") {
        moveTo(4f, 7f)
        lineTo(8f, 7f)
        moveTo(12f, 7f)
        lineTo(20f, 7f)
        moveTo(8f, 5f)
        lineTo(12f, 5f)
        lineTo(12f, 9f)
        lineTo(8f, 9f)
        close()
        moveTo(4f, 12f)
        lineTo(12f, 12f)
        moveTo(16f, 12f)
        lineTo(20f, 12f)
        moveTo(12f, 10f)
        lineTo(16f, 10f)
        lineTo(16f, 14f)
        lineTo(12f, 14f)
        close()
        moveTo(4f, 17f)
        lineTo(8f, 17f)
        moveTo(12f, 17f)
        lineTo(20f, 17f)
        moveTo(8f, 15f)
        lineTo(12f, 15f)
        lineTo(12f, 19f)
        lineTo(8f, 19f)
        close()
    }

    val Bell: ImageVector = strokeIcon("Bell") {
        moveTo(6f, 16.5f)
        lineTo(18f, 16.5f)
        moveTo(7.5f, 16.5f)
        lineTo(7.5f, 11f)
        arcTo(4.5f, 4.5f, 0f, false, true, 16.5f, 11f)
        lineTo(16.5f, 16.5f)
        moveTo(10f, 19.5f)
        arcTo(2f, 2f, 0f, false, false, 14f, 19.5f)
        moveTo(12f, 4f)
        lineTo(12f, 5.5f)
    }

    val Palette: ImageVector = strokeIcon("Palette") {
        moveTo(12f, 3.5f)
        curveTo(8.3f, 3.5f, 5.5f, 7f, 5.5f, 11.5f)
        curveTo(5.5f, 15.8f, 8.2f, 19f, 11.8f, 19f)
        curveTo(13.2f, 19f, 13.5f, 18f, 13.5f, 17.2f)
        curveTo(13.5f, 16.2f, 14.2f, 15.5f, 15.3f, 15.5f)
        lineTo(17.2f, 15.5f)
        curveTo(18.7f, 15.5f, 19.8f, 14.4f, 19.8f, 12.9f)
        curveTo(19.8f, 7.8f, 16.4f, 3.5f, 12f, 3.5f)
        close()
        dot(9f, 10f)
        dot(12f, 7.8f)
        dot(15.2f, 10f)
    }

    val Data: ImageVector = strokeIcon("Data") {
        moveTo(4.5f, 6.5f)
        curveTo(4.5f, 4.8f, 7.8f, 3.5f, 12f, 3.5f)
        curveTo(16.2f, 3.5f, 19.5f, 4.8f, 19.5f, 6.5f)
        curveTo(19.5f, 8.2f, 16.2f, 9.5f, 12f, 9.5f)
        curveTo(7.8f, 9.5f, 4.5f, 8.2f, 4.5f, 6.5f)
        close()
        moveTo(4.5f, 6.5f)
        lineTo(4.5f, 17.5f)
        curveTo(4.5f, 19.2f, 7.8f, 20.5f, 12f, 20.5f)
        curveTo(16.2f, 20.5f, 19.5f, 19.2f, 19.5f, 17.5f)
        lineTo(19.5f, 6.5f)
        moveTo(4.5f, 12f)
        curveTo(4.5f, 13.7f, 7.8f, 15f, 12f, 15f)
        curveTo(16.2f, 15f, 19.5f, 13.7f, 19.5f, 12f)
    }

    val Info: ImageVector = strokeIcon("Info", extraPath = {
        dot(12f, 8f)
    }) {
        circle(12f, 12f, 8.2f)
        moveTo(12f, 11f)
        lineTo(12f, 16f)
    }

    val Share: ImageVector = strokeIcon("Share") {
        moveTo(8f, 12f)
        lineTo(4.5f, 12f)
        lineTo(4.5f, 19.5f)
        lineTo(19.5f, 19.5f)
        lineTo(19.5f, 12f)
        lineTo(16f, 12f)
        moveTo(12f, 15f)
        lineTo(12f, 4f)
        moveTo(8.5f, 7.5f)
        lineTo(12f, 4f)
        lineTo(15.5f, 7.5f)
    }

    val Import: ImageVector = strokeIcon("Import") {
        moveTo(12f, 4f)
        lineTo(12f, 15f)
        moveTo(8f, 11f)
        lineTo(12f, 15f)
        lineTo(16f, 11f)
        moveTo(5f, 19.5f)
        lineTo(19f, 19.5f)
    }

    val Export: ImageVector = strokeIcon("Export") {
        moveTo(12f, 15f)
        lineTo(12f, 4f)
        moveTo(8f, 8f)
        lineTo(12f, 4f)
        lineTo(16f, 8f)
        moveTo(5f, 19.5f)
        lineTo(19f, 19.5f)
    }

    val Adjust: ImageVector = strokeIcon("Adjust") {
        moveTo(4f, 8f)
        lineTo(17f, 8f)
        moveTo(14f, 5f)
        lineTo(17f, 8f)
        lineTo(14f, 11f)
        moveTo(20f, 16f)
        lineTo(7f, 16f)
        moveTo(10f, 13f)
        lineTo(7f, 16f)
        lineTo(10f, 19f)
    }

    val CancelClass: ImageVector = strokeIcon("CancelClass") {
        circle(12f, 12f, 8.2f)
        moveTo(8.5f, 8.5f)
        lineTo(15.5f, 15.5f)
    }

    val Locate: ImageVector = strokeIcon("Locate") {
        circle(12f, 12f, 6.2f)
        moveTo(12f, 2.5f)
        lineTo(12f, 5.5f)
        moveTo(12f, 18.5f)
        lineTo(12f, 21.5f)
        moveTo(2.5f, 12f)
        lineTo(5.5f, 12f)
        moveTo(18.5f, 12f)
        lineTo(21.5f, 12f)
    }

    val Book: ImageVector = strokeIcon("Book") {
        moveTo(4f, 5.5f)
        curveTo(6.5f, 4.5f, 9.5f, 4.8f, 12f, 6.2f)
        curveTo(14.5f, 4.8f, 17.5f, 4.5f, 20f, 5.5f)
        lineTo(20f, 18.5f)
        curveTo(17.5f, 17.5f, 14.5f, 17.8f, 12f, 19.2f)
        curveTo(9.5f, 17.8f, 6.5f, 17.5f, 4f, 18.5f)
        close()
        moveTo(12f, 6.2f)
        lineTo(12f, 19.2f)
    }

    val Layers: ImageVector = strokeIcon("Layers") {
        moveTo(12f, 3.5f)
        lineTo(20.5f, 8f)
        lineTo(12f, 12.5f)
        lineTo(3.5f, 8f)
        close()
        moveTo(3.5f, 12.5f)
        lineTo(12f, 17f)
        lineTo(20.5f, 12.5f)
        moveTo(3.5f, 16.5f)
        lineTo(12f, 21f)
        lineTo(20.5f, 16.5f)
    }

    val Restore: ImageVector = strokeIcon("Restore") {
        moveTo(4.5f, 12f)
        arcTo(7.5f, 7.5f, 0f, false, true, 19.3f, 9f)
        moveTo(4.5f, 4.5f)
        lineTo(4.5f, 8f)
        lineTo(8f, 8f)
        moveTo(19.5f, 12f)
        arcTo(7.5f, 7.5f, 0f, false, true, 4.7f, 15f)
        moveTo(19.5f, 19.5f)
        lineTo(19.5f, 16f)
        lineTo(16f, 16f)
    }

    val CheckCircle: ImageVector = strokeIcon("CheckCircle") {
        circle(12f, 12f, 8.2f)
        moveTo(8f, 12.3f)
        lineTo(10.8f, 15f)
        lineTo(16f, 9.5f)
    }

    val Circle: ImageVector = strokeIcon("Circle") {
        circle(12f, 12f, 7.5f)
    }

    val Week: ImageVector = strokeIcon("Week") {
        moveTo(4f, 6f)
        lineTo(20f, 6f)
        lineTo(20f, 19f)
        lineTo(4f, 19f)
        close()
        moveTo(4f, 10f)
        lineTo(20f, 10f)
        moveTo(8.5f, 3.5f)
        lineTo(8.5f, 7.5f)
        moveTo(15.5f, 3.5f)
        lineTo(15.5f, 7.5f)
        moveTo(8f, 14f)
        lineTo(16f, 14f)
    }

    val Moon: ImageVector = strokeIcon("Moon") {
        moveTo(19.5f, 14.5f)
        curveTo(18.4f, 15f, 17.2f, 15.3f, 15.9f, 15.3f)
        curveTo(11.4f, 15.3f, 7.7f, 11.6f, 7.7f, 7.1f)
        curveTo(7.7f, 5.8f, 8f, 4.6f, 8.5f, 3.5f)
        curveTo(5.4f, 4.8f, 3.5f, 7.8f, 3.5f, 11.2f)
        curveTo(3.5f, 16.2f, 7.6f, 20.2f, 12.6f, 20.2f)
        curveTo(16f, 20.2f, 19f, 18f, 20.3f, 15f)
        close()
    }
}

/* 构造统一规格的描边图标 */
private fun strokeIcon(
    name: String,
    extraPath: (PathBuilder.() -> Unit)? = null,
    block: (PathBuilder.() -> Unit)? = null,
): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        if (block != null) {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = ICON_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }
        if (extraPath != null) {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = DOT_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = extraPath,
            )
        }
    }.build()

/* 圆点以极短线加圆头描边表达,与整条线宽区分 */
private fun PathBuilder.dot(x: Float, y: Float) {
    moveTo(x, y)
    lineTo(x + 0.1f, y)
}

/* 32 分之一圆近似的四段贝塞尔圆,线段与圆共线宽 */
private fun PathBuilder.circle(cx: Float, cy: Float, radius: Float) {
    val c = radius * CIRCLE_KAPPA
    moveTo(cx, cy - radius)
    curveTo(cx + c, cy - radius, cx + radius, cy - c, cx + radius, cy)
    curveTo(cx + radius, cy + c, cx + c, cy + radius, cx, cy + radius)
    curveTo(cx - c, cy + radius, cx - radius, cy + c, cx - radius, cy)
    curveTo(cx - radius, cy - c, cx - c, cy - radius, cx, cy - radius)
    close()
}

/* 图标线宽与圆点线宽 */
private const val ICON_STROKE = 1.5f
private const val DOT_STROKE = 2.4f

/* 四段贝塞尔近似圆的系数 */
private const val CIRCLE_KAPPA = 0.5523f

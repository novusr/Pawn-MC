package com.pocketsamp.server.user_interface

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Hand drawn vector icons reused by PocketSAMP File Manager (mirrors Xed Editor workspace panel). */
object _Icons {

    /**
     * Document glyph: a sheet of paper with horizontal lines — editing, writing, paper, document.
     * Replaces the generic Material Description icon for files in the File Manager.
     */
    val FilePaper: ImageVector by lazy {
        ImageVector.Builder(
            name = "_Icons.FilePaper",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Sheet outline with folded top-right corner.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.4f, 3.6f)
                lineTo(14.2f, 3.6f)
                lineTo(18.6f, 8.0f)
                lineTo(18.6f, 20.4f)
                lineTo(5.4f, 20.4f)
                close()
            }
            // Solid fold at the top-right corner.
            path(fill = SolidColor(Color.Black)) {
                moveTo(14.2f, 3.6f)
                lineTo(18.6f, 8.0f)
                lineTo(14.2f, 8.0f)
                close()
            }
            // Horizontal writing lines on the body.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.0f, 9.0f)
                lineTo(17.0f, 9.0f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.0f, 11.0f)
                lineTo(16.0f, 11.0f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.0f, 13.0f)
                lineTo(15.0f, 13.0f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.0f, 15.0f)
                lineTo(14.0f, 15.0f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.0f, 17.0f)
                lineTo(13.0f, 17.0f)
            }
        }.build()
    }

    /**
     * Closed-folder glyph for the File Manager — same shape as Xed Editor workspace panel.
     */
    val FolderRect: ImageVector by lazy {
        ImageVector.Builder(
            name = "_Icons.FolderRect",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Filled tab, the identity wedge.
            path(fill = SolidColor(Color.Black)) {
                moveTo(3.4f, 5.6f)
                lineTo(9.2f, 5.6f)
                lineTo(10.9f, 7.6f)
                lineTo(3.4f, 7.6f)
                close()
            }
            // Outlined body.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.4f, 7.6f)
                lineTo(20.6f, 7.6f)
                lineTo(20.6f, 18.6f)
                lineTo(3.4f, 18.6f)
                close()
            }
        }.build()
    }

    /**
     * Open-folder glyph for the File Manager — same shape as Xed Editor workspace panel.
     * Used while a directory is expanded.
     */
    val FolderRectOpen: ImageVector by lazy {
        ImageVector.Builder(
            name = "_Icons.FolderRectOpen",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Filled tab of the back plate.
            path(fill = SolidColor(Color.Black)) {
                moveTo(3.4f, 5.6f)
                lineTo(9.2f, 5.6f)
                lineTo(10.9f, 7.6f)
                lineTo(3.4f, 7.6f)
                close()
            }
            // Back plate outline, truncated where the front plate overlaps it.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.4f, 7.6f)
                lineTo(20.6f, 7.6f)
                lineTo(20.6f, 10.2f)
            }
            // Front plate, skewed, open at the top-right.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.6f, 10.2f)
                lineTo(20.6f, 10.2f)
                lineTo(20.6f, 18.6f)
                lineTo(3.4f, 18.6f)
                lineTo(6.6f, 10.2f)
                close()
            }
        }.build()
    }

    /**
     * Plain circle glyph — the same outer circle the circled-letter and X-series
     * families share, with nothing drawn inside. Used by the floating rail buttons
     * so the circular controls stay but no letters or numbers are labelled on them.
     */
    val CirclePlain: ImageVector by lazy {
        ImageVector.Builder(
            name = "_Icons.CirclePlain",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                val k = 9f * 0.5523f
                moveTo(21f, 12f)
                curveTo(21f, 12f + k, 12f + k, 21f, 12f, 21f)
                curveTo(12f - k, 21f, 3f, 12f + k, 3f, 12f)
                curveTo(3f, 12f - k, 12f - k, 3f, 12f, 3f)
                curveTo(12f + k, 3f, 21f, 12f - k, 21f, 12f)
                close()
            }
        }.build()
    }

    /** Circled letter glyph family — same circle, different letter inside. */
    private fun CircledLetter(letter: String): ImageVector =
        ImageVector.Builder(
            name = "_Icons.Circled$letter",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Outer circle (same for all three icons). Drawn with four cubic curves
            // because PathBuilder.addCircle is not available in this Compose version.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                val k = 9f * 0.5523f
                moveTo(21f, 12f)
                curveTo(21f, 12f + k, 12f + k, 21f, 12f, 21f)
                curveTo(12f - k, 21f, 3f, 12f + k, 3f, 12f)
                curveTo(3f, 12f - k, 12f - k, 3f, 12f, 3f)
                curveTo(12f + k, 3f, 21f, 12f - k, 21f, 12f)
                close()
            }
            // Filled letters (same baseline, same size so the family reads as one set).
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero
            ) {
                when (letter) {
                    "B" -> {
                        moveTo(10.2f, 8.4f)
                        lineTo(13.8f, 8.4f)
                        curveTo(15.0f, 8.4f, 16.0f, 9.6f, 16.0f, 12.0f)
                        curveTo(16.0f, 14.4f, 15.0f, 15.6f, 13.8f, 15.6f)
                        lineTo(10.2f, 15.6f)
                        curveTo(9.0f, 15.6f, 8.2f, 14.4f, 8.2f, 12.0f)
                        curveTo(8.2f, 9.6f, 9.0f, 8.4f, 10.2f, 8.4f)
                    }
                    "i" -> {
                        moveTo(11.2f, 8.4f)
                        lineTo(12.8f, 8.4f)
                        lineTo(12.8f, 14.4f)
                        lineTo(11.2f, 14.4f)
                        close()
                        moveTo(11.6f, 7.0f)
                        lineTo(12.4f, 7.0f)
                        lineTo(12.4f, 7.8f)
                        lineTo(11.6f, 7.8f)
                        close()
                    }
                    "I" -> {
                        moveTo(11.4f, 8.4f)
                        lineTo(12.6f, 8.4f)
                        lineTo(12.6f, 15.6f)
                        lineTo(11.4f, 15.6f)
                        close()
                    }
                }
            }
            // Outlined letters, drawn with strokes in the same outlined style as the circle.
            if (letter in setOf("A", "C", "D", "E", "F", "G", "H", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z")) {
                path(
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.6f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round
                ) {
                    when (letter) {
                        "A" -> {
                            moveTo(9.6f, 16.0f)
                            lineTo(12.0f, 8.0f)
                            lineTo(14.4f, 16.0f)
                            moveTo(10.6f, 13.4f)
                            lineTo(13.4f, 13.4f)
                        }
                        "C" -> {
                            moveTo(15.6f, 9.0f)
                            curveTo(14.4f, 7.4f, 11.6f, 7.0f, 9.8f, 8.4f)
                            curveTo(8.0f, 9.8f, 8.0f, 14.2f, 9.8f, 15.6f)
                            curveTo(11.6f, 17.0f, 14.4f, 16.6f, 15.6f, 15.0f)
                        }
                        "D" -> {
                            moveTo(9.8f, 8.4f)
                            lineTo(12.2f, 8.4f)
                            curveTo(15.6f, 8.4f, 15.6f, 15.6f, 12.2f, 15.6f)
                            lineTo(9.8f, 15.6f)
                            close()
                        }
                        "E" -> {
                            moveTo(15.6f, 8.4f)
                            lineTo(9.8f, 8.4f)
                            lineTo(9.8f, 15.6f)
                            lineTo(15.6f, 15.6f)
                            moveTo(9.8f, 12.0f)
                            lineTo(14.4f, 12.0f)
                        }
                        "F" -> {
                            moveTo(15.6f, 8.4f)
                            lineTo(9.8f, 8.4f)
                            lineTo(9.8f, 15.6f)
                            moveTo(9.8f, 12.0f)
                            lineTo(14.4f, 12.0f)
                        }
                        "G" -> {
                            moveTo(15.6f, 9.0f)
                            curveTo(14.4f, 7.4f, 11.6f, 7.0f, 9.8f, 8.4f)
                            curveTo(8.0f, 9.8f, 8.0f, 14.2f, 9.8f, 15.6f)
                            curveTo(11.6f, 17.0f, 14.4f, 16.6f, 15.6f, 15.0f)
                            lineTo(15.6f, 12.4f)
                            lineTo(12.8f, 12.4f)
                        }
                        "H" -> {
                            moveTo(10.0f, 8.4f)
                            lineTo(10.0f, 15.6f)
                            moveTo(14.0f, 8.4f)
                            lineTo(14.0f, 15.6f)
                            moveTo(10.0f, 12.0f)
                            lineTo(14.0f, 12.0f)
                        }
                        "X" -> {
                            moveTo(9.8f, 8.4f)
                            lineTo(14.2f, 15.6f)
                            moveTo(14.2f, 8.4f)
                            lineTo(9.8f, 15.6f)
                        }
                    }
                }
            }
        }.build()

    /**
     * Magnifier (eyeglass) glyph for the File Manager search button — a lens with a
     * handle, matching the outlined style of the folder/paper icons above.
     */
    val SearchMagnify: ImageVector by lazy {
        ImageVector.Builder(
            name = "_Icons.SearchMagnify",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Lens ring, drawn with four cubic curves (addCircle is unavailable here).
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                val k = 7.5f * 0.5523f
                moveTo(17.5f, 10f)
                curveTo(17.5f, 10f + k, 10f + k, 17.5f, 10f, 17.5f)
                curveTo(10f - k, 17.5f, 2.5f, 10f + k, 2.5f, 10f)
                curveTo(2.5f, 10f - k, 10f - k, 2.5f, 10f, 2.5f)
                curveTo(10f + k, 2.5f, 17.5f, 10f - k, 17.5f, 10f)
                close()
            }
            // Handle, from the lower-right edge of the lens outwards.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(15.6f, 15.6f)
                lineTo(21.0f, 21.0f)
            }
        }.build()
    }

    /**
     * X-series glyph family: the same circle with an "X" plus an index number
     * (X1, X2, ... ) inside, so the rail reads as a numbered sequence instead of
     * the plain alphabet. [index] is rendered as a smaller digit pair after the X.
     */
    private fun CircledSeries(index: Int): ImageVector =
        ImageVector.Builder(
            name = "_Icons.CircledX$index",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Outer circle, identical to the circled-letter family above.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                val k = 9f * 0.5523f
                moveTo(21f, 12f)
                curveTo(21f, 12f + k, 12f + k, 21f, 12f, 21f)
                curveTo(12f - k, 21f, 3f, 12f + k, 3f, 12f)
                curveTo(3f, 12f - k, 12f - k, 3f, 12f, 3f)
                curveTo(12f + k, 3f, 21f, 12f - k, 21f, 12f)
                close()
            }
            // Outlined "X" on the left half, same stroke style as CircledLetter("X").
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8.2f, 9.0f)
                lineTo(12.0f, 15.0f)
                moveTo(12.0f, 9.0f)
                lineTo(8.2f, 15.0f)
            }
            // Index digit on the right half, drawn from seven-segment-style strokes
            // so every number shares the same size and baseline.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                when (index) {
                    1 -> {
                        moveTo(15.4f, 9.4f)
                        lineTo(16.6f, 8.6f)
                        lineTo(16.6f, 15.4f)
                    }
                    2 -> {
                        moveTo(14.8f, 10.0f)
                        curveTo(15.2f, 8.8f, 17.2f, 8.8f, 17.2f, 10.2f)
                        curveTo(17.2f, 11.4f, 14.8f, 13.4f, 14.8f, 15.4f)
                        lineTo(17.4f, 15.4f)
                    }
                    3 -> {
                        moveTo(14.8f, 9.2f)
                        lineTo(17.2f, 9.2f)
                        lineTo(15.8f, 11.6f)
                        curveTo(17.4f, 11.6f, 17.8f, 12.6f, 17.8f, 13.4f)
                        curveTo(17.8f, 14.8f, 16.6f, 15.8f, 14.8f, 15.0f)
                    }
                    4 -> {
                        moveTo(17.4f, 15.4f)
                        lineTo(17.4f, 8.6f)
                        lineTo(14.6f, 13.0f)
                        lineTo(18.2f, 13.0f)
                    }
                    5 -> {
                        moveTo(17.4f, 9.2f)
                        lineTo(14.8f, 9.2f)
                        lineTo(14.8f, 12.0f)
                        curveTo(16.6f, 11.6f, 17.8f, 12.4f, 17.8f, 13.6f)
                        curveTo(17.8f, 14.8f, 16.8f, 15.8f, 14.8f, 15.0f)
                    }
                    6 -> {
                        moveTo(17.2f, 9.0f)
                        curveTo(15.4f, 9.4f, 14.8f, 10.8f, 14.8f, 12.6f)
                        curveTo(14.8f, 14.4f, 15.6f, 15.6f, 16.6f, 15.6f)
                        curveTo(17.8f, 15.6f, 18.0f, 14.4f, 17.4f, 13.4f)
                        curveTo(16.8f, 12.6f, 15.4f, 12.6f, 14.8f, 13.4f)
                    }
                }
            }
        }.build()

    /** Circled series glyphs X1..X6 for the rail tabs (Help, Dashboard, ...). */
    val CircledX1: ImageVector by lazy { CircledSeries(1) }
    val CircledX2: ImageVector by lazy { CircledSeries(2) }
    val CircledX3: ImageVector by lazy { CircledSeries(3) }
    val CircledX4: ImageVector by lazy { CircledSeries(4) }
    val CircledX5: ImageVector by lazy { CircledSeries(5) }
    val CircledX6: ImageVector by lazy { CircledSeries(6) }

    /** Circled uppercase A. */
    val CircledA: ImageVector by lazy { CircledLetter("A") }

    /** Circled uppercase B — the Help page button in the floating rail (X1). */
    val CircledB: ImageVector by lazy { CircledLetter("B") }

    /** Copy-with-slash icon: a letter C pierced by a forward slash from right to left,
     * replacing the generic two-boxes copy glyph everywhere a copy action appears.
     */
    val CopySlash: ImageVector by lazy {
        ImageVector.Builder(
            name = "_Icons.CopySlash",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            // Letter C: open curve on the right, thick hand-drawn stroke.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.6f, 9.0f)
                curveTo(14.4f, 7.4f, 11.6f, 7.0f, 9.8f, 8.4f)
                curveTo(8.0f, 9.8f, 8.0f, 14.2f, 9.8f, 15.6f)
                curveTo(11.6f, 17.0f, 14.4f, 16.6f, 15.6f, 15.0f)
            }
            // Forward slash piercing the C from top-right down to bottom-left.
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.6f, 4.4f)
                lineTo(4.4f, 19.6f)
            }
        }.build()
    }

    /** Circled uppercase C. */
    val CircledC: ImageVector by lazy { CircledLetter("C") }

    /** Circled uppercase D. */
    val CircledD: ImageVector by lazy { CircledLetter("D") }

    /** Circled uppercase E. */
    val CircledE: ImageVector by lazy { CircledLetter("E") }

    /** Circled uppercase F. */
    val CircledF: ImageVector by lazy { CircledLetter("F") }

    /** Circled uppercase G. */
    val CircledG: ImageVector by lazy { CircledLetter("G") }

    /** Circled uppercase H. */
    val CircledH: ImageVector by lazy { CircledLetter("H") }

    /** Circled uppercase X — marks the hide/show-rail button. */
    val CircledX: ImageVector by lazy { CircledLetter("X") }

    /** Circled lowercase i — replaces the question-mark help icon. */
    val CircledI: ImageVector by lazy { CircledLetter("i") }

    /** Circled uppercase I — replaces the bug-report crash icon. */
    val CircledBigI: ImageVector by lazy { CircledLetter("I") }
}
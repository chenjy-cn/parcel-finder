package com.example.parcelfinder.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** 独立透明 Overlay，只绘制目标红框，不参与 OCR 或坐标计算。 */
@Composable
fun BoundingBoxOverlay(
    boundingBox: PreviewBoundingBox,
    color: Color = Color.Red,
    testTag: String = "target_bounding_box_overlay",
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag(testTag),
    ) {
        drawRect(
            color = color,
            topLeft = Offset(boundingBox.left, boundingBox.top),
            size = Size(boundingBox.width, boundingBox.height),
            style = Stroke(width = BOX_STROKE_WIDTH.toPx()),
        )
    }
}

/** 同一层 Canvas 绘制全部目标框；单目标是 boxes.size == 1 的特例。 */
@Composable
fun MultiTargetBoundingBoxOverlay(
    boxes: List<PreviewBoundingBox>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize().testTag("target_bounding_box_overlay")) {
        boxes.forEach { box ->
            drawRect(
                color = Color.Red,
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height),
                style = Stroke(width = BOX_STROKE_WIDTH.toPx()),
            )
        }
    }
}

private val BOX_STROKE_WIDTH = 4.dp

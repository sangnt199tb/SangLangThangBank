package com.example.hydro.ui.facecapture

import com.example.hydro.ui.idcapture.PixelBox

/** Tỉ lệ rộng/cao của khung oval căn khuôn mặt. */
const val FACE_OVAL_RATIO = 0.78f

/**
 * Vị trí khung oval trên màn camera có kích thước [containerWidth] × [containerHeight].
 * Khung rộng 72% màn (không cao quá 55% màn khi xoay ngang), căn giữa, tâm khung ở 42% chiều cao
 * (hơi lệch lên để chừa chỗ cho nút chụp phía dưới).
 */
fun faceFrameBox(containerWidth: Float, containerHeight: Float): PixelBox {
    val width = minOf(containerWidth * 0.72f, containerHeight * 0.55f * FACE_OVAL_RATIO)
    val height = width / FACE_OVAL_RATIO
    return PixelBox(
        left = (containerWidth - width) / 2,
        top = containerHeight * 0.42f - height / 2,
        width = width,
        height = height,
    )
}

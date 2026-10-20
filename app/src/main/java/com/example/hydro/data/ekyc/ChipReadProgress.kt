package com.example.hydro.data.ekyc

/** Đang đọc phần nào của chip, để hiện dòng chữ cho khách. */
enum class ChipReadStep(val label: String) {
    CONNECTING("Đang kết nối với chip..."),
    PERSONAL_INFO("Đang đọc thông tin cá nhân..."),
    PORTRAIT("Đang đọc ảnh chân dung..."),
    VERIFYING("Đang kiểm tra tính toàn vẹn dữ liệu..."),
}

/**
 * Cộng dồn tiến độ từng nhóm dữ liệu trong chip thành phần trăm chung.
 * SDK báo % riêng cho từng nhóm (COM, SOD, DG1, DG2...), mỗi nhóm lại to nhỏ khác nhau
 * nên gán trọng số: ảnh chân dung (DG2) nặng nhất. Không phụ thuộc thứ tự SDK đọc các nhóm.
 */
class ChipProgressTracker {
    private val percents = mutableMapOf<String, Int>()

    /** Ghi nhận nhóm [dataGroup] (ví dụ "DG2") đã đọc được [percent]%. Trả về % chung, từ 0 đến 100. */
    fun update(dataGroup: String, percent: Int): Int {
        if (dataGroup in WEIGHTS) {
            val clamped = percent.coerceIn(0, 100)
            // % của một nhóm chỉ tăng, tránh thanh tiến độ bị giật lùi
            percents[dataGroup] = maxOf(percents[dataGroup] ?: 0, clamped)
        }
        return WEIGHTS.entries.sumOf { (group, weight) -> weight * (percents[group] ?: 0) } / 100
    }

    companion object {
        /** Trọng số từng nhóm, tổng là 100. Nhóm không có trong danh sách thì bỏ qua. */
        private val WEIGHTS = mapOf(
            "COM" to 5,
            "SOD" to 10,
            "DG1" to 5,
            "DG2" to 50,
            "DG13" to 15,
            "DG14" to 10,
            "DG15" to 5,
        )

        /** Bước tương ứng với nhóm dữ liệu [dataGroup]. */
        fun stepOf(dataGroup: String): ChipReadStep = when (dataGroup) {
            "DG1", "DG13" -> ChipReadStep.PERSONAL_INFO
            "DG2" -> ChipReadStep.PORTRAIT
            "SOD", "DG14", "DG15" -> ChipReadStep.VERIFYING
            else -> ChipReadStep.CONNECTING
        }
    }
}

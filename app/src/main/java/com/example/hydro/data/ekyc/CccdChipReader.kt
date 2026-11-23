package com.example.hydro.data.ekyc

import kotlinx.coroutines.delay

/**
 * Đọc chip CCCD qua NFC. Màn quét chip chỉ biết đến interface này.
 * Bản thật là [XVerifyChipReader]; [MockCccdChipReader] dùng để thử luồng khi không có thẻ.
 */
interface CccdChipReader {
    /**
     * Mở chip bằng [key], chờ khách áp thẻ rồi đọc. Gọi [onCardDetected] khi điện thoại nhận được thẻ,
     * [onProgress] (% chung 0..100 và bước đang đọc) trong lúc đọc. Đọc lỗi thì ném [ChipReadException].
     */
    suspend fun read(
        key: ChipAccessKey,
        onCardDetected: () -> Unit,
        onProgress: (percent: Int, step: ChipReadStep) -> Unit,
    ): ChipReadResult
}

/** Lỗi khi đọc chip, [message] là câu hiển thị thẳng cho khách. */
class ChipReadException(message: String) : Exception(message)

/**
 * Bản giả lập: không cần NFC, không cần thẻ thật, lúc nào cũng đọc thành công. Dữ liệu rỗng nên server sẽ báo
 * `VALIDATION_ERROR` ở API 6a: chỉ dùng để xem giao diện màn quét.
 * Muốn thử luồng mà không có thẻ thì đổi `reader` trong `NfcScanViewModel` sang lớp này.
 */
class MockCccdChipReader : CccdChipReader {

    override suspend fun read(
        key: ChipAccessKey,
        onCardDetected: () -> Unit,
        onProgress: (percent: Int, step: ChipReadStep) -> Unit,
    ): ChipReadResult {
        delay(2000) // giả vờ chờ khách áp thẻ
        onCardDetected()
        for (percent in 0..100 step 5) {
            val step = when {
                percent < 20 -> ChipReadStep.CONNECTING
                percent < 70 -> ChipReadStep.PORTRAIT
                percent < 85 -> ChipReadStep.PERSONAL_INFO
                else -> ChipReadStep.VERIFYING
            }
            onProgress(percent, step)
            delay(120)
        }
        return ChipReadResult(ChipRawData(sod = "", dg2 = "", dg13 = ""), portrait = null)
    }

    companion object {
        /** Người mẫu, thông tin bịa ra để demo. */
        val SAMPLE_CITIZEN = CitizenInfo(
            idNumber = "001095012345",
            oldIdNumber = "013456789",
            fullName = "NGUYỄN VĂN AN",
            dateOfBirth = "15/05/1995",
            gender = "Nam",
            nationality = "Việt Nam",
            ethnicity = "Kinh",
            placeOfOrigin = "Xã Tân Hòa, Huyện Quốc Oai, Hà Nội",
            placeOfResidence = "Số 12 ngõ 34 Trần Thái Tông, Phường Dịch Vọng, Quận Cầu Giấy, Hà Nội",
            issueDate = "10/08/2021",
            expiryDate = "15/05/2035",
        )
    }
}

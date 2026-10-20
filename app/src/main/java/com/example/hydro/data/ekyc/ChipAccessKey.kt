package com.example.hydro.data.ekyc

/**
 * Thông tin dùng để mở khóa chip CCCD (chip chỉ cho đọc khi đưa đúng 3 thông tin này).
 * Ngày giữ dạng 8 chữ số "ddMMyyyy", ví dụ "15051995".
 * Lấy từ kết quả OCR ảnh CCCD (API 6), khách vẫn sửa được ở màn quét chip nếu OCR đọc sai.
 */
data class ChipAccessKey(
    /** Số CCCD 12 chữ số. */
    val idNumber: String,
    val dateOfBirth: String,
    val expiryDate: String,
)

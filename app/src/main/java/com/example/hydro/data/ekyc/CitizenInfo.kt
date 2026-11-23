package com.example.hydro.data.ekyc

import androidx.compose.ui.graphics.ImageBitmap
import com.example.hydro.data.api.ChipCitizen

/**
 * Thông tin công dân để hiển thị ở màn Xác nhận, do server trả sau khi xác minh chip (API 6a).
 * Đây là dữ liệu cá nhân nhạy cảm (Nghị định 13/2023): không ghi ra log, không lưu xuống máy.
 * Ngày tháng giữ dạng chuỗi "dd/MM/yyyy" như trên thẻ.
 */
data class CitizenInfo(
    val idNumber: String,
    val oldIdNumber: String?,
    val fullName: String,
    val dateOfBirth: String,
    val gender: String,
    val nationality: String,
    val ethnicity: String,
    val placeOfOrigin: String,
    val placeOfResidence: String,
    val issueDate: String,
    val expiryDate: String,
    val religion: String? = null,
    /** Đặc điểm nhận dạng. */
    val personalIdentification: String? = null,
    val fatherName: String? = null,
    val motherName: String? = null,
    /** Ảnh chân dung lưu trong chip. Bản giả lập chưa có ảnh. */
    val portrait: ImageBitmap? = null,
)

/** Dữ liệu gốc của chip, mã hoá base64. Gửi lên server để server tự xác minh và đọc (API 6a). Không ghi ra log. */
data class ChipRawData(val sod: String, val dg2: String, val dg13: String)

/** Kết quả đọc chip trên máy: dữ liệu gốc gửi server, và ảnh chân dung để hiển thị, so khuôn mặt. */
data class ChipReadResult(val raw: ChipRawData, val portrait: ImageBitmap?)

/** Thông tin server trả sau khi xác minh chip, kèm [portrait] đọc trên máy. */
fun ChipCitizen.toCitizenInfo(portrait: ImageBitmap?): CitizenInfo = CitizenInfo(
    idNumber = idNumber.orEmpty(),
    oldIdNumber = oldIdNumber,
    fullName = fullName.orEmpty(),
    dateOfBirth = dateOfBirth.orEmpty(),
    gender = displayGender(gender),
    nationality = nationality.orEmpty(),
    ethnicity = ethnicity.orEmpty(),
    placeOfOrigin = placeOfOrigin.orEmpty(),
    placeOfResidence = placeOfResidence.orEmpty(),
    issueDate = issueDate.orEmpty(),
    expiryDate = expiryDate.orEmpty(),
    religion = religion,
    personalIdentification = personalIdentification,
    fatherName = fatherName,
    motherName = motherName,
    portrait = portrait,
)

/** Server trả MALE, FEMALE. Màn Xác nhận hiện như trên thẻ. */
private fun displayGender(gender: String?): String = when (gender) {
    "MALE" -> "Nam"
    "FEMALE" -> "Nữ"
    else -> gender.orEmpty()
}

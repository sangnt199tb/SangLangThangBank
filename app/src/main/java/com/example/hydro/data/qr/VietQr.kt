package com.example.hydro.data.qr

import java.text.Normalizer

/** Thông tin trong một mã VietQR chuyển khoản. [amount] null: QR tĩnh, người chuyển tự nhập số tiền. */
data class VietQrData(
    val bin: String,
    val accountNumber: String,
    val name: String? = null,
    val amount: Long? = null,
    val note: String? = null,
)

/**
 * Mã hoá / đọc VietQR (chuẩn EMVCo QR thanh toán, phần chuyển khoản của NAPAS), docs/design/lich-su-va-qr.md mục 2.
 *
 * Mỗi trường là `ID (2 số) + độ dài (2 số) + giá trị`:
 * - 00 "01" (phiên bản), 01 "11" QR tĩnh / "12" QR có số tiền
 * - 38 thông tin người nhận: 00 "A000000727" (NAPAS), 01 { 00 BIN ngân hàng, 01 số tài khoản }, 02 "QRIBFTTA"
 * - 53 "704" (VND), 54 số tiền, 58 "VN", 59 tên người nhận, 62 { 08 nội dung }
 * - 63 CRC16-CCITT (đa thức 0x1021, khởi đầu 0xFFFF) tính trên toàn bộ chuỗi trước nó, kể cả "6304"
 */
object VietQr {

    /** HUST Bank không có mã BIN thật của NAPAS: dùng mã giả này (ghi trong báo cáo). */
    const val HUST_BANK_BIN = "970499"

    private const val NAPAS_GUID = "A000000727"
    private const val SERVICE_TO_ACCOUNT = "QRIBFTTA"
    private const val MAX_NOTE = 50
    private const val MAX_NAME = 50

    fun encode(data: VietQrData): String {
        val beneficiary = field("00", data.bin) + field("01", data.accountNumber)
        val merchant = field("00", NAPAS_GUID) + field("01", beneficiary) + field("02", SERVICE_TO_ACCOUNT)
        val body = buildString {
            append(field("00", "01"))
            append(field("01", if (data.amount != null) "12" else "11"))
            append(field("38", merchant))
            append(field("53", "704"))
            data.amount?.let { append(field("54", it.toString())) }
            append(field("58", "VN"))
            data.name?.let(::ascii)?.take(MAX_NAME)?.takeIf { it.isNotBlank() }?.let { append(field("59", it)) }
            data.note?.let(::ascii)?.take(MAX_NOTE)?.takeIf { it.isNotBlank() }?.let {
                append(field("62", field("08", it)))
            }
            append("6304")
        }
        return body + crc16(body)
    }

    /** null: không phải VietQR chuyển khoản, hoặc sai CRC (ảnh chụp lỗi, mã bị sửa). */
    fun parse(payload: String): VietQrData? {
        val text = payload.trim()
        if (text.length < 8 || text.substring(text.length - 8, text.length - 4) != "6304") return null
        if (!crc16(text.dropLast(4)).equals(text.takeLast(4), ignoreCase = true)) return null
        val top = tlv(text.dropLast(8)) ?: return null
        if (top["00"] != "01") return null
        val merchant = top["38"]?.let(::tlv) ?: return null
        if (merchant["00"] != NAPAS_GUID) return null
        val beneficiary = merchant["01"]?.let(::tlv) ?: return null
        val bin = beneficiary["00"]?.takeIf { it.isNotBlank() } ?: return null
        val account = beneficiary["01"]?.takeIf { it.isNotBlank() } ?: return null
        val amount = top["54"]?.let { it.toDoubleOrNull()?.toLong() ?: return null }?.takeIf { it > 0 }
        return VietQrData(
            bin = bin,
            accountNumber = account,
            name = top["59"],
            amount = amount,
            note = top["62"]?.let(::tlv)?.get("08"),
        )
    }

    /** Bỏ dấu tiếng Việt: QR theo chuẩn chỉ nên chứa ký tự ASCII. */
    fun ascii(value: String): String =
        Normalizer.normalize(value.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace(Regex("[^\\x20-\\x7E]"), "")
            .trim()

    /** CRC16-CCITT-FALSE, 4 chữ số hex in hoa. */
    fun crc16(text: String): String {
        var crc = 0xFFFF
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            crc = crc xor ((byte.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
        }
        return "%04X".format(crc)
    }

    private fun field(id: String, value: String): String {
        require(value.length <= 99) { "Trường $id quá dài" }
        return id + "%02d".format(value.length) + value
    }

    /** Tách chuỗi TLV một cấp. null: sai cấu trúc. */
    private fun tlv(text: String): Map<String, String>? {
        val out = LinkedHashMap<String, String>()
        var i = 0
        while (i < text.length) {
            if (i + 4 > text.length) return null
            val id = text.substring(i, i + 2)
            val length = text.substring(i + 2, i + 4).toIntOrNull() ?: return null
            val end = i + 4 + length
            if (end > text.length) return null
            out[id] = text.substring(i + 4, end)
            i = end
        }
        return out
    }
}

package com.example.hydro.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response

/** Tệp PDF server trả về, kèm header (mã băm, phiên bản) nếu có. */
class PdfFile(val bytes: ByteArray, val headers: Map<String, String> = emptyMap()) {
    fun header(name: String): String? = headers[name.lowercase()]
}

/**
 * Đọc body PDF. Lỗi HTTP thì ném [HttpException] để [apiCall] đọc body JSON thành [ApiException] như mọi API.
 * Body không phải PDF (5 byte đầu không là "%PDF-") thì coi là lỗi máy chủ.
 */
suspend fun Response<ResponseBody>.toPdfFile(): PdfFile {
    if (!isSuccessful) throw HttpException(this)
    val bytes = withContext(Dispatchers.IO) { body()?.bytes() } ?: throw notPdf()
    if (!isPdf(bytes)) throw notPdf()
    return PdfFile(bytes, headers().toMultimap().mapKeys { it.key.lowercase() }.mapValues { it.value.first() })
}

fun isPdf(bytes: ByteArray): Boolean = bytes.size >= 5 &&
    bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'D'.code.toByte() &&
    bytes[3] == 'F'.code.toByte() && bytes[4] == '-'.code.toByte()

private fun notPdf() = ApiException(ApiException.SERVER_ERROR, "Hệ thống đang bận, vui lòng thử lại sau.")

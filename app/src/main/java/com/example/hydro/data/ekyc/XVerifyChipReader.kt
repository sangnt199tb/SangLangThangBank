package com.example.hydro.data.ekyc

import android.content.Context
import android.nfc.Tag
import androidx.compose.ui.graphics.asImageBitmap
import co.vnsafe.xverifysdk.card.EidCallback
import co.vnsafe.xverifysdk.card.EidFacade
import co.vnsafe.xverifysdk.card.NFCError
import co.vnsafe.xverifysdk.card.ParamInvalidateException
import co.vnsafe.xverifysdk.data.BasicInformation
import co.vnsafe.xverifysdk.data.Eid
import co.vnsafe.xverifysdk.jmrtd.DataGroupId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jmrtd.lds.icao.MRZInfo
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val WRONG_KEY_MESSAGE =
    "Thông tin mở chip không khớp với thẻ. Vui lòng kiểm tra lại số CCCD, ngày sinh và ngày hết hạn."
private const val GENERAL_ERROR_MESSAGE = "Không đọc được chip. Vui lòng giữ yên thẻ và thử lại."

/**
 * Đọc chip CCCD bằng SDK xVerify (VNSafe). Chỉ giải mã trên máy, không gửi dữ liệu đi đâu.
 * Thẻ NFC lấy từ [NfcTagSource] (màn quét chip bật chế độ reader mode và đẩy thẻ vào đó).
 * SDK không có tài liệu: cách dùng dưới đây suy ra từ mã đã biên dịch, cần kiểm tra lại trên máy thật.
 */
class XVerifyChipReader(context: Context) : CccdChipReader {

    private val appContext = context.applicationContext

    override suspend fun read(
        key: ChipAccessKey,
        onCardDetected: () -> Unit,
        onProgress: (percent: Int, step: ChipReadStep) -> Unit,
    ): CitizenInfo = try {
        readChip(key, onCardDetected, onProgress)
    } catch (e: LinkageError) {
        // SDK gọi tới hàm/class không có trong thư viện đi kèm (sai phiên bản jmrtd, BouncyCastle...).
        // Đây là Error chứ không phải Exception nên phải bắt riêng, nếu không app sẽ văng.
        throw ChipReadException("Thư viện đọc chip không tương thích. Vui lòng cập nhật ứng dụng.")
    }

    private suspend fun readChip(
        key: ChipAccessKey,
        onCardDetected: () -> Unit,
        onProgress: (percent: Int, step: ChipReadStep) -> Unit,
    ): CitizenInfo {
        val mrzInfo = try {
            // SDK nhận số CCCD 12 số (tự lấy 9 số cuối) và ngày dạng ddMMyyyy
            EidFacade.createMrzInfo(key.idNumber, key.dateOfBirth, key.expiryDate)
        } catch (e: ParamInvalidateException) {
            throw ChipReadException(WRONG_KEY_MESSAGE)
        }

        val tag = NfcTagSource.awaitTag()
        onCardDetected()
        try {
            return readEid(tag, mrzInfo, onProgress).toCitizenInfo()
        } finally {
            // SDK giữ trạng thái chung cho cả app: dọn đi để lần quét sau không bị kẹt
            EidFacade.removeReadNfc()
        }
    }

    private suspend fun readEid(
        tag: Tag,
        mrzInfo: MRZInfo,
        onProgress: (percent: Int, step: ChipReadStep) -> Unit,
    ): Eid = coroutineScope {
        // Callback của SDK chạy ở luồng nền: chuyển tiến độ qua Channel để onProgress chạy ở luồng của người gọi
        val updates = Channel<Pair<Int, ChipReadStep>>(Channel.CONFLATED)
        launch {
            for ((percent, step) in updates) onProgress(percent, step)
        }
        val tracker = ChipProgressTracker()

        try {
            suspendCancellableCoroutine { cont ->
                val callback = object : EidCallback {
                    override fun onEidReadStart() {}

                    override fun onEidReadFinish() {}

                    override fun onEidReading(dataGroupId: DataGroupId, progress: Int?) {
                        val group = dataGroupId.name
                        updates.trySend(tracker.update(group, progress ?: 0) to ChipProgressTracker.stepOf(group))
                    }

                    override fun onEidRead(eid: Eid?) {
                        if (!cont.isActive) return
                        if (eid != null) {
                            cont.resume(eid)
                        } else {
                            cont.resumeWithException(ChipReadException(GENERAL_ERROR_MESSAGE))
                        }
                    }

                    override fun onError(error: NFCError) {
                        if (cont.isActive) cont.resumeWithException(ChipReadException(error.toMessage()))
                    }
                }

                try {
                    val job = EidFacade.readChipNfc(appContext, tag, mrzInfo, BasicInformation(), callback)
                    cont.invokeOnCancellation { job.cancel() }
                } catch (e: ParamInvalidateException) {
                    cont.resumeWithException(ChipReadException(GENERAL_ERROR_MESSAGE))
                }
            }
        } finally {
            updates.close()
        }
    }

    private fun NFCError.toMessage(): String = when (this) {
        NFCError.BAC_DENIED_ERROR, NFCError.ACCESS_DENIED_ERROR, NFCError.PACE_ERROR -> WRONG_KEY_MESSAGE
        NFCError.TAG_LOST_CONNECT_EXCEPTION ->
            "Mất kết nối với thẻ. Vui lòng giữ yên thẻ sát lưng điện thoại và thử lại."
        else -> GENERAL_ERROR_MESSAGE
    }

    /** Đổi dữ liệu SDK sang [CitizenInfo]. Giải mã ảnh chân dung khá nặng nên làm ở luồng nền. */
    private suspend fun Eid.toCitizenInfo(): CitizenInfo = withContext(Dispatchers.Default) {
        // Thông tin chữ nằm trong nhóm DG13 của chip
        val details = personOptionalDetails
            ?: throw ChipReadException("Không đọc được thông tin trong chip. Vui lòng thử lại.")
        // TODO: kiểm tra trên thẻ thật định dạng ngày SDK trả về (màn xác nhận đang hiện dạng dd/MM/yyyy)
        CitizenInfo(
            idNumber = details.eidNumber.clean(),
            oldIdNumber = details.oldEidNumber.clean().ifEmpty { null },
            fullName = details.fullName.clean(),
            dateOfBirth = details.dateOfBirth.clean(),
            gender = details.gender.clean(),
            nationality = details.nationality.clean(),
            ethnicity = details.ethnicity.clean(),
            placeOfOrigin = details.placeOfOrigin.clean(),
            placeOfResidence = details.placeOfResidence.clean(),
            issueDate = details.dateOfIssue.clean(),
            expiryDate = details.dateOfExpiry.clean(),
            religion = details.religion.clean().ifEmpty { null },
            personalIdentification = details.personalIdentification.clean().ifEmpty { null },
            fatherName = details.fatherName.clean().ifEmpty { null },
            motherName = details.motherName.clean().ifEmpty { null },
            // SDK chỉ trả ảnh khi dữ liệu ảnh khớp mã kiểm tra trong chip, nên có thể null
            portrait = runCatching { faceImage }.getOrNull()?.asImageBitmap(),
        )
    }

    private fun String?.clean(): String = this?.trim().orEmpty()
}

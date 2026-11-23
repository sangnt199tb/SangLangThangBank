package com.example.hydro.data.ekyc

import androidx.compose.ui.graphics.ImageBitmap
import com.example.hydro.data.api.OtpInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Nơi giữ tạm dữ liệu mở tài khoản để chuyển giữa các màn
 * (OTP → quét chip → chụp khuôn mặt → xác nhận → tạo tài khoản).
 * Chỉ nằm trong bộ nhớ: tắt app là mất, đúng ý đồ vì đây là dữ liệu nhạy cảm.
 * Không truyền qua đường dẫn điều hướng vì Android có thể lưu đường dẫn đó lại.
 */
object EkycSession {
    /** Mã giao dịch mở tài khoản do API 2 trả về, gửi kèm mọi API sau đó. Không ghi ra log. */
    var transactionId: String? = null

    /** Thông tin mã OTP vừa gửi (nơi nhận, thời gian chờ gửi lại, số lần thử). */
    var otp: OtpInfo? = null

    /** Số điện thoại đã xác thực OTP, dùng làm tên đăng nhập mặc định. */
    var phone: String? = null

    /** Thông tin mở khóa chip (số CCCD, ngày sinh, ngày hết hạn), lấy từ kết quả OCR ảnh CCCD. */
    var chipKey: ChipAccessKey? = null
    var citizenInfo: CitizenInfo? = null

    /** Ảnh khuôn mặt đã so khớp thành công với ảnh trong chip. */
    var selfie: ImageBitmap? = null

    /** Tên đăng nhập server gợi ý sau khi xác nhận thông tin. */
    var suggestedUsername: String? = null

    /** Luồng VNeID: thẻ vừa quét QR (số CCCD đã che, họ tên) để khách kiểm tra đúng thẻ. */
    var vneidCard: VneidCard? = null

    /** Luồng VNeID: đã gửi yêu cầu chia sẻ, màn cuối hiện câu hướng dẫn và thời hạn. */
    var vneidSubmitted: VneidSubmitted? = null

    /** Lý do phải làm lại từ đầu (giao dịch hết hạn...), màn nhập thông tin hiện câu này. */
    var restartMessage: String? = null
        private set

    private val restarts = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Phát mỗi khi giao dịch không dùng được nữa: app phải đưa khách về màn nhập thông tin. */
    val restartEvents: SharedFlow<Unit> = restarts

    /** Bắt đầu giao dịch mới: bỏ hết dữ liệu của giao dịch cũ. */
    fun startTransaction(id: String) {
        clear()
        transactionId = id
    }

    /** Giao dịch hết hạn, không hợp lệ hoặc bị server huỷ: xoá dữ liệu, báo app về màn nhập thông tin. */
    fun endTransaction(message: String) {
        clear()
        restartMessage = message
        restarts.tryEmit(Unit)
    }

    /** Lấy lý do phải làm lại (nếu có), lấy xong thì xoá để không hiện lại lần nữa. */
    fun consumeRestartMessage(): String? = restartMessage.also { restartMessage = null }

    /** Gọi khi đăng ký xong để xoá dữ liệu khỏi bộ nhớ. */
    fun clear() {
        transactionId = null
        otp = null
        phone = null
        chipKey = null
        citizenInfo = null
        selfie = null
        suggestedUsername = null
        vneidCard = null
        vneidSubmitted = null
    }
}

/** Thông tin đọc từ QR trên CCCD, server đã che bớt số CCCD. */
data class VneidCard(val maskedIdNumber: String, val fullName: String)

/** Kết quả gửi yêu cầu chia sẻ trên VNeID. */
data class VneidSubmitted(val username: String, val expiresInSeconds: Long, val message: String)

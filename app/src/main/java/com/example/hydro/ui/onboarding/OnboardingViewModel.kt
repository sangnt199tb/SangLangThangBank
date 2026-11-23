package com.example.hydro.ui.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.OnboardingDocuments
import com.example.hydro.data.onboarding.OnboardingRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

const val CAPTCHA_LENGTH = 5

/** Toàn bộ dữ liệu mà màn hình cần để hiển thị. */
data class OnboardingUiState(
    val email: String = "",
    val phone: String = "",
    val misCode: String = "",
    val captchaInput: String = "",
    /** Mã và ảnh captcha do server cấp (API 1). null khi đang tải hoặc tải lỗi. */
    val captchaId: String? = null,
    val captchaImage: ImageBitmap? = null,
    val isCaptchaLoading: Boolean = false,
    /** Đồng ý điều khoản dịch vụ. */
    val acceptedTerms: Boolean = false,
    /** Đồng ý xử lý dữ liệu cá nhân: ô riêng, không tích sẵn (Nghị định 13/2023). */
    val acceptedPrivacy: Boolean = false,
    /** Phiên bản văn bản đang hiệu lực (D0). null khi đang tải hoặc tải lỗi. */
    val documents: OnboardingDocuments? = null,
    /** Văn bản đang mở xem. */
    val viewer: DocumentViewer? = null,
    val isDocumentLoading: Boolean = false,
    val emailError: String? = null,
    val phoneError: String? = null,
    val misCodeError: String? = null,
    val captchaError: String? = null,
    /** Lỗi chung từ server (mất mạng, gọi quá nhiều lần, giao dịch hết hạn...), hiện phía trên nút "Tiếp tục". */
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
)

/** Văn bản đang mở trong [com.example.hydro.ui.components.PdfViewerDialog]. */
class DocumentViewer(val type: String, val title: String, val pdf: ByteArray, val fileName: String)

val OnboardingUiState.acceptedAll: Boolean get() = acceptedTerms && acceptedPrivacy

/**
 * ViewModel giữ trạng thái màn hình onboarding. Dữ liệu không bị mất khi xoay màn hình.
 * Bấm "Tiếp tục" thì gọi API 2 (kiểm tra thông tin, tạo giao dịch) rồi API 3 (gửi OTP qua email).
 */
class OnboardingViewModel : ViewModel() {

    // Bị đưa về đây vì giao dịch cũ hết hạn/bị huỷ thì hiện lý do cho khách
    var uiState by mutableStateOf(OnboardingUiState(errorMessage = EkycSession.consumeRestartMessage()))
        private set

    private var captchaJob: Job? = null

    init {
        loadCaptcha()
        loadDocuments()
    }

    fun onEmailChange(value: String) {
        uiState = uiState.copy(email = value.filterNot { it.isWhitespace() }, emailError = null)
    }

    fun onPhoneChange(value: String) {
        uiState = uiState.copy(phone = value.filter { it in '0'..'9' }.take(10), phoneError = null)
    }

    fun onMisCodeChange(value: String) {
        val cleaned = value.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(10)
        uiState = uiState.copy(misCode = cleaned, misCodeError = null)
    }

    fun onCaptchaInputChange(value: String) {
        uiState = uiState.copy(captchaInput = value.trim().take(CAPTCHA_LENGTH), captchaError = null)
    }

    /** Gọi sau khi đã chuyển sang màn tiếp theo, để sự kiện "gửi thành công" chỉ xử lý một lần. */
    fun onSubmittedHandled() {
        uiState = uiState.copy(isSubmitted = false)
    }

    fun onAcceptedTermsChange(accepted: Boolean) {
        uiState = uiState.copy(acceptedTerms = accepted)
    }

    fun onAcceptedPrivacyChange(accepted: Boolean) {
        uiState = uiState.copy(acceptedPrivacy = accepted)
    }

    /** Mở văn bản [type] ([OnboardingDocuments.TERMS] hoặc [OnboardingDocuments.PRIVACY]) để khách đọc. */
    fun openDocument(type: String) {
        if (uiState.isDocumentLoading) return
        uiState = uiState.copy(isDocumentLoading = true, errorMessage = null)
        viewModelScope.launch {
            uiState = try {
                val documents = uiState.documents ?: OnboardingRepository.documents()
                val document = if (type == OnboardingDocuments.PRIVACY) documents.privacy else documents.terms
                val pdf = OnboardingRepository.document(document)
                uiState.copy(
                    documents = documents,
                    isDocumentLoading = false,
                    viewer = DocumentViewer(type, document.title.orEmpty(), pdf, "$type-${document.version}.pdf"),
                )
            } catch (e: ApiException) {
                uiState.copy(isDocumentLoading = false, errorMessage = e.displayMessage)
            }
        }
    }

    /** Khách bấm "Tôi đã đọc và đồng ý" trong màn xem: tích ô tương ứng. */
    fun onViewerAccepted() {
        val viewer = uiState.viewer ?: return
        uiState = if (viewer.type == OnboardingDocuments.PRIVACY) {
            uiState.copy(acceptedPrivacy = true, viewer = null)
        } else {
            uiState.copy(acceptedTerms = true, viewer = null)
        }
    }

    fun onViewerDismissed() {
        uiState = uiState.copy(viewer = null)
    }

    fun refreshCaptcha() {
        if (uiState.isSubmitting) return
        uiState = uiState.copy(captchaError = null)
        loadCaptcha()
    }

    fun submit() {
        val state = uiState
        // Nút đã bị khoá khi chưa đồng ý đủ hai văn bản, kiểm tra lại cho chắc
        if (state.isSubmitting || !state.acceptedAll) return
        val documents = state.documents
        if (documents == null) {
            uiState = state.copy(errorMessage = "Chưa tải được điều khoản. Vui lòng thử lại.")
            loadDocuments()
            return
        }

        // Kiểm tra nhanh ở app để báo lỗi sớm, server sẽ kiểm tra lại
        val emailError = OnboardingValidator.validateEmail(state.email)
        val phoneError = OnboardingValidator.validatePhone(state.phone)
        val misCodeError = OnboardingValidator.validateMisCode(state.misCode)
        val captchaError = OnboardingValidator.validateCaptcha(state.captchaInput)
        if (listOf(emailError, phoneError, misCodeError, captchaError).any { it != null }) {
            uiState = state.copy(
                emailError = emailError,
                phoneError = phoneError,
                misCodeError = misCodeError,
                captchaError = captchaError,
            )
            return
        }
        val captchaId = state.captchaId
        if (captchaId == null) {
            uiState = state.copy(captchaError = "Chưa tải được mã captcha. Bấm nút bên cạnh để tải lại.")
            return
        }

        uiState = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            try {
                OnboardingRepository.check(
                    email = state.email,
                    phone = state.phone,
                    misCode = state.misCode.ifEmpty { null },
                    captchaId = captchaId,
                    captchaAnswer = state.captchaInput,
                    termsVersion = documents.terms.version.orEmpty(),
                    privacyVersion = documents.privacy.version.orEmpty(),
                )
                OnboardingRepository.sendOtp()
                uiState = uiState.copy(isSubmitting = false, isSubmitted = true)
            } catch (e: ApiException) {
                uiState = uiState.copy(isSubmitting = false).withError(e)
            }
            // Captcha chỉ dùng được một lần: gọi API 2 xong (dù thành công hay lỗi) thì lấy mã mới,
            // để khách quay lại màn này vẫn gửi lại được
            loadCaptcha()
        }
    }

    /** D0. Lỗi thì để null, khi khách mở văn bản hoặc bấm "Tiếp tục" sẽ tải lại. */
    private fun loadDocuments() {
        viewModelScope.launch {
            try {
                val documents = OnboardingRepository.documents()
                uiState = uiState.copy(documents = documents)
            } catch (e: ApiException) {
                // Không báo ngay: khách chưa thao tác gì
            }
        }
    }

    private fun loadCaptcha() {
        captchaJob?.cancel()
        uiState = uiState.copy(isCaptchaLoading = true, captchaId = null, captchaImage = null, captchaInput = "")
        captchaJob = viewModelScope.launch {
            uiState = try {
                val captcha = OnboardingRepository.getCaptcha()
                uiState.copy(isCaptchaLoading = false, captchaId = captcha.id, captchaImage = captcha.image)
            } catch (e: ApiException) {
                uiState.copy(isCaptchaLoading = false, errorMessage = e.displayMessage)
            }
        }
    }

    /** Hiện lỗi server trả về: lỗi của ô nào thì hiện dưới ô đó, còn lại hiện lỗi chung. */
    private fun OnboardingUiState.withError(e: ApiException): OnboardingUiState = when (e.code) {
        "VALIDATION_ERROR" -> copy(
            emailError = e.fieldError("email"),
            phoneError = e.fieldError("phone"),
            misCodeError = e.fieldError("misCode"),
            captchaError = e.fieldError("captchaAnswer"),
            errorMessage = e.displayMessage,
        )
        "CAPTCHA_INVALID" -> copy(captchaError = e.message)
        "MIS_CODE_NOT_FOUND" -> copy(misCodeError = e.message)
        // Văn bản vừa có phiên bản mới: bỏ tích, tải lại để khách đọc và đồng ý bản mới
        "TERMS_VERSION_OUTDATED" -> copy(
            acceptedTerms = false,
            acceptedPrivacy = false,
            documents = null,
            errorMessage = e.displayMessage,
        ).also { loadDocuments() }
        else -> copy(errorMessage = e.displayMessage)
    }
}

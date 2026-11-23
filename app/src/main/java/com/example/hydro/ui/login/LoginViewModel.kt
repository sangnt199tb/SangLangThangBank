package com.example.hydro.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.BuildConfig
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.auth.AuthService
import com.example.hydro.data.auth.BiometricAuthService
import com.example.hydro.data.biometric.BiometricKeyInvalidatedException
import com.example.hydro.data.biometric.BiometricKeys
import com.example.hydro.data.biometric.BiometricLogin
import com.example.hydro.ui.components.FingerprintResult
import java.security.Signature
import com.example.hydro.data.auth.LoginResult
import com.example.hydro.data.auth.RemoteAuthService
import com.example.hydro.data.auth.UserSession
import com.example.hydro.data.auth.VneidAuthorization
import com.example.hydro.data.auth.VneidCallback
import com.example.hydro.data.auth.VneidCallbacks
import com.example.hydro.data.auth.VneidLink
import com.example.hydro.data.auth.VneidLoginResult
import com.example.hydro.data.auth.VneidLoginService
import com.example.hydro.data.auth.VneidRequest
import com.example.hydro.ui.register.CredentialValidator
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Tên tham số tên đăng nhập điền sẵn trên đường dẫn điều hướng, ví dụ "login?username=nguyenvan.an". */
const val LOGIN_USERNAME_ARG = "username"

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val usernameError: String? = null,
    val passwordError: String? = null,
    /** Lỗi chung (sai tên đăng nhập hoặc mật khẩu, mất mạng), hiện phía trên nút đăng nhập. */
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
    val isLoggedIn: Boolean = false,
    /** Địa chỉ trang đăng nhập VNeID cần mở bằng Custom Tab. Mở xong thì gọi [LoginViewModel.onVneidOpened]. */
    val vneidUrl: String? = null,
    /** Lần đầu đăng nhập bằng VNeID: chuyển sang màn nhập OTP liên kết. */
    val needsVneidLink: Boolean = false,
    /** Đăng nhập bằng mật khẩu tạm (tài khoản mở qua VNeID): chuyển sang màn đặt mật khẩu mới. */
    val needsPasswordChange: Boolean = false,
    /** Đăng nhập đúng trên máy khác máy đang dùng: chuyển sang màn xác thực thiết bị mới. */
    val needsDeviceVerification: Boolean = false,
    /** Tên đăng nhập đã bật vân tay trên máy này: hiện nút "Đăng nhập bằng vân tay". */
    val fingerprintUsername: String? = null,
    /** Đã có challenge: màn hình mở hộp quét vân tay rồi gọi [LoginViewModel.onFingerprintResult]. */
    val fingerprintRequest: FingerprintRequest? = null,
)

/** Challenge đăng nhập chờ quét vân tay. [signature] gắn khoá Keystore, chỉ ký được sau khi quét đúng. */
class FingerprintRequest(
    val signature: Signature,
    val challengeId: String,
    val message: ByteArray,
    val username: String,
)

/**
 * ViewModel màn đăng nhập. Tên đăng nhập điền sẵn (nếu có, ví dụ vừa đăng ký xong)
 * lấy từ đường dẫn điều hướng qua [SavedStateHandle].
 */
class LoginViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val authService: AuthService = RemoteAuthService()
    private val vneidService = VneidLoginService()
    private val biometricService = BiometricAuthService()

    var uiState by mutableStateOf(
        LoginUiState(
            username = savedStateHandle.get<String>(LOGIN_USERNAME_ARG).orEmpty(),
            fingerprintUsername = BiometricLogin.enabledUsername(),
        ),
    )
        private set

    /** Bấm "Đăng nhập bằng vân tay": lấy challenge, màn hình mở hộp quét. */
    fun loginWithFingerprint() {
        val username = uiState.fingerprintUsername ?: return
        if (uiState.isSubmitting) return
        uiState = uiState.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            uiState = try {
                val signer = BiometricKeys.signer() ?: throw BiometricKeyInvalidatedException()
                val challenge = biometricService.loginChallenge(username)
                uiState.copy(
                    fingerprintRequest = FingerprintRequest(signer, challenge.challengeId, challenge.message, username),
                )
            } catch (e: BiometricKeyInvalidatedException) {
                fingerprintDisabled(FINGERPRINT_CHANGED)
            } catch (e: ApiException) {
                if (e.code == BiometricAuthService.BIOMETRIC_NOT_ENABLED) {
                    fingerprintDisabled(e.displayMessage)
                } else {
                    uiState.copy(isSubmitting = false, errorMessage = e.displayMessage)
                }
            }
        }
    }

    /** Kết quả hộp quét vân tay: quét đúng thì ký challenge, gửi lên server. */
    fun onFingerprintResult(result: FingerprintResult) {
        val request = uiState.fingerprintRequest ?: return
        uiState = uiState.copy(fingerprintRequest = null)
        when (result) {
            FingerprintResult.Cancelled -> uiState = uiState.copy(isSubmitting = false)
            is FingerprintResult.Error -> uiState = uiState.copy(isSubmitting = false, errorMessage = result.message)
            is FingerprintResult.Success -> viewModelScope.launch {
                uiState = try {
                    val signature = BiometricKeys.sign(result.signature, request.message)
                    UserSession.currentUser = biometricService.login(request.challengeId, signature, request.username)
                    uiState.copy(isSubmitting = false, password = "", isLoggedIn = true)
                } catch (e: ApiException) {
                    if (e.code == BiometricAuthService.BIOMETRIC_NOT_ENABLED) {
                        fingerprintDisabled(e.displayMessage)
                    } else {
                        uiState.copy(isSubmitting = false, errorMessage = e.displayMessage)
                    }
                }
            }
        }
    }

    /** Server hoặc máy báo vân tay không dùng được nữa: xoá khoá trên máy, ẩn nút. */
    private fun fingerprintDisabled(message: String): LoginUiState {
        BiometricLogin.clear()
        return uiState.copy(isSubmitting = false, fingerprintUsername = null, errorMessage = message)
    }

    fun onUsernameChange(value: String) {
        uiState = uiState.copy(username = CredentialValidator.cleanUsername(value), usernameError = null, errorMessage = null)
    }

    fun onPasswordChange(value: String) {
        uiState = uiState.copy(password = CredentialValidator.cleanPassword(value), passwordError = null, errorMessage = null)
    }

    fun login() {
        val state = uiState
        if (state.isSubmitting) return

        val usernameError = LoginValidator.validateUsername(state.username)
        val passwordError = LoginValidator.validatePassword(state.password)
        if (usernameError != null || passwordError != null) {
            uiState = state.copy(usernameError = usernameError, passwordError = passwordError)
            return
        }

        uiState = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            when (val result = authService.login(state.username, state.password)) {
                is LoginResult.Success -> {
                    UserSession.currentUser = result.user
                    uiState = uiState.copy(isSubmitting = false, password = "", isLoggedIn = true)
                }

                // Số lần sai và khoá tài khoản do server quyết định (ACCOUNT_LOCKED)
                is LoginResult.Failed -> {
                    uiState = uiState.copy(isSubmitting = false, password = "", errorMessage = result.message)
                }

                LoginResult.PasswordChangeRequired -> {
                    uiState = uiState.copy(isSubmitting = false, password = "", needsPasswordChange = true)
                }

                LoginResult.DeviceVerificationRequired -> {
                    uiState = uiState.copy(isSubmitting = false, password = "", needsDeviceVerification = true)
                }
            }
        }
    }

    /** Gọi sau khi đã chuyển màn, để khi quay lại không tự chuyển đi lần nữa. */
    fun onLoggedInHandled() {
        uiState = uiState.copy(isLoggedIn = false)
    }

    init {
        // VNeID gọi về qua MainActivity. Callback có thể tới cả khi màn này vừa mở lại (Android đã tắt app giữa chừng)
        viewModelScope.launch {
            VneidCallbacks.pending.filterNotNull().collect { callback ->
                VneidCallbacks.clear()
                handleVneidCallback(callback)
            }
        }
    }

    /** Bấm "Đăng nhập bằng VNeID": tạo yêu cầu mới, màn hình mở trang VNeID. */
    fun loginWithVneid() {
        if (uiState.isSubmitting) return
        val request = VneidAuthorization.newRequest()
        uiState = uiState.copy(
            errorMessage = null,
            vneidUrl = VneidAuthorization.authorizationUrl(BuildConfig.VNEID_ISSUER, request),
        )
    }

    fun onVneidOpened() {
        uiState = uiState.copy(vneidUrl = null)
    }

    /** Máy không có trình duyệt nào mở được trang VNeID. */
    fun onVneidUnavailable() {
        uiState = uiState.copy(vneidUrl = null, errorMessage = "Không mở được trang đăng nhập VNeID trên máy này.")
    }

    fun onPasswordChangeHandled() {
        uiState = uiState.copy(needsPasswordChange = false)
    }

    fun onVneidLinkHandled() {
        uiState = uiState.copy(needsVneidLink = false)
    }

    fun onDeviceVerificationHandled() {
        uiState = uiState.copy(needsDeviceVerification = false)
    }

    private fun handleVneidCallback(callback: VneidCallback) {
        val request = VneidAuthorization.consume(callback.state)
        when {
            callback.error != null -> uiState = uiState.copy(errorMessage = vneidErrorMessage(callback.error))
            // state sai: callback không do app này yêu cầu, hoặc yêu cầu đã dùng / mất khi Android tắt app
            request == null || callback.code.isNullOrEmpty() ->
                uiState = uiState.copy(errorMessage = "Phiên đăng nhập VNeID đã hết hoặc không hợp lệ. Vui lòng thử lại.")
            else -> exchangeVneidCode(callback.code, request)
        }
    }

    private fun exchangeVneidCode(code: String, request: VneidRequest) {
        uiState = uiState.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            uiState = try {
                when (val result = vneidService.login(code, request.codeVerifier, request.nonce)) {
                    is VneidLoginResult.LoggedIn -> {
                        UserSession.currentUser = result.user
                        uiState.copy(isSubmitting = false, isLoggedIn = true)
                    }
                    is VneidLoginResult.LinkRequired -> {
                        VneidLink.start(result.linkId, result.otp)
                        uiState.copy(isSubmitting = false, needsVneidLink = true)
                    }
                    VneidLoginResult.DeviceVerificationRequired ->
                        uiState.copy(isSubmitting = false, needsDeviceVerification = true)
                }
            } catch (e: ApiException) {
                uiState.copy(isSubmitting = false, errorMessage = e.displayMessage)
            }
        }
    }
}

private const val FINGERPRINT_CHANGED =
    "Vân tay trên máy đã thay đổi nên đăng nhập bằng vân tay đã tắt. Vui lòng đăng nhập bằng mật khẩu rồi bật lại."

/** Lỗi VNeID trả qua callback: `access_denied` là khách bấm huỷ trên trang VNeID. */
internal fun vneidErrorMessage(error: String): String =
    if (error == "access_denied") "Bạn đã huỷ đăng nhập bằng VNeID." else "Không đăng nhập được bằng VNeID. Vui lòng thử lại."

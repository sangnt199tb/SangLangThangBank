package com.example.hydro.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.AccountService
import com.example.hydro.data.account.HomeData
import com.example.hydro.data.account.RemoteAccountService
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.DeviceItem
import com.example.hydro.data.auth.AuthService
import com.example.hydro.data.auth.BiometricAuthService
import com.example.hydro.data.biometric.BiometricLogin
import com.example.hydro.data.auth.NewDeviceService
import com.example.hydro.data.auth.RemoteAuthService
import com.example.hydro.data.auth.UserProfile
import com.example.hydro.data.auth.UserSession
import com.example.hydro.data.transfer.BalanceUpdates
import kotlinx.coroutines.launch
import java.util.Calendar

data class HomeUiState(
    val user: UserProfile? = null,
    val greeting: String = "",
    val data: HomeData? = null,
    val isLoading: Boolean = true,
    /** Không tải được tài khoản (ví dụ mất mạng), hiện trong thẻ tài khoản kèm nút thử lại. */
    val errorMessage: String? = null,
    /** Số dư mặc định bị ẩn, khách bấm con mắt mới hiện (tránh người bên cạnh nhìn thấy). */
    val isBalanceVisible: Boolean = false,
    /** Không còn khách đăng nhập (ví dụ Android đã tắt app chạy nền): phải về màn chưa đăng nhập. */
    val isSessionExpired: Boolean = false,
    val isLoggedOut: Boolean = false,
    /** Thiết bị đăng nhập (máy đang dùng lên đầu). Null: chưa tải hoặc tải lỗi, ẩn thẻ thiết bị. */
    val devices: List<DeviceItem>? = null,
    /** Máy có vân tay mức mạnh: hiện công tắc "Đăng nhập bằng vân tay". */
    val biometricAvailable: Boolean = false,
    /** Đã bật trên máy này cho khách đang đăng nhập (server có khoá và máy còn khoá). */
    val biometricEnabled: Boolean = false,
    val isBiometricUpdating: Boolean = false,
    /** Báo kết quả tắt vân tay (snackbar). */
    val biometricMessage: String? = null,
    /** Hợp đồng mở tài khoản đang mở xem (C7). */
    val contractPdf: ByteArray? = null,
    val isContractLoading: Boolean = false,
    val isStatementEmailUpdating: Boolean = false,
)

/** ViewModel màn chính: lấy khách đang đăng nhập từ [UserSession] rồi tải thông tin tài khoản. */
class HomeViewModel : ViewModel() {

    private val accountService: AccountService = RemoteAccountService()
    private val authService: AuthService = RemoteAuthService()
    private val deviceService = NewDeviceService()
    private val biometricService = BiometricAuthService()
    private var isLoggingOut = false

    var uiState by mutableStateOf(HomeUiState())
        private set

    init {
        val user = UserSession.currentUser
        if (user == null) {
            uiState = uiState.copy(isLoading = false, isSessionExpired = true)
        } else {
            uiState = uiState.copy(
                user = user,
                greeting = greetingFor(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)),
            )
            load()
            loadDevices()
            // Chuyển tiền xong, hoặc nhận push biến động số dư khi app đang mở: tải lại số dư, giao dịch gần đây
            viewModelScope.launch { BalanceUpdates.changes.collect { load() } }
        }
    }

    /** Thẻ thiết bị là phần phụ: lỗi thì ẩn thẻ, không hiện lỗi. */
    private fun loadDevices() {
        viewModelScope.launch {
            val devices = try {
                deviceService.devices()
            } catch (e: ApiException) {
                null
            }
            val serverEnabled = devices?.firstOrNull { it.current == true }?.biometricEnabled == true
            val localEnabled = BiometricLogin.enabledUsername() == uiState.user?.username
            uiState = uiState.copy(
                devices = devices,
                biometricAvailable = BiometricLogin.isAvailable(),
                biometricEnabled = serverEnabled && localEnabled,
            )
        }
    }

    /** Tắt đăng nhập bằng vân tay: báo server huỷ khoá, xoá khoá trên máy. */
    fun disableBiometric() {
        if (uiState.isBiometricUpdating) return
        uiState = uiState.copy(isBiometricUpdating = true)
        viewModelScope.launch {
            uiState = try {
                biometricService.disable()
                BiometricLogin.clear()
                uiState.copy(isBiometricUpdating = false, biometricEnabled = false,
                    biometricMessage = "Đã tắt đăng nhập bằng vân tay.")
            } catch (e: ApiException) {
                uiState.copy(isBiometricUpdating = false, biometricMessage = e.displayMessage)
            }
        }
    }

    fun onBiometricMessageShown() {
        uiState = uiState.copy(biometricMessage = null)
    }

    private fun load() {
        viewModelScope.launch {
            uiState = try {
                uiState.copy(data = accountService.loadHome(), isLoading = false, errorMessage = null)
            } catch (e: ApiException) {
                uiState.copy(isLoading = false, errorMessage = e.displayMessage)
            }
        }
    }

    /** Xem lại hợp đồng mở tài khoản. Lỗi (khách mở trước khi có hợp đồng, mất mạng) báo bằng snackbar. */
    fun openContract() {
        if (uiState.isContractLoading) return
        uiState = uiState.copy(isContractLoading = true)
        viewModelScope.launch {
            uiState = try {
                uiState.copy(contractPdf = accountService.contract(), isContractLoading = false)
            } catch (e: ApiException) {
                uiState.copy(isContractLoading = false, biometricMessage = e.displayMessage)
            }
        }
    }

    fun onContractClosed() {
        uiState = uiState.copy(contractPdf = null)
    }

    /** C9: bật / tắt email sao kê hằng tháng. Kết quả báo bằng snackbar. */
    fun setStatementEmail(enabled: Boolean) {
        val data = uiState.data ?: return
        if (uiState.isStatementEmailUpdating) return
        uiState = uiState.copy(isStatementEmailUpdating = true)
        viewModelScope.launch {
            uiState = try {
                val now = accountService.setStatementEmail(enabled)
                uiState.copy(
                    isStatementEmailUpdating = false,
                    data = data.copy(statementEmailEnabled = now),
                    biometricMessage = if (now) "Đã bật nhận sao kê qua email hằng tháng."
                    else "Đã tắt email sao kê hằng tháng. Bạn vẫn tự tải sao kê được trong ứng dụng.",
                )
            } catch (e: ApiException) {
                uiState.copy(isStatementEmailUpdating = false, biometricMessage = e.displayMessage)
            }
        }
    }

    fun retry() {
        uiState = uiState.copy(isLoading = true, errorMessage = null)
        load()
    }

    fun toggleBalanceVisible() {
        uiState = uiState.copy(isBalanceVisible = !uiState.isBalanceVisible)
    }

    fun logout() {
        if (isLoggingOut) return
        isLoggingOut = true
        viewModelScope.launch {
            authService.logout()
            UserSession.clear()
            uiState = uiState.copy(isLoggedOut = true)
        }
    }
}

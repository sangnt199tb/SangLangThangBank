package com.example.hydro.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.account.AccountService
import com.example.hydro.data.account.HomeData
import com.example.hydro.data.account.MockAccountService
import com.example.hydro.data.auth.UserProfile
import com.example.hydro.data.auth.UserSession
import kotlinx.coroutines.launch
import java.util.Calendar

data class HomeUiState(
    val user: UserProfile? = null,
    val greeting: String = "",
    val data: HomeData? = null,
    val isLoading: Boolean = true,
    /** Số dư mặc định bị ẩn, khách bấm con mắt mới hiện (tránh người bên cạnh nhìn thấy). */
    val isBalanceVisible: Boolean = false,
    /** Không còn khách đăng nhập (ví dụ Android đã tắt app chạy nền): phải về màn chưa đăng nhập. */
    val isSessionExpired: Boolean = false,
    val isLoggedOut: Boolean = false,
)

/** ViewModel màn chính: lấy khách đang đăng nhập từ [UserSession] rồi tải thông tin tài khoản. */
class HomeViewModel : ViewModel() {

    // TODO: thay bằng lớp gọi API của BE
    private val accountService: AccountService = MockAccountService()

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
            load(user)
        }
    }

    private fun load(user: UserProfile) {
        viewModelScope.launch {
            val data = accountService.loadHome(user)
            uiState = uiState.copy(data = data, isLoading = false)
        }
    }

    fun toggleBalanceVisible() {
        uiState = uiState.copy(isBalanceVisible = !uiState.isBalanceVisible)
    }

    fun logout() {
        UserSession.clear()
        uiState = uiState.copy(isLoggedOut = true)
    }
}

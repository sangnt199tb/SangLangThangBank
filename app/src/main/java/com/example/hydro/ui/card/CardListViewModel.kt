package com.example.hydro.ui.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CardInfo
import com.example.hydro.data.card.CardAppService
import kotlinx.coroutines.launch

data class CardListUiState(
    /** null: chưa tải xong lần đầu. */
    val cards: List<CardInfo>? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

/** Danh sách thẻ. Tải lại mỗi lần màn hiện lên (quay về từ màn phát hành, chi tiết). */
class CardListViewModel : ViewModel() {

    private val service = CardAppService()

    var uiState by mutableStateOf(CardListUiState())
        private set

    fun refresh() {
        if (uiState.isLoading) return
        uiState = uiState.copy(isLoading = true, error = null)
        viewModelScope.launch {
            uiState = try {
                // Thẻ đang dùng lên trước, thẻ đã báo mất / đóng xuống cuối
                val cards = service.list().sortedBy { if (it.status == "ACTIVE" || it.status == "LOCKED") 0 else 1 }
                uiState.copy(isLoading = false, cards = cards)
            } catch (e: ApiException) {
                uiState.copy(isLoading = false, error = e.displayMessage)
            }
        }
    }
}

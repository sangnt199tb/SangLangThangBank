package com.example.hydro.ui.card

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hydro.data.api.ApiException
import com.example.hydro.data.api.CardEntry
import com.example.hydro.data.api.CardInfo
import com.example.hydro.data.api.CardOrderCreateRequest
import com.example.hydro.data.api.CardOrderResult
import com.example.hydro.data.api.CardOrderStartResponse
import com.example.hydro.data.api.CardReveal
import com.example.hydro.data.card.CardAppService
import com.example.hydro.ui.components.OrderAuth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Tham số đường dẫn: mã thẻ (cardRef). */
const val CARD_REF_ARG = "cardRef"

data class CardDetailUiState(
    val card: CardInfo? = null,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    // Lịch sử (thẻ tín dụng)
    val history: List<CardEntry> = emptyList(),
    val historyPage: Int = 0,
    val hasMoreHistory: Boolean = false,
    val isLoadingHistory: Boolean = false,
    // Số thẻ đầy đủ: chỉ giữ trong bộ nhớ, tự ẩn khi hết giờ
    val reveal: CardReveal? = null,
    val revealSeconds: Int = 0,
    // Hạn mức, thanh toán online đang sửa
    val dailyLimitInput: String = "",
    val onlineEnabled: Boolean = true,
    /** Loại lệnh vừa bấm (UNLOCK, REVEAL, CONTROLS): nút đó hiện vòng quay khi lệnh đang chạy. */
    val pendingType: String? = null,
    val isProtecting: Boolean = false,
    val showBlockDialog: Boolean = false,
    val error: String? = null,
    val info: String? = null,
) {
    val isCredit: Boolean get() = card?.cardType == CardAppService.CARD_CREDIT
    val isActive: Boolean get() = card?.status == CardAppService.CARD_ACTIVE
    val isLocked: Boolean get() = card?.status == CardAppService.CARD_LOCKED

    /** Còn dùng được (chưa báo mất, chưa đóng). */
    val isUsable: Boolean get() = isActive || isLocked

    val dailyLimitValue: Long? get() = parseDailyLimit(dailyLimitInput)

    val controlsChanged: Boolean
        get() {
            val card = card ?: return false
            val limit = dailyLimitValue ?: return false
            return limit != card.dailyLimit || onlineEnabled != (card.onlineEnabled == true)
        }
}

/**
 * Chi tiết thẻ: khoá tạm / mở khoá, xem số thẻ (60 giây, màn hình chặn chụp), hạn mức ngày, bật / tắt thanh toán
 * online, báo mất. Thẻ tín dụng thêm dư nợ, tối thiểu, hạn trả, lịch sử. Khoá và báo mất không cần xác thực (bảo vệ
 * khách); mở khoá, xem số, nâng hạn mức phải xác thực.
 */
class CardDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val cardRef: String = savedStateHandle.get<String>(CARD_REF_ARG).orEmpty()
    private val service = CardAppService()
    private var revealJob: Job? = null

    val auth = OrderAuth<CardOrderStartResponse, CardOrderResult>(
        scope = viewModelScope,
        signingMessage = service::signingMessage,
        confirm = { id, signature, otp -> service.confirm(id, signature, otp) },
    )

    var uiState by mutableStateOf(CardDetailUiState())
        private set

    init {
        load()
    }

    fun load() {
        uiState = uiState.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            try {
                showCard(service.get(cardRef))
                uiState = uiState.copy(isLoading = false)
                if (uiState.isCredit) loadHistory(reset = true)
            } catch (e: ApiException) {
                uiState = uiState.copy(isLoading = false, loadError = e.displayMessage)
            }
        }
    }

    private fun showCard(card: CardInfo) {
        uiState = uiState.copy(
            card = card,
            dailyLimitInput = (card.dailyLimit ?: 0).toString(),
            onlineEnabled = card.onlineEnabled == true,
        )
    }

    fun loadHistory(reset: Boolean = false) {
        if (uiState.isLoadingHistory) return
        val page = if (reset) 0 else uiState.historyPage + 1
        uiState = uiState.copy(isLoadingHistory = true)
        viewModelScope.launch {
            uiState = try {
                val (items, hasMore) = service.history(cardRef, page)
                uiState.copy(
                    isLoadingHistory = false,
                    history = if (reset) items else uiState.history + items,
                    historyPage = page,
                    hasMoreHistory = hasMore,
                )
            } catch (e: ApiException) {
                uiState.copy(isLoadingHistory = false)
            }
        }
    }

    // ---------- Khoá, báo mất (không cần xác thực) ----------

    fun lock() = protect { service.lock(cardRef) }

    fun requestBlock() {
        uiState = uiState.copy(showBlockDialog = true)
    }

    fun dismissBlock() {
        uiState = uiState.copy(showBlockDialog = false)
    }

    fun block() {
        uiState = uiState.copy(showBlockDialog = false)
        protect { service.block(cardRef) }
    }

    private fun protect(call: suspend () -> CardInfo) {
        if (uiState.isProtecting) return
        hideReveal()
        uiState = uiState.copy(isProtecting = true, error = null, info = null)
        viewModelScope.launch {
            uiState = try {
                showCard(call())
                uiState.copy(isProtecting = false, info = "Đã cập nhật trạng thái thẻ.")
            } catch (e: ApiException) {
                uiState.copy(isProtecting = false, error = e.displayMessage)
            }
        }
    }

    // ---------- Lệnh cần xác thực ----------

    fun unlock() = order(CardOrderCreateRequest(type = CardAppService.TYPE_UNLOCK, cardRef = cardRef))

    fun reveal() = order(CardOrderCreateRequest(type = CardAppService.TYPE_REVEAL, cardRef = cardRef))

    fun onDailyLimitChange(value: String) {
        uiState = uiState.copy(dailyLimitInput = parseDailyLimit(value)?.toString().orEmpty())
    }

    fun onOnlineChange(enabled: Boolean) {
        uiState = uiState.copy(onlineEnabled = enabled)
    }

    /** Chỉ giảm hạn mức / tắt online: BE chạy ngay (NONE). Nâng hạn mức, bật online: phải xác thực. */
    fun saveControls() {
        val state = uiState
        if (!state.controlsChanged) return
        order(
            CardOrderCreateRequest(
                type = CardAppService.TYPE_CONTROLS,
                cardRef = cardRef,
                dailyLimit = state.dailyLimitValue,
                onlineEnabled = state.onlineEnabled,
            ),
        )
    }

    private fun order(request: CardOrderCreateRequest) {
        uiState = uiState.copy(pendingType = request.type, error = null, info = null)
        auth.start(
            create = { preferOtp -> service.create(request.copy(preferOtp = preferOtp)) },
            immediate = { it.result },
            onSuccess = ::onOrderDone,
        )
    }

    private fun onOrderDone(result: CardOrderResult) {
        if (result.status != CardAppService.STATUS_SUCCESS) {
            uiState = uiState.copy(info = "Yêu cầu đang được xử lý, vui lòng kiểm tra lại sau ít phút.")
            return
        }
        result.card?.let(::showCard)
        when (result.type) {
            CardAppService.TYPE_REVEAL -> result.reveal?.let(::startReveal)
            CardAppService.TYPE_UNLOCK -> uiState = uiState.copy(info = "Đã mở khoá thẻ.")
            CardAppService.TYPE_CONTROLS -> uiState = uiState.copy(info = "Đã lưu hạn mức và thanh toán online.")
        }
    }

    private fun startReveal(reveal: CardReveal) {
        revealJob?.cancel()
        uiState = uiState.copy(reveal = reveal, revealSeconds = reveal.hideAfterSeconds ?: DEFAULT_REVEAL_SECONDS)
        revealJob = viewModelScope.launch {
            while (uiState.revealSeconds > 0) {
                delay(1000)
                uiState = uiState.copy(revealSeconds = uiState.revealSeconds - 1)
            }
            uiState = uiState.copy(reveal = null)
        }
    }

    fun hideReveal() {
        revealJob?.cancel()
        uiState = uiState.copy(reveal = null, revealSeconds = 0)
    }

    override fun onCleared() {
        revealJob?.cancel()
        uiState = uiState.copy(reveal = null)
    }

    private companion object {
        const val DEFAULT_REVEAL_SECONDS = 60
    }
}

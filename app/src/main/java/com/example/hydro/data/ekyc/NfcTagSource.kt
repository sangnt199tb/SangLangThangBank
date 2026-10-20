package com.example.hydro.data.ekyc

import android.nfc.Tag
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first

/**
 * Chuyển thẻ NFC mà màn hình bắt được (chế độ reader mode gắn với Activity) sang cho lớp đọc chip.
 * Chỉ nhận thẻ khi đang có người chờ ([awaitTag]); áp thẻ lúc không quét thì bỏ qua.
 */
object NfcTagSource {
    private val tags = MutableSharedFlow<Tag>(extraBufferCapacity = 1)

    /** Màn hình gọi khi điện thoại nhận được thẻ. Gọi từ luồng nào cũng được. */
    fun onTagDiscovered(tag: Tag) {
        tags.tryEmit(tag)
    }

    /** Chờ đến khi khách áp thẻ. */
    suspend fun awaitTag(): Tag = tags.first()
}

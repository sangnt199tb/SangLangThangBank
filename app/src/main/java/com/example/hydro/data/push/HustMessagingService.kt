package com.example.hydro.data.push

import com.example.hydro.data.transfer.BalanceUpdates
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Nhận thông báo từ FCM. App đang chạy nền hoặc đã tắt: FCM tự hiện thông báo (kênh `account`), không vào đây.
 * App đang mở: vào [onMessageReceived], app tự hiện để khách vẫn thấy.
 */
class HustMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val notification = message.notification ?: return
        PushNotifications.show(
            context = applicationContext,
            title = notification.title ?: "HUST Bank",
            body = notification.body.orEmpty(),
            screen = message.data[PushNotifications.EXTRA_SCREEN],
        )
        // Biến động số dư (chuyển / nhận tiền): màn chính đang mở thì tải lại số dư
        if (message.data[PushNotifications.EXTRA_SCREEN] == PushNotifications.SCREEN_HOME) BalanceUpdates.notifyChanged()
    }

    override fun onNewToken(token: String) {
        // Token chỉ dùng trong lúc mở tài khoản (gửi kèm API 2, lấy lại mỗi lần), không cần lưu ở đây
    }
}

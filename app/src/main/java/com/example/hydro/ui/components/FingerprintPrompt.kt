package com.example.hydro.ui.components

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import android.content.Context
import android.content.ContextWrapper
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.Signature
import kotlin.coroutines.resume

/** Activity chứa [Context] của Compose (LocalContext có thể là ContextWrapper). */
tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/** Kết quả quét vân tay. */
sealed interface FingerprintResult {
    /** Quét đúng: [signature] đã được mở khoá, ký được một lần. */
    data class Success(val signature: Signature) : FingerprintResult

    /** Khách bấm Huỷ hoặc thoát. */
    data object Cancelled : FingerprintResult

    /** Lỗi (sai quá nhiều lần bị khoá tạm...), [message] do Android gửi, hiện cho khách. */
    data class Error(val message: String) : FingerprintResult
}

/**
 * Hiện hộp quét vân tay của Android, gắn với [signature] (khoá Keystore): chỉ khi quét đúng thì khoá mới ký được.
 * Quét sai thì hộp tự cho quét lại, không trả kết quả.
 */
suspend fun FragmentActivity.scanFingerprint(
    title: String,
    subtitle: String,
    signature: Signature,
): FingerprintResult = suspendCancellableCoroutine { continuation ->
    val prompt = BiometricPrompt(
        this,
        ContextCompat.getMainExecutor(this),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val unlocked = result.cryptoObject?.signature
                if (continuation.isActive) {
                    continuation.resume(
                        if (unlocked != null) FingerprintResult.Success(unlocked)
                        else FingerprintResult.Error("Không xác thực được vân tay. Vui lòng thử lại."),
                    )
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (!continuation.isActive) return
                val cancelled = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                continuation.resume(if (cancelled) FingerprintResult.Cancelled else FingerprintResult.Error(errString.toString()))
            }
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText("Huỷ")
        .setAllowedAuthenticators(BIOMETRIC_STRONG)
        .build()
    prompt.authenticate(info, BiometricPrompt.CryptoObject(signature))
    continuation.invokeOnCancellation { prompt.cancelAuthentication() }
}

package com.example.hydro.data.biometric

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Khoá vân tay đã hỏng (khách thêm, xoá vân tay trên máy): phải xoá khoá và bật lại bằng OTP. */
class BiometricKeyInvalidatedException : Exception("Biometric key invalidated")

/**
 * Khoá ký vân tay trong Android Keystore (đặc tả BE: docs/design/sinh-trac-hoc-thiet-bi.md, mục 3).
 * EC P-256, SHA256withECDSA; mỗi lần ký phải quét vân tay (BIOMETRIC_STRONG); thêm vân tay mới thì khoá hỏng.
 * Khoá bí mật không rời chip bảo mật, app chỉ lấy được khoá công khai.
 */
object BiometricKeys {

    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "hust_bank_biometric"
    private const val ALGORITHM = "SHA256withECDSA"

    /** Máy có vân tay mức mạnh và khách đã cài ít nhất một vân tay. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    fun exists(): Boolean = runCatching { keyStore().containsAlias(ALIAS) }.getOrDefault(false)

    /** Tạo cặp khoá mới (ghi đè khoá cũ), trả khoá công khai X.509 dạng base64 để gửi server. */
    fun create(): String {
        delete()
        val publicKey = try {
            generate(strongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        } catch (e: StrongBoxUnavailableException) {
            // Máy không có chip StrongBox: dùng Keystore thường (TEE)
            generate(strongBox = false)
        }
        return Base64.encodeToString(publicKey, Base64.NO_WRAP)
    }

    /**
     * Signature đã gắn khoá bí mật, đưa vào BiometricPrompt. Chỉ ký được sau khi quét vân tay thành công.
     * Chưa có khoá: null. Khoá hỏng: [BiometricKeyInvalidatedException].
     */
    fun signer(): Signature? {
        val key = runCatching { keyStore().getKey(ALIAS, null) as? PrivateKey }.getOrNull() ?: return null
        return try {
            Signature.getInstance(ALGORITHM).apply { initSign(key) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            delete()
            throw BiometricKeyInvalidatedException()
        }
    }

    fun delete() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    /** Ký [message] bằng Signature đã được BiometricPrompt mở khoá, trả base64. */
    fun sign(unlocked: Signature, message: ByteArray): String {
        unlocked.update(message)
        return Base64.encodeToString(unlocked.sign(), Base64.NO_WRAP)
    }

    private fun generate(strongBox: Boolean): ByteArray {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply {
                // Mỗi lần ký phải quét vân tay, không nhận mã PIN màn hình
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                }
                if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setIsStrongBoxBacked(true)
            }
            .build()
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE)
        generator.initialize(spec)
        return generator.generateKeyPair().public.encoded
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
}

/** Nội dung app ký, trùng với BE: `HUSTBANK|purpose|challengeId|challenge|deviceId|payloadHash`. */
fun biometricMessage(
    purpose: String,
    challengeId: String,
    challenge: String,
    deviceId: String,
    payloadHash: String = "",
): ByteArray = listOf("HUSTBANK", purpose, challengeId, challenge, deviceId, payloadHash)
    .joinToString("|")
    .toByteArray(Charsets.UTF_8)

/**
 * Tên đăng nhập đã bật vân tay trên máy này (để hiện nút "Đăng nhập bằng vân tay"). Không nhạy cảm, không lưu mật khẩu.
 * Phải gọi [init] khi mở app.
 */
object BiometricLogin {
    private const val PREFS = "biometric"
    private const val KEY_USERNAME = "username"
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Tên đăng nhập đã bật trên máy này, chỉ khi khoá còn và máy vẫn có vân tay. */
    fun enabledUsername(): String? {
        val context = appContext ?: return null
        val username = prefs(context).getString(KEY_USERNAME, null)?.takeIf { it.isNotBlank() } ?: return null
        return if (BiometricKeys.exists() && BiometricKeys.isAvailable(context)) username else null
    }

    fun isAvailable(): Boolean = appContext?.let(BiometricKeys::isAvailable) ?: false

    fun save(username: String) {
        appContext?.let { prefs(it).edit().putString(KEY_USERNAME, username).apply() }
    }

    /** Tắt trên máy: xoá tên đăng nhập và khoá. */
    fun clear() {
        appContext?.let { prefs(it).edit().remove(KEY_USERNAME).apply() }
        BiometricKeys.delete()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

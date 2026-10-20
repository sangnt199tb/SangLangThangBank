package com.example.hydro.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.hydro.data.api.BackendErrors
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.onboarding.DEFAULT_REVIEW_MESSAGE
import com.example.hydro.ui.components.BackendErrorDialog
import com.example.hydro.ui.confirminfo.ConfirmInfoScreen
import com.example.hydro.ui.facecapture.FaceCaptureScreen
import com.example.hydro.ui.home.HomeScreen
import com.example.hydro.ui.idcapture.IdCaptureScreen
import com.example.hydro.ui.login.LOGIN_USERNAME_ARG
import com.example.hydro.ui.login.LoginScreen
import com.example.hydro.ui.nfc.NfcScanScreen
import com.example.hydro.ui.onboarding.OnboardingScreen
import com.example.hydro.ui.otp.OtpScreen
import com.example.hydro.ui.otp.PHONE_ARG
import com.example.hydro.ui.register.REVIEW_MESSAGE_ARG
import com.example.hydro.ui.register.RegisterPendingScreen
import com.example.hydro.ui.register.RegisterScreen
import com.example.hydro.ui.register.RegisterSuccessScreen
import com.example.hydro.ui.register.USERNAME_ARG
import com.example.hydro.ui.welcome.WelcomeScreen

/** Tên các màn hình (đường dẫn điều hướng). */
private object Routes {
    const val WELCOME = "welcome"
    const val LOGIN = "login?$LOGIN_USERNAME_ARG={$LOGIN_USERNAME_ARG}"
    const val ONBOARDING = "onboarding"
    const val OTP = "otp/{$PHONE_ARG}"
    const val ID_CAPTURE = "id_capture"
    const val NFC_SCAN = "nfc_scan"
    const val FACE_CAPTURE = "face_capture"
    const val CONFIRM_INFO = "confirm_info"
    const val REGISTER = "register"
    const val REGISTER_SUCCESS = "register_success/{$USERNAME_ARG}"
    const val REGISTER_PENDING = "register_pending/{$USERNAME_ARG}?$REVIEW_MESSAGE_ARG={$REVIEW_MESSAGE_ARG}"
    const val HOME = "home"

    fun otp(phone: String) = "otp/$phone"
    fun login(username: String = "") = "login?$LOGIN_USERNAME_ARG=$username"
    fun registerSuccess(username: String) = "register_success/$username"

    // Câu báo có dấu cách, dấu "?"... nên phải mã hoá trước khi đưa vào đường dẫn
    fun registerPending(username: String, message: String) =
        "register_pending/$username?$REVIEW_MESSAGE_ARG=${Uri.encode(message)}"
}

/**
 * Sơ đồ chuyển màn:
 * - Chưa đăng nhập (Welcome) → Đăng nhập → Màn chính. Đăng xuất thì về lại Welcome.
 * - Chưa đăng nhập (Welcome) → Onboarding → OTP → Chụp CCCD → Quét chip → Chụp khuôn mặt → Xác nhận thông tin
 * → Tạo tài khoản đăng nhập → Đăng ký thành công → Đăng nhập (điền sẵn tên đăng nhập).
 * Hồ sơ cần ngân hàng duyệt (API 9 trả `PENDING_REVIEW`): Tạo tài khoản → Hồ sơ đang được xem xét → Welcome.
 */
@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    // Giao dịch mở tài khoản hết hạn hoặc bị server huỷ (đang ở bất kỳ bước nào): về màn nhập thông tin,
    // màn đó hiện lý do cho khách
    LaunchedEffect(navController) {
        EkycSession.restartEvents.collect {
            navController.navigate(Routes.ONBOARDING) {
                popUpTo(Routes.WELCOME)
            }
        }
    }

    // Lỗi BE có mã lỗi (ở bất kỳ màn nào): hiện popup, khách bấm "Tôi đã hiểu" thì bỏ dở việc đang làm,
    // về màn đăng nhập (Back ở màn đăng nhập về Welcome)
    val backendError by BackendErrors.pending.collectAsState()
    backendError?.let { error ->
        BackendErrorDialog(
            error = error,
            onConfirm = {
                BackendErrors.dismiss()
                EkycSession.clear()
                navController.navigate(Routes.login()) {
                    popUpTo(Routes.WELCOME)
                }
            },
        )
    }

    NavHost(navController = navController, startDestination = Routes.WELCOME) {
        composable(Routes.WELCOME) {
            WelcomeScreen(
                onLogin = { navController.navigate(Routes.login()) },
                onRegister = { navController.navigate(Routes.ONBOARDING) },
            )
        }

        composable(
            route = Routes.LOGIN,
            arguments = listOf(
                navArgument(LOGIN_USERNAME_ARG) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) {
            LoginScreen(
                onLoggedIn = {
                    navController.navigate(Routes.HOME) {
                        // Xoá hết lịch sử: bấm Back ở màn chính sẽ thoát app, không quay lại màn đăng nhập
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
                onRegister = {
                    navController.navigate(Routes.ONBOARDING) {
                        // Bỏ màn đăng nhập: Back ở màn onboarding về thẳng Welcome
                        popUpTo(Routes.WELCOME)
                    }
                },
                onBack = { navController.popBackStack(Routes.WELCOME, inclusive = false) },
            )
        }

        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onSubmitted = { phone -> navController.navigate(Routes.otp(phone)) },
                // Quay về màn chưa đăng nhập, an toàn cả khi bấm nút Back hai lần liền
                onBack = { navController.popBackStack(Routes.WELCOME, inclusive = false) },
            )
        }

        composable(
            route = Routes.OTP,
            arguments = listOf(navArgument(PHONE_ARG) { type = NavType.StringType }),
        ) {
            OtpScreen(
                onVerified = {
                    navController.navigate(Routes.ID_CAPTURE) {
                        // Xoá màn nhập thông tin và OTP khỏi lịch sử: đã xác thực thì không quay lại được nữa
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                },
                // Quay về đúng màn onboarding (an toàn cả khi bấm nút Back hai lần liền)
                onBack = { navController.popBackStack(Routes.ONBOARDING, inclusive = false) },
            )
        }

        composable(Routes.ID_CAPTURE) {
            IdCaptureScreen(
                onSubmitted = { navController.navigate(Routes.NFC_SCAN) },
            )
        }

        composable(Routes.NFC_SCAN) {
            NfcScanScreen(
                onCompleted = { navController.navigate(Routes.FACE_CAPTURE) },
                // Quay về màn chụp CCCD (ảnh đã chụp vẫn còn), an toàn cả khi bấm Back hai lần liền
                onBack = { navController.popBackStack(Routes.ID_CAPTURE, inclusive = false) },
            )
        }

        composable(Routes.FACE_CAPTURE) {
            FaceCaptureScreen(
                onCompleted = { navController.navigate(Routes.CONFIRM_INFO) },
                // Quay về màn quét chip (để quét lại nếu cần)
                onBack = { navController.popBackStack(Routes.NFC_SCAN, inclusive = false) },
            )
        }

        composable(Routes.CONFIRM_INFO) {
            ConfirmInfoScreen(
                onSubmitted = {
                    navController.navigate(Routes.REGISTER) {
                        // Xoá các màn eKYC khỏi lịch sử: đã xác nhận thì không quay lại sửa được nữa
                        popUpTo(Routes.ID_CAPTURE) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack(Routes.FACE_CAPTURE, inclusive = false) },
                // Thông tin chip không khớp ảnh CCCD: về màn chụp CCCD (ảnh cũ vẫn còn, bấm vào để chụp lại)
                onRetakeIdCard = { navController.popBackStack(Routes.ID_CAPTURE, inclusive = false) },
            )
        }

        composable(Routes.REGISTER) {
            RegisterScreen(
                onRegistered = { username ->
                    navController.navigate(Routes.registerSuccess(username)) {
                        popUpTo(Routes.REGISTER) { inclusive = true }
                    }
                },
                onPendingReview = { username, message ->
                    navController.navigate(Routes.registerPending(username, message)) {
                        // Back ở màn chờ duyệt về thẳng Welcome
                        popUpTo(Routes.REGISTER) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route = Routes.REGISTER_PENDING,
            arguments = listOf(
                navArgument(USERNAME_ARG) { type = NavType.StringType },
                navArgument(REVIEW_MESSAGE_ARG) {
                    type = NavType.StringType
                    defaultValue = DEFAULT_REVIEW_MESSAGE
                },
            ),
        ) { backStackEntry ->
            RegisterPendingScreen(
                username = backStackEntry.arguments?.getString(USERNAME_ARG).orEmpty(),
                message = backStackEntry.arguments?.getString(REVIEW_MESSAGE_ARG) ?: DEFAULT_REVIEW_MESSAGE,
                // Chưa đăng nhập được cho tới khi được duyệt, nên về Welcome chứ không sang màn đăng nhập
                onHome = { navController.popBackStack(Routes.WELCOME, inclusive = false) },
            )
        }

        composable(
            route = Routes.REGISTER_SUCCESS,
            arguments = listOf(navArgument(USERNAME_ARG) { type = NavType.StringType }),
        ) { backStackEntry ->
            RegisterSuccessScreen(
                username = backStackEntry.arguments?.getString(USERNAME_ARG).orEmpty(),
                onLogin = { username ->
                    navController.navigate(Routes.login(username)) {
                        // Back ở màn đăng nhập về Welcome, không quay lại màn thành công
                        popUpTo(Routes.REGISTER_SUCCESS) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onLoggedOut = {
                    navController.navigate(Routes.WELCOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
            )
        }
    }
}

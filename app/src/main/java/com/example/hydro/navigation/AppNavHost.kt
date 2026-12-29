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
import com.example.hydro.data.auth.UserSession
import com.example.hydro.data.ekyc.EkycSession
import com.example.hydro.data.push.LastUsername
import com.example.hydro.data.push.PushNavigation
import com.example.hydro.data.push.PushNotifications
import androidx.compose.ui.platform.LocalContext
import com.example.hydro.data.onboarding.DEFAULT_REVIEW_MESSAGE
import com.example.hydro.ui.components.BackendErrorDialog
import com.example.hydro.ui.confirminfo.ConfirmInfoScreen
import com.example.hydro.ui.facecapture.FaceCaptureScreen
import com.example.hydro.ui.firstpassword.FirstPasswordScreen
import com.example.hydro.ui.home.HomeScreen
import com.example.hydro.ui.idcapture.IdCaptureScreen
import com.example.hydro.ui.login.LOGIN_USERNAME_ARG
import com.example.hydro.ui.biometric.BiometricEnrollScreen
import com.example.hydro.ui.login.LoginScreen
import com.example.hydro.ui.openaccount.OpenAccountScreen
import com.example.hydro.ui.transfer.TransferScreen
import com.example.hydro.ui.transfer.TRANSFER_ACCOUNT_ARG
import com.example.hydro.ui.transfer.TRANSFER_AMOUNT_ARG
import com.example.hydro.ui.transfer.TRANSFER_NOTE_ARG
import com.example.hydro.ui.history.HISTORY_BALANCE_VISIBLE_ARG
import com.example.hydro.ui.history.HistoryScreen
import com.example.hydro.ui.qr.QrReceiveScreen
import com.example.hydro.ui.qr.QrScanScreen
import com.example.hydro.data.qr.VietQrData
import com.example.hydro.data.transfer.BalanceUpdates
import com.example.hydro.ui.newdevice.NewDeviceScreen
import com.example.hydro.ui.nfc.NfcScanScreen
import com.example.hydro.ui.onboarding.OnboardingScreen
import com.example.hydro.ui.otp.OtpScreen
import com.example.hydro.ui.otp.PHONE_ARG
import com.example.hydro.ui.register.REVIEW_MESSAGE_ARG
import com.example.hydro.ui.register.RegisterPendingScreen
import com.example.hydro.ui.register.RegisterScreen
import com.example.hydro.ui.register.RegisterSuccessScreen
import com.example.hydro.ui.register.USERNAME_ARG
import com.example.hydro.ui.vneid.VerifyMethodScreen
import com.example.hydro.ui.vneid.VneidFaceScreen
import com.example.hydro.ui.vneid.VneidQrScreen
import com.example.hydro.ui.vneid.VneidSentScreen
import com.example.hydro.ui.vneid.VneidSubmitScreen
import com.example.hydro.ui.vneidlink.VneidLinkScreen
import com.example.hydro.ui.welcome.WelcomeScreen
import com.example.hydro.ui.card.CARD_REF_ARG
import com.example.hydro.ui.card.CardDetailScreen
import com.example.hydro.ui.card.CardIssueScreen
import com.example.hydro.ui.card.CardListScreen
import com.example.hydro.ui.card.CardRepayScreen
import com.example.hydro.ui.loan.LOAN_ACCOUNT_ARG
import com.example.hydro.ui.loan.LoanDetailScreen
import com.example.hydro.ui.loan.LoanListScreen
import com.example.hydro.ui.loan.LoanOpenScreen
import com.example.hydro.ui.saving.DEPOSIT_ACCOUNT_ARG
import com.example.hydro.ui.saving.SavingDetailScreen
import com.example.hydro.ui.saving.SavingListScreen
import com.example.hydro.ui.saving.SavingOpenScreen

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
    const val VNEID_LINK = "vneid_link"
    const val FIRST_PASSWORD = "first_password"
    const val VERIFY_METHOD = "verify_method"
    const val VNEID_QR = "vneid_qr"
    const val VNEID_FACE = "vneid_face"
    const val VNEID_SUBMIT = "vneid_submit"
    const val VNEID_SENT = "vneid_sent"
    const val NEW_DEVICE = "new_device"
    const val BIOMETRIC_ENROLL = "biometric_enroll"
    const val OPEN_ACCOUNT = "open_account"
    /** Chuyển tiền; mở từ màn quét QR thì kèm người nhận, số tiền (khoá), nội dung. */
    const val TRANSFER = "transfer?$TRANSFER_ACCOUNT_ARG={$TRANSFER_ACCOUNT_ARG}" +
        "&$TRANSFER_AMOUNT_ARG={$TRANSFER_AMOUNT_ARG}&$TRANSFER_NOTE_ARG={$TRANSFER_NOTE_ARG}"
    const val HISTORY = "history?$HISTORY_BALANCE_VISIBLE_ARG={$HISTORY_BALANCE_VISIBLE_ARG}"
    const val QR_SCAN = "qr_scan"
    const val QR_RECEIVE = "qr_receive"
    const val CARDS = "cards"
    const val CARD_ISSUE = "card_issue"
    const val CARD_DETAIL = "card/{$CARD_REF_ARG}"
    const val CARD_REPAY = "card_repay/{$CARD_REF_ARG}"
    const val SAVINGS = "savings"
    const val SAVING_OPEN = "saving_open"
    const val SAVING_DETAIL = "saving/{$DEPOSIT_ACCOUNT_ARG}"
    const val LOANS = "loans"
    const val LOAN_OPEN = "loan_open"
    const val LOAN_DETAIL = "loan/{$LOAN_ACCOUNT_ARG}"

    fun cardDetail(cardRef: String) = "card/${Uri.encode(cardRef)}"
    fun cardRepay(cardRef: String) = "card_repay/${Uri.encode(cardRef)}"
    fun savingDetail(accountNumber: String) = "saving/${Uri.encode(accountNumber)}"
    fun loanDetail(accountNumber: String) = "loan/${Uri.encode(accountNumber)}"

    fun transfer(qr: VietQrData? = null): String {
        if (qr == null) return "transfer"
        return "transfer?$TRANSFER_ACCOUNT_ARG=${Uri.encode(qr.accountNumber)}" +
            "&$TRANSFER_AMOUNT_ARG=${qr.amount?.toString().orEmpty()}" +
            "&$TRANSFER_NOTE_ARG=${Uri.encode(qr.note.orEmpty())}"
    }

    fun history(balanceVisible: Boolean) = "history?$HISTORY_BALANCE_VISIBLE_ARG=$balanceVisible"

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
 * - Sau OTP chọn cách xác thực. Qua VNeID: Quét QR CCCD → Chụp khuôn mặt → Chọn tên đăng nhập → Đã gửi yêu cầu
 * (khách sang VNeID đồng ý, kết quả và mật khẩu tạm gửi qua email) → Welcome.
 * - Đăng nhập bằng mật khẩu tạm → Đặt mật khẩu mới → Màn chính.
 * - Đăng nhập (mật khẩu hoặc VNeID) trên máy khác máy đang dùng → Xác thực thiết bị mới (OTP email, khuôn mặt)
 * → Màn chính (mật khẩu tạm: → Đặt mật khẩu mới → Màn chính).
 * - Màn chính → Thẻ (danh sách) → Phát hành thẻ / Chi tiết thẻ → Trả nợ thẻ tín dụng.
 * - Màn chính → Tiết kiệm (danh sách sổ) → Mở sổ / Chi tiết sổ.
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

    // Khách bấm vào thông báo kết quả mở tài khoản: sang màn đăng nhập, điền sẵn tên đăng nhập đã chọn
    val pushScreen by PushNavigation.pending.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(pushScreen) {
        if (pushScreen == PushNotifications.SCREEN_LOGIN) {
            PushNavigation.consume()
            if (UserSession.currentUser == null) {
                navController.navigate(Routes.login(LastUsername.get(context))) {
                    popUpTo(Routes.WELCOME)
                }
            }
        } else if (pushScreen == PushNotifications.SCREEN_HOME) {
            // Biến động số dư: đã đăng nhập thì về màn chính (tải lại số dư); chưa thì ở màn hiện tại
            PushNavigation.consume()
            if (UserSession.currentUser != null) {
                BalanceUpdates.notifyChanged()
                if (navController.currentDestination?.route != Routes.HOME) {
                    navController.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } }
                }
            }
        } else if (pushScreen != null) {
            PushNavigation.consume()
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
                UserSession.clear()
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
                onVneidLinkRequired = { navController.navigate(Routes.VNEID_LINK) },
                onPasswordChangeRequired = { navController.navigate(Routes.FIRST_PASSWORD) },
                onDeviceVerificationRequired = { navController.navigate(Routes.NEW_DEVICE) },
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
                    navController.navigate(Routes.VERIFY_METHOD) {
                        // Xoá màn nhập thông tin và OTP khỏi lịch sử: đã xác thực thì không quay lại được nữa
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                },
                // Quay về đúng màn onboarding (an toàn cả khi bấm nút Back hai lần liền)
                onBack = { navController.popBackStack(Routes.ONBOARDING, inclusive = false) },
            )
        }

        composable(Routes.VERIFY_METHOD) {
            VerifyMethodScreen(
                onChooseNfc = { navController.navigate(Routes.ID_CAPTURE) },
                onChooseVneid = { navController.navigate(Routes.VNEID_QR) },
            )
        }

        composable(Routes.VNEID_QR) {
            VneidQrScreen(
                onConfirmed = { navController.navigate(Routes.VNEID_FACE) },
                onClose = { navController.popBackStack(Routes.VERIFY_METHOD, inclusive = false) },
            )
        }

        composable(Routes.VNEID_FACE) {
            VneidFaceScreen(
                onCompleted = { navController.navigate(Routes.VNEID_SUBMIT) },
                onBack = { navController.popBackStack(Routes.VNEID_QR, inclusive = false) },
            )
        }

        composable(Routes.VNEID_SUBMIT) {
            VneidSubmitScreen(
                onSubmitted = {
                    navController.navigate(Routes.VNEID_SENT) {
                        // Đã gửi yêu cầu sang VNeID: không quay lại các bước trước được nữa
                        popUpTo(Routes.VERIFY_METHOD) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.VNEID_SENT) {
            VneidSentScreen(
                onHome = { navController.popBackStack(Routes.WELCOME, inclusive = false) },
                onLogin = { username ->
                    navController.navigate(Routes.login(username)) {
                        popUpTo(Routes.WELCOME)
                    }
                },
            )
        }

        composable(Routes.NEW_DEVICE) {
            NewDeviceScreen(
                onLoggedIn = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
                onPasswordChangeRequired = {
                    navController.navigate(Routes.FIRST_PASSWORD) {
                        // Máy đã xác thực xong: Back ở màn đổi mật khẩu về màn đăng nhập, không quay lại đây
                        popUpTo(Routes.NEW_DEVICE) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.FIRST_PASSWORD) {
            FirstPasswordScreen(
                onCompleted = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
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

        composable(Routes.VNEID_LINK) {
            VneidLinkScreen(
                onLinked = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
                onDeviceVerificationRequired = {
                    navController.navigate(Routes.NEW_DEVICE) {
                        // Đã liên kết xong: Back ở màn xác thực thiết bị về màn đăng nhập
                        popUpTo(Routes.VNEID_LINK) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onLoggedOut = {
                    navController.navigate(Routes.WELCOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
                onEnableBiometric = { navController.navigate(Routes.BIOMETRIC_ENROLL) },
                onOpenAccount = { navController.navigate(Routes.OPEN_ACCOUNT) },
                onTransfer = { navController.navigate(Routes.transfer()) },
                onHistory = { visible -> navController.navigate(Routes.history(visible)) },
                onScanQr = { navController.navigate(Routes.QR_SCAN) },
                onReceiveQr = { navController.navigate(Routes.QR_RECEIVE) },
                onCards = { navController.navigate(Routes.CARDS) },
                onSavings = { navController.navigate(Routes.SAVINGS) },
                onLoans = { navController.navigate(Routes.LOANS) },
            )
        }

        composable(
            route = Routes.TRANSFER,
            arguments = listOf(
                navArgument(TRANSFER_ACCOUNT_ARG) { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument(TRANSFER_AMOUNT_ARG) { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument(TRANSFER_NOTE_ARG) { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) {
            TransferScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.HISTORY,
            arguments = listOf(navArgument(HISTORY_BALANCE_VISIBLE_ARG) { type = NavType.BoolType; defaultValue = false }),
        ) {
            HistoryScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.QR_SCAN) {
            QrScanScreen(
                // Thay màn quét bằng màn chuyển tiền: Back từ chuyển tiền về màn chính
                onScanned = { qr ->
                    navController.navigate(Routes.transfer(qr)) {
                        popUpTo(Routes.QR_SCAN) { inclusive = true }
                    }
                },
                onReceive = { navController.navigate(Routes.QR_RECEIVE) },
                onClose = { navController.popBackStack() },
            )
        }

        composable(Routes.QR_RECEIVE) {
            QrReceiveScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.OPEN_ACCOUNT) {
            OpenAccountScreen(
                onDone = {
                    // Mở lại màn chính để tải danh sách tài khoản mới
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        // ---------- Thẻ ----------
        composable(Routes.CARDS) {
            CardListScreen(
                onCard = { ref -> navController.navigate(Routes.cardDetail(ref)) },
                onIssue = { navController.navigate(Routes.CARD_ISSUE) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.CARD_ISSUE) {
            // Danh sách thẻ tự tải lại khi hiện lên
            CardIssueScreen(onDone = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.CARD_DETAIL,
            arguments = listOf(navArgument(CARD_REF_ARG) { type = NavType.StringType }),
        ) {
            CardDetailScreen(
                onRepay = { ref -> navController.navigate(Routes.cardRepay(ref)) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.CARD_REPAY,
            arguments = listOf(navArgument(CARD_REF_ARG) { type = NavType.StringType }),
        ) { entry ->
            val cardRef = entry.arguments?.getString(CARD_REF_ARG).orEmpty()
            CardRepayScreen(
                onDone = {
                    // Mở lại chi tiết thẻ để thấy dư nợ mới
                    navController.navigate(Routes.cardDetail(cardRef)) {
                        popUpTo(Routes.CARD_DETAIL) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        // ---------- Tiết kiệm ----------
        composable(Routes.SAVINGS) {
            SavingListScreen(
                onDeposit = { number -> navController.navigate(Routes.savingDetail(number)) },
                onOpen = { navController.navigate(Routes.SAVING_OPEN) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SAVING_OPEN) {
            SavingOpenScreen(onDone = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.SAVING_DETAIL,
            arguments = listOf(navArgument(DEPOSIT_ACCOUNT_ARG) { type = NavType.StringType }),
        ) {
            SavingDetailScreen(onDone = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }

        // ---------- Vay ----------
        composable(Routes.LOANS) {
            LoanListScreen(
                onLoan = { number -> navController.navigate(Routes.loanDetail(number)) },
                onOpen = { navController.navigate(Routes.LOAN_OPEN) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.LOAN_OPEN) {
            LoanOpenScreen(onDone = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.LOAN_DETAIL,
            arguments = listOf(navArgument(LOAN_ACCOUNT_ARG) { type = NavType.StringType }),
        ) {
            LoanDetailScreen(onDone = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }

        composable(Routes.BIOMETRIC_ENROLL) {
            BiometricEnrollScreen(
                onDone = {
                    // Mở lại màn chính để tải lại trạng thái vân tay
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }
    }
}

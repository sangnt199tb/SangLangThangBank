package com.example.hydro.ui.login

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.R
import com.example.hydro.ui.components.findFragmentActivity
import com.example.hydro.ui.components.scanFingerprint
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.components.PasswordField
import com.example.hydro.ui.theme.HydroTheme
import kotlinx.coroutines.launch

private val FieldShape = RoundedCornerShape(12.dp)

/**
 * Màn đăng nhập: tên đăng nhập và mật khẩu.
 * [onLoggedIn] được gọi khi đăng nhập thành công, [onRegister] khi bấm "Đăng ký ngay".
 */
@Composable
fun LoginScreen(
    onLoggedIn: () -> Unit,
    onVneidLinkRequired: () -> Unit,
    onRegister: () -> Unit,
    onPasswordChangeRequired: () -> Unit,
    onDeviceVerificationRequired: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = viewModel(),
) {
    val state = viewModel.uiState
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val context = LocalContext.current

    LaunchedEffect(state.isLoggedIn) {
        if (state.isLoggedIn) {
            onLoggedIn()
            viewModel.onLoggedInHandled()
        }
    }

    LaunchedEffect(state.needsPasswordChange) {
        if (state.needsPasswordChange) {
            onPasswordChangeRequired()
            viewModel.onPasswordChangeHandled()
        }
    }

    LaunchedEffect(state.needsDeviceVerification) {
        if (state.needsDeviceVerification) {
            onDeviceVerificationRequired()
            viewModel.onDeviceVerificationHandled()
        }
    }

    LaunchedEffect(state.needsVneidLink) {
        if (state.needsVneidLink) {
            onVneidLinkRequired()
            viewModel.onVneidLinkHandled()
        }
    }

    // Có challenge: mở hộp quét vân tay của Android (cần FragmentActivity)
    LaunchedEffect(state.fingerprintRequest) {
        val request = state.fingerprintRequest ?: return@LaunchedEffect
        val activity = context.findFragmentActivity() ?: return@LaunchedEffect
        viewModel.onFingerprintResult(
            activity.scanFingerprint(
                title = "Đăng nhập HUST Bank",
                subtitle = "Đặt ngón tay đã đăng ký lên cảm biến",
                signature = request.signature,
            ),
        )
    }

    // Mở trang VNeID bằng Custom Tab: khách thấy địa chỉ thật của VNeID, app không đọc được mật khẩu khách gõ
    LaunchedEffect(state.vneidUrl) {
        val url = state.vneidUrl ?: return@LaunchedEffect
        try {
            CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))
            viewModel.onVneidOpened()
        } catch (e: ActivityNotFoundException) {
            viewModel.onVneidUnavailable()
        }
    }

    LoginContent(
        state = state,
        onUsernameChange = viewModel::onUsernameChange,
        onPasswordChange = viewModel::onPasswordChange,
        onLogin = viewModel::login,
        onLoginWithVneid = viewModel::loginWithVneid,
        onLoginWithFingerprint = viewModel::loginWithFingerprint,
        onForgotPassword = {
            // TODO: làm màn quên mật khẩu khi có API của BE
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Chức năng quên mật khẩu đang được phát triển")
            }
        },
        onRegister = onRegister,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** Phần giao diện chỉ hiển thị theo [state], không chứa logic: dễ xem trước (Preview). */
@Composable
private fun LoginContent(
    state: LoginUiState,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit,
    onLoginWithVneid: () -> Unit,
    onLoginWithFingerprint: () -> Unit,
    onForgotPassword: () -> Unit,
    onRegister: () -> Unit,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val enabled = !state.isSubmitting

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding() // chừa chỗ cho bàn phím, tránh che ô nhập
                .verticalScroll(rememberScrollState()),
        ) {
            BrandHeader(
                title = "Đăng nhập",
                subtitle = "Chào mừng bạn quay lại HUST Bank.",
                onBack = onBack,
            )

            Column(
                modifier = Modifier
                    .offset(y = -BrandHeaderOverlap)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = state.username,
                            onValueChange = onUsernameChange,
                            label = { Text("Tên đăng nhập") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_person), contentDescription = null) },
                            isError = state.usernameError != null,
                            supportingText = state.usernameError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Next,
                            ),
                            singleLine = true,
                            enabled = enabled,
                            shape = FieldShape,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        PasswordField(
                            value = state.password,
                            onValueChange = onPasswordChange,
                            label = "Mật khẩu",
                            error = state.passwordError,
                            imeAction = ImeAction.Done,
                            keyboardActions = KeyboardActions(onDone = { onLogin() }),
                            enabled = enabled,
                        )

                        TextButton(
                            onClick = onForgotPassword,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text("Quên mật khẩu?")
                        }

                        if (state.errorMessage != null) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.errorContainer, FieldShape)
                                    .padding(12.dp),
                            )
                        }

                        Button(
                            onClick = onLogin,
                            enabled = enabled,
                            shape = FieldShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            if (state.isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text("Đăng nhập", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Text(
                            text = "hoặc",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        state.fingerprintUsername?.let { fingerprintUser ->
                            OutlinedButton(
                                onClick = onLoginWithFingerprint,
                                enabled = enabled,
                                shape = FieldShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_fingerprint),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = "Vân tay ($fingerprintUser)",
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onLoginWithVneid,
                            enabled = enabled,
                            shape = FieldShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text("Đăng nhập bằng VNeID", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Bạn chưa có tài khoản?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onRegister) {
                        Text("Đăng ký ngay", fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.navigationBarsPadding())
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun LoginPreview() {
    HydroTheme {
        LoginContent(
            state = LoginUiState(
                username = "hustbank",
                errorMessage = "Tên đăng nhập hoặc mật khẩu không đúng.",
            ),
            onUsernameChange = {},
            onPasswordChange = {},
            onLogin = {},
            onLoginWithVneid = {},
            onLoginWithFingerprint = {},
            onForgotPassword = {},
            onRegister = {},
            onBack = {},
            snackbarHostState = remember { SnackbarHostState() },
        )
    }
}

package com.example.hydro.ui.firstpassword

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hydro.R
import com.example.hydro.ui.components.BrandHeader
import com.example.hydro.ui.components.BrandHeaderOverlap
import com.example.hydro.ui.components.PasswordField
import com.example.hydro.ui.register.CredentialValidator
import com.example.hydro.ui.register.PasswordRule
import com.example.hydro.ui.theme.HydroTheme
import com.example.hydro.ui.vneid.VneidCard
import com.example.hydro.ui.vneid.VneidError
import com.example.hydro.ui.vneid.VneidPrimaryButton

/** Đăng nhập bằng mật khẩu tạm: đặt mật khẩu mới rồi vào thẳng màn chính. */
@Composable
fun FirstPasswordScreen(
    onCompleted: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FirstPasswordViewModel = viewModel(),
) {
    val state = viewModel.uiState
    LaunchedEffect(state.isDone) {
        if (state.isDone) {
            onCompleted()
            viewModel.onDoneHandled()
        }
    }
    FirstPasswordContent(
        state = state,
        onPasswordChange = viewModel::onPasswordChange,
        onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
        onSubmit = viewModel::submit,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
private fun FirstPasswordContent(
    state: FirstPasswordUiState,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !state.isSubmitting
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader(
            title = "Đặt mật khẩu mới",
            subtitle = "Bạn đang dùng mật khẩu tạm. Hãy đặt mật khẩu của riêng bạn để tiếp tục.",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .offset(y = -BrandHeaderOverlap)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            VneidCard {
                if (state.username.isNotEmpty()) {
                    Text("Tên đăng nhập: ${state.username}", style = MaterialTheme.typography.bodyMedium)
                }
                PasswordField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = "Mật khẩu mới",
                    error = state.passwordError,
                    imeAction = ImeAction.Next,
                    enabled = enabled,
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    PasswordRule.entries.forEach { rule ->
                        RuleRow(rule.label, CredentialValidator.isRuleMet(rule, state.password, state.username))
                    }
                }
                PasswordField(
                    value = state.confirmPassword,
                    onValueChange = onConfirmPasswordChange,
                    label = "Nhập lại mật khẩu mới",
                    error = state.confirmPasswordError,
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                    enabled = enabled,
                )
                VneidError(state.errorMessage)
                VneidPrimaryButton(text = "Đổi mật khẩu và đăng nhập", onClick = onSubmit,
                    isLoading = state.isSubmitting)
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun RuleRow(label: String, met: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (met) {
            Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, tint = colors.primary,
                modifier = Modifier.size(16.dp))
        } else {
            Box(Modifier.size(16.dp).border(1.5.dp, colors.outline, CircleShape))
        }
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall,
            color = if (met) colors.onSurface else colors.onSurfaceVariant)
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun FirstPasswordPreview() {
    HydroTheme {
        FirstPasswordContent(FirstPasswordUiState(username = "0912345678", password = "Abc@1"), {}, {}, {}, {})
    }
}

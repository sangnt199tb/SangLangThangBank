package com.example.hydro.ui.nfc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

private val FieldShape = RoundedCornerShape(12.dp)

/**
 * Thẻ nhập thông tin mở chip: số CCCD, ngày sinh, ngày hết hạn.
 * Tự điền sẵn từ kết quả OCR ảnh CCCD (API 6), khách xem lại và sửa nếu OCR đọc sai.
 */
@Composable
internal fun ChipKeyCard(
    state: NfcScanUiState,
    enabled: Boolean,
    onIdNumberChange: (String) -> Unit,
    onDateOfBirthChange: (String) -> Unit,
    onExpiryDateChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            Text(
                text = "Thông tin mở chip",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Nhập đúng như in trên CCCD. Chip chỉ cho đọc khi thông tin khớp với thẻ.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            KeyField(
                value = state.idNumber,
                onValueChange = onIdNumberChange,
                label = "Số CCCD",
                placeholder = "12 chữ số",
                error = state.idNumberError,
                enabled = enabled,
                imeAction = ImeAction.Next,
            )
            KeyField(
                value = state.dateOfBirth,
                onValueChange = onDateOfBirthChange,
                label = "Ngày sinh",
                placeholder = "dd/mm/yyyy",
                error = state.dateOfBirthError,
                enabled = enabled,
                imeAction = ImeAction.Next,
                visualTransformation = DateVisualTransformation,
            )
            KeyField(
                value = state.expiryDate,
                onValueChange = onExpiryDateChange,
                label = "Ngày hết hạn",
                placeholder = "dd/mm/yyyy",
                hint = "Dòng \"Có giá trị đến\" trên thẻ",
                error = state.expiryDateError,
                enabled = enabled,
                imeAction = ImeAction.Done,
                visualTransformation = DateVisualTransformation,
            )
        }
    }
}

@Composable
private fun KeyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    error: String?,
    enabled: Boolean,
    imeAction: ImeAction,
    hint: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        visualTransformation = visualTransformation,
        singleLine = true,
        enabled = enabled,
        shape = FieldShape,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Ô ngày chỉ lưu 8 chữ số ("15051995") nhưng hiện có dấu "/" ("15/05/1995").
 * [OffsetMapping] đổi vị trí con trỏ giữa hai dạng: sau chữ số thứ 2 và thứ 4 có thêm một dấu "/".
 */
private object DateVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)

            override fun transformedToOriginal(offset: Int): Int =
                (offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)).coerceIn(0, digits.length)
        }
        return TransformedText(AnnotatedString(ChipKeyValidator.formatDateInput(digits)), mapping)
    }
}

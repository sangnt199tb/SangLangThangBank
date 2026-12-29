package com.example.hydro.ui.components

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Thư mục cache chứa PDF tạm (khai trong res/xml/file_paths.xml để chia sẻ được). */
private const val PDF_DIR = "docs"
/** Ảnh trang vẽ rộng tối đa (px): đủ nét khi phóng to 2 lần trên máy thường, không tốn quá nhiều bộ nhớ. */
private const val MAX_RENDER_WIDTH = 1800
private val ZOOM_LEVELS = listOf(1f, 1.5f, 2f)

/**
 * Xem tệp PDF toàn màn hình (điều khoản, hợp đồng mở tài khoản), dùng PdfRenderer có sẵn của Android.
 * Đặc tả: docs/design/hop-dong-mo-tai-khoan.md (repo ebank-system).
 *
 * - [acceptLabel] khác null: hiện nút đồng ý ở dưới. [requireReadToEnd] = true thì nút chỉ bấm được sau khi khách đã
 *   kéo tới trang cuối.
 * - [allowShare]: nút chia sẻ tệp (gửi qua ứng dụng khác).
 * - [allowSave]: nút lưu tệp vào thư mục Download/HUST Bank của điện thoại (Android 10 trở lên; máy cũ hơn mở hộp chia
 *   sẻ để khách tự chọn nơi lưu).
 */
@Composable
fun PdfViewerDialog(
    title: String,
    pdf: ByteArray,
    fileName: String,
    onDismiss: () -> Unit,
    acceptLabel: String? = null,
    requireReadToEnd: Boolean = true,
    onAccept: () -> Unit = {},
    allowShare: Boolean = false,
    allowSave: Boolean = false,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            PdfViewerContent(title, pdf, fileName, onDismiss, acceptLabel, requireReadToEnd, onAccept, allowShare,
                allowSave)
        }
    }
}

@Composable
private fun PdfViewerContent(
    title: String,
    pdf: ByteArray,
    fileName: String,
    onDismiss: () -> Unit,
    acceptLabel: String?,
    requireReadToEnd: Boolean,
    onAccept: () -> Unit,
    allowShare: Boolean,
    allowSave: Boolean,
) {
    val context = LocalContext.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val renderWidth = with(LocalDensity.current) { (screenWidthDp.dp.toPx() * 2).toInt() }
        .coerceAtMost(MAX_RENDER_WIDTH)

    // null: đang vẽ; danh sách rỗng: không đọc được tệp
    val pages by produceState<List<ImageBitmap>?>(initialValue = null, pdf) {
        value = withContext(Dispatchers.IO) { runCatching { renderPages(context, pdf, fileName, renderWidth) } }
            .getOrDefault(emptyList())
    }
    var zoomIndex by rememberSaveable { mutableStateOf(0) }
    var reachedEnd by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val loaded = pages

    LaunchedEffect(loaded) {
        if (loaded.isNullOrEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { last -> if (last == loaded.size - 1) reachedEnd = true }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            TextButton(onClick = onDismiss) { Text("Đóng") }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { zoomIndex = (zoomIndex + 1) % ZOOM_LEVELS.size }) {
                Text("${(ZOOM_LEVELS[zoomIndex] * 100).toInt()}%")
            }
            if (allowSave) {
                TextButton(onClick = { savePdf(context, fileName, title) }) { Text("Lưu") }
            }
            if (allowShare) {
                TextButton(onClick = { sharePdf(context, fileName, title) }) { Text("Chia sẻ") }
            }
        }
        HorizontalDivider()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loaded == null -> CircularProgressIndicator()
                loaded.isEmpty() -> Text(
                    text = "Không mở được tệp. Vui lòng thử lại.",
                    color = MaterialTheme.colorScheme.error,
                )
                else -> {
                    val pageWidth = (screenWidthDp * ZOOM_LEVELS[zoomIndex]).dp
                    // Phóng to: trang rộng hơn màn hình, kéo ngang để xem
                    Box(modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.width(pageWidth).fillMaxSize().padding(vertical = 8.dp),
                        ) {
                            itemsIndexed(loaded) { index, page ->
                                Image(
                                    bitmap = page,
                                    contentDescription = "Trang ${index + 1}/${loaded.size}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (acceptLabel != null) {
            HorizontalDivider()
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                val canAccept = !loaded.isNullOrEmpty() && (!requireReadToEnd || reachedEnd)
                if (requireReadToEnd && !reachedEnd) {
                    Text(
                        text = "Vui lòng đọc đến trang cuối để đồng ý.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = onAccept,
                    enabled = canAccept,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(acceptLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Ghi tệp vào cache rồi vẽ từng trang thành ảnh nền trắng, rộng [width] px. */
private fun renderPages(context: Context, pdf: ByteArray, fileName: String, width: Int): List<ImageBitmap> {
    val file = pdfFile(context, fileName).apply { writeBytes(pdf) }
    val pages = mutableListOf<ImageBitmap>()
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            for (index in 0 until renderer.pageCount) {
                renderer.openPage(index).use { page ->
                    val height = (width.toLong() * page.height / page.width).toInt()
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pages += bitmap.asImageBitmap()
                }
            }
        }
    }
    return pages
}

private fun pdfFile(context: Context, fileName: String): File =
    File(File(context.cacheDir, PDF_DIR).apply { mkdirs() }, fileName)

/**
 * Lưu tệp (đã ghi vào cache khi mở xem) vào Download/HUST Bank qua MediaStore: không cần xin quyền bộ nhớ.
 * Android 9 trở xuống cần quyền ghi bộ nhớ ngoài, nên mở hộp chia sẻ để khách tự lưu.
 */
private fun savePdf(context: Context, fileName: String, title: String) {
    val file = pdfFile(context, fileName)
    if (!file.exists()) return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        sharePdf(context, fileName, title)
        return
    }
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/HUST Bank")
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
    val ok = uri != null && try {
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } != null
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        false
    }
    Toast.makeText(
        context,
        if (ok) "Đã lưu vào Download/HUST Bank/$fileName" else "Không lưu được tệp. Bạn thử dùng Chia sẻ.",
        Toast.LENGTH_LONG,
    ).show()
}

/** Mở hộp chọn ứng dụng để lưu hoặc gửi tệp (tệp đã được ghi khi mở xem). */
private fun sharePdf(context: Context, fileName: String, title: String) {
    val file = pdfFile(context, fileName)
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

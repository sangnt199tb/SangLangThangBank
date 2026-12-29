package com.example.hydro.data.qr

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

/** Vẽ, lưu, chia sẻ ảnh mã QR nhận tiền (docs/design/lich-su-va-qr.md mục 2). */
object QrImages {

    private const val SHARE_DIR = "qr"
    private const val SHARE_FILE = "hustbank-qr.png"

    /** Ảnh QR vuông [size] px, nền trắng, viền 1 ô. */
    fun qrBitmap(text: String, size: Int): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size) { i -> if (matrix[i % size, i / size]) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Ảnh để lưu / gửi: chữ "HUST Bank", mã QR, các dòng thông tin bên dưới (tên, số tài khoản, số tiền...). */
    fun cardBitmap(qr: Bitmap, lines: List<String>): Bitmap {
        val padding = 48
        val titleSize = 56f
        val lineSize = 40f
        val lineGap = 16
        val width = qr.width + padding * 2
        val height = padding + titleSize.toInt() + padding / 2 + qr.height + padding / 2 +
            lines.size * (lineSize.toInt() + lineGap) + padding
        val card = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(card)
        canvas.drawColor(Color.WHITE)
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0xE1, 0x1B, 0x22)
            textSize = titleSize
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        var y = padding + titleSize
        canvas.drawText("HUST Bank", width / 2f, y, title)
        y += padding / 2
        canvas.drawBitmap(qr, padding.toFloat(), y, null)
        y += qr.height + padding / 2
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0x1C, 0x1B, 0x1F)
            textSize = lineSize
            textAlign = Paint.Align.CENTER
        }
        lines.forEachIndexed { index, line ->
            text.typeface = if (index == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            y += lineSize
            canvas.drawText(line, width / 2f, y, text)
            y += lineGap
        }
        return card
    }

    /**
     * Lưu vào thư viện ảnh (Pictures/HUST Bank). Android 10 trở lên không cần xin quyền.
     * @return false: máy Android 9 trở xuống (dùng "Chia sẻ") hoặc lưu lỗi
     */
    fun saveToGallery(context: Context, bitmap: Bitmap, name: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/HUST Bank")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    /** Mở hộp chọn ứng dụng để gửi ảnh (Zalo, Messenger...). Ảnh tạm nằm trong cache, ghi đè mỗi lần. */
    fun share(context: Context, bitmap: Bitmap) {
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val file = File(dir, SHARE_FILE)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Gửi mã QR nhận tiền").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

package com.ktuongfx.app

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Bắt lỗi làm văng app, lưu stack trace vào file; lần mở sau hiện hộp thoại để đọc/sao chép.
 * Dùng tạm khi debug, xong việc có thể gỡ 2 chỗ gọi (KTuongApplication + MainActivity).
 */
object CrashReport {
    private fun file(context: Context) = File(context.applicationContext.filesDir, "last_crash.txt")

    /** Gọi trong Application.onCreate(). */
    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val text = "Thread: ${thread.name}\n${sw}"
                file(app).writeText(text.take(6000))
            } catch (e: Throwable) {
                // Không để việc ghi log làm hỏng việc thoát app.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? =
        try { file(context).takeIf { it.exists() }?.readText() } catch (e: Throwable) { null }

    fun clear(context: Context) {
        try { file(context).delete() } catch (e: Throwable) { }
    }
}

/** Đặt trong setContent { }: có lỗi lần trước thì hiện lên. */
@Composable
fun CrashReportDialog() {
    val context = LocalContext.current
    var text by remember { mutableStateOf(CrashReport.read(context)) }
    val t = text ?: return
    AlertDialog(
        onDismissRequest = { CrashReport.clear(context); text = null },
        title = { Text("Lần trước app bị văng") },
        text = {
            SelectionContainer {
                Text(
                    t,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("crash", t))
                Toast.makeText(context, "Đã sao chép", Toast.LENGTH_SHORT).show()
            }) { Text("Sao chép") }
        },
        dismissButton = {
            TextButton(onClick = { CrashReport.clear(context); text = null }) { Text("Đóng") }
        }
    )
}

package io.github.emadqi.familytracker.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

/**
 * حفظ ملف التصدير. الملف يطلع من التطبيق بس لما المستخدم يطلب (التنزيلات أو المشاركة)، وما يروح لأي سيرفر منّا.
 */
object Export {
    private const val TAG = "Export"
    const val MIME = "application/json"

    /** يحفظ في مجلد التنزيلات (أندرويد 10 وأحدث، بدون صلاحية) ويقرأ الملف ويتأكد. يرجّع false لو ما انحفظ. */
    fun saveToDownloads(context: Context, name: String, text: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = try { resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) } catch (e: Exception) { Log.e(TAG, "insert", e); null } ?: return false
        return try {
            val bytes = text.toByteArray(Charsets.UTF_8)
            resolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
            val back = resolver.openInputStream(uri)!!.use { it.readBytes() }
            if (!back.contentEquals(bytes)) throw IllegalStateException("الملف المحفوظ يختلف")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            Log.e(TAG, "تعذّر الحفظ في التنزيلات", e)
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            false
        }
    }

    /** قائمة المشاركة في أندرويد (يختار المستخدم وين يرسله). الملف في مجلد مؤقت داخل التطبيق. */
    fun share(context: Context, name: String, text: String): Boolean = try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // ما نخلي نسخ قديمة
        val f = File(dir, name)
        f.writeText(text, Charsets.UTF_8)
        if (f.readText(Charsets.UTF_8) != text) throw IllegalStateException("الملف المؤقت يختلف")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "مشاركة ملف البيانات").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        Log.e(TAG, "تعذّرت المشاركة", e)
        false
    }
}

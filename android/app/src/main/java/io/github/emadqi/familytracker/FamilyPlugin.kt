package io.github.emadqi.familytracker

import android.content.ContentValues
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** أشياء صغيرة تحتاجها الواجهة من أندرويد: النسخة الفورية من الحفظ، والحفظ في «التنزيلات»، ولون النافذة. */
@CapacitorPlugin(name = "Family")
class FamilyPlugin : Plugin() {
    private companion object {
        val MIRROR_LOCK = Any()
        // mine = بياناتك، demo = العائلة التجريبية (أسماء ثابتة بس، عشان ما ينكتب ملف برا مجلد التطبيق)
        val NAMES = setOf("mine", "demo")
    }

    private fun mirrorFile(name: String) = File(context.filesDir, "save-mirror-$name.json")

    /** نسخة فورية من البيانات في ملف خاص بالتطبيق (localStorage يكتب على القرص متأخر).
     *  السطر الأول وقت الحفظ، والباقي البيانات. json فاضي = البيانات انمسحت. */
    @PluginMethod
    fun mirrorSave(call: PluginCall) {
        val name = call.getString("name")
        if (name == null || name !in NAMES) return call.reject("bad name")
        val json = call.getString("json") ?: return call.reject("json missing")
        val t = call.getLong("t") ?: System.currentTimeMillis()
        try {
            synchronized(MIRROR_LOCK) {
                val tmp = File(context.filesDir, "save-mirror-$name.tmp")
                FileOutputStream(tmp).use { out ->
                    out.write("$t\n".toByteArray())
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.fd.sync()
                }
                if (!tmp.renameTo(mirrorFile(name))) throw IOException("rename failed")
            }
            call.resolve()
        } catch (e: Exception) {
            call.reject("mirror failed", e)
        }
    }

    @PluginMethod
    fun mirrorLoad(call: PluginCall) {
        val ret = JSObject()
        val name = call.getString("name")
        if (name != null && name in NAMES) {
            try {
                val f = mirrorFile(name)
                if (f.exists()) {
                    val text = f.readText(Charsets.UTF_8)
                    val nl = text.indexOf('\n')
                    if (nl > 0) {
                        ret.put("t", text.substring(0, nl).toLong())
                        ret.put("json", text.substring(nl + 1))
                    }
                }
            } catch (e: Exception) { /* ملف تالف: نتجاهله */ }
        }
        call.resolve(ret)
    }

    /** يحفظ ملف نصي في مجلد «التنزيلات» بدون أي إذن (أندرويد 10 وأعلى). */
    @PluginMethod
    fun saveToDownloads(call: PluginCall) {
        val name = call.getString("name")
        val text = call.getString("text")
        if (name == null || text == null) return call.reject("name/text missing")
        // قبل أندرويد 10 يحتاج إذن تخزين، فالواجهة تستخدم المشاركة بداله
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return call.reject("unsupported", "UNSUPPORTED")
        // اسم الملف بس، بدون مجلدات
        val safeName = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120)

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, call.getString("mime") ?: "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        } catch (e: Exception) {
            return call.reject("insert failed", e)
        } ?: return call.reject("insert failed")

        try {
            resolver.openOutputStream(uri)!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            call.resolve()
        } catch (e: Exception) {
            // ما نترك ملف ناقص
            resolver.delete(uri, null, null)
            call.reject("write failed", e)
        }
    }

    /** لون النافذة ورا الصفحة: يبان تحت شريط الحالة (WebView قديم) ومع فتح الكيبورد. */
    @PluginMethod
    fun setWindowColor(call: PluginCall) {
        val color = try {
            Color.parseColor(call.getString("color"))
        } catch (e: Exception) {
            return call.reject("bad color", e)
        }
        activity.runOnUiThread {
            windowColor = color
            applyWindowColor()
            call.resolve()
        }
    }

    private var windowColor: Int? = null

    private fun applyWindowColor() {
        windowColor?.let { activity.window.decorView.setBackgroundColor(it) }
    }

    override fun handleOnConfigurationChanged(newConfig: Configuration?) {
        super.handleOnConfigurationChanged(newConfig)
        // SystemBars يرجّع لون الثيم مع كل تغيير (مثل الليلي)، فنحط لوننا بعده
        val decor = activity.window.decorView
        decor.post { decor.post { applyWindowColor() } }
    }
}

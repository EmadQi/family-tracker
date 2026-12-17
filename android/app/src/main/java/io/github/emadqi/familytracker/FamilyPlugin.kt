package io.github.emadqi.familytracker

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.getcapacitor.JSObject
import com.getcapacitor.PermissionState
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** أشياء صغيرة تحتاجها الواجهة من أندرويد: النسخة الفورية من الحفظ، والحفظ في «التنزيلات»، ولون النافذة، والتذكير. */
@CapacitorPlugin(
    name = "Family",
    permissions = [Permission(strings = [Manifest.permission.POST_NOTIFICATIONS], alias = "notify")]
)
class FamilyPlugin : Plugin() {
    private companion object {
        val MIRROR_LOCK = Any()
        // mine = بياناتك، demo = العائلة التجريبية (أسماء ثابتة بس، عشان ما ينكتب ملف برا مجلد التطبيق)
        val NAMES = setOf("mine", "demo")
    }

    override fun load() {
        Reminders.createChannel(context)
        // تحديث التطبيق أو أول فتح بعده: نتأكد إن منبّه التذكير محطوط
        Reminders.run(context)
        opened(activity.intent)
    }

    override fun handleOnNewIntent(intent: Intent) {
        super.handleOnNewIntent(intent)
        opened(intent)
    }

    /** ضغط على تنبيه التذكير: الواجهة تفتح تسجيل اليوم. ما فيه بيانات في الطلب، فأي تطبيق يفتحه ما يضر. */
    private fun opened(intent: Intent?) {
        if (intent?.action != Reminders.ACTION_OPEN) return
        // فتح من «التطبيقات الأخيرة» يعيد نفس الطلب القديم
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.action = Intent.ACTION_MAIN
        notifyListeners("openToday", JSObject(), true)
    }

    /* ---------- التذكير ---------- */

    @PluginMethod
    fun getReminders(call: PluginCall) = call.resolve(JSObject(Reminders.toJson(context).toString()))

    /** أي مفتاح ناقص يبقى مثل ما هو: on و times و days من الإعدادات، و filled (الأيام المعبّاة) بعد كل حفظ */
    @PluginMethod
    fun setReminders(call: PluginCall) {
        try {
            Reminders.update(
                context,
                if (call.data.has("on")) call.getBoolean("on") else null,
                call.getArray("times")?.toList<String>(),
                call.getArray("days")?.toList<Int>(),
                call.getArray("filled")?.toList<String>(),
            )
            call.resolve(JSObject(Reminders.toJson(context).toString()))
        } catch (e: Exception) {
            call.reject("reminders failed", e)
        }
    }

    /** يطلب إذن التنبيهات. لو المستخدم رفض من قبل، أندرويد ما يعرض الطلب، فنفتح إعدادات تنبيهات التطبيق. */
    @PluginMethod
    fun enableNotifications(call: PluginCall) {
        val prefs = context.getSharedPreferences("reminders", 0)
        val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            getPermissionState("notify") != PermissionState.GRANTED &&
            (!prefs.getBoolean("asked", false) || activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
        if (canAsk) {
            prefs.edit().putBoolean("asked", true).apply()
            return requestPermissionForAlias("notify", call, "notifyAsked")
        }
        if (!Reminders.enabled(context)) openNotificationSettings()
        call.resolve(JSObject().put("enabled", Reminders.enabled(context)))
    }

    @PermissionCallback
    private fun notifyAsked(call: PluginCall) = call.resolve(JSObject().put("enabled", Reminders.enabled(context)))

    private fun openNotificationSettings() {
        activity.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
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

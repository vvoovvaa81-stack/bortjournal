package kz.bortjournal

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import org.json.JSONObject

/** Читает пробег, который магнитола (приложение «Борткомпьютер») пишет в файл на Google Диске. */
object CarOdo {
    private val thread = HandlerThread("carodo").apply { start() }
    private val handler = Handler(thread.looper)

    fun setUri(ctx: Context, uri: Uri, done: () -> Unit) {
        val app = ctx.applicationContext
        try {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) { /* провайдер может не давать постоянный доступ */ }
        prefs(app).edit().clear().putString("uri", uri.toString()).apply()
        handler.post { read(app); done() }
    }

    fun disable(ctx: Context) {
        val p = prefs(ctx)
        p.getString("uri", null)?.let {
            try {
                ctx.contentResolver.releasePersistableUriPermission(Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) { }
        }
        p.edit().clear().apply()
    }

    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        if (prefs(app).contains("uri")) handler.post { read(app) }
    }

    /** Пустая строка, если приём не настроен. */
    fun info(ctx: Context): String {
        val p = prefs(ctx)
        if (!p.contains("uri")) return ""
        return JSONObject()
            .put("odo", p.getLong("odo", 0L))
            .put("base", p.getLong("base", 0L))
            .put("time", p.getLong("time", 0L))
            .put("error", p.getBoolean("error", false))
            .toString()
    }

    private fun read(ctx: Context) {
        val s = prefs(ctx).getString("uri", null) ?: return
        val uri = Uri.parse(s)
        val ed = prefs(ctx).edit()
        try {
            try { ctx.contentResolver.refresh(uri, null, null) } catch (e: Exception) { }
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            val o = JSONObject(text ?: throw IllegalStateException("нет доступа к файлу"))
            require(o.getString("app") == "bortcomp")
            ed.putLong("odo", o.getLong("odo")).putLong("base", o.getLong("base")).putLong("time", o.getLong("time")).remove("error")
        } catch (e: Exception) {
            ed.putBoolean("error", true)
        }
        if (prefs(ctx).getString("uri", null) == s) ed.apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("carodo", Context.MODE_PRIVATE)
}

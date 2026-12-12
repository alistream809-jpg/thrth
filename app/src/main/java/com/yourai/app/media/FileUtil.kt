package com.yourai.app.media

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File

/** Asistanın oluşturduğu dosyalar uygulamanın özel klasörüne yazılır; paylaşım FileProvider ile yapılır. */
object FileUtil {
    private val ALLOWED = setOf("html", "htm", "txt", "md", "csv", "tsv", "json", "xml", "css", "js", "py", "kt", "java", "svg", "yml", "yaml", "ini", "log", "tex", "sql", "c", "cpp", "h", "ts", "php", "rb", "go", "rs", "swift", "bat", "sh")

    fun create(ctx: Context, rawName: String, content: String): JSONObject {
        val name = rawName.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        val ext = name.substringAfterLast('.', "").lowercase()
        if (name.isBlank() || ext !in ALLOWED) return fail("Desteklenmeyen dosya türü. İzin verilen: metin, HTML, kod, CSV, JSON, Markdown…")
        return try {
            val dir = File(ctx.filesDir, "created").apply { mkdirs() }
            val f = File(dir, name)
            f.writeText(content)
            JSONObject().put("ok", true).put("message", "$name oluşturuldu (${f.length() / 1024 + 1} KB).").put("file_path", f.absolutePath)
        } catch (e: Exception) { fail("Dosya yazılamadı.") }
    }

    private fun fail(m: String) = JSONObject().put("ok", false).put("message", m)

    fun mime(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "text/plain"

    fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)

    fun share(ctx: Context, f: File, mime: String = mime(f.name)) {
        runCatching {
            val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri(ctx, f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(i, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Toast.makeText(ctx, "Paylaşılamadı.", Toast.LENGTH_SHORT).show() }
    }

    fun open(ctx: Context, f: File) {
        runCatching {
            val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, f), mime(f.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        }.onFailure { Toast.makeText(ctx, "Bu dosyayı açabilecek uygulama yok. Paylaş'ı dene.", Toast.LENGTH_SHORT).show() }
    }
}

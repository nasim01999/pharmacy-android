package eg.pharmacy.mobile

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * تحديث التطبيق من جوه نفسه.
 * بيقرا آخر إصدار من ريبو GitHub العام (latest.json جوه الـ release)،
 * بينزّل الـ APK بتقدّم، بيتأكد من الـ versionCode والـ SHA-256، وبعدها بيسلّمه لمسطّب أندرويد.
 */
object Updater {
    /** ريبو الـ APK: لازم يكون عام عشان التطبيق يقراه من غير توكن */
    const val OWNER = "Nasim01111"
    const val REPO = "pharmacy-mobile"

    private const val API = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    /** آخر نسخة على GitHub */
    data class Release(
        val versionCode: Int,
        val versionName: String,
        val apkName: String,
        val sha256: String,
        val apkUrl: String
    )

    /** نسخة التطبيق المتثبتة دلوقتي */
    fun installedCode(context: Context): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()
    } catch (e: PackageManager.NameNotFoundException) {
        0L
    }

    fun installedName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }

    /** بيقرا آخر إصدار من GitHub. بيرمي ApiException لو الشبكة أو الريبو مش متاحين */
    suspend fun latest(context: Context): Release = withContext(Dispatchers.IO) {
        val body = get(API, accept = "application/vnd.github+json")
        val root = JSONObject(body)
        val assets = root.optJSONArray("assets")
        if (assets == null || assets.length() == 0) {
            throw ApiException(0, "no_assets", "مفيش ملفات في آخر إصدار على GitHub")
        }
        var manifestUrl = ""
        var apkUrl = ""
        var apkName = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = Json.str(asset.opt("name"))
            val url = Json.str(asset.opt("browser_download_url"))
            when {
                name == "latest.json" -> manifestUrl = url
                name.endsWith(".apk") -> {
                    apkUrl = url
                    apkName = name
                }
            }
        }
        if (manifestUrl.isEmpty()) throw ApiException(0, "no_manifest", "مفيش latest.json في آخر إصدار")
        val manifest = JSONObject(get(manifestUrl, accept = "application/json"))
        val versionCode = Json.int(manifest.opt("versionCode"))
        val versionName = Json.str(manifest.opt("versionName"))
        val sha = Json.str(manifest.opt("sha256"))
        val manifestApk = Json.str(manifest.opt("apk"))
        if (apkUrl.isEmpty() && manifestApk.isNotEmpty()) {
            throw ApiException(0, "no_apk", "مفيش ملف APK في آخر إصدار")
        }
        Release(
            versionCode = versionCode,
            versionName = versionName,
            apkName = if (manifestApk.isNotEmpty()) manifestApk else apkName,
            sha256 = sha,
            apkUrl = apkUrl
        )
    }

    /** بينزّل الـ APK في الكاش وبيبلّغ بالنسبة */
    suspend fun download(context: Context, release: Release, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // بنمسح أي ملف قديم قبل التنزيل
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, if (release.apkName.isNotEmpty()) release.apkName else "update.apk")
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 120_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PharmacyMobile")
            }
            try {
                if (conn.responseCode >= 400) {
                    throw ApiException(conn.responseCode, "download_failed", "مش قادر أنزّل التحديث (${conn.responseCode})")
                }
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var read: Int
                        var done = 0L
                        var lastPercent = -1
                        while (true) {
                            read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) {
                                val percent = ((done * 100) / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                target.delete()
                throw ApiException(0, "unreachable", "التنزيل وقف. جرّب تاني")
            } finally {
                conn.disconnect()
            }
            target
        }

    /** بيتأكد إن الملف هو النسخة الصح: نفس الـ versionCode ونفس الـ SHA-256 */
    fun verify(context: Context, file: File, release: Release): String? {
        if (!file.exists() || file.length() == 0L) return "الملف ناقص، جرّب تنزّله تاني."
        if (release.sha256.isNotEmpty()) {
            val actual = sha256(file)
            if (!actual.equals(release.sha256, ignoreCase = true)) {
                file.delete()
                return "الملف اللي نزل مش مطابق (البصمة مختلفة). جرّب تاني."
            }
        }
        val archive = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        if (archive == null) {
            file.delete()
            return "الملف مش تطبيق صالح."
        }
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode
        else @Suppress("DEPRECATION") archive.versionCode.toLong()
        if (release.versionCode > 0 && code != release.versionCode.toLong()) {
            file.delete()
            return "رقم النسخة اللي نزلت مش هو المطلوب."
        }
        if (code <= installedCode(context)) {
            file.delete()
            return "النسخة اللي نزلت مش أحدث من المتثبتة."
        }
        return null
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** هل النظام بيسمح للتطبيق ده يثبّت تطبيقات؟ */
    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** فتح إعدادات «تثبيت تطبيقات غير معروفة» للتطبيق ده */
    fun openInstallSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** تسليم الملف لمسطّب أندرويد: النظام هو اللي بيسأل المستخدم ويأكّد */
    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** مسح أي ملفات تحديث قديمة من الكاش */
    fun clean(context: Context) {
        File(context.cacheDir, "updates").listFiles()?.forEach { it.delete() }
    }

    private fun get(url: String, accept: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "PharmacyMobile")
        }
        try {
            val status = conn.responseCode
            val text = (if (status >= 400) conn.errorStream else conn.inputStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (status >= 400) {
                val message = when (status) {
                    404 -> "مفيش إصدارات على GitHub لسه"
                    else -> "GitHub مردّش ($status)"
                }
                throw ApiException(status, "github_$status", message)
            }
            return text
        } catch (e: IOException) {
            throw ApiException(0, "unreachable", "مش قادر أوصل لـ GitHub. اتأكد من النت")
        } finally {
            conn.disconnect()
        }
    }
}

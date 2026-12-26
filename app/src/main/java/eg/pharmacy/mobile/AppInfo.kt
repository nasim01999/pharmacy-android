package eg.pharmacy.mobile

import android.content.Context
import android.content.pm.PackageManager

fun appVersion(context: Context): String = try {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val name = info.versionName ?: "1.0"
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    "$name ($code)"
} catch (e: PackageManager.NameNotFoundException) {
    "1.0"
}

fun appVersionName(context: Context): String = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
} catch (e: PackageManager.NameNotFoundException) {
    "1.0"
}

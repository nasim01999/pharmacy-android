package eg.pharmacy.mobile

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** عرض الـ PDF: بيفتحه في أي برنامج PDF على الموبايل، ولو مفيش بيشاركه. */
object Pdf {

    fun open(context: Context, bytes: ByteArray, number: Int): String? {
        return try {
            val dir = File(context.cacheDir, "invoices")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "invoice-$number.pdf")
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(view)
            } catch (e: ActivityNotFoundException) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, "افتح الـ PDF"))
            }
            null
        } catch (e: Exception) {
            "مش قادر أفتح الـ PDF على الموبايل."
        }
    }
}

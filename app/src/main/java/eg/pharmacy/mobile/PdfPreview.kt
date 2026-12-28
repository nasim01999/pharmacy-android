package eg.pharmacy.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** عرض الـ PDF جوه التطبيق (مش في برنامج تاني) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPreviewSheet(
    title: String,
    pdf: ByteArray?,
    error: String?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Ph.bg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(title, style = txt(15f, FontWeight.Bold, Ph.ink))
            Spacer(Modifier.height(10.dp))
            when {
                error != null -> {
                    Banner(BannerKind.BAD, error)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(text = "تمام") { onDismiss() }
                }
                pdf == null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Ph.accent, strokeWidth = 2.dp)
                    }
                }
                else -> {
                    val pages = rememberPdfPages(pdf)
                    if (pages.error != null) {
                        Banner(BannerKind.BAD, pages.error!!)
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton(text = "تمام") { onDismiss() }
                    } else if (pages.bitmaps.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Ph.accent, strokeWidth = 2.dp)
                        }
                    } else {
                        pages.bitmaps.forEach { bitmap ->
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Ph.card)
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        PrimaryButton(text = "تمام") { onDismiss() }
                    }
                }
            }
        }
    }
}

private class RenderedPdf(val bitmaps: List<Bitmap>, val error: String?)

@Composable
private fun rememberPdfPages(pdf: ByteArray): RenderedPdf {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = with(density) { configuration.screenWidthDp.dp.toPx().toInt() - 28 }
    var state by remember(pdf) { mutableStateOf(RenderedPdf(emptyList(), null)) }
    LaunchedEffect(pdf) {
        state = withContext(Dispatchers.IO) {
            try {
                RenderedPdf(renderPdf(context, pdf, widthPx), null)
            } catch (e: Exception) {
                RenderedPdf(emptyList(), "مش قادر أعرض الـ PDF")
            }
        }
    }
    return state
}

/** بيفتح الـ PDF بـ PdfRenderer بتاع أندرويد ويرسم أول كام صفحة كصور */
private fun renderPdf(context: Context, pdf: ByteArray, widthPx: Int): List<Bitmap> {
    val dir = File(context.cacheDir, "invoices")
    if (!dir.exists()) dir.mkdirs()
    val file = File(dir, "preview-${System.currentTimeMillis()}.pdf")
    file.writeBytes(pdf)
    val out = ArrayList<Bitmap>()
    var fd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    try {
        fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(fd)
        val count = minOf(renderer.pageCount, 5)
        for (index in 0 until count) {
            val page = renderer.openPage(index)
            try {
                val width = widthPx.coerceAtLeast(240)
                val height = (page.height.toFloat() / page.width.toFloat() * width).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
                bitmap.eraseColor(AndroidColor.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                out.add(bitmap)
            } finally {
                page.close()
            }
        }
    } finally {
        renderer?.close()
        fd?.close()
        file.delete()
    }
    return out
}

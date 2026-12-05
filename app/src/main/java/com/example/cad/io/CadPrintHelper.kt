package com.example.cad.io

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.cad.model.CadDocument
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream

/**
 * Integrates Mobile CAD's vector PDF generator with Android's native Print / Save-as-PDF framework.
 */
object CadPrintHelper {

    fun printDrawing(
        context: Context,
        doc: CadDocument,
        config: ExportConfig = ExportConfig(format = ExportFormat.PDF)
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Mobile CAD - ${doc.name}"
        val baseMedia = when (config.paperSize) {
            ExportPaperSize.A0 -> PrintAttributes.MediaSize.ISO_A0
            ExportPaperSize.A1 -> PrintAttributes.MediaSize.ISO_A1
            ExportPaperSize.A2 -> PrintAttributes.MediaSize.ISO_A2
            ExportPaperSize.A3 -> PrintAttributes.MediaSize.ISO_A3
            ExportPaperSize.A4 -> PrintAttributes.MediaSize.ISO_A4
            ExportPaperSize.LETTER -> PrintAttributes.MediaSize.NA_LETTER
        }
        val mediaSize = if (config.orientation == ExportOrientation.LANDSCAPE) {
            baseMedia.asLandscape()
        } else {
            baseMedia.asPortrait()
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("${doc.name}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                try {
                    val pdfBytes = ByteArrayOutputStream().use { baos ->
                        CadVectorExporter.exportToPdf(doc, baos, config.copy(format = ExportFormat.PDF))
                        baos.toByteArray()
                    }
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        out.write(pdfBytes)
                        out.flush()
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message ?: "Failed to render PDF for printing")
                }
            }
        }
        printManager.print(jobName, adapter, attrs)
    }
}

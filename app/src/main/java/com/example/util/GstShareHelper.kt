package com.example.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Zero-permission sharing, printing, and clipboard helper backed by the registered
 * `${applicationId}.fileprovider` cache directory.
 */
object GstShareHelper {

    fun getPdfUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareFileChooser(
        context: Context,
        file: File,
        mimeType: String,
        title: String,
        bodyText: String = ""
    ) {
        val uri = getPdfUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            if (bodyText.isNotBlank()) putExtra(Intent.EXTRA_TEXT, bodyText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, title, uri)
        }
        context.startActivity(Intent.createChooser(intent, "Share $title"))
    }

    fun sharePdfOnWhatsApp(
        context: Context,
        file: File,
        messageText: String,
        phone: String = ""
    ) {
        val uri = getPdfUri(context, file)
        val pm = context.packageManager
        val targetPkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
        if (targetPkg != null) {
            val digits = phone.filter { it.isDigit() }
            val jid = when {
                digits.length == 10 -> "91$digits@s.whatsapp.net"
                digits.length >= 11 -> "$digits@s.whatsapp.net"
                else -> ""
            }
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                setPackage(targetPkg)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, messageText)
                if (jid.isNotBlank()) putExtra("jid", jid)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(context.contentResolver, "Invoice PDF", uri)
            }
            val launched = runCatching { context.startActivity(waIntent) }.isSuccess
            if (launched) return
        }
        // Clean fallback to system chooser if WhatsApp is unavailable
        shareFileChooser(context, file, "application/pdf", "Invoice PDF", messageText)
    }

    fun sharePdfByEmail(
        context: Context,
        file: File,
        toEmail: String,
        subject: String,
        bodyText: String
    ) {
        val uri = getPdfUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            if (toEmail.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(toEmail.trim()))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, bodyText)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, subject, uri)
        }
        context.startActivity(Intent.createChooser(intent, "Send Invoice via Email"))
    }

    fun printPdf(context: Context, file: File, jobName: String) {
        val activity = context.findActivity()
        val pm = (activity ?: context).getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (pm == null || activity == null) {
            shareFileChooser(context, file, "application/pdf", jobName)
            return
        }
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
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message ?: "Print failed")
                }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        pm.print("CrewBook — $jobName", adapter, attrs)
    }

    fun copySummaryToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /** Launches WhatsApp directly with pre-filled text (or falls back to system share chooser). */
    fun openWhatsAppText(context: Context, phone: String, message: String, fallbackTitle: String = "Payment Reminder") {
        val url = GstBridgeAndAging.buildWhatsAppDeepLink(phone, message)
        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        val launched = runCatching { context.startActivity(waIntent) }.isSuccess
        if (!launched) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, fallbackTitle)
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(send, fallbackTitle))
        }
    }

    private fun Context.findActivity(): Activity? {
        var ctx: Context? = this
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}

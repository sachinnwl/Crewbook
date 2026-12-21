package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.PayrollFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object ChallanExporter {

    suspend fun exportCsv(
        context: Context,
        firmLabel: String,
        monthYear: String,
        lines: List<ChallanSummaryLine>
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val safeMonth = monthYear.replace(Regex("[^0-9\\-]"), "")
            val file = File(dir, "Statutory_Challan_${safeMonth}.csv")
            val sb = StringBuilder()
            sb.appendLine("Firm,Month,Head,Eligible Workers,Employee Share (INR),Employer Share (INR),Total Payable (INR),Due Date,Rule Note")
            lines.forEach { l ->
                sb.appendLine(
                    listOf(
                        firmLabel,
                        PayrollFormatters.monthLabelFromKey(monthYear),
                        l.title,
                        l.eligibleWorkers.toString(),
                        l.employeeShare.toLong().toString(),
                        l.employerShare.toLong().toString(),
                        l.totalPayable.toLong().toString(),
                        l.dueDateLabel,
                        l.cycleNote
                    ).joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" }
                )
            }
            val totEmp = lines.sumOf { it.employeeShare }
            val totEr = lines.sumOf { it.employerShare }
            sb.appendLine("\"$firmLabel\",\"${PayrollFormatters.monthLabelFromKey(monthYear)}\",\"GRAND TOTAL\",\"\",\"${totEmp.toLong()}\",\"${totEr.toLong()}\",\"${(totEmp + totEr).toLong()}\",\"\",\"\"")
            file.writeText(sb.toString())
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportPdf(
        context: Context,
        firmLabel: String,
        monthYear: String,
        lines: List<ChallanSummaryLine>
    ): Result<File> = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)

            val navy = Color.rgb(22, 50, 79)
            val emerald = Color.rgb(15, 118, 110)
            val border = Color.rgb(203, 213, 225)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = border; strokeWidth = 1f }
            val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 18f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
            val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 232, 246); textSize = 10f }
            val headP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 9.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
            val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42); textSize = 10f }
            val monoR = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42); textSize = 10f; textAlign = Paint.Align.RIGHT; typeface = Typeface.MONOSPACE }
            val monoBR = Paint(monoR).apply { typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }

            fill.color = navy
            c.drawRoundRect(RectF(36f, 32f, 559f, 110f), 10f, 10f, fill)
            c.drawText("Statutory Challan Summary", 54f, 64f, titleP)
            c.drawText("$firmLabel  •  ${PayrollFormatters.monthLabelFromKey(monthYear)}", 54f, 86f, subP)

            var y = 132f
            fill.color = navy
            c.drawRect(36f, y, 559f, y + 28f, fill)
            c.drawText("STATUTORY HEAD", 46f, y + 18f, headP)
            c.drawText("EMP", 270f, y + 18f, Paint(headP).apply { textAlign = Paint.Align.RIGHT })
            c.drawText("EMPLOYER", 355f, y + 18f, Paint(headP).apply { textAlign = Paint.Align.RIGHT })
            c.drawText("TOTAL", 440f, y + 18f, Paint(headP).apply { textAlign = Paint.Align.RIGHT })
            c.drawText("DUE", 548f, y + 18f, Paint(headP).apply { textAlign = Paint.Align.RIGHT })
            y += 28f

            lines.forEachIndexed { idx, l ->
                if (idx % 2 == 1) {
                    fill.color = Color.rgb(245, 247, 250)
                    c.drawRect(36f, y, 559f, y + 36f, fill)
                }
                c.drawText("${l.title} (${l.eligibleWorkers})", 46f, y + 15f, textP)
                c.drawText(l.cycleNote, 46f, y + 28f, Paint(textP).apply { textSize = 8f; color = Color.rgb(100, 116, 139) })
                c.drawText(rs(l.employeeShare), 270f, y + 22f, monoR)
                c.drawText(rs(l.employerShare), 355f, y + 22f, monoR)
                c.drawText(rs(l.totalPayable), 440f, y + 22f, monoBR)
                c.drawText(l.dueDateLabel, 548f, y + 22f, Paint(textP).apply { textSize = 8.5f; textAlign = Paint.Align.RIGHT })
                c.drawLine(36f, y + 36f, 559f, y + 36f, stroke)
                y += 36f
            }

            val grandEmp = lines.sumOf { it.employeeShare }
            val grandEr = lines.sumOf { it.employerShare }
            fill.color = emerald
            c.drawRoundRect(RectF(36f, y + 16f, 559f, y + 66f), 8f, 8f, fill)
            c.drawText("GRAND TOTAL PAYABLE", 52f, y + 46f, Paint(titleP).apply { textSize = 12f })
            c.drawText(rs(grandEmp + grandEr), 542f, y + 48f, Paint(titleP).apply { textSize = 18f; textAlign = Paint.Align.RIGHT; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) })

            doc.finishPage(page)
            val dir = File(context.cacheDir, "salary_slips").apply { mkdirs() }
            val safeMonth = monthYear.replace(Regex("[^0-9\\-]"), "")
            val file = File(dir, "Statutory_Challan_${safeMonth}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            doc.close()
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    private fun rs(v: Double): String = "Rs. ${String.format(Locale("en", "IN"), "%,.0f", v)}"
}

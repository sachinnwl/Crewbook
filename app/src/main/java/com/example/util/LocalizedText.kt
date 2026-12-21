package com.example.util

import com.example.data.model.AdvanceEntry
import com.example.data.model.AdvanceType
import com.example.data.model.PayrollFormatters
import com.example.data.model.SalarySlip

enum class SlipLanguage(val code: String, val label: String) {
    ENGLISH("EN", "EN"),
    MARATHI("MR", "मराठी"),
    HINDI("HI", "हिन्दी");

    companion object {
        fun fromCode(code: String): SlipLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

data class SlipLabels(
    val salarySlipTitle: String,
    val statusPaid: String,
    val statusPending: String,
    val employeeName: String,
    val designation: String,
    val site: String,
    val mobile: String,
    val empCode: String,
    val workingDays: String,
    val presentDays: String,
    val overtime: String,
    val earnings: String,
    val deductions: String,
    val amount: String,
    val basicWages: String,
    val otPay: String,
    val pf: String,
    val esic: String,
    val ptrc: String,
    val mlwf: String,
    val advanceRecovery: String,
    val otherDeduction: String,
    val noDeductions: String,
    val grossEarnings: String,
    val totalDeductions: String,
    val netSalaryPayable: String,
    val carryForwardNote: String,
    val employeeSign: String,
    val authSign: String,
    val remarks: String
)

object LocalizedText {
    fun slipLabels(lang: SlipLanguage): SlipLabels = when (lang) {
        SlipLanguage.ENGLISH -> SlipLabels(
            salarySlipTitle = "SALARY SLIP",
            statusPaid = "STATUS: PAID",
            statusPending = "STATUS: PENDING",
            employeeName = "EMPLOYEE NAME",
            designation = "DESIGNATION",
            site = "SITE / LOCATION",
            mobile = "MOBILE",
            empCode = "EMP CODE",
            workingDays = "WORKING DAYS",
            presentDays = "PRESENT DAYS",
            overtime = "OVERTIME",
            earnings = "EARNINGS",
            deductions = "DEDUCTIONS",
            amount = "AMOUNT (INR)",
            basicWages = "Earned Wages",
            otPay = "Overtime Pay",
            pf = "Provident Fund (PF)",
            esic = "ESIC Contribution",
            ptrc = "Professional Tax (PTRC)",
            mlwf = "Labour Welfare (MLWF)",
            advanceRecovery = "Advance / Kharchi Recovery",
            otherDeduction = "Other Deductions",
            noDeductions = "No Deductions",
            grossEarnings = "GROSS EARNINGS",
            totalDeductions = "TOTAL DEDUCTIONS",
            netSalaryPayable = "NET SALARY PAYABLE",
            carryForwardNote = "Advance Balance Carry-Forward",
            employeeSign = "EMPLOYEE SIGNATURE",
            authSign = "AUTHORIZED SIGNATORY",
            remarks = "REMARKS"
        )
        SlipLanguage.MARATHI -> SlipLabels(
            salarySlipTitle = "पगार पावती",
            statusPaid = "स्थिती: अदा केले",
            statusPending = "स्थिती: प्रलंबित",
            employeeName = "कर्मचारी नाव",
            designation = "पद",
            site = "साईट / ठिकाण",
            mobile = "मोबाईल",
            empCode = "कोड",
            workingDays = "कामाचे दिवस",
            presentDays = "हजर दिवस",
            overtime = "ओव्हरटाईम",
            earnings = "उत्पन्न",
            deductions = "कपात",
            amount = "रक्कम (₹)",
            basicWages = "मिळकत मजुरी",
            otPay = "ओव्हरटाईम रक्कम",
            pf = "भविष्य निर्वाह निधी (PF)",
            esic = "कामगार विमा (ESIC)",
            ptrc = "व्यवसाय कर (PTRC)",
            mlwf = "कामगार कल्याण निधी (MLWF)",
            advanceRecovery = "अग्रिम / खर्ची वसुली",
            otherDeduction = "इतर कपात",
            noDeductions = "कपात नाही",
            grossEarnings = "एकूण उत्पन्न",
            totalDeductions = "एकूण कपात",
            netSalaryPayable = "निव्वळ देय पगार",
            carryForwardNote = "पुढील महिन्याची बाकी उचल",
            employeeSign = "कर्मचारी स्वाक्षरी",
            authSign = "अधिकृत स्वाक्षरी",
            remarks = "शेरा"
        )
        SlipLanguage.HINDI -> SlipLabels(
            salarySlipTitle = "वेतन पर्ची",
            statusPaid = "स्थिति: भुगतान हो गया",
            statusPending = "स्थिति: लंबित",
            employeeName = "कर्मचारी का नाम",
            designation = "पद",
            site = "साइट / स्थान",
            mobile = "मोबाइल",
            empCode = "कोड",
            workingDays = "कार्य दिवस",
            presentDays = "उपस्थित दिन",
            overtime = "ओवरटाइम",
            earnings = "आय",
            deductions = "कटौती",
            amount = "राशि (₹)",
            basicWages = "अर्जित मजदूरी",
            otPay = "ओवरटाइम राशि",
            pf = "भविष्य निधि (PF)",
            esic = "ईएसआईसी (ESIC)",
            ptrc = "व्यवसाय कर (PTRC)",
            mlwf = "श्रम कल्याण निधि (MLWF)",
            advanceRecovery = "अग्रिम / खर्ची कटौती",
            otherDeduction = "अन्य कटौती",
            noDeductions = "कोई कटौती नहीं",
            grossEarnings = "कुल आय",
            totalDeductions = "कुल कटौती",
            netSalaryPayable = "शुद्ध देय वेतन",
            carryForwardNote = "अगले माह बाकी एडवांस",
            employeeSign = "कर्मचारी हस्ताक्षर",
            authSign = "अधिकृत हस्ताक्षर",
            remarks = "टिप्पणी"
        )
    }

    fun whatsappSlipMessage(slip: SalarySlip, lang: SlipLanguage = SlipLanguage.fromCode(slip.languageCode)): String {
        val firm = slip.firmName.ifBlank { "CrewBook" }
        val gross = PayrollFormatters.formatInr(slip.grossEarnings)
        val ded = PayrollFormatters.formatInr(slip.totalDeductions)
        val net = PayrollFormatters.formatInr(slip.netPay)
        val cf = if (slip.carryForwardAdvance > 0.0) PayrollFormatters.formatInr(slip.carryForwardAdvance) else ""

        return when (lang) {
            SlipLanguage.ENGLISH -> buildString {
                appendLine("*$firm — Salary Slip (${slip.periodLabel})*")
                appendLine("Employee: ${slip.employeeName}")
                appendLine("Present: ${PayrollFormatters.formatNumber(slip.daysPresent)} d | OT: ${PayrollFormatters.formatNumber(slip.overtimeHours)} hrs")
                appendLine("Gross: $gross")
                if (slip.pfDeduction > 0.0) appendLine("PF: ${PayrollFormatters.formatInr(slip.pfDeduction)}")
                if (slip.esiDeduction > 0.0) appendLine("ESIC: ${PayrollFormatters.formatInr(slip.esiDeduction)}")
                if (slip.ptrcDeduction > 0.0) appendLine("PTRC: ${PayrollFormatters.formatInr(slip.ptrcDeduction)}")
                if (slip.mlwfDeduction > 0.0) appendLine("MLWF: ${PayrollFormatters.formatInr(slip.mlwfDeduction)}")
                if (slip.advanceDeduction > 0.0) appendLine("Advance Recovery: ${PayrollFormatters.formatInr(slip.advanceDeduction)}")
                appendLine("Total Deductions: $ded")
                appendLine("*Net Payable: $net*")
                if (cf.isNotEmpty()) appendLine("Balance Advance (Next Month): $cf")
            }.trim()

            SlipLanguage.MARATHI -> buildString {
                appendLine("*$firm — पगार पावती (${slip.periodLabel})*")
                appendLine("नाव: ${slip.employeeName}")
                appendLine("हजर: ${PayrollFormatters.formatNumber(slip.daysPresent)} दिवस | ओव्हरटाईम: ${PayrollFormatters.formatNumber(slip.overtimeHours)} तास")
                appendLine("एकूण उत्पन्न: $gross")
                if (slip.pfDeduction > 0.0) appendLine("PF: ${PayrollFormatters.formatInr(slip.pfDeduction)}")
                if (slip.esiDeduction > 0.0) appendLine("ESIC: ${PayrollFormatters.formatInr(slip.esiDeduction)}")
                if (slip.ptrcDeduction > 0.0) appendLine("PTRC: ${PayrollFormatters.formatInr(slip.ptrcDeduction)}")
                if (slip.mlwfDeduction > 0.0) appendLine("MLWF: ${PayrollFormatters.formatInr(slip.mlwfDeduction)}")
                if (slip.advanceDeduction > 0.0) appendLine("उचल वसुली: ${PayrollFormatters.formatInr(slip.advanceDeduction)}")
                appendLine("एकूण कपात: $ded")
                appendLine("*निव्वळ देय पगार: $net*")
                if (cf.isNotEmpty()) appendLine("पुढील महिन्याची बाकी उचल: $cf")
            }.trim()

            SlipLanguage.HINDI -> buildString {
                appendLine("*$firm — वेतन पर्ची (${slip.periodLabel})*")
                appendLine("नाम: ${slip.employeeName}")
                appendLine("उपस्थिति: ${PayrollFormatters.formatNumber(slip.daysPresent)} दिन | ओवरटाइम: ${PayrollFormatters.formatNumber(slip.overtimeHours)} घंटे")
                appendLine("कुल आय: $gross")
                if (slip.pfDeduction > 0.0) appendLine("PF: ${PayrollFormatters.formatInr(slip.pfDeduction)}")
                if (slip.esiDeduction > 0.0) appendLine("ESIC: ${PayrollFormatters.formatInr(slip.esiDeduction)}")
                if (slip.ptrcDeduction > 0.0) appendLine("PTRC: ${PayrollFormatters.formatInr(slip.ptrcDeduction)}")
                if (slip.mlwfDeduction > 0.0) appendLine("MLWF: ${PayrollFormatters.formatInr(slip.mlwfDeduction)}")
                if (slip.advanceDeduction > 0.0) appendLine("एडवांस कटौती: ${PayrollFormatters.formatInr(slip.advanceDeduction)}")
                appendLine("कुल कटौती: $ded")
                appendLine("*शुद्ध देय वेतन: $net*")
                if (cf.isNotEmpty()) appendLine("अगले माह बाकी एडवांस: $cf")
            }.trim()
        }
    }

    fun whatsappAdvanceReceipt(
        firmName: String,
        entry: AdvanceEntry,
        runningBalance: Double,
        lang: SlipLanguage = SlipLanguage.ENGLISH
    ): String {
        val firm = firmName.ifBlank { "CrewBook" }
        val amt = PayrollFormatters.formatInr(entry.amount)
        val bal = PayrollFormatters.formatInr(runningBalance)
        val isRecovery = entry.typeEnum == AdvanceType.RECOVERY
        return when (lang) {
            SlipLanguage.ENGLISH -> buildString {
                appendLine("*$firm — ${if (isRecovery) "Advance Recovery Receipt" else "Advance / Kharchi Receipt"}*")
                appendLine("Employee: ${entry.employeeName}")
                appendLine("Date: ${PayrollFormatters.formatReadableDate(entry.entryDate)}")
                appendLine("${if (isRecovery) "Recovered" else "Amount Given"}: $amt (${entry.paymentMode})")
                if (entry.note.isNotBlank()) appendLine("Note: ${entry.note}")
                appendLine("*Pending Balance: $bal*")
            }.trim()

            SlipLanguage.MARATHI -> buildString {
                appendLine("*$firm — ${if (isRecovery) "उचल वसुली पावती" else "उचल / खर्ची पावती"}*")
                appendLine("नाव: ${entry.employeeName}")
                appendLine("तारीख: ${PayrollFormatters.formatReadableDate(entry.entryDate)}")
                appendLine("${if (isRecovery) "वसूल रक्कम" else "दिलेली रक्कम"}: $amt (${entry.paymentMode})")
                if (entry.note.isNotBlank()) appendLine("नोंद: ${entry.note}")
                appendLine("*बाकी उचल: $bal*")
            }.trim()

            SlipLanguage.HINDI -> buildString {
                appendLine("*$firm — ${if (isRecovery) "एडवांस वसूली रसीद" else "एडवांस / खर्ची रसीद"}*")
                appendLine("नाम: ${entry.employeeName}")
                appendLine("दिनांक: ${PayrollFormatters.formatReadableDate(entry.entryDate)}")
                appendLine("${if (isRecovery) "वसूल राशि" else "दी गई राशि"}: $amt (${entry.paymentMode})")
                if (entry.note.isNotBlank()) appendLine("नोट: ${entry.note}")
                appendLine("*बाकी एडवांस: $bal*")
            }.trim()
        }
    }
}

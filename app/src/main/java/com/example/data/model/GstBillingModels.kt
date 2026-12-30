package com.example.data.model

/**
 * Native CrewBook GST Billing & Inventory data models.
 * Field names match the Desktop Web Companion (`web/js/gst-engine.js`) 1:1
 * for seamless live cloud sync across Android and Desktop.
 */
enum class GstDocType(val label: String, val shortLabel: String, val defaultPrefix: String) {
    TAX_INVOICE("Tax Invoice", "Invoice", "INV"),
    QUOTATION("Quotation / Estimate", "Quote", "QT"),
    BILL_OF_SUPPLY("Bill of Supply", "BOS", "BOS"),
    CREDIT_NOTE("Credit Note", "CN", "CN"),
    DELIVERY_CHALLAN("Delivery Challan", "DC", "DC");

    val affectsStockOut: Boolean get() = this == TAX_INVOICE || this == BILL_OF_SUPPLY || this == DELIVERY_CHALLAN
    val affectsStockReturn: Boolean get() = this == CREDIT_NOTE
    val appliesGst: Boolean get() = this != BILL_OF_SUPPLY && this != DELIVERY_CHALLAN
    val affectsReceivable: Boolean get() = this == TAX_INVOICE || this == BILL_OF_SUPPLY || this == CREDIT_NOTE

    companion object {
        fun fromName(raw: String?): GstDocType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TAX_INVOICE
    }
}

enum class GstDocStatus(val label: String) {
    DRAFT("Draft"),
    SENT("Sent"),
    PARTIAL("Partial"),
    PAID("Paid"),
    OVERDUE("Overdue"),
    CONVERTED("Converted"),
    CANCELLED("Cancelled");

    companion object {
        fun fromName(raw: String?): GstDocStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAFT
    }
}

enum class GstPartyType(val label: String) {
    CUSTOMER("Customer"),
    VENDOR("Vendor");

    companion object {
        fun fromName(raw: String?): GstPartyType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CUSTOMER
    }
}

enum class GstItemType(val label: String) {
    SERVICE("Service"),
    GOODS("Goods");

    companion object {
        fun fromName(raw: String?): GstItemType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SERVICE
    }
}

enum class GstPaymentDirection(val label: String) {
    RECEIPT_IN("Receipt In"),
    PAYMENT_OUT("Payment Out");

    companion object {
        fun fromName(raw: String?): GstPaymentDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RECEIPT_IN
    }
}

enum class GstPaymentMode(val label: String) {
    UPI("UPI"),
    BANK_NEFT("Bank / NEFT"),
    CASH("Cash"),
    CHEQUE("Cheque");

    companion object {
        fun fromName(raw: String?): GstPaymentMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BANK_NEFT
    }
}

enum class GstStockMoveType(val label: String) {
    SALE_OUT("Sale Out"),
    CHALLAN_OUT("Challan Out"),
    CREDIT_RETURN("Credit Return"),
    PURCHASE_IN("Purchase In"),
    ADJUSTMENT("Adjustment");

    companion object {
        fun fromName(raw: String?): GstStockMoveType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ADJUSTMENT
    }
}

data class IndianStateCode(val code: String, val name: String)

object IndianStates {
    val ALL: List<IndianStateCode> = listOf(
        IndianStateCode("27", "Maharashtra"),
        IndianStateCode("24", "Gujarat"),
        IndianStateCode("07", "Delhi"),
        IndianStateCode("29", "Karnataka"),
        IndianStateCode("33", "Tamil Nadu"),
        IndianStateCode("36", "Telangana"),
        IndianStateCode("09", "Uttar Pradesh"),
        IndianStateCode("08", "Rajasthan"),
        IndianStateCode("23", "Madhya Pradesh"),
        IndianStateCode("19", "West Bengal"),
        IndianStateCode("06", "Haryana"),
        IndianStateCode("03", "Punjab"),
        IndianStateCode("32", "Kerala"),
        IndianStateCode("37", "Andhra Pradesh"),
        IndianStateCode("10", "Bihar"),
        IndianStateCode("21", "Odisha"),
        IndianStateCode("22", "Chhattisgarh"),
        IndianStateCode("20", "Jharkhand"),
        IndianStateCode("18", "Assam"),
        IndianStateCode("05", "Uttarakhand"),
        IndianStateCode("02", "Himachal Pradesh"),
        IndianStateCode("30", "Goa"),
        IndianStateCode("01", "Jammu & Kashmir"),
        IndianStateCode("04", "Chandigarh"),
        IndianStateCode("34", "Puducherry"),
        IndianStateCode("11", "Sikkim"),
        IndianStateCode("12", "Arunachal Pradesh"),
        IndianStateCode("13", "Nagaland"),
        IndianStateCode("14", "Manipur"),
        IndianStateCode("15", "Mizoram"),
        IndianStateCode("16", "Tripura"),
        IndianStateCode("17", "Meghalaya"),
        IndianStateCode("26", "Dadra & Nagar Haveli and Daman & Diu"),
        IndianStateCode("31", "Lakshadweep"),
        IndianStateCode("35", "Andaman & Nicobar Islands"),
        IndianStateCode("38", "Ladakh")
    )

    val GST_RATES: List<Double> = listOf(0.0, 5.0, 12.0, 18.0, 28.0)
    val COMMON_UNITS: List<String> = listOf("Nos", "Pcs", "Kg", "Mtr", "Box", "Hrs", "Days", "Month", "Lot", "Service")

    fun nameForCode(code: String): String =
        ALL.firstOrNull { it.code == code.trim().padStart(2, '0') }?.name ?: "Maharashtra"

    fun labelForCode(code: String): String {
        val norm = code.trim().padStart(2, '0')
        val name = ALL.firstOrNull { it.code == norm }?.name ?: return norm
        return "$norm - $name"
    }
}

data class GstFirmSettings(
    val firmId: String = "",
    val stateCode: String = "27",
    val invoicePrefix: String = "INV",
    val quotationPrefix: String = "QT",
    val bosPrefix: String = "BOS",
    val creditNotePrefix: String = "CN",
    val challanPrefix: String = "DC",
    val bankName: String = "",
    val bankAccountNumber: String = "",
    val bankIfsc: String = "",
    val upiId: String = "",
    val terms: String = "1. Payment due within credit period.\n2. Subject to local jurisdiction.\n3. Interest @ 18% p.a. may apply on overdue invoices.",
    val countersByFy: Map<String, Map<String, Int>> = emptyMap()
) {
    fun prefixFor(type: GstDocType): String = when (type) {
        GstDocType.TAX_INVOICE -> invoicePrefix.ifBlank { "INV" }
        GstDocType.QUOTATION -> quotationPrefix.ifBlank { "QT" }
        GstDocType.BILL_OF_SUPPLY -> bosPrefix.ifBlank { "BOS" }
        GstDocType.CREDIT_NOTE -> creditNotePrefix.ifBlank { "CN" }
        GstDocType.DELIVERY_CHALLAN -> challanPrefix.ifBlank { "DC" }
    }
}

data class GstSettings(
    val defaultFirmId: String = DefaultFirms.UTILITY_ID,
    val byFirm: Map<String, GstFirmSettings> = emptyMap(),
    val updatedAtMs: Long = 0L
) {
    fun forFirm(firmId: String, gstNumber: String = ""): GstFirmSettings {
        val existing = byFirm[firmId]
        if (existing != null) return existing
        val inferredState = if (gstNumber.length >= 2 && gstNumber.take(2).all { it.isDigit() }) {
            gstNumber.take(2)
        } else {
            "27"
        }
        return GstFirmSettings(firmId = firmId, stateCode = inferredState)
    }
}

data class GstParty(
    val id: String = "",
    val type: GstPartyType = GstPartyType.CUSTOMER,
    val name: String = "",
    val gstin: String = "",
    val stateCode: String = "27",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val creditDays: Int = 30,
    val openingBalance: Double = 0.0,
    val openingIsDebit: Boolean = true,
    val notes: String = "",
    val updatedAtMs: Long = 0L
)

data class GstItem(
    val id: String = "",
    val type: GstItemType = GstItemType.SERVICE,
    val name: String = "",
    val hsnSac: String = "9985",
    val unit: String = "Month",
    val salePrice: Double = 0.0,
    val purchasePrice: Double = 0.0,
    val gstRate: Double = 18.0,
    val openingStock: Double = 0.0,
    val currentStock: Double = 0.0,
    val lowStockThreshold: Double = 5.0,
    val description: String = "",
    val updatedAtMs: Long = 0L
) {
    val isLowStock: Boolean get() = type == GstItemType.GOODS && currentStock <= lowStockThreshold
}

data class GstLineItem(
    val itemId: String = "",
    val name: String = "",
    val itemType: GstItemType = GstItemType.SERVICE,
    val hsnSac: String = "",
    val quantity: Double = 1.0,
    val unit: String = "Nos",
    val rate: Double = 0.0,
    val discountPct: Double = 0.0,
    val gstRate: Double = 18.0,
    val grossAmount: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxableValue: Double = 0.0,
    val cgstRate: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstRate: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstRate: Double = 0.0,
    val igstAmount: Double = 0.0,
    val lineTotal: Double = 0.0
)

data class GstDocument(
    val id: String = "",
    val docType: GstDocType = GstDocType.TAX_INVOICE,
    val docNumber: String = "",
    val fyKey: String = "",
    val firmId: String = "",
    val firmName: String = "",
    val firmGstin: String = "",
    val firmStateCode: String = "27",
    val siteLocation: String = "",
    val partyId: String = "",
    val partyName: String = "",
    val partyGstin: String = "",
    val partyPhone: String = "",
    val partyAddress: String = "",
    val placeOfSupplyCode: String = "27",
    val isInterState: Boolean = false,
    val issueDate: String = "",
    val dueDate: String = "",
    val linkedDocId: String = "",
    val linkedDocNumber: String = "",
    val poNumber: String = "",
    val vehicleNumber: String = "",
    val transportMode: String = "",
    val dispatchFrom: String = "",
    val isTaxInclusive: Boolean = false,
    val lines: List<GstLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountTotal: Double = 0.0,
    val taxableTotal: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val roundOff: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val status: GstDocStatus = GstDocStatus.DRAFT,
    val notes: String = "",
    val amountInWords: String = "",
    val updatedAtMs: Long = 0L
) {
    val balanceDue: Double
        get() = (grandTotal - paidAmount).coerceAtLeast(0.0)
}

data class GstPayment(
    val id: String = "",
    val partyId: String = "",
    val partyName: String = "",
    val docId: String = "",
    val docNumber: String = "",
    val firmId: String = "",
    val direction: GstPaymentDirection = GstPaymentDirection.RECEIPT_IN,
    val amount: Double = 0.0,
    val mode: GstPaymentMode = GstPaymentMode.BANK_NEFT,
    val referenceNo: String = "",
    val paymentDate: String = "",
    val note: String = "",
    val updatedAtMs: Long = 0L
)

data class GstStockMovement(
    val id: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val moveType: GstStockMoveType = GstStockMoveType.ADJUSTMENT,
    val qtyDelta: Double = 0.0,
    val refDocId: String = "",
    val refDocNumber: String = "",
    val date: String = "",
    val note: String = "",
    val timestampMs: Long = 0L
)

data class GstHsnSummaryRow(
    val hsnSac: String,
    val totalQty: Double,
    val taxableValue: Double,
    val gstRate: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val igstAmount: Double,
    val totalTax: Double
)

data class GstMonthlySummary(
    val monthYear: String,
    val invoiceCount: Int,
    val creditNoteCount: Int,
    val taxableTotal: Double,
    val cgstTotal: Double,
    val sgstTotal: Double,
    val igstTotal: Double,
    val totalTax: Double,
    val grandTotal: Double,
    val hsnRows: List<GstHsnSummaryRow>
)

data class PartyLedgerEntry(
    val date: String,
    val refNumber: String,
    val description: String,
    val debit: Double,
    val credit: Double,
    val runningBalance: Double,
    val isPayment: Boolean,
    val sourceId: String
)

data class PartyLedgerSummary(
    val party: GstParty,
    val entries: List<PartyLedgerEntry>,
    val totalBilled: Double,
    val totalCreditsAndPayments: Double,
    val closingBalance: Double // >0 means Receivable (Dr), <0 means Payable/Advance (Cr)
)

data class GstBillingSnapshot(
    val settings: GstSettings = GstSettings(),
    val parties: List<GstParty> = emptyList(),
    val items: List<GstItem> = emptyList(),
    val documents: List<GstDocument> = emptyList(),
    val payments: List<GstPayment> = emptyList(),
    val stockMovements: List<GstStockMovement> = emptyList(),
    val maxShardBytes: Int = 0,
    val totalCloudBytes: Int = 0,
    val isLoaded: Boolean = false
)

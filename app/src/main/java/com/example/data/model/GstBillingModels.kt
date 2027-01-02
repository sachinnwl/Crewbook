package com.example.data.model

/**
 * Native CrewBook Invoices, Material Supply & Multi-Firm Books models.
 * Field names match Desktop Web Companion (`web/js/gst-engine.js`) 1:1
 * for seamless live Cloud Firestore sync across Android and Desktop.
 */
enum class GstFirmBusinessType(val label: String, val shortLabel: String, val subtitle: String) {
    SERVICE_PROVIDER(
        label = "Service Provider",
        shortLabel = "Service",
        subtitle = "Clean service invoicing — hides stock, POs & material clutter"
    ),
    TRADER(
        label = "Trader / Material Supply",
        shortLabel = "Trader",
        subtitle = "Full stock, secondary units, barcodes, purchases & debit notes"
    );

    val isTrader: Boolean get() = this == TRADER

    companion object {
        fun fromName(raw: String?): GstFirmBusinessType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SERVICE_PROVIDER
    }
}

enum class GstInvoiceLayout(val id: String, val label: String, val hint: String) {
    EXECUTIVE("executive", "Executive (Exact)", "Dark grouped tax header, rounded Bill To & Total Due cards"),
    CLASSIC("classic", "Classic", "Bordered corporate header & shaded bands"),
    MODERN("modern", "Modern", "Accent top stripe & crisp summary card"),
    MINIMAL("minimal", "Minimal", "Airy warm editorial look, clean rules"),
    BOXED("boxed", "Boxed Grid", "Full spreadsheet borders for trade bills"),
    TALLY("tally", "Tally Style", "Compact voucher grid, tax words & seal");

    companion object {
        fun fromId(raw: String?): GstInvoiceLayout = when (raw?.trim()?.lowercase()) {
            "executive", "exact" -> EXECUTIVE
            "classic" -> CLASSIC
            "modern" -> MODERN
            "boxed", "boxed_grid", "grid" -> BOXED
            "tally", "tally_style" -> TALLY
            "minimal", "minimalist" -> MINIMAL
            else -> EXECUTIVE
        }
    }
}

data class GstInvoiceThemePalette(
    val id: String,
    val label: String,
    val primaryHex: String,
    val softBgHex: String,
    val borderHex: String,
    val inkHex: String = "#1C1917",
    val primaryDarkHex: String = primaryHex
)

object GstInvoiceThemes {
    val ALL: List<GstInvoiceThemePalette> = listOf(
        GstInvoiceThemePalette("warm_stone", "Warm Stone", "#1C1917", "#F5F5F4", "#D6D3D1"),
        GstInvoiceThemePalette("royal_indigo", "Royal Indigo", "#1E3A8A", "#EEF2FF", "#C7D2FE"),
        GstInvoiceThemePalette("forest_emerald", "Forest Emerald", "#065F46", "#ECFDF5", "#A7F3D0"),
        GstInvoiceThemePalette("slate_steel", "Slate Steel", "#334155", "#F1F5F9", "#CBD5E1"),
        GstInvoiceThemePalette("burgundy", "Burgundy", "#881337", "#FFF1F2", "#FECDD3"),
        GstInvoiceThemePalette("ocean_teal", "Ocean Teal", "#115E59", "#F0FDFA", "#99F6E4"),
        GstInvoiceThemePalette("burnt_amber", "Burnt Amber", "#92400E", "#FFFBEB", "#FDE68A"),
        GstInvoiceThemePalette("charcoal_mono", "Charcoal Mono", "#18181B", "#F4F4F5", "#D4D4D8")
    )

    fun byId(id: String?): GstInvoiceThemePalette =
        ALL.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: ALL.first()
}

/**
 * Core document types (TAX_INVOICE, BILL_OF_SUPPLY, QUOTATION, DELIVERY_CHALLAN)
 * remain available for ALL firms regardless of Service Provider vs. Trader mode.
 */
enum class GstDocType(
    val label: String,
    val shortLabel: String,
    val defaultPrefix: String,
    val partyLabel: String = "Bill To",
    val printsCopies: Boolean = true
) {
    TAX_INVOICE("Tax Invoice", "Invoice", "INV", "Bill To", true),
    BILL_OF_SUPPLY("Bill of Supply", "BOS", "BOS", "Bill To", true),
    QUOTATION("Quotation", "Quote", "QT", "Quotation For", false),
    SALES_ORDER("Sales Order", "SO", "SO", "Customer", false),
    PROFORMA("Proforma / Estimate", "Proforma", "EST", "Prepared For", false),
    DELIVERY_CHALLAN("Delivery Challan", "DC", "DC", "To", true),
    CREDIT_NOTE("Credit Note", "CN", "CN", "Bill To", true);

    val affectsStockOut: Boolean
        get() = this == TAX_INVOICE || this == BILL_OF_SUPPLY || this == DELIVERY_CHALLAN
    val affectsStockReturn: Boolean
        get() = this == CREDIT_NOTE
    val appliesGst: Boolean
        get() = this != BILL_OF_SUPPLY && this != DELIVERY_CHALLAN
    val affectsReceivable: Boolean
        get() = this == TAX_INVOICE || this == BILL_OF_SUPPLY || this == CREDIT_NOTE
    val tracksPayment: Boolean
        get() = this == TAX_INVOICE || this == BILL_OF_SUPPLY
    val showsCopyStamp: Boolean
        get() = printsCopies
    val isSalesDoc: Boolean
        get() = this == TAX_INVOICE || this == BILL_OF_SUPPLY

    companion object {
        val CORE_TYPES: List<GstDocType> = listOf(TAX_INVOICE, BILL_OF_SUPPLY, QUOTATION, DELIVERY_CHALLAN)
        val COPY_LABELS: List<String> = listOf(
            "ORIGINAL FOR RECIPIENT",
            "DUPLICATE FOR TRANSPORTER",
            "TRIPLICATE FOR SUPPLIER"
        )

        fun fromName(raw: String?): GstDocType = when (raw?.trim()?.lowercase()) {
            "tax_invoice", "tax-invoice", "invoice" -> TAX_INVOICE
            "bill_of_supply", "bill-of-supply", "bos", "composition" -> BILL_OF_SUPPLY
            "quotation", "quote", "quo" -> QUOTATION
            "sales_order", "sales-order", "so" -> SALES_ORDER
            "proforma", "estimate", "est" -> PROFORMA
            "delivery_challan", "delivery-challan", "dc", "challan" -> DELIVERY_CHALLAN
            "credit_note", "credit-note", "cn" -> CREDIT_NOTE
            else -> entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TAX_INVOICE
        }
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
    DEBIT_RETURN("Purchase Return"),
    DAMAGED("Damaged"),
    LOST("Lost"),
    FOUND("Found"),
    OPENING("Opening Stock"),
    ADJUSTMENT("Adjustment");

    companion object {
        fun fromName(raw: String?): GstStockMoveType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ADJUSTMENT
    }
}

enum class GstOrderStatus(val label: String) {
    OPEN("Open"),
    PARTIAL("Partial"),
    RECEIVED("Received"),
    CANCELLED("Cancelled");

    companion object {
        fun fromName(raw: String?): GstOrderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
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

    val UT_WITHOUT_LEGISLATURE: Set<String> = setOf("04", "26", "31", "35", "38")
    val GST_RATES: List<Double> = listOf(0.0, 5.0, 12.0, 18.0, 28.0)
    val COMMON_UNITS: List<String> = listOf(
        "Nos", "Pcs", "Box", "Pack", "Set", "Pair", "Kg", "Gram", "Ton",
        "Ltr", "Mtr", "SqFt", "Rft", "Hrs", "Days", "Month", "Lot", "Service"
    )
    val ADJUSTMENT_REASONS: List<String> = listOf("Damaged", "Lost / Missing", "Found / Surplus", "Count Correction", "Opening Stock")

    fun nameForCode(code: String): String =
        ALL.firstOrNull { it.code == code.trim().padStart(2, '0') }?.name ?: "Maharashtra"

    fun labelForCode(code: String): String {
        val norm = code.trim().padStart(2, '0')
        val name = ALL.firstOrNull { it.code == norm }?.name ?: return norm
        return "$norm - $name"
    }

    fun isUnionTerritoryWithoutLegislature(code: String): Boolean =
        code.trim().padStart(2, '0') in UT_WITHOUT_LEGISLATURE
}

data class GstFirmSettings(
    val firmId: String = "",
    val businessType: GstFirmBusinessType = GstFirmBusinessType.SERVICE_PROVIDER,
    val stateCode: String = "27",
    val invoicePrefix: String = "INV",
    val quotationPrefix: String = "QT",
    val soPrefix: String = "SO",
    val proformaPrefix: String = "EST",
    val bosPrefix: String = "BOS",
    val creditNotePrefix: String = "CN",
    val challanPrefix: String = "DC",
    val poPrefix: String = "PO",
    val dnPrefix: String = "DN",
    val brandPrefix: String = "",
    val separator: String = "/",
    val showFinYear: Boolean = true,
    val numberFormatMode: String = "branded",
    val padDigits: Int = 4,
    val startNumber: Int = 1,
    val dateFormat: String = "dd-mon-yyyy",
    val pdfTemplate: String = "executive",
    val invoiceTheme: String = "warm_stone",
    val roundOffMode: String = "nearest",
    val showBankDetails: Boolean = true,
    val showAmountWords: Boolean = true,
    val showTaxInWords: Boolean = false,
    val showDueDate: Boolean = true,
    val showItemUnit: Boolean = true,
    val showTerms: Boolean = true,
    val showNotes: Boolean = true,
    val showHsnSummary: Boolean = false,
    val showDeclaration: Boolean = false,
    val showCustomerSeal: Boolean = false,
    val showSystemGeneratedNote: Boolean = false,
    val showUpi: Boolean = false,
    val showRoundOff: Boolean = true,
    val lowStockThreshold: Double = 5.0,
    val openingCashBalance: Double = 0.0,
    val openingBankBalance: Double = 0.0,
    val openingBalanceDate: String = "",
    val bankName: String = "",
    val bankAccountName: String = "",
    val bankAccountNumber: String = "",
    val bankAccountType: String = "CURRENT",
    val bankIfsc: String = "",
    val upiId: String = "",
    val terms: String = "1. Payment due within 30 days of invoice date.\n2. Subject to local jurisdiction.",
    val declaration: String = "We declare that this invoice shows the actual price of the goods/services described and that all particulars are true and correct.",
    val signatureLabel: String = "AUTHORIZED SIGNATORY",
    val gstSlabsCsv: String = "0,5,18,40",
    val includeLegacySlabs: Boolean = false,
    val defaultGstRate: Double = 18.0,
    val ewayThreshold: Double = 50000.0,
    val tds194cIndPct: Double = 1.0,
    val tds194cCoPct: Double = 2.0,
    val clientPosJson: String = "",
    val filingChecksJson: String = "",
    val countersByFy: Map<String, Map<String, Int>> = emptyMap()
) {
    val isTrader: Boolean get() = businessType == GstFirmBusinessType.TRADER
    val layout: GstInvoiceLayout get() = GstInvoiceLayout.fromId(pdfTemplate)
    val themePalette: GstInvoiceThemePalette get() = GstInvoiceThemes.byId(invoiceTheme)

    fun activeGstSlabs(alwaysInclude: Double? = null): List<Double> {
        val parsed = com.example.util.CrewBookRuleEngine.parseSlabsCsv(gstSlabsCsv)
        return com.example.util.CrewBookRuleEngine.resolveActiveGstSlabs(
            customSlabs = if (includeLegacySlabs) (parsed + listOf(12.0, 28.0)).distinct().sorted() else parsed,
            includeLegacy = includeLegacySlabs,
            alwaysIncludeRate = alwaysInclude
        )
    }

    fun prefixFor(type: GstDocType): String = when (type) {
        GstDocType.TAX_INVOICE -> invoicePrefix.ifBlank { "INV" }
        GstDocType.QUOTATION -> quotationPrefix.ifBlank { "QT" }
        GstDocType.SALES_ORDER -> soPrefix.ifBlank { "SO" }
        GstDocType.PROFORMA -> proformaPrefix.ifBlank { "EST" }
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
    val firmId: String = "",
    val type: GstPartyType = GstPartyType.CUSTOMER,
    val name: String = "",
    val gstin: String = "",
    val stateCode: String = "27",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val shippingAddress: String = "",
    val creditDays: Int = 30,
    val creditLimit: Double = 0.0,
    val openingBalance: Double = 0.0,
    val openingIsDebit: Boolean = true,
    val notes: String = "",
    val updatedAtMs: Long = 0L
)

data class GstItem(
    val id: String = "",
    val firmId: String = "",
    val type: GstItemType = GstItemType.SERVICE,
    val name: String = "",
    val hsnSac: String = "9985",
    val unit: String = "Month",
    val altUnit: String = "",
    val unitFactor: Double = 1.0,
    val skuBarcode: String = "",
    val category: String = "",
    val brand: String = "",
    val mrp: Double = 0.0,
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
    val hasAltUnit: Boolean get() = altUnit.isNotBlank() && unitFactor > 1.0001
    val altUnitStockLabel: String
        get() = if (!hasAltUnit) "" else {
            val fullBoxes = (currentStock / unitFactor).toInt()
            val rem = currentStock - fullBoxes * unitFactor
            if (rem > 0.01) "$fullBoxes $altUnit + ${"%.2f".format(rem).trimEnd('0').trimEnd('.')} $unit"
            else "$fullBoxes $altUnit"
        }
}

data class GstLineItem(
    val itemId: String = "",
    val name: String = "",
    val description: String = "",
    val itemType: GstItemType = GstItemType.SERVICE,
    val hsnSac: String = "",
    val quantity: Double = 1.0,
    val unit: String = "Nos",
    val baseUnit: String = "",
    val altUnitUsed: Boolean = false,
    val unitFactor: Double = 1.0,
    val freeQty: Double = 0.0,
    val serialNo: String = "",
    val returnCondition: String = "Good", // "Good" returns to stock; "Damaged" does not
    val rate: Double = 0.0,
    val discountType: String = "percent", // "percent" | "fixed"
    val discountValue: Double = 0.0,
    val discountPct: Double = 0.0,
    val billDiscShare: Double = 0.0,
    val purchaseCost: Double = 0.0,
    val isDeliveryCharge: Boolean = false,
    val gstRate: Double = 0.0,
    val grossAmount: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxableValue: Double = 0.0,
    val cgstRate: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstRate: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val utgstRate: Double = 0.0,
    val utgstAmount: Double = 0.0,
    val igstRate: Double = 0.0,
    val igstAmount: Double = 0.0,
    val lineTotal: Double = 0.0
) {
    val effectiveBaseQty: Double
        get() = quantity * (if (unitFactor > 0.0) unitFactor else 1.0)
    val effectiveStockQty: Double
        get() = (quantity + freeQty.coerceAtLeast(0.0)) * (if (unitFactor > 0.0) unitFactor else 1.0)
}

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
    val partyEmail: String = "",
    val partyAddress: String = "",
    val shippingAddress: String = "",
    val placeOfSupplyCode: String = "27",
    val isInterState: Boolean = false,
    val isIntraUt: Boolean = false,
    val issueDate: String = "",
    val dueDate: String = "",
    val linkedDocId: String = "",
    val linkedDocNumber: String = "",
    val absorbedChallanIds: List<String> = emptyList(),
    val poNumber: String = "",
    val buyerOrderDate: String = "",
    val deliveryNote: String = "",
    val vehicleNumber: String = "",
    val transportMode: String = "",
    val dispatchedThrough: String = "",
    val dispatchFrom: String = "",
    val destination: String = "",
    val servicePeriodFrom: String = "",
    val servicePeriodTo: String = "",
    val paymentTerms: String = "",
    val deliveryTerms: String = "",
    val copyLabel: String = "ORIGINAL FOR RECIPIENT",
    val isTaxInclusive: Boolean = false,
    val billDiscountType: String = "fixed", // "fixed" | "percent"
    val billDiscountValue: Double = 0.0,
    val billDiscountBeforeGst: Boolean = false,
    val billDiscountAmount: Double = 0.0,
    val roundOffMode: String = "nearest", // "nearest" | "up" | "down"
    val roundOffManual: Double? = null,
    val lines: List<GstLineItem> = emptyList(),
    val stockApplied: Map<String, Double> = emptyMap(),
    val subtotal: Double = 0.0,
    val discountTotal: Double = 0.0,
    val taxableTotal: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val utgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val roundOff: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val receivedNowAmount: Double = 0.0,
    val receivedNowMode: String = "",
    val estimatedProfit: Double = 0.0,
    val status: GstDocStatus = GstDocStatus.DRAFT,
    val workDetails: String = "",
    val notes: String = "",
    val customTerms: String = "",
    val internalNote: String = "",
    val amountInWords: String = "",
    val updatedAtMs: Long = 0L
) {
    val balanceDue: Double
        get() = (grandTotal - paidAmount).coerceAtLeast(0.0)
    val totalTax: Double
        get() = cgstTotal + sgstTotal + utgstTotal + igstTotal
}

data class GstPurchaseOrder(
    val id: String = "",
    val firmId: String = "",
    val poNumber: String = "",
    val fyKey: String = "",
    val vendorId: String = "",
    val vendorName: String = "",
    val vendorGstin: String = "",
    val vendorStateCode: String = "27",
    val issueDate: String = "",
    val expectedDate: String = "",
    val lines: List<GstLineItem> = emptyList(),
    val taxableTotal: Double = 0.0,
    val totalTax: Double = 0.0,
    val grandTotal: Double = 0.0,
    val status: GstOrderStatus = GstOrderStatus.OPEN,
    val notes: String = "",
    val updatedAtMs: Long = 0L
)

data class GstPurchaseBill(
    val id: String = "",
    val firmId: String = "",
    val billNumber: String = "",
    val vendorInvoiceNo: String = "",
    val fyKey: String = "",
    val vendorId: String = "",
    val vendorName: String = "",
    val vendorGstin: String = "",
    val vendorStateCode: String = "27",
    val firmStateCode: String = "27",
    val isInterState: Boolean = false,
    val isIntraUt: Boolean = false,
    val billDate: String = "",
    val dueDate: String = "",
    val linkedPoId: String = "",
    val linkedPoNumber: String = "",
    val lines: List<GstLineItem> = emptyList(),
    val stockApplied: Map<String, Double> = emptyMap(),
    val taxableTotal: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val utgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val roundOff: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val status: GstDocStatus = GstDocStatus.SENT,
    val notes: String = "",
    val updatedAtMs: Long = 0L
) {
    val balanceDue: Double get() = (grandTotal - paidAmount).coerceAtLeast(0.0)
    val totalTax: Double get() = cgstTotal + sgstTotal + utgstTotal + igstTotal
}

data class GstDebitNote(
    val id: String = "",
    val firmId: String = "",
    val dnNumber: String = "",
    val fyKey: String = "",
    val vendorId: String = "",
    val vendorName: String = "",
    val vendorGstin: String = "",
    val vendorStateCode: String = "27",
    val firmStateCode: String = "27",
    val isInterState: Boolean = false,
    val issueDate: String = "",
    val linkedPurchaseId: String = "",
    val linkedPurchaseNumber: String = "",
    val reason: String = "",
    val lines: List<GstLineItem> = emptyList(),
    val stockApplied: Map<String, Double> = emptyMap(),
    val taxableTotal: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val utgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val grandTotal: Double = 0.0,
    val updatedAtMs: Long = 0L
) {
    val totalTax: Double get() = cgstTotal + sgstTotal + utgstTotal + igstTotal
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
    val firmId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val moveType: GstStockMoveType = GstStockMoveType.ADJUSTMENT,
    val qtyDelta: Double = 0.0,
    val reason: String = "",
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
    val utgstAmount: Double = 0.0,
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
    val utgstTotal: Double = 0.0,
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
    val purchaseOrders: List<GstPurchaseOrder> = emptyList(),
    val purchases: List<GstPurchaseBill> = emptyList(),
    val debitNotes: List<GstDebitNote> = emptyList(),
    val maxShardBytes: Int = 0,
    val totalCloudBytes: Int = 0,
    val isLoaded: Boolean = false
)

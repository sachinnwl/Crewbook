package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "AiCopilotViewModel"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_SCAN_EDGE_PX = 1280

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiBusinessContext(
    val firmScopeLabel: String,
    val monthLabel: String,
    val totalActiveCrew: Int,
    val totalInactiveCrew: Int,
    val kycPendingCount: Int,
    val currentMonthPayrollTotal: Double,
    val currentMonthPaidCount: Int,
    val pendingSlipsCount: Int,
    val pendingSlipsTotal: Double,
    val alertCount: Int,
    val alertSummaries: List<String>,
    val siteSummaries: List<String>,
    val gstBilledFy: Double,
    val gstCollectedFy: Double,
    val gstOutstanding: Double,
    val gstOverdueCount: Int,
    val gstLowStockCount: Int,
    val gstAging0To30: Double,
    val gstAging31To60: Double,
    val gstAging60Plus: Double
) {
    fun toPromptSnapshot(): String = buildString {
        appendLine("Scope: $firmScopeLabel | Month: $monthLabel")
        appendLine("Crew: $totalActiveCrew active, $totalInactiveCrew inactive, $kycPendingCount KYC pending")
        appendLine("Payroll: ₹${currentMonthPayrollTotal.roundToInt()} this month ($currentMonthPaidCount paid), $pendingSlipsCount pending slips totaling ₹${pendingSlipsTotal.roundToInt()}")
        if (siteSummaries.isNotEmpty()) {
            appendLine("Sites: ${siteSummaries.take(8).joinToString("; ")}")
        }
        appendLine("Alerts ($alertCount): ${if (alertSummaries.isEmpty()) "None" else alertSummaries.take(8).joinToString(" | ")}")
        appendLine("GST Billing FY: billed ₹${gstBilledFy.roundToInt()}, collected ₹${gstCollectedFy.roundToInt()}, outstanding ₹${gstOutstanding.roundToInt()}, overdue invoices: $gstOverdueCount, low-stock items: $gstLowStockCount")
        appendLine("GST Receivables Aging: 0-30d ₹${gstAging0To30.roundToInt()}, 31-60d ₹${gstAging31To60.roundToInt()}, 60+d ₹${gstAging60Plus.roundToInt()}")
    }
}

data class AiBriefingResult(
    val headline: String,
    val bullets: List<String>,
    val topAction: String,
    val generatedAtMs: Long,
    val syncedToCloud: Boolean = false
)

sealed interface AiBriefingState {
    data object Idle : AiBriefingState
    data object Loading : AiBriefingState
    data class Success(val result: AiBriefingResult) : AiBriefingState
    data class Error(val message: String) : AiBriefingState
}

data class AiScanResult(
    val docKind: String,
    val partyName: String,
    val gstin: String,
    val invoiceNumber: String,
    val date: String,
    val totalAmount: Double,
    val taxAmount: Double,
    val employeeName: String,
    val idNumber: String,
    val notes: String
)

sealed interface AiScanState {
    data object Idle : AiScanState
    data object Loading : AiScanState
    data class Success(val result: AiScanResult) : AiScanState
    data class Error(val message: String) : AiScanState
}

sealed interface AiDraftState {
    data object Idle : AiDraftState
    data object Loading : AiDraftState
    data class Streaming(val text: String) : AiDraftState
    data class Success(val text: String) : AiDraftState
    data class Error(val message: String) : AiDraftState
}

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

sealed interface AiChatStatus {
    data object Idle : AiChatStatus
    data object Loading : AiChatStatus
    data class Error(val message: String) : AiChatStatus
}

enum class DraftMode(val label: String) {
    PAYMENT_REMINDER("Payment Reminder"),
    SALARY_SENT("Salary Sent"),
    WARNING_NOTICE("Warning / Notice"),
    ATTENDANCE_FOLLOW_UP("Attendance Follow-up")
}

enum class DraftLanguage(val label: String) {
    ENGLISH("English"),
    HINDI("Hindi"),
    HINGLISH("Hinglish")
}

class AiCopilotViewModel : ViewModel() {

    private val briefingSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "One sharp executive headline under 12 words summarizing business health"),
            "bullets" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 crisp, actionable bullet points citing real numbers from the snapshot"
            ),
            "topAction" to Schema.string(description = "The single highest-priority action the owner should take today")
        )
    )

    private val scanSchema = Schema.obj(
        properties = mapOf(
            "docKind" to Schema.enumeration(
                values = listOf("GST_INVOICE", "EXPENSE_RECEIPT", "AADHAAR_ID", "PAN_CARD", "BANK_PASSBOOK", "OTHER"),
                description = "Detected document type"
            ),
            "partyName" to Schema.string(description = "Vendor or client legal name if visible, else empty"),
            "gstin" to Schema.string(description = "15-character GSTIN if visible, else empty"),
            "invoiceNumber" to Schema.string(description = "Invoice or bill number if visible, else empty"),
            "date" to Schema.string(description = "Document date in YYYY-MM-DD if visible, else empty"),
            "totalAmount" to Schema.double(description = "Grand total amount in INR if visible, else 0"),
            "taxAmount" to Schema.double(description = "Total GST/tax amount in INR if visible, else 0"),
            "employeeName" to Schema.string(description = "Person full name on KYC/ID/passbook if visible, else empty"),
            "idNumber" to Schema.string(description = "ID/Aadhaar/PAN/account number if visible, else empty"),
            "notes" to Schema.string(description = "Short helpful extraction note or caution about blurry fields")
        )
    )

    private val advisorSystemInstruction: Content by lazy {
        content {
            text(
                "You are CrewBook Copilot, a concise, practical business advisor for an Indian manpower contracting and GST billing owner. " +
                    "Answer strictly using the live CrewBook snapshot provided by the user. Never invent workers, invoices, GSTINs, or Rupee figures not present in the snapshot. " +
                    "Keep responses crisp, direct, and easy to scan in INR (₹)."
            )
        }
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel, withAdvisorSystem: Boolean = false): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = if (withAdvisorSystem) advisorSystemInstruction else null
        )

    private fun createJsonModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy {
        createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, withAdvisorSystem = false)
    }
    private val fallbackTextModel by lazy {
        createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, withAdvisorSystem = false)
    }

    private val primaryAdvisorModel by lazy {
        createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, withAdvisorSystem = true)
    }
    private val fallbackAdvisorModel by lazy {
        createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, withAdvisorSystem = true)
    }

    private val primaryBriefingModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, briefingSchema)
    }
    private val fallbackBriefingModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, briefingSchema)
    }

    private val primaryScanModel by lazy {
        createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, scanSchema)
    }
    private val fallbackScanModel by lazy {
        createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, scanSchema)
    }

    private val _briefingState = MutableStateFlow<AiBriefingState>(AiBriefingState.Idle)
    val briefingState: StateFlow<AiBriefingState> = _briefingState.asStateFlow()

    private val _scanState = MutableStateFlow<AiScanState>(AiScanState.Idle)
    val scanState: StateFlow<AiScanState> = _scanState.asStateFlow()

    private val _draftState = MutableStateFlow<AiDraftState>(AiDraftState.Idle)
    val draftState: StateFlow<AiDraftState> = _draftState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    private val _chatStatus = MutableStateFlow<AiChatStatus>(AiChatStatus.Idle)
    val chatStatus: StateFlow<AiChatStatus> = _chatStatus.asStateFlow()

    private val chatHistory = mutableListOf<Content>()

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun hydrateSavedBriefing(rawJson: String) {
        if (rawJson.isBlank() || _briefingState.value !is AiBriefingState.Idle) return
        try {
            val obj = JSONObject(rawJson)
            val headline = obj.optString("headline", "").trim()
            val arr = obj.optJSONArray("bullets") ?: JSONArray()
            val bullets = (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }
            val topAction = obj.optString("topAction", "").trim()
            val ts = obj.optLong("generatedAtMs", 0L)
            if (headline.isNotBlank() || bullets.isNotEmpty()) {
                _briefingState.value = AiBriefingState.Success(
                    AiBriefingResult(
                        headline = headline,
                        bullets = bullets,
                        topAction = topAction,
                        generatedAtMs = ts,
                        syncedToCloud = true
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not hydrate saved AI briefing", e)
        }
    }

    fun generateBriefing(
        context: AiBusinessContext,
        onSaveBriefing: suspend (String) -> Result<Unit>
    ) {
        viewModelScope.launch {
            _briefingState.value = AiBriefingState.Loading
            val prompt = buildString {
                appendLine("Generate a concise Morning Executive Briefing for the owner of this manpower & GST billing business.")
                appendLine("Use ONLY the real numbers below. Highlight payroll readiness, overdue GST receivables, alerts, and low stock.")
                appendLine()
                appendLine(context.toPromptSnapshot())
            }
            try {
                val jsonText = runWithFallback(primaryBriefingModel, fallbackBriefingModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
                if (jsonText.isBlank()) {
                    _briefingState.value = AiBriefingState.Error("AI returned an empty briefing.")
                    return@launch
                }
                val parsed = JSONObject(jsonText)
                val headline = parsed.optString("headline", "Daily Business Briefing").trim()
                val arr = parsed.optJSONArray("bullets") ?: JSONArray()
                val bullets = (0 until arr.length())
                    .mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }
                    .take(5)
                val topAction = parsed.optString("topAction", "").trim()
                val nowMs = System.currentTimeMillis()

                val syncPayload = JSONObject().apply {
                    put("headline", headline)
                    put("bullets", JSONArray(bullets))
                    put("topAction", topAction)
                    put("generatedAtMs", nowMs)
                }.toString()

                val saveRes = onSaveBriefing(syncPayload)
                if (saveRes.isFailure) {
                    Log.w(TAG, "Briefing generated but cloud sync failed", saveRes.exceptionOrNull())
                }
                _briefingState.value = AiBriefingState.Success(
                    AiBriefingResult(
                        headline = headline,
                        bullets = bullets,
                        topAction = topAction,
                        generatedAtMs = nowMs,
                        syncedToCloud = saveRes.isSuccess
                    )
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Briefing timed out after fallback", e)
                _briefingState.value = AiBriefingState.Error("Briefing timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate briefing", e)
                _briefingState.value = AiBriefingState.Error(e.localizedMessage ?: "Failed to generate briefing.")
            }
        }
    }

    fun scanDocumentImage(bitmap: Bitmap) {
        viewModelScope.launch {
            _scanState.value = AiScanState.Loading
            try {
                val scaled = downscaleBitmap(bitmap, MAX_SCAN_EDGE_PX)
                val prompt = content {
                    image(scaled)
                    text(
                        "Extract structured details from this Indian business document (GST invoice, expense receipt, Aadhaar, PAN, or bank passbook). " +
                            "Leave fields empty or 0 if not clearly visible. Do not guess digits."
                    )
                }
                val jsonText = runWithFallback(primaryScanModel, fallbackScanModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
                if (jsonText.isBlank()) {
                    _scanState.value = AiScanState.Error("AI could not read this image. Try a clearer photo.")
                    return@launch
                }
                val parsed = JSONObject(jsonText)
                _scanState.value = AiScanState.Success(
                    AiScanResult(
                        docKind = parsed.optString("docKind", "OTHER"),
                        partyName = parsed.optString("partyName", ""),
                        gstin = parsed.optString("gstin", "").uppercase(),
                        invoiceNumber = parsed.optString("invoiceNumber", ""),
                        date = parsed.optString("date", ""),
                        totalAmount = parsed.optDouble("totalAmount", 0.0).let { if (it.isNaN()) 0.0 else it },
                        taxAmount = parsed.optDouble("taxAmount", 0.0).let { if (it.isNaN()) 0.0 else it },
                        employeeName = parsed.optString("employeeName", ""),
                        idNumber = parsed.optString("idNumber", ""),
                        notes = parsed.optString("notes", "")
                    )
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Document scan timed out after fallback", e)
                _scanState.value = AiScanState.Error("Scan timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document scan failed", e)
                _scanState.value = AiScanState.Error(e.localizedMessage ?: "Failed to scan document.")
            }
        }
    }

    fun clearScan() {
        _scanState.value = AiScanState.Idle
    }

    fun draftMessage(
        mode: DraftMode,
        language: DraftLanguage,
        recipient: String,
        details: String,
        firmName: String
    ) {
        viewModelScope.launch {
            _draftState.value = AiDraftState.Loading
            val prompt = buildString {
                appendLine("Write a ready-to-send WhatsApp message for an Indian manpower contracting & GST business.")
                appendLine("Sender company: ${firmName.ifBlank { "CrewBook Business" }}")
                appendLine("Message type: ${mode.label}")
                appendLine("Language: ${language.label}")
                appendLine("Recipient: ${recipient.ifBlank { "Sir/Madam" }}")
                appendLine("Key details/amounts/dates: ${details.ifBlank { "General polite follow-up" }}")
                appendLine("Keep it concise, professional, polite, plain WhatsApp formatting, no placeholder brackets left unfilled unless essential.")
            }
            try {
                val fullText = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                    _draftState.value = AiDraftState.Loading
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _draftState.value = AiDraftState.Streaming(buffer.toString())
                        }
                    }
                    buffer.toString()
                }
                if (fullText.isNotBlank()) {
                    _draftState.value = AiDraftState.Success(fullText.trim())
                } else {
                    _draftState.value = AiDraftState.Error("AI returned an empty draft.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Message draft timed out after fallback", e)
                _draftState.value = AiDraftState.Error("Draft generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Message draft failed", e)
                _draftState.value = AiDraftState.Error(e.localizedMessage ?: "Failed to generate draft.")
            }
        }
    }

    fun sendAdvisorQuestion(question: String, context: AiBusinessContext) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        val userMsgId = "u_${System.currentTimeMillis()}"
        val modelMsgId = "m_${System.currentTimeMillis() + 1}"
        _chatMessages.value = _chatMessages.value + AiChatMessage(userMsgId, isUser = true, text = trimmed)
        _chatStatus.value = AiChatStatus.Loading

        val groundedPrompt = if (chatHistory.isEmpty()) {
            "Live CrewBook Snapshot:\n${context.toPromptSnapshot()}\n\nOwner Question: $trimmed"
        } else {
            "(Updated Snapshot: ${context.toPromptSnapshot().replace("\n", " | ")})\n\nOwner Question: $trimmed"
        }

        viewModelScope.launch {
            try {
                val replyText = runWithFallback(primaryAdvisorModel, fallbackAdvisorModel) { model ->
                    val chat = model.startChat(history = chatHistory.toList())
                    val buffer = StringBuilder()
                    var addedBubble = false
                    chat.sendMessageStream(groundedPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            val snapshot = buffer.toString()
                            if (!addedBubble) {
                                addedBubble = true
                                _chatMessages.value = _chatMessages.value + AiChatMessage(
                                    id = modelMsgId,
                                    isUser = false,
                                    text = snapshot,
                                    isStreaming = true
                                )
                            } else {
                                _chatMessages.value = _chatMessages.value.map { msg ->
                                    if (msg.id == modelMsgId) msg.copy(text = snapshot, isStreaming = true) else msg
                                }
                            }
                        }
                    }
                    buffer.toString()
                }
                if (replyText.isNotBlank()) {
                    chatHistory.add(content("user") { text(groundedPrompt) })
                    chatHistory.add(content("model") { text(replyText) })
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == modelMsgId) msg.copy(text = replyText.trim(), isStreaming = false) else msg
                    }
                    _chatStatus.value = AiChatStatus.Idle
                } else {
                    _chatStatus.value = AiChatStatus.Error("AI returned an empty answer.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Advisor timed out after fallback", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == modelMsgId && it.text.isBlank() }
                _chatStatus.value = AiChatStatus.Error("Answer timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Advisor question failed", e)
                _chatMessages.value = _chatMessages.value.filterNot { it.id == modelMsgId && it.text.isBlank() }
                _chatStatus.value = AiChatStatus.Error(e.localizedMessage ?: "Failed to answer question.")
            }
        }
    }

    fun clearChat() {
        chatHistory.clear()
        _chatMessages.value = emptyList()
        _chatStatus.value = AiChatStatus.Idle
    }

    private fun downscaleBitmap(source: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxEdge) return source
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val targetW = (source.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }
}

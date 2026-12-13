package com.ezfinance.app.ui.feature.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.capture.CaptureDetection
import com.ezfinance.app.data.capture.CaptureKind
import com.ezfinance.app.data.capture.GroupRef
import com.ezfinance.app.data.capture.KindRefs
import com.ezfinance.app.data.capture.ManageKind
import com.ezfinance.app.data.capture.QuickActionTile
import com.ezfinance.app.data.capture.tileBias
import com.ezfinance.app.data.capture.ScanEngine
import com.ezfinance.app.data.capture.ScanEnhanceNoKeyException
import com.ezfinance.app.data.capture.ScanImageIO
import com.ezfinance.app.data.capture.enhanceScanImage
import com.ezfinance.app.data.capture.ScanLineItem
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.capture.VoiceRecognizer
import com.ezfinance.app.data.capture.buildCaptureSentence
import com.ezfinance.app.data.capture.categoryHintFor
import com.ezfinance.app.data.capture.categorySuggestion
import com.ezfinance.app.data.capture.detectCaptureKind
import com.ezfinance.app.data.capture.isComplexCaptureIntent
import com.ezfinance.app.data.capture.parseScan
import com.ezfinance.app.data.capture.parseScanLineItems
import com.ezfinance.app.data.capture.parseVoice
import com.ezfinance.app.data.capture.voiceErrorMessage
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.ContactsSnapshot
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.TransactionInput
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.TransferInput
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.GlassButton
import com.ezfinance.app.ui.common.GlassButtonKind
import com.ezfinance.app.ui.common.DownloadIcon
import com.ezfinance.app.ui.common.FlagIcon
import com.ezfinance.app.ui.common.GroupPeopleIcon
import com.ezfinance.app.ui.common.MicIcon
import com.ezfinance.app.ui.common.PersonIcon
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.RepeatIcon
import com.ezfinance.app.ui.common.ScanIcon
import com.ezfinance.app.ui.common.StopIcon
import com.ezfinance.app.ui.common.SwapIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.TargetIcon
import com.ezfinance.app.ui.feature.voice.formatCaptureAmount
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Why the sheet was opened (FAB satellite / deep link / Munim quick action). */
enum class QuickAddIntent { NONE, VOICE, SCAN }

data class DepOverride(val label: String, val id: String? = null)

data class DepFieldUi(
    val key: String,
    val label: String,
    val valueLabel: String? = null,
    val valueId: String? = null,
    val req: Boolean = true,
    val suggestedTag: String? = null,
)

data class SegOptionUi(val label: String, val value: String, val on: Boolean)

data class QuickCardData(
    val id: String,
    val kind: CaptureKind,
    val icon: ImageVector,
    val title: String,
    val sub: String,
    val chips: List<String>,
    val amountLabel: String,
    val dirLabel: String? = null,
    val missingAmount: Boolean = false,
    val dirIn: Boolean = false,
    val rawAmount: Double? = null,
    val dateStr: String,
    val categoryName: String? = null,
    val fields: List<DepFieldUi> = emptyList(),
    val seg: List<SegOptionUi>? = null,
)

data class CardStateUi(
    val status: String = "pending",
    val editing: Boolean = false,
    val overrideTitle: String? = null,
    val overrideAmount: Double? = null,
    val overrideAmountLabel: String? = null,
    val depOverrides: Map<String, DepOverride> = emptyMap(),
    val segLabel: String? = null,
    val kindOverride: CaptureKind? = null,
    val dismissed: Boolean = false,
    val createdIds: List<String> = emptyList(),
    val busy: Boolean = false,
    val draftTitle: String = "",
    val draftAmount: String = "",
    val draftDeps: Map<String, String> = emptyMap(),
)

data class ReviewDraft(
    val cardId: String,
    val dirIn: Boolean,
    val amount: String,
    val title: String,
    val dateStr: String,
    val accountId: String?,
    val categoryId: String?,
)

data class ScanItemUi(val title: String, val amount: Double, val dirIn: Boolean, val dateStr: String)

data class QuickAddUiState(
    val menuOpen: Boolean = true,
    val mgmt: ManageKind? = null,
    val input: String = "",
    val parse: VoiceParse? = null,
    val detection: CaptureDetection? = null,
    val listening: Boolean = false,
    val voiceError: String? = null,
    val permissionDenied: Boolean = false,
    val scanBusy: Boolean = false,
    val scanError: String? = null,
    val scanFailed: Boolean = false,
    val scanVisible: Boolean = false,
    val scanItems: List<ScanItemUi> = emptyList(),
    val scanThumb: Bitmap? = null,
    val cardStates: Map<String, CardStateUi> = emptyMap(),
    val openDep: Pair<String, String>? = null,
    val review: ReviewDraft? = null,
    val error: String? = null,
    val refsTick: Int = 0,
    val editFocusField: String? = null,
    val scanConfidencePct: Int = 95,
)

class QuickAddViewModel(
    private val recognizer: VoiceRecognizer,
    private val appContext: Context,
    private val transactionsRepo: TransactionsRepository = TransactionsRepository(),
    private val ledgerRepo: LedgerRepository = LedgerRepository(),
    private val groupsRepo: GroupsRepository = GroupsRepository(),
    private val goalsRepo: GoalsRepository = GoalsRepository(),
    private val contactsRepo: ContactsRepository = ContactsRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(QuickAddUiState())
    val state: StateFlow<QuickAddUiState> = _state.asStateFlow()

    private var accounts: List<AccountRow> = emptyList()
    private var categories: List<CategoryRow> = emptyList()
    private var contacts: List<com.ezfinance.app.data.repository.ContactSummary> = emptyList()
    private var groups: List<GroupSummary> = emptyList()
    private var goals: List<GoalItem> = emptyList()
    private var defaultAccountId: String? = null
    private var groupRefs: List<GroupRef> = emptyList()
    private var scanFullBitmap: Bitmap? = null

    fun accountLabels(): List<Pair<String, String>> = accounts.map { it.name to it.id }

    fun categoryLabels(dirIn: Boolean): List<Pair<String, String>> =
        categories.filter { it.kind == if (dirIn) "income" else "expense" }.map { it.name to it.id }

    fun editFocusField(): String? = _state.value.editFocusField

    fun currentInputText(): String = _state.value.input

    fun isComplex(card: QuickCardData): Boolean =
        card.id == "main" && _state.value.parse != null && isComplexCaptureIntent(_state.value.input)

    fun isLowScan(card: QuickCardData): Boolean =
        card.id.startsWith("scan-") && _state.value.scanConfidencePct < 75

    fun enhanceScanCard(cardId: String) {
        val bitmap = scanFullBitmap ?: return
        val index = cardId.removePrefix("scan-").toIntOrNull() ?: return
        updateCardState(cardId) { it.copy(busy = true) }
        viewModelScope.launch {
            val result = enhanceScanImage(
                bitmap = bitmap,
                store = com.ezfinance.app.data.munim.MunimStore(appContext),
                client = com.ezfinance.app.data.munim.MunimClient(),
                audit = com.ezfinance.app.data.munim.MunimAuditRepository(),
                auditItemId = cardId,
            )
            result.fold(
                onSuccess = { enh ->
                    _state.update { s ->
                        val items = s.scanItems.toMutableList()
                        if (index in items.indices) {
                            val cur = items[index]
                            items[index] = cur.copy(
                                title = enh.merchant?.takeIf { it.isNotBlank() } ?: cur.title,
                                amount = enh.amount ?: cur.amount,
                                dirIn = when (enh.direction?.lowercase()) {
                                    "credit", "in" -> true
                                    "debit", "out" -> false
                                    else -> cur.dirIn
                                },
                                dateStr = enh.dateIso ?: cur.dateStr,
                            )
                        }
                        s.copy(
                            scanItems = items,
                            scanConfidencePct = minOf(99, maxOf(s.scanConfidencePct + 15, 85)),
                            cardStates = s.cardStates + (cardId to cardStateOf(s, cardId).copy(busy = false)),
                            error = null,
                        )
                    }
                },
                onFailure = { e ->
                    updateCardState(cardId) { it.copy(busy = false) }
                    _state.update {
                        it.copy(
                            error = if (e is ScanEnhanceNoKeyException) {
                                "Add a provider key in Settings → Munim to enhance scans."
                            } else {
                                "Munim enhance failed: ${e.message}"
                            },
                        )
                    }
                },
            )
        }
    }

    init {
        viewModelScope.launch { loadRefs() }
    }

    private val currentUserId: String? get() = SupabaseProvider.client.auth.currentUserOrNull()?.id

    private suspend fun loadRefs() {
        val tx = transactionsRepo.load().getOrNull()
        accounts = tx?.accounts.orEmpty()
        categories = tx?.categories.orEmpty()
        defaultAccountId = tx?.items.orEmpty()
            .filter { it.accountId != null }
            .groupingBy { it.accountId!! }
            .eachCount()
            .maxByOrNull { it.value }?.key
            ?: accounts.firstOrNull()?.id
        contacts = contactsRepo.load().getOrNull()?.contacts.orEmpty()
        groups = groupsRepo.load().getOrDefault(emptyList())
        goals = goalsRepo.load().getOrNull()?.goals.orEmpty()
        val namesById = contacts.associate { it.contact.id to it.contact.name }
        groupRefs = groups.map { g ->
            GroupRef(g.id, g.name, g.memberNets.mapNotNull { namesById[it.memberId] }.distinct())
        }
        _state.update { it.copy(refsTick = it.refsTick + 1) }
    }

    private fun kindRefs(): KindRefs = KindRefs(
        accountTokens = accounts.flatMap { a ->
            listOf(a.name.lowercase(Locale.US)) +
                a.name.lowercase(Locale.US).split(" ") +
                (Regex("""\d{4,}""").find(a.notes.orEmpty())?.value?.takeLast(4)?.let { listOf(it) } ?: emptyList())
        }.distinct() + listOf("hdfc", "icici", "sbi", "kotak", "axis"),
        contactTokens = contacts.flatMap { it.contact.name.lowercase(Locale.US).split(" ") }.filter { it.isNotBlank() }.distinct(),
        groupNames = groups.map { it.name },
        goalNames = goals.map { it.goal.name },
    )

    private fun fmtShort(iso: String?): String = if (iso == null) "" else
        runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)) }.getOrDefault(iso)

    private fun accountByToken(token: String?): AccountRow? = token?.let { t ->
        accounts.firstOrNull { a ->
            a.name.lowercase(Locale.US).contains(t) ||
                Regex("""\d{4,}""").find(a.notes.orEmpty())?.value?.takeLast(4) == t
        }
    }

    private fun accountField(key: String, label: String, token: String?): DepFieldUi {
        accountByToken(token)?.let { return DepFieldUi(key, label, it.name, it.id, req = true) }
        val def = accounts.firstOrNull { it.id == defaultAccountId } ?: accounts.firstOrNull()
        return if (def != null) {
            DepFieldUi(key, label, def.name, def.id, req = true, suggestedTag = "default")
        } else {
            DepFieldUi(key, label, null, null, req = true)
        }
    }

    private fun categoryField(text: String, parse: VoiceParse, dirIn: Boolean): DepFieldUi {
        val (name, suggested) = categorySuggestion(text, parse)
        val cat = name?.let { n ->
            categories.firstOrNull { it.name.equals(n, ignoreCase = true) && it.kind == if (dirIn) "income" else "expense" }
        }
        return DepFieldUi(
            "category", "Category", cat?.name ?: name, cat?.id, req = false,
            suggestedTag = if (suggested) "auto" else null,
        )
    }

    private fun resolveCategoryByName(name: String?, dirIn: Boolean): String? =
        name?.let { n -> categories.firstOrNull { it.name.equals(n, ignoreCase = true) && it.kind == if (dirIn) "income" else "expense" }?.id }

    private fun contactByName(name: String?): com.ezfinance.app.data.repository.ContactSummary? =
        name?.let { n -> contacts.firstOrNull { it.contact.name.equals(n, ignoreCase = true) } }

    private fun personField(key: String, label: String, fullName: String?, token: String?): DepFieldUi {
        val contact = contactByName(fullName)
            ?: token?.let { t -> contacts.firstOrNull { it.contact.name.lowercase(Locale.US).startsWith(t) } }
        val display = contact?.contact?.name ?: fullName ?: token?.let { it.replaceFirstChar { c -> c.uppercase() } }
        return DepFieldUi(key, label, display, contact?.contact?.id, req = true)
    }

    private fun groupField(name: String?): DepFieldUi {
        val g = name?.let { n -> groups.firstOrNull { it.name.equals(n, ignoreCase = true) } }
        return DepFieldUi("group", "Group", g?.name ?: name, g?.id, req = true)
    }

    private fun goalField(name: String?): DepFieldUi {
        val g = name?.let { n -> goals.firstOrNull { it.goal.name.equals(n, ignoreCase = true) } }
        return DepFieldUi("goal", "Goal", g?.goal?.name ?: name, g?.goal?.id, req = true)
    }

    fun cardStateOf(s: QuickAddUiState, cardId: String): CardStateUi = s.cardStates[cardId] ?: CardStateUi()

    private fun kindRefsTokens(): KindRefs = kindRefs()

    fun currentCards(s: QuickAddUiState): List<QuickCardData> {
        if (s.scanVisible && s.scanItems.isNotEmpty()) {
            return s.scanItems.mapIndexed { index, item ->
                val st = cardStateOf(s, "scan-$index")
                val catName = categoryHintFor(item.title)
                val cat = catName?.let { n -> categories.firstOrNull { it.name.equals(n, true) && it.kind == "expense" } }
                QuickCardData(
                    id = "scan-$index", kind = if (item.dirIn) CaptureKind.INCOME else CaptureKind.EXPENSE,
                    icon = if (item.dirIn) ArrowInIcon else ArrowOutIcon,
                    title = item.title,
                    sub = listOf(if (item.dirIn) "Money in" else "Money out", fmtShort(item.dateStr)).joinToString(" · "),
                    chips = (cat?.let { listOf(it.name) } ?: emptyList()) + "${s.scanConfidencePct}% sure",
                    amountLabel = "${if (item.dirIn) '+' else '−'}${formatCaptureAmount(item.amount)}",
                    missingAmount = false, dirIn = item.dirIn, rawAmount = item.amount,
                    dateStr = item.dateStr, categoryName = cat?.name,
                    fields = listOf(
                        accountField("account", "Account", null),
                        DepFieldUi("category", "Category", cat?.name, cat?.id, req = false, suggestedTag = if (cat != null) "auto" else null),
                        DepFieldUi("date", "Date", fmtShort(item.dateStr), item.dateStr, req = true),
                    ),
                    seg = listOf(
                        SegOptionUi("Expense", "out", !item.dirIn),
                        SegOptionUi("Income", "in", item.dirIn),
                        SegOptionUi("Transfer", "transfer", false),
                    ),
                )
            }
        }
        val parse = s.parse ?: return emptyList()
        val detection = s.detection ?: return emptyList()
        return listOf(buildParseCard(parse, detection, cardStateOf(s, "main")))
    }

    private fun buildParseCard(parse: VoiceParse, detection: CaptureDetection, st: CardStateUi): QuickCardData {
        val kind = st.kindOverride ?: detection.kind
        val segState = st.segLabel
        val dateField = DepFieldUi("date", "Date", fmtShort(parse.date), parse.date, req = true)
        val token0 = detection.accountTokensFound.firstOrNull()
        val token1 = detection.accountTokensFound.getOrNull(1)
        val base = QuickCardData(
            id = "main", kind = kind, icon = ArrowOutIcon, title = "", sub = "", chips = emptyList(),
            amountLabel = "", dateStr = parse.date ?: LocalDate.now().toString(), rawAmount = parse.amount,
        )
        fun amtField() = DepFieldUi("amount", "Amount", null, null, req = true)
        fun withAmt(fields: List<DepFieldUi>): List<DepFieldUi> =
            if (parse.amount == null) listOf(amtField()) + fields else fields
        fun pctChip() = "${parse.confidencePct}% sure"
        return when (kind) {
            CaptureKind.TRANSFER -> {
                val fromAcc = accountByToken(token0)
                val toAcc = accountByToken(token1)
                val fromField = if (fromAcc != null) {
                    DepFieldUi("fromAccount", "From", fromAcc.name, fromAcc.id, req = true)
                } else {
                    val def = accounts.firstOrNull { it.id == defaultAccountId } ?: accounts.firstOrNull()
                    DepFieldUi("fromAccount", "From", def?.name, def?.id, req = true, suggestedTag = if (def != null) "default" else null)
                }
                base.copy(
                    icon = ArrowOutIcon,
                    title = if (fromAcc != null && toAcc != null) "${fromAcc.name} → ${toAcc.name}" else "Transfer",
                    sub = listOf("Transfer", fmtShort(parse.date)).joinToString(" · "),
                    chips = listOf(pctChip()),
                    seg = listOf(
                        SegOptionUi("Expense", "out", false),
                        SegOptionUi("Income", "in", false),
                        SegOptionUi("Transfer", "transfer", true),
                    ),
                    fields = withAmt(listOf(fromField, DepFieldUi("toAccount", "To", toAcc?.name, toAcc?.id, req = true), dateField)),
                    amountLabel = if (parse.amount == null) "No amount" else "−${formatCaptureAmount(parse.amount)}",
                    dirLabel = if (parse.amount == null) "fill in next step" else null,
                    missingAmount = parse.amount == null, dirIn = false,
                )
            }
            CaptureKind.LEDGER -> {
                val got = segState == "got" || (segState == null && parse.direction == "in")
                base.copy(
                    kind = CaptureKind.LEDGER, dirIn = got, icon = PersonIcon,
                    title = personField("person", "Person", parse.contactName, detection.personToken).valueLabel ?: "Person",
                    sub = listOf(if (got) "You Got" else "You Gave", fmtShort(parse.date)).joinToString(" · "),
                    chips = listOf(pctChip()),
                    seg = listOf(SegOptionUi("You Gave", "gave", !got), SegOptionUi("You Got", "got", got)),
                    fields = withAmt(
                        listOf(
                            personField("person", "Person", parse.contactName, detection.personToken),
                            accountField("account", "Account", token0),
                            DepFieldUi("description", "Description", parse.merchant, null, req = false),
                            categoryField(currentInputText(), parse, got),
                            dateField,
                        ),
                    ),
                    amountLabel = if (parse.amount == null) "No amount" else "${if (got) '+' else '−'}${formatCaptureAmount(parse.amount)}",
                    dirLabel = if (parse.amount == null) "fill in next step" else null, missingAmount = parse.amount == null,
                )
            }
            CaptureKind.SETTLEMENT -> {
                val group = groups.firstOrNull { it.name.equals(detection.groupName, true) }
                base.copy(
                    kind = CaptureKind.SETTLEMENT, dirIn = true, icon = GroupPeopleIcon,
                    title = "${personField("from", "From", null, detection.personToken).valueLabel ?: "Someone"} → You",
                    sub = listOf("${group?.name ?: detection.groupName ?: "Group"} settlement", fmtShort(parse.date)).joinToString(" · "),
                    chips = listOf(pctChip()),
                    fields = withAmt(
                        listOf(
                            DepFieldUi("group", "Group", group?.name ?: detection.groupName, group?.id, req = true),
                            personField("from", "From", null, detection.personToken),
                            DepFieldUi("to", "To", "You", currentUserId, req = true),
                            dateField,
                        ),
                    ),
                    amountLabel = if (parse.amount == null) "No amount" else "+${formatCaptureAmount(parse.amount)}",
                    missingAmount = parse.amount == null,
                )
            }
            CaptureKind.GOAL_CONTRIBUTE -> {
                val deduct = segState == "deduct"
                val goal = goals.firstOrNull { it.goal.name.equals(detection.goalName, true) }
                base.copy(
                    kind = CaptureKind.GOAL_CONTRIBUTE, dirIn = !deduct, icon = TargetIcon, categoryName = "Goal",
                    title = goal?.goal?.name ?: detection.goalName ?: "Goal",
                    sub = if (deduct) "Deduct from goal" else "Add to goal",
                    chips = listOf("Goal", pctChip()),
                    seg = listOf(SegOptionUi("Add", "add", !deduct), SegOptionUi("Deduct", "deduct", deduct)),
                    fields = withAmt(listOf(DepFieldUi("goal", "Goal", goal?.goal?.name ?: detection.goalName, goal?.goal?.id, req = true))),
                    amountLabel = if (parse.amount == null) "No amount" else "${if (deduct) '−' else '+'}${formatCaptureAmount(parse.amount)}",
                    missingAmount = parse.amount == null,
                )
            }
            CaptureKind.GROUP_EXPENSE -> {
                val group = groups.firstOrNull { it.id == parse.groupId } ?: detection.groupName?.let { n ->
                    groups.firstOrNull { it.name.equals(n, true) }
                }
                base.copy(
                    kind = CaptureKind.GROUP_EXPENSE, dirIn = false, icon = GroupPeopleIcon,
                    title = parse.merchant ?: "Split expense",
                    sub = listOf("Money out", fmtShort(parse.date), group?.name?.let { "Split in $it" } ?: if (parse.needsGroupPick) "Pick group next" else null).filterNotNull().joinToString(" · "),
                    chips = listOf(pctChip()),
                    fields = withAmt(
                        listOf(
                            DepFieldUi("group", "Group", group?.name, group?.id, req = true),
                            DepFieldUi("paidBy", "Paid by", "You", currentUserId, req = true),
                            DepFieldUi("splitRule", "Split rule", "Equal", "equal", req = true),
                            categoryField(currentInputText(), parse, false),
                            dateField,
                        ),
                    ),
                    amountLabel = if (parse.amount == null) "No amount" else "−${formatCaptureAmount(parse.amount)}",
                    dirLabel = if (parse.amount == null) "fill in next step" else null, missingAmount = parse.amount == null,
                )
            }
            CaptureKind.UNKNOWN -> base.copy(
                kind = CaptureKind.UNKNOWN, dirIn = false, icon = ReceiptIcon, title = "New entry",
                sub = "Pick a type to continue", chips = listOf(pctChip()),
                seg = listOf(
                    SegOptionUi("Expense", "expense", false), SegOptionUi("Income", "income", false),
                    SegOptionUi("Transfer", "transfer", false), SegOptionUi("Ledger", "ledger", false),
                    SegOptionUi("Split", "split", false), SegOptionUi("Goal add", "goal-add", false),
                ),
                fields = listOf(
                    DepFieldUi("type", "Type", null, null, req = true),
                    amtField(), accountField("account", "Account", token0),
                    categoryField(currentInputText(), parse, false), dateField,
                ),
                amountLabel = if (parse.amount == null) "No amount" else "−${formatCaptureAmount(parse.amount)}",
                dirLabel = "type missing", missingAmount = true,
            )
            else -> {
                val dirIn = segState == "in" || (segState == null && parse.direction == "in")
                base.copy(
                    kind = if (dirIn) CaptureKind.INCOME else CaptureKind.EXPENSE, dirIn = dirIn,
                    icon = if (dirIn) ArrowInIcon else ArrowOutIcon,
                    title = parse.merchant ?: parse.contactName ?: if (dirIn) "Income" else "Payment",
                    sub = listOf(if (dirIn) "Money in" else "Money out", fmtShort(parse.date)).filter { it.isNotBlank() }.joinToString(" · "),
                    chips = (parse.categoryHint?.let { listOf(it) } ?: emptyList()) + pctChip(),
                    seg = listOf(
                        SegOptionUi("Expense", "out", !dirIn),
                        SegOptionUi("Income", "in", dirIn),
                        SegOptionUi("Transfer", "transfer", false),
                    ),
                    fields = withAmt(listOf(accountField("account", "Account", token0), categoryField(currentInputText(), parse, dirIn), dateField)),
                    amountLabel = if (parse.amount == null) "No amount" else "${if (dirIn) '+' else '−'}${formatCaptureAmount(parse.amount)}",
                    dirLabel = if (parse.amount == null) "fill in next step" else null, missingAmount = parse.amount == null,
                    categoryName = parse.categoryHint,
                )
            }
        }
    }

    fun effectiveCard(base: QuickCardData, st: CardStateUi): QuickCardData {
        var amountLabel = st.overrideAmountLabel ?: base.amountLabel
        if (st.overrideAmountLabel == null && (st.segLabel == "in" || st.segLabel == "out") && base.amountLabel != "No amount") {
            val digits = amountLabel.replace(Regex("^[+\\-−]"), "")
            amountLabel = (if (st.segLabel == "in") "+" else "−") + digits
        }
        val fields = base.fields.map { f ->
            val ov = st.depOverrides[f.key]
            f.copy(
                valueLabel = ov?.label ?: f.valueLabel,
                valueId = ov?.id ?: f.valueId,
                suggestedTag = if (ov != null) null else f.suggestedTag,
            )
        }
        return base.copy(
            title = st.overrideTitle ?: base.title,
            amountLabel = amountLabel,
            fields = fields,
            missingAmount = fields.any { it.key == "amount" && it.valueLabel == null } || (base.missingAmount && st.overrideAmount == null),
            chips = listOf(moduleOf(base.kind)) + base.chips,
        )
    }

    private fun moduleOf(kind: CaptureKind): String = when (kind) {
        CaptureKind.LEDGER -> "Ledger"
        CaptureKind.GROUP_EXPENSE, CaptureKind.SETTLEMENT -> "Splitee"
        else -> "Personal"
    }

    fun isAddEnabled(card: QuickCardData, st: CardStateUi): Boolean {
        if (st.status == "added") return false
        val eff = effectiveCard(card, st)
        if (eff.kind == CaptureKind.UNKNOWN) return false
        return eff.fields.none { it.req && it.valueLabel.isNullOrBlank() }
    }

    /* ---------- input / parse ---------- */

    fun onInput(text: String) {
        _state.update { s ->
            s.copy(
                input = text,
                menuOpen = false,
                mgmt = null,
                scanVisible = false,
                cardStates = s.cardStates - "main",
                parse = if (text.isBlank()) null else parseVoice(text, contacts.map { it.contact.name }, groupRefs),
            )
        }
        refreshDetection()
    }

    /* ---------- fused menu (quick actions layer) ---------- */

    fun toggleMenu() {
        val s = _state.value
        _state.update { it.copy(menuOpen = !s.menuOpen, mgmt = if (!s.menuOpen) null else it.mgmt) }
    }

    fun collapseMenu() {
        if (_state.value.menuOpen || _state.value.mgmt != null) {
            _state.update { it.copy(menuOpen = false, mgmt = null) }
        }
    }

    fun openMgmt(kind: ManageKind) {
        _state.update { it.copy(mgmt = kind, menuOpen = false) }
    }

    fun closeMgmt() {
        _state.update { it.copy(mgmt = null, menuOpen = true) }
    }

    /** Tile tap: seed the box, bias the main card's kind/segment, collapse the menu. */
    fun tapTile(tile: QuickActionTile) {
        onInput(tile.seed)
        val bias = tileBias(tile)
        _state.update { s ->
            val states = if (bias != null) {
                val st = cardStateOf(s, "main")
                s.cardStates + ("main" to st.copy(
                    kindOverride = bias.kind ?: st.kindOverride,
                    segLabel = bias.segLabel ?: st.segLabel,
                ))
            } else {
                s.cardStates
            }
            s.copy(menuOpen = false, mgmt = null, cardStates = states)
        }
    }

    private fun refreshDetection() {
        val s = _state.value
        val p = s.parse ?: return _state.update { it.copy(detection = null) }
        _state.update { it.copy(detection = detectCaptureKind(s.input, p, kindRefs())) }
    }

    fun clearInput() {
        val states = _state.value.cardStates - "main"
        _state.update { it.copy(input = "", parse = null, detection = null, cardStates = states, scanVisible = false, scanFailed = false, menuOpen = true, mgmt = null) }
    }

    /* ---------- seg / dropdowns / edit ---------- */

    private fun updateCardState(cardId: String, transform: (CardStateUi) -> CardStateUi) {
        _state.update { s -> s.copy(cardStates = s.cardStates + (cardId to transform(cardStateOf(s, cardId)))) }
    }

    fun onSeg(cardId: String, value: String) {
        updateCardState(cardId) { st ->
            when (value) {
                "expense" -> st.copy(kindOverride = CaptureKind.EXPENSE, segLabel = "out")
                "income" -> st.copy(kindOverride = CaptureKind.INCOME, segLabel = "in")
                "out", "in" -> st.copy(segLabel = value)
                "transfer" -> st.copy(kindOverride = CaptureKind.TRANSFER, segLabel = "transfer")
                "ledger" -> st.copy(kindOverride = CaptureKind.LEDGER, segLabel = null)
                "split" -> st.copy(kindOverride = CaptureKind.GROUP_EXPENSE, segLabel = null)
                "goal-add" -> st.copy(kindOverride = CaptureKind.GOAL_CONTRIBUTE, segLabel = null)
                else -> st.copy(segLabel = value)
            }
        }
    }

    fun onDepOpen(cardId: String, field: String) {
        _state.update { s ->
            val cur = s.openDep
            s.copy(openDep = if (cur?.first == cardId && cur.second == field) null else (cardId to field))
        }
    }

    fun depOptions(card: QuickCardData, fieldKey: String): List<Pair<String, String?>> {
        return when (fieldKey) {
            "account", "fromAccount", "toAccount" -> accounts.map { it.name to it.id }
            "category" -> categories.filter { it.kind == if (card.dirIn) "income" else "expense" }.map { it.name to it.id }
            "person", "from" -> contacts.map { it.contact.name to it.contact.id } + (if (fieldKey == "from" && card.kind == CaptureKind.SETTLEMENT) emptyList() else listOf("+ New person" to null))
            "to", "paidBy" -> listOf("You" to currentUserId) + contacts.map { it.contact.name to it.contact.id }
            "group" -> groups.map { it.name to it.id }
            "goal" -> goals.map { it.goal.name to it.goal.id }
            "splitRule" -> listOf("Equal" to "equal")
            "date" -> {
                val today = LocalDate.now()
                listOf(
                    "Today · ${fmtShort(today.toString())}" to today.toString(),
                    "Yesterday · ${fmtShort(today.minusDays(1).toString())}" to today.minusDays(1).toString(),
                    "Last week · ${fmtShort(today.minusDays(7).toString())}" to today.minusDays(7).toString(),
                    "Last month · ${fmtShort(today.minusMonths(1).toString())}" to today.minusMonths(1).toString(),
                )
            }
            "type" -> listOf("Expense" to "expense", "Income" to "income", "Transfer" to "transfer", "Ledger" to "ledger", "Split" to "split", "Goal add" to "goal-add")
            else -> emptyList()
        }
    }

    fun onDepPick(cardId: String, field: String, label: String, id: String?) {
        if (label.startsWith("+")) {
            startEdit(cardId, focusField = field)
            return
        }
        if (field == "type") {
            onSeg(cardId, label.lowercase(Locale.US))
            _state.update { it.copy(openDep = null) }
            return
        }
        val storedLabel = if (field == "date") label.substringAfter("· ").trim() else label
        updateCardState(cardId) { st ->
            st.copy(depOverrides = st.depOverrides + (field to DepOverride(storedLabel, id)))
        }
        _state.update { it.copy(openDep = null) }
        if (cardId == "main") rebuildTypedFromCard()
    }

    fun startEdit(cardId: String, focusField: String? = null) {
        val s = _state.value
        val base = currentCards(s).firstOrNull { it.id == cardId } ?: return
        val eff = effectiveCard(base, cardStateOf(s, cardId))
        val st = cardStateOf(s, cardId)
        val drafts = eff.fields.associate { it.key to (it.valueLabel ?: "") }
        _state.update { cur ->
            cur.copy(
                cardStates = cur.cardStates + (cardId to st.copy(
                    editing = true,
                    draftTitle = eff.title,
                    draftAmount = st.overrideAmount?.let { formatCaptureAmount(it) } ?: (base.rawAmount?.let { formatCaptureAmount(it) } ?: ""),
                    draftDeps = drafts,
                )),
                editFocusField = focusField,
            )
        }
    }

    fun onDraftChange(cardId: String, field: String, value: String) {
        updateCardState(cardId) { st ->
            when (field) {
                "title" -> st.copy(draftTitle = value)
                "amount" -> st.copy(draftAmount = value)
                else -> st.copy(draftDeps = st.draftDeps + (field to value))
            }
        }
        if (cardId == "main") syncMainSentenceFromEdit()
    }

    fun doneEdit(cardId: String) {
        val s = _state.value
        val st = cardStateOf(s, cardId)
        val base = currentCards(s).firstOrNull { it.id == cardId }
        val amt = st.draftAmount.trim().toDoubleOrNull()
        val dirIn = base?.dirIn ?: false
        val deps = mutableMapOf<String, DepOverride>()
        if (base != null) {
            base.fields.forEach { f ->
                if (f.key == "amount") return@forEach
                val label = st.draftDeps[f.key]?.trim().orEmpty()
                if (label.isNotBlank()) deps[f.key] = DepOverride(label, resolveDepId(f.key, label, base))
            }
        }
        updateCardState(cardId) { cur ->
            cur.copy(
                editing = false,
                overrideTitle = st.draftTitle.trim().takeIf { it.isNotBlank() },
                overrideAmount = amt,
                overrideAmountLabel = amt?.let { (if (dirIn) "+" else "−") + formatCaptureAmount(it) },
                depOverrides = cur.depOverrides + deps,
            )
        }
        if (cardId == "main") rebuildTypedFromCard()
    }

    fun cancelEdit(cardId: String) = updateCardState(cardId) { it.copy(editing = false) }

    fun cancelCard(cardId: String) {
        if (cardId == "main") {
            clearInput()
        } else {
            updateCardState(cardId) { it.copy(dismissed = true) }
            _state.update { it.copy(openDep = null) }
        }
    }

    private fun resolveDepId(field: String, label: String, card: QuickCardData): String? = when (field) {
        "account", "fromAccount", "toAccount" -> accounts.firstOrNull {
            it.name.equals(label, true) || it.name.lowercase(Locale.US).contains(label.lowercase(Locale.US))
        }?.id
        "category" -> resolveCategoryByName(label, card.dirIn)
        "person", "from", "to", "paidBy" -> contacts.firstOrNull { it.contact.name.equals(label, true) }?.contact?.id
        "group" -> groups.firstOrNull { it.name.equals(label, true) }?.id
        "goal" -> goals.firstOrNull { it.goal.name.equals(label, true) }?.goal?.id
        "date" -> label
        "splitRule" -> "equal"
        else -> null
    }

    private fun sentenceKindFor(card: QuickCardData, st: CardStateUi): CaptureKind {
        val k = st.kindOverride ?: card.kind
        return when (k) {
            CaptureKind.EXPENSE, CaptureKind.INCOME -> k
            else -> k
        }
    }

    private fun buildSentence(kind: CaptureKind, title: String, amount: String, dirIn: Boolean, deps: Map<String, String>): String? =
        buildCaptureSentence(kind, title, amount, dirIn, deps)

    private fun rebuildTypedFromCard() {
        val s = _state.value
        val base = currentCards(s).firstOrNull { it.id == "main" } ?: return
        val st = cardStateOf(s, "main")
        val eff = effectiveCard(base, st)
        val deps = eff.fields.associate { it.key to (it.valueLabel ?: "") }
        val kind = sentenceKindFor(base, st)
        val amt = eff.rawAmount?.let { formatCaptureAmount(it) } ?: eff.amountLabel.replace(Regex("^[+\\-−]"), "")
        val sentence = buildCaptureSentence(kind, eff.title, amt, eff.dirIn, deps) ?: return
        _state.update { it.copy(input = sentence, parse = parseVoice(sentence, contacts.map { c -> c.contact.name }, groupRefs)) }
        refreshDetection()
    }

    private fun syncMainSentenceFromEdit() {
        val s = _state.value
        val base = currentCards(s).firstOrNull { it.id == "main" } ?: return
        val st = cardStateOf(s, "main")
        val deps = mutableMapOf<String, String>()
        base.fields.forEach { f -> deps[f.key] = st.draftDeps[f.key] ?: (f.valueLabel ?: "") }
        val kind = sentenceKindFor(base, st)
        val sentence = buildCaptureSentence(kind, st.draftTitle, st.draftAmount, base.dirIn, deps) ?: return
        _state.update { it.copy(input = sentence) }
    }

    /* ---------- voice ---------- */

    fun startListening() {
        if (!recognizer.isAvailable()) {
            _state.update { it.copy(voiceError = "Speech recognition isn't available on this device. Type instead.") }
            return
        }
        _state.update { it.copy(listening = true, voiceError = null, permissionDenied = false, menuOpen = false, mgmt = null) }
        recognizer.start(
            onPartial = { text ->
                _state.update {
                    it.copy(
                        input = text, listening = true, scanVisible = false,
                        parse = parseVoice(text, contacts.map { c -> c.contact.name }, groupRefs),
                        cardStates = it.cardStates - "main",
                    )
                }
                refreshDetection()
            },
            onFinal = { text ->
                _state.update {
                    it.copy(
                        listening = false, input = text, scanVisible = false,
                        parse = parseVoice(text, contacts.map { c -> c.contact.name }, groupRefs),
                        cardStates = it.cardStates - "main",
                    )
                }
                refreshDetection()
            },
            onError = { code ->
                _state.update { it.copy(listening = false, voiceError = voiceErrorMessage(code)) }
            },
        )
    }

    fun stopListening() {
        recognizer.stop()
    }

    fun cancelListening() {
        recognizer.cancel()
        recognizer.destroy()
        _state.update { it.copy(listening = false) }
    }

    fun markPermissionDenied() = _state.update { it.copy(permissionDenied = true, listening = false) }

    /* ---------- scan ---------- */

    fun onScanUri(context: Context, uri: Uri) {
        if (_state.value.scanBusy) return
        _state.update { it.copy(scanBusy = true, scanError = null, scanFailed = false, menuOpen = false, mgmt = null) }
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) { ScanImageIO.decodeNormalized(context, uri) }
            if (bitmap == null) {
                _state.update { it.copy(scanBusy = false, scanError = "Couldn't read that image") }
                return@launch
            }
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val ocrBitmap = ScanImageIO.downscale(bitmap, 2048)
                    val text = ScanEngine().recognizeText(ocrBitmap)
                    text to parseScan(text.lines())
                }
            }
            outcome.fold(
                onSuccess = { (text, result) ->
                    if (result == null) {
                        _state.update {
                            it.copy(scanBusy = false, scanFailed = true, scanVisible = true, scanError = "No amount found in that image")
                        }
                    } else {
                        scanFullBitmap = bitmap
                        val items = parseScanLineItems(text.lines())
                        val dateStr = result.dateIso ?: LocalDate.now().toString()
                        val scanItems = if (items.size >= 2) {
                            items.map { ScanItemUi(it.title, it.amount, false, dateStr) }
                        } else {
                            listOf(
                                ScanItemUi(
                                    title = result.parsed.merchant ?: "Payment",
                                    amount = result.parsed.amount,
                                    dirIn = result.parsed.direction == "credit",
                                    dateStr = dateStr,
                                ),
                            )
                        }
                        _state.update {
                            it.copy(
                                scanBusy = false, scanVisible = true, scanFailed = false,
                                scanConfidencePct = result.confidencePct,
                                scanItems = scanItems,
                                scanThumb = ScanImageIO.downscale(bitmap, 240),
                                cardStates = it.cardStates.filterKeys { k -> !k.startsWith("scan-") },
                            )
                        }
                    }
                },
                onFailure = { e ->
                    _state.update { it.copy(scanBusy = false, scanError = e.message ?: "Scan failed") }
                },
            )
        }
    }

    fun clearScan() = _state.update { it.copy(scanVisible = false, scanFailed = false, scanItems = emptyList(), scanError = null) }

    /* ---------- add / undo ---------- */

    fun addCard(cardId: String) {
        if (cardStateOf(_state.value, cardId).busy) return
        updateCardState(cardId) { it.copy(busy = true) }
        _state.update { it.copy(error = null) }
        viewModelScope.launch {
            runCatching { performAdd(cardId, null) }.fold(
                onSuccess = { ids ->
                    updateCardState(cardId) { it.copy(status = "added", createdIds = ids, busy = false) }
                    _state.update { it.copy(review = null) }
                },
                onFailure = { e ->
                    _state.update { s -> s.copy(error = e.message, cardStates = s.cardStates + (cardId to cardStateOf(s, cardId).copy(busy = false))) }
                },
            )
        }
    }

    private fun depIdOf(eff: QuickCardData, st: CardStateUi, key: String): String? =
        st.depOverrides[key]?.id ?: eff.fields.firstOrNull { it.key == key }?.valueId

    private fun depLabelOf(eff: QuickCardData, st: CardStateUi, key: String): String? =
        st.depOverrides[key]?.label ?: eff.fields.firstOrNull { it.key == key }?.valueLabel

    private suspend fun performAdd(cardId: String, review: ReviewDraft?): List<String> {
        val s = _state.value
        val base = currentCards(s).firstOrNull { it.id == cardId } ?: error("Card not found")
        val st = cardStateOf(s, cardId)
        val eff = effectiveCard(base, st)
        val amount = review?.amount?.toDoubleOrNull() ?: eff.rawAmount ?: error("Amount is missing")
        val title = review?.title?.takeIf { it.isNotBlank() } ?: eff.title
        val date = review?.dateStr?.takeIf { it.isNotBlank() } ?: eff.dateStr
        fun depId(key: String): String? {
            if (review != null) {
                when (key) {
                    "account", "fromAccount" -> review.accountId?.let { return it }
                    "category" -> review.categoryId?.let { return it }
                }
            }
            return depIdOf(eff, st, key)
        }
        fun depLabel(key: String): String? = depLabelOf(eff, st, key)
        return when (eff.kind) {
            CaptureKind.EXPENSE, CaptureKind.INCOME -> {
                val accId = depId("account") ?: error("Pick an account")
                val tx = transactionsRepo.create(
                    TransactionInput(title, amount, if (eff.dirIn) "in" else "out", date, accId, depId("category")),
                ).getOrThrow()
                listOf(tx.id)
            }
            CaptureKind.TRANSFER -> transactionsRepo.createTransfer(
                TransferInput(
                    amount = amount,
                    fromAccountId = depId("fromAccount") ?: error("Pick the from account"),
                    toAccountId = depId("toAccount") ?: error("Pick the to account"),
                    date = date, description = title,
                ),
            ).getOrThrow()
            CaptureKind.LEDGER -> {
                var contactId = depId("person")
                if (contactId == null) {
                    val name = depLabel("person") ?: error("Pick a person")
                    contactId = contactsRepo.create(ContactInput(name = name, type = "other", phone = null, email = null))
                        .getOrThrow().contact.id
                }
                val item = ledgerRepo.create(
                    LedgerInput(
                        amount = amount,
                        direction = if (eff.dirIn) "out" else "in",
                        contactId = contactId,
                        date = date,
                        description = depLabel("description") ?: title,
                        accountId = depId("account"),
                        categoryId = depId("category"),
                    ),
                ).getOrThrow()
                listOf(item.row.id)
            }
            CaptureKind.GROUP_EXPENSE -> {
                val gid = depId("group") ?: error("Pick a group")
                val g = groups.firstOrNull { it.id == gid } ?: error("Group not found")
                val members = g.memberNets.map { it.memberId }
                listOf(
                    groupsRepo.createExpense(
                        groupId = gid, title = title, amount = amount, currency = g.currency.ifBlank { "USD" },
                        date = date, memberIds = members, categoryId = depId("category"),
                    ).getOrThrow(),
                )
            }
            CaptureKind.SETTLEMENT -> {
                val gid = depId("group") ?: error("Pick a group")
                val fromId = depId("from") ?: error("Pick who is paying")
                val toId = depId("to") ?: error("Pick who receives")
                val g = groups.firstOrNull { it.id == gid }
                listOf(
                    groupsRepo.settle(gid, fromId, toId, amount, g?.currency?.ifBlank { "USD" } ?: "USD", date).getOrThrow(),
                )
            }
            CaptureKind.GOAL_CONTRIBUTE -> {
                val gid = depId("goal") ?: error("Pick a goal")
                goalsRepo.contribute(gid, amount, if (st.segLabel == "deduct") "deduct" else "add").getOrThrow()
                listOf(gid)
            }
            CaptureKind.UNKNOWN -> error("Pick a type first")
        }
    }

    fun undoCard(cardId: String) {
        val s = _state.value
        val st = cardStateOf(s, cardId)
        val base = currentCards(s).firstOrNull { it.id == cardId } ?: return
        val ids = st.createdIds
        if (ids.isEmpty()) return
        updateCardState(cardId) { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching {
                when (base.kind) {
                    CaptureKind.EXPENSE, CaptureKind.INCOME, CaptureKind.TRANSFER ->
                        ids.forEach { transactionsRepo.softDelete(it).getOrThrow() }
                    CaptureKind.LEDGER -> ledgerRepo.softDelete(ids, "Undone Quick Add").getOrThrow()
                    CaptureKind.GROUP_EXPENSE -> ids.forEach { groupsRepo.deleteExpense(it).getOrThrow() }
                    CaptureKind.SETTLEMENT -> ids.forEach { groupsRepo.deleteSettlement(it).getOrThrow() }
                    CaptureKind.GOAL_CONTRIBUTE -> goalsRepo.contribute(
                        ids.first(), base.rawAmount ?: 0.0,
                        if (st.segLabel == "deduct") "add" else "deduct",
                    ).getOrThrow()
                    CaptureKind.UNKNOWN -> Unit
                }
            }.fold(
                onSuccess = {
                    updateCardState(cardId) { it.copy(status = "pending", createdIds = emptyList(), busy = false) }
                },
                onFailure = { e ->
                    _state.update { cur -> cur.copy(error = e.message, cardStates = cur.cardStates + (cardId to cardStateOf(cur, cardId).copy(busy = false))) }
                },
            )
        }
    }

    /* ---------- review ---------- */

    fun openReview(cardId: String) {
        val s = _state.value
        val base = currentCards(s).firstOrNull { it.id == cardId } ?: return
        val st = cardStateOf(s, cardId)
        val eff = effectiveCard(base, st)
        _state.update {
            it.copy(
                review = ReviewDraft(
                    cardId = cardId,
                    dirIn = eff.dirIn,
                    amount = eff.rawAmount?.let { formatCaptureAmount(it) } ?: "",
                    title = eff.title,
                    dateStr = eff.dateStr,
                    accountId = depIdOf(eff, st, "account") ?: depIdOf(eff, st, "fromAccount") ?: defaultAccountId,
                    categoryId = depIdOf(eff, st, "category"),
                ),
            )
        }
    }

    fun onReviewChange(field: String, value: String) {
        _state.update { s ->
            val r = s.review ?: return@update s
            s.copy(
                review = when (field) {
                    "amount" -> r.copy(amount = value)
                    "title" -> r.copy(title = value)
                    "date" -> r.copy(dateStr = value)
                    "account" -> r.copy(accountId = value)
                    "category" -> r.copy(categoryId = value.takeIf { it.isNotBlank() })
                    else -> r
                },
            )
        }
    }

    fun onReviewDir(dirIn: Boolean) = _state.update { s ->
        s.review?.let { s.copy(review = it.copy(dirIn = dirIn)) } ?: s
    }

    fun closeReview() = _state.update { it.copy(review = null) }

    fun reviewAdd() {
        val r = _state.value.review ?: return
        // Apply review edits as card overrides, then save through the same add path.
        val amount = r.amount.toDoubleOrNull()
        updateCardState(r.cardId) { st ->
            var next = st.copy(editing = false)
            if (r.title.isNotBlank()) next = next.copy(overrideTitle = r.title)
            if (amount != null) {
                next = next.copy(
                    overrideAmount = amount,
                    overrideAmountLabel = (if (r.dirIn) "+" else "−") + formatCaptureAmount(amount),
                )
            }
            val deps = next.depOverrides.toMutableMap()
            r.accountId?.let { deps["account"] = DepOverride(accounts.firstOrNull { a -> a.id == it }?.name ?: it, it) }
            r.accountId?.let { deps["fromAccount"] = DepOverride(accounts.firstOrNull { a -> a.id == it }?.name ?: it, it) }
            deps.putIfAbsent("date", DepOverride(fmtShort(r.dateStr), r.dateStr))
            next = next.copy(depOverrides = deps, segLabel = if (r.dirIn) "in" else "out")
            next
        }
        if (r.cardId == "main") rebuildTypedFromCardAfterReview(r)
        // Save with the review values taking precedence inside performAdd via overrides.
        viewModelScope.launch {
            runCatching { performAdd(r.cardId, r) }.fold(
                onSuccess = { ids ->
                    updateCardState(r.cardId) { it.copy(status = "added", createdIds = ids, busy = false) }
                    _state.update { it.copy(review = null, error = null) }
                },
                onFailure = { e -> _state.update { it.copy(error = e.message) } },
            )
        }
    }

    private fun rebuildTypedFromCardAfterReview(r: ReviewDraft) {
        val base = findBaseCardFor(r.cardId) ?: return
        val st = cardStateOf(_state.value, r.cardId)
        val eff = effectiveCard(base, st)
        val deps = eff.fields.associate { it.key to (it.valueLabel ?: "") }
        val kind = sentenceKindFor(base, st)
        val sentence = buildCaptureSentence(kind, eff.title, eff.rawAmount?.let { formatCaptureAmount(it) } ?: r.amount, r.dirIn, deps)
        if (sentence != null) _state.update { it.copy(input = sentence) }
    }

    private fun findBaseCardFor(cardId: String): QuickCardData? = currentCards(_state.value).firstOrNull { it.id == cardId }

    override fun onCleared() {
        recognizer.destroy()
        super.onCleared()
    }
}

/* ================= UI ================= */

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSheet(
    intent: QuickAddIntent = QuickAddIntent.NONE,
    onSendToMunimText: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val viewModel: QuickAddViewModel = viewModel {
        QuickAddViewModel(
            recognizer = VoiceRecognizer(context.applicationContext),
            appContext = context.applicationContext,
        )
    }
    val state by viewModel.state.collectAsState()
    val screenHeightDp = LocalConfiguration.current.screenHeightDp

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) cameraUri?.let { viewModel.onScanUri(context, it) }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.onScanUri(context, uri)
    }
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) viewModel.startListening() else viewModel.markPermissionDenied()
    }
    fun launchCamera() {
        val dir = File(context.cacheDir, "scan_images").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        cameraUri = uri
        cameraLauncher.launch(uri)
    }
    fun startVoice() {
        viewModel.collapseMenu()
        if (permissionGranted) viewModel.startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(intent) {
        when (intent) {
            QuickAddIntent.VOICE -> if (permissionGranted) viewModel.startListening() else viewModel.markPermissionDenied()
            QuickAddIntent.SCAN -> launchCamera()
            QuickAddIntent.NONE -> Unit
        }
    }

    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = (screenHeightDp * 0.9f).dp)
                .padding(horizontal = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Manual collapse/expand of the actions menu at any time (fast spring, slight settle).
                val reduceMotion = LocalReduceMotion.current
                val chevRotation by animateFloatAsState(
                    targetValue = if (state.menuOpen) 180f else 0f,
                    animationSpec = if (reduceMotion) {
                        tween(1)
                    } else {
                        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessHigh)
                    },
                    label = "menu-chevron",
                )
                IconButton(onClick = viewModel::toggleMenu, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (state.menuOpen) "Collapse menu" else "Expand menu",
                        tint = colors.accentStrong,
                        modifier = Modifier.graphicsLayer { rotationZ = chevRotation },
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (state.menuOpen && state.mgmt == null) "What happened?" else "Quick Add",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (state.menuOpen && state.mgmt == null) {
                        Text(
                            "Pick one, or type below — nothing saves until you tap Add.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Quick Add")
                }
            }

            state.error?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 6.dp))
            }
            state.voiceError?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 6.dp))
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = (screenHeightDp * 0.9f - 190).dp),
            ) {
                when {
                    state.mgmt != null -> ManageView(
                        kind = state.mgmt!!,
                        onClose = viewModel::closeMgmt,
                    )
                    state.menuOpen -> QuickActionsMenu(
                        onTile = viewModel::tapTile,
                        onMgmt = viewModel::openMgmt,
                    )
                    state.permissionDenied -> PermissionCard(
                        onAllow = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onSettings = {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)),
                            )
                        },
                    )
                    state.scanBusy -> ScanProcessingView(thumb = state.scanThumb)
                    state.scanFailed -> ScanFailedView(
                        onRetry = { launchCamera() },
                        onCancel = viewModel::clearScan,
                    )
                    else -> {
                        val cards = viewModel.currentCards(state)
                        if (cards.isEmpty()) {
                            EmptyHint()
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(cards, key = { it.id }) { card ->
                                    QuickCardView(
                                        card = card,
                                        st = viewModel.cardStateOf(state, card.id),
                                        viewModel = viewModel,
                                        openDepField = state.openDep?.let { if (it.first == card.id) it.second else null },
                                        onSendToMunimText = onSendToMunimText,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            InputRow(
                input = state.input,
                listening = state.listening,
                onInput = viewModel::onInput,
                onMic = { if (state.listening) viewModel.stopListening() else startVoice() },
                onScan = { viewModel.collapseMenu(); launchCamera() },
                onScanGallery = { viewModel.collapseMenu(); galleryLauncher.launch("image/*") },
                onFocused = viewModel::collapseMenu,
            )
            Spacer(Modifier.height(10.dp))
        }

        val review = state.review
        if (review != null) {
            ModalBottomSheet(
                onDismissRequest = viewModel::closeReview,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                ReviewContent(
                    review = review,
                    viewModel = viewModel,
                    onClose = viewModel::closeReview,
                )
            }
        }
    }
}

private fun tileIcon(tile: QuickActionTile): ImageVector = when (tile) {
    QuickActionTile.SPENT -> ArrowOutIcon
    QuickActionTile.EARNED -> ArrowInIcon
    QuickActionTile.SPLIT -> GroupPeopleIcon
    QuickActionTile.SETTLE -> RepeatIcon
    QuickActionTile.SENT -> PersonIcon
    QuickActionTile.RECEIVED -> DownloadIcon
    QuickActionTile.TRANSFER -> SwapIcon
    QuickActionTile.GOAL -> TargetIcon
}

private fun manageIcon(kind: ManageKind): ImageVector = when (kind) {
    ManageKind.CATEGORIES -> TagIcon
    ManageKind.PRIORITIES -> FlagIcon
    ManageKind.BUDGETS -> ChartIcon
    ManageKind.GOALS -> TargetIcon
}

private fun manageLabel(kind: ManageKind): String = when (kind) {
    ManageKind.CATEGORIES -> "Categories"
    ManageKind.PRIORITIES -> "Priorities"
    ManageKind.BUDGETS -> "Budgets"
    ManageKind.GOALS -> "Goals"
}

/** Quick actions layer of the fused sheet: 8 tiles + Manage strip (Categories · Priorities · Budgets · Goals). */
@Composable
private fun QuickActionsMenu(
    onTile: (QuickActionTile) -> Unit,
    onMgmt: (ManageKind) -> Unit,
) {
    val colors = LocalAppColors.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QuickActionTile.entries.chunked(2).forEach { rowTiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowTiles.forEach { tile ->
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                            .clickable { onTile(tile) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(tileIcon(tile), contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(tile.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(tile.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ManageKind.entries.forEach { kind ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onMgmt(kind) }
                        .padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(manageIcon(kind), contentDescription = manageLabel(kind), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(manageLabel(kind), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        Text(
            "…or just type, speak or scan below. Tap ⌄ up top anytime to tuck this menu away.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun EmptyHint() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(10.dp))
            Text(
                "Type, speak or scan a photo.\nThe card appears here as you go.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PermissionCard(onAllow: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Voice needs the microphone. Your voice never leaves this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        EZButton("Allow microphone", onClick = onAllow, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) { Text("Open app settings") }
    }
}

@Composable
private fun ScanProcessingView(thumb: Bitmap?) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = "Scanned photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(12.dp)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
            Text("Reading photo…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ScanFailedView(onRetry: () -> Unit, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "No amount found.\nTry a clearer photo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton("Try again", onClick = onRetry, modifier = Modifier.weight(1f))
            GlassButton("Cancel", onClick = onCancel, kind = GlassButtonKind.Secondary, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun InputRow(
    input: String,
    listening: Boolean,
    onInput: (String) -> Unit,
    onMic: () -> Unit,
    onScan: () -> Unit,
    onScanGallery: () -> Unit,
    onFocused: () -> Unit = {},
) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .clickable { onScanGallery() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(ScanIcon, contentDescription = "Scan a photo", tint = colors.accentStrong, modifier = Modifier.size(24.dp))
        }
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { if (it.isFocused) onFocused() },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                maxLines = 4,
                cursorBrush = SolidColor(colors.accent),
                decorationBox = { inner ->
                    Box {
                        if (input.isEmpty()) {
                            Text(
                                "Type or speak…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
            )
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (listening) colors.accent else MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, if (listening) colors.accent else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable { onMic() },
                contentAlignment = Alignment.Center,
            ) {
                if (listening) {
                    Icon(StopIcon, contentDescription = "Stop speaking", tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(16.dp))
                } else {
                    Icon(MicIcon, contentDescription = "Speak", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickCardView(
    card: QuickCardData,
    st: CardStateUi,
    viewModel: QuickAddViewModel,
    openDepField: String?,
    onSendToMunimText: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val eff = viewModel.effectiveCard(card, st)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (eff.kind == CaptureKind.INCOME) colors.accentSoft.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(13.dp),
    ) {
        if (st.editing) {
            EditCardContent(card = eff, st = st, viewModel = viewModel)
            return@Column
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (st.status == "added") {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = colors.success, modifier = Modifier.size(20.dp))
                } else {
                    Icon(card.icon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(20.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    eff.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    eff.sub,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    eff.chips.forEach { chip ->
                        val isConf = chip.endsWith("sure")
                        Text(
                            chip,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isConf) colors.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    eff.amountLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (eff.missingAmount) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                eff.dirLabel?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        eff.seg?.let { seg ->
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                seg.forEach { opt ->
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (opt.on) colors.accentSoft else MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, if (opt.on) colors.accent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                            .clickable { viewModel.onSeg(card.id, opt.value) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            opt.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (opt.on) colors.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (eff.fields.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            eff.fields.chunked(2).forEach { rowFields ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    rowFields.forEach { field ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    1.dp,
                                    if (field.valueLabel == null && field.req) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    if (field.key == "amount") viewModel.startEdit(card.id, focusField = "amount")
                                    else viewModel.onDepOpen(card.id, field.key)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                field.label.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (field.valueLabel != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        field.valueLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    field.suggestedTag?.let { tag ->
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.accentStrong,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(colors.accentSoft)
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            } else if (field.req) {
                                Text("Missing", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                            } else {
                                Text("Empty", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (rowFields.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (openDepField != null) {
                DepListContent(card = eff, fieldKey = openDepField, viewModel = viewModel)
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        if (st.status == "added") {
            GlassButton(
                "Undo",
                onClick = { viewModel.undoCard(card.id) },
                kind = GlassButtonKind.Secondary,
                enabled = !st.busy,
                modifier = Modifier.fillMaxWidth().height(42.dp),
            )
        } else {
            val complex = card.kind == CaptureKind.UNKNOWN || (card.id == "main" && viewModel.isComplex(card))
            val lowScan = card.id.startsWith("scan-") && viewModel.isLowScan(card)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (complex) {
                    EZButton(
                        "Send to Munim",
                        onClick = { onSendToMunimText(viewModel.currentInputText()) },
                        modifier = Modifier.weight(1f).height(42.dp),
                    )
                } else if (lowScan) {
                    EZButton(
                        "Send image to Munim",
                        onClick = { viewModel.enhanceScanCard(card.id) },
                        modifier = Modifier.weight(1f).height(42.dp),
                    )
                } else {
                    EZButton(
                        "Add",
                        onClick = { viewModel.addCard(card.id) },
                        enabled = viewModel.isAddEnabled(card, st) && !st.busy,
                        modifier = Modifier.weight(1f).height(42.dp),
                    )
                }
                GlassButton("Edit", onClick = { viewModel.startEdit(card.id) }, kind = GlassButtonKind.Secondary, modifier = Modifier.weight(1f).height(42.dp))
                GlassButton("Review", onClick = { viewModel.openReview(card.id) }, kind = GlassButtonKind.Secondary, modifier = Modifier.weight(1f).height(42.dp))
                GlassButton("Cancel", onClick = { viewModel.cancelCard(card.id) }, kind = GlassButtonKind.Secondary, modifier = Modifier.width(76.dp).height(42.dp))
            }
        }
    }
}

@Composable
private fun DepListContent(card: QuickCardData, fieldKey: String, viewModel: QuickAddViewModel) {
    val options = viewModel.depOptions(card, fieldKey)
    if (options.isEmpty()) return
    val currentLabel = card.fields.firstOrNull { it.key == fieldKey }?.valueLabel
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
    ) {
        options.forEachIndexed { index, (label, id) ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.onDepPick(card.id, fieldKey, label, id) }
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (label == currentLabel) {
                    Text("current", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EditCardContent(card: QuickCardData, st: CardStateUi, viewModel: QuickAddViewModel) {
    val titleFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    LaunchedEffect(st.editing) {
        if (st.editing) {
            when (viewModel.editFocusField()) {
                "amount" -> runCatching { amountFocus.requestFocus() }
                else -> runCatching { titleFocus.requestFocus() }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        EZField("Name", st.draftTitle, { viewModel.onDraftChange(card.id, "title", it) }, modifier = Modifier.focusRequester(titleFocus))
        EZField("Amount", st.draftAmount, { viewModel.onDraftChange(card.id, "amount", it) }, modifier = Modifier.focusRequester(amountFocus))
        card.fields.filter { it.key != "amount" }.forEach { field ->
            EZField(
                field.label + if (field.req) " *" else "",
                st.draftDeps[field.key] ?: "",
                { viewModel.onDraftChange(card.id, field.key, it) },
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton("Done", onClick = { viewModel.doneEdit(card.id) }, modifier = Modifier.weight(1f).height(42.dp))
            GlassButton("Back", onClick = { viewModel.cancelEdit(card.id) }, kind = GlassButtonKind.Secondary, modifier = Modifier.width(88.dp).height(42.dp))
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ReviewContent(review: ReviewDraft, viewModel: QuickAddViewModel, onClose: () -> Unit) {
    val accounts = viewModel.accountLabels()
    val accountLabel = accounts.firstOrNull { it.second == review.accountId }?.first ?: accounts.firstOrNull()?.first ?: ""
    val cats = viewModel.categoryLabels(review.dirIn)
    val catLabel = cats.firstOrNull { it.second == review.categoryId }?.first ?: "None"
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Review transaction",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close review")
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(false to "Expense", true to "Income").forEach { (dirIn, label) ->
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (review.dirIn == dirIn) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { viewModel.onReviewDir(dirIn) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (review.dirIn == dirIn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        EZField("Amount", review.amount, { viewModel.onReviewChange("amount", it) })
        EZField("Description", review.title, { viewModel.onReviewChange("title", it) })
        EZField("Date", review.dateStr, { viewModel.onReviewChange("date", it) })
        Text("Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        EZPillRow(
            options = accounts.map { it.first },
            selected = accountLabel,
            onSelect = { label -> viewModel.onReviewChange("account", accounts.firstOrNull { it.first == label }?.second ?: "") },
            label = { it },
        )
        Spacer(Modifier.height(10.dp))
        Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        EZPillRow(
            options = listOf("None") + cats.map { it.first },
            selected = catLabel,
            onSelect = { label ->
                viewModel.onReviewChange("category", cats.firstOrNull { it.first == label }?.second ?: "")
            },
            label = { it },
        )
        Spacer(Modifier.height(16.dp))
        EZButton("Add transaction", onClick = { viewModel.reviewAdd() }, modifier = Modifier.fillMaxWidth().height(48.dp))
        Spacer(Modifier.height(8.dp))
        GlassButton("Cancel", onClick = onClose, kind = GlassButtonKind.Secondary, modifier = Modifier.fillMaxWidth().height(48.dp))
        Spacer(Modifier.height(14.dp))
    }
}

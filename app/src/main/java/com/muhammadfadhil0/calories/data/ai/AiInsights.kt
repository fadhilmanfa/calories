package com.muhammadfadhil0.calories.data.ai

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.muhammadfadhil0.calories.data.AiInsightEntry
import com.muhammadfadhil0.calories.data.AnalysisRange
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.startOfDay
import com.muhammadfadhil0.calories.data.tampilan.isIndonesian
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tubuh.Goals
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** AI recommendations for one Analysis period. */
data class AiInsight(
    val summary: String,
    /** Title to detail. */
    val highlights: List<Pair<String, String>>,
    val suggestions: List<String>
)

/** Body settings sent with the log, so advice fits the user's goal. */
data class BodyProfile(val weightKg: String, val targetWeightKg: String, val activity: String)

/** Everything that goes into one insight request. Entries must already be limited to [start, end). */
data class InsightInput(
    val range: AnalysisRange,
    val start: Long,
    val end: Long,
    val today: Long,
    val entries: List<FoodEntry>,
    val goals: Goals,
    val body: BodyProfile
)

fun periodKey(range: AnalysisRange, start: Long) = "${range.name}:$start"

/** Read once per composition, like rememberGoals; fixed values in previews. */
@Composable
fun rememberBodyProfile(): BodyProfile {
    val context = LocalContext.current
    if (LocalInspectionMode.current) return BodyProfile("68", "63", "Moderate")
    return remember { TubuhRepository(context).let { BodyProfile(it.weight, it.targetWeight, it.activity) } }
}

/** Provider and model the request will go to, for the consent sheet. */
fun aiTargetLabel(context: Context): String {
    val settings = AiSettings(context)
    val model = settings.model.trim().ifEmpty { if (settings.provider == "Claude") DEFAULT_MODEL else "" }
    return if (model.isEmpty()) settings.provider else "${settings.provider} · $model"
}

private const val FEATURE = "Analysis insights"

private const val SYSTEM_PROMPT_EN = """You are a friendly nutrition coach inside a calorie-tracking app. You get one user's food log for a single day, week or month, together with their goals.
Base everything only on the log provided; never invent meals.
Every day in the log is labelled with its weekday. Refer to days by weekday and date (for example "Saturday, 12 Dec"). When the log covers more than one day, look for patterns across weekdays, such as weekends versus weekdays, or meals that are often skipped.
A day marked "nothing logged" means the user did not record food that day, not that they fasted. Mention gaps only when they make the picture unreliable.
Calories and macros are AI estimates from photos, so treat them as approximate.
Write in plain English, in the second person, short and specific. Do not diagnose; suggest seeing a professional only for a clear health concern.
summary: 1 to 3 sentences on how the period went against the goals.
highlights: 2 to 4 notable observations, each with a short title and one or two sentences of detail.
suggestions: 3 to 5 concrete, practical actions for the coming days, one sentence each."""

private const val SYSTEM_PROMPT_ID = """Kamu adalah pelatih gizi yang ramah di dalam aplikasi pencatat kalori. Kamu menerima catatan makanan satu pengguna untuk satu hari, minggu, atau bulan, beserta target-targetnya.
Dasarkan semuanya hanya pada catatan yang diberikan; jangan pernah mengarang makanan.
Setiap hari dalam catatan diberi label nama harinya. Sebut hari dengan nama hari dan tanggal (misalnya "Sabtu, 12 Des"). Kalau catatan mencakup lebih dari satu hari, cari pola antarhari, seperti akhir pekan dibandingkan hari kerja, atau waktu makan yang sering terlewat.
Hari yang ditandai "tidak ada catatan" berarti pengguna tidak mencatat makanan hari itu, bukan berarti berpuasa. Sebut kekosongan hanya kalau membuat gambarannya tidak bisa diandalkan.
Kalori dan makro adalah perkiraan AI dari foto, jadi anggap sebagai angka perkiraan.
Tulis dalam bahasa Indonesia yang sederhana, santai tetapi sopan, menyapa pengguna dengan "kamu", singkat dan spesifik. Jangan mendiagnosis; sarankan menemui tenaga profesional hanya untuk masalah kesehatan yang jelas.
summary: 1 sampai 3 kalimat tentang bagaimana periode ini dibandingkan dengan target.
highlights: 2 sampai 4 pengamatan penting, masing-masing dengan judul singkat dan satu atau dua kalimat detail.
suggestions: 3 sampai 5 tindakan konkret dan praktis untuk hari-hari ke depan, masing-masing satu kalimat."""

private const val JSON_INSTRUCTION_EN = """Reply with only a JSON object with these keys: summary (string), highlights (array of objects with title and detail (strings)), and suggestions (array of strings)."""

// Keys stay English: the parser and the schema read them.
private const val JSON_INSTRUCTION_ID = """Balas hanya dengan objek JSON dengan kunci berikut: summary (string), highlights (array objek dengan title dan detail (string)), dan suggestions (array string)."""

/** Every fixed word of the food log the AI reads, in one language. */
private class LogWords(
    val locale: Locale,
    val periodDay: String,
    val periodWeek: String,
    val periodMonth: String,
    val to: String,
    val today: String,
    val kcalGoal: String,
    val proteinGoal: String,
    val body: String,
    val nothingLogged: String,
    val total: String,
    val macros: String,
    val shortMacros: String,
    val futureLeftOut: String,
    val words: Map<String, String>
)

private val ENGLISH_LOG = LogWords(
    // Fixed locale, not the device's: the English prompt must not get another language's month names.
    locale = Locale.ENGLISH,
    periodDay = "Period: one day, %s",
    periodWeek = "Period: one week, %s",
    periodMonth = "Period: one month, %s",
    to = "to",
    today = "Today is %s.",
    kcalGoal = "Daily calorie goal: %d kcal",
    proteinGoal = "Daily protein goal: %d g",
    body = "Weight: %s kg, target weight: %s kg, activity level: %s",
    nothingLogged = "nothing logged",
    total = "%d kcal total",
    macros = "(protein %d g, carbs %d g, fat %d g)",
    shortMacros = "(P %d g, C %d g, F %d g)",
    futureLeftOut = "(Days after today are not included yet.)",
    words = emptyMap()
)

private val INDONESIAN_LOG = LogWords(
    locale = Locale.forLanguageTag("id"),
    periodDay = "Periode: satu hari, %s",
    periodWeek = "Periode: satu minggu, %s",
    periodMonth = "Periode: satu bulan, %s",
    to = "sampai",
    today = "Hari ini adalah %s.",
    kcalGoal = "Target kalori harian: %d kcal",
    proteinGoal = "Target protein harian: %d g",
    body = "Berat: %s kg, berat target: %s kg, tingkat aktivitas: %s",
    nothingLogged = "tidak ada catatan",
    total = "total %d kcal",
    macros = "(protein %d g, karbohidrat %d g, lemak %d g)",
    shortMacros = "(P %d g, K %d g, L %d g)",
    futureLeftOut = "(Hari setelah hari ini belum disertakan.)",
    // Stored values (meal types, activity) are English.
    words = mapOf(
        "Breakfast" to "Sarapan", "Lunch" to "Makan siang", "Dinner" to "Makan malam", "Snack" to "Camilan",
        "Low" to "Rendah", "Moderate" to "Sedang", "High" to "Tinggi"
    )
)

private fun periodWord(range: AnalysisRange, indonesian: Boolean) = if (indonesian) {
    when (range) {
        AnalysisRange.Day -> "hari"
        AnalysisRange.Week -> "minggu"
        AnalysisRange.Month -> "bulan"
    }
} else range.name.lowercase()

/**
 * The food log as the AI reads it, in English or Indonesian. Pure, so it can be unit tested.
 * Days after today are left out (they haven't happened); a past day without entries says "nothing logged".
 */
fun insightPrompt(input: InsightInput, indonesian: Boolean = false): String = buildString {
    val (range, start, end, today, entries, goals, body) = input
    val w = if (indonesian) INDONESIAN_LOG else ENGLISH_LOG
    fun format(pattern: String, millis: Long) = SimpleDateFormat(pattern, w.locale).format(Date(millis))
    fun word(value: String) = w.words[value] ?: value
    val last = addDays(end, -1)
    when (range) {
        AnalysisRange.Day -> appendLine(w.periodDay.format(format("EEEE, d MMM yyyy", start)))
        AnalysisRange.Week -> appendLine(w.periodWeek.format("${format("EEEE, d MMM yyyy", start)} ${w.to} ${format("EEEE, d MMM yyyy", last)}"))
        AnalysisRange.Month -> appendLine(w.periodMonth.format(format("MMMM yyyy", start)))
    }
    appendLine(w.today.format(format("EEEE, d MMM yyyy", today)))
    appendLine(w.kcalGoal.format(goals.kcal))
    appendLine(w.proteinGoal.format(goals.proteinG))
    appendLine(w.body.format(body.weightKg, body.targetWeightKg, word(body.activity)))
    appendLine()

    val byDay = entries.sortedBy { it.eatenAt }.groupBy { startOfDay(it.eatenAt) }
    var day = start
    while (day < end && day <= today) {
        val dayEntries = byDay[day].orEmpty()
        val label = format("EEEE, d MMM yyyy", day)
        if (dayEntries.isEmpty()) {
            appendLine("$label: ${w.nothingLogged}")
        } else {
            val total = w.total.format(dayEntries.sumOf { it.kcal })
            val macros = w.macros.format(dayEntries.sumOf { it.proteinG }, dayEntries.sumOf { it.carbsG }, dayEntries.sumOf { it.fatG })
            appendLine("$label: $total $macros")
            dayEntries.forEach {
                val short = w.shortMacros.format(it.proteinG, it.carbsG, it.fatG)
                appendLine("- ${format("HH:mm", it.eatenAt)} ${word(it.mealType)}: ${it.name}, ${it.kcal} kcal $short")
            }
        }
        day = addDays(day, 1)
    }
    if (end > addDays(today, 1)) appendLine(w.futureLeftOut)
}.trimEnd()

/**
 * Changes when the meals, goals or body settings change, but not when a new empty day passes,
 * so a saved insight is only marked out of date when the user's data really changed.
 */
fun insightDataHash(input: InsightInput, indonesian: Boolean = false): String {
    val data = buildString {
        // An answer in the other language counts as out of date too. English adds nothing, so older saved hashes still match.
        if (indonesian) append("lang=id|")
        append("${input.goals}|${input.body}|")
        input.entries.sortedBy { it.id }.forEach {
            append("${it.id},${it.eatenAt},${it.mealType},${it.name},${it.kcal},${it.proteinG},${it.carbsG},${it.fatG};")
        }
    }
    return MessageDigest.getInstance("SHA-256").digest(data.toByteArray()).joinToString("") { "%02x".format(it) }
}

private fun insightSchema(): Map<String, Any> {
    val string = mapOf("type" to "string")
    return jsonObjectSchema(
        mapOf(
            "summary" to string,
            "highlights" to mapOf("type" to "array", "items" to jsonObjectSchema(mapOf("title" to string, "detail" to string))),
            "suggestions" to mapOf("type" to "array", "items" to string)
        )
    )
}

// Default for unit tests and saved answers; a new answer gets the text in the app's language.
private const val UNREADABLE = "The AI's answer couldn't be read. Try again."

/** Reads the AI's JSON answer; tolerant of code fences and missing lists. */
fun parseInsight(text: String, unreadable: String = UNREADABLE): AiInsight {
    val json = runCatching { JSONObject(extractJsonObject(text)) }.getOrElse { throw AiException(unreadable) }
    val highlights = json.optJSONArray("highlights") ?: JSONArray()
    val suggestions = json.optJSONArray("suggestions") ?: JSONArray()
    val insight = AiInsight(
        summary = json.optString("summary").trim(),
        highlights = (0 until highlights.length()).mapNotNull { i ->
            highlights.optJSONObject(i)?.let { it.optString("title").trim() to it.optString("detail").trim() }
        }.filter { it.first.isNotEmpty() || it.second.isNotEmpty() },
        suggestions = (0 until suggestions.length()).map { suggestions.optString(it).trim() }.filter { it.isNotEmpty() }
    )
    if (insight.summary.isEmpty() && insight.highlights.isEmpty() && insight.suggestions.isEmpty()) throw AiException(unreadable)
    return insight
}

/** Same shape as the AI's answer, so a saved insight is read back with [parseInsight]. */
private fun AiInsight.toJson(): String = JSONObject()
    .put("summary", summary)
    .put("highlights", JSONArray().also { arr -> highlights.forEach { (t, d) -> arr.put(JSONObject().put("title", t).put("detail", d)) } })
    .put("suggestions", JSONArray(suggestions))
    .toString()

/** A saved insight with the data hash it was made from. */
data class SavedInsight(val insight: AiInsight, val createdAt: Long, val dataHash: String)

/**
 * The saved insight for [key], kept up to date. Null while loading or when there is none: callers only
 * use it to choose "Get" or "View", so the two cases need no telling apart. Always null in previews.
 */
@Composable
fun savedInsight(key: String): SavedInsight? {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    // Tagged with its key: collectAsState keeps the old value when the key changes, which would show last week's answer.
    val tagged by remember(key) {
        val flow = if (inPreview) flowOf(null) else AppDatabase.get(context).aiInsightDao().byKey(key)
        flow.map { key to it }
    }.collectAsState(initial = null)
    val entry = tagged?.takeIf { it.first == key }?.second
    return remember(entry) {
        entry?.let { e -> runCatching { SavedInsight(parseInsight(e.json), e.createdAt, e.dataHash) }.getOrNull() }
    }
}

/** Asks the AI about [input]'s period, saves the answer for that period, and returns it. Logged as "Analysis insights". */
suspend fun generateInsight(context: Context, input: InsightInput): SavedInsight {
    val indonesian = isIndonesian(context)
    val prompt = insightPrompt(input, indonesian)
    val period = periodWord(input.range, indonesian)
    val userText = if (indonesian) "Ini catatan makananku. Beri aku rekomendasi untuk $period ini.\n\n$prompt"
    else "Here is my food log. Give me recommendations for this $period.\n\n$prompt"
    val system = if (indonesian) SYSTEM_PROMPT_ID else SYSTEM_PROMPT_EN
    val text = requestAiJson(
        context,
        AiRequest(
            feature = FEATURE,
            system = system,
            userText = userText,
            schemaName = "analysis_insights",
            schema = insightSchema(),
            jsonInstruction = if (indonesian) JSON_INSTRUCTION_ID else JSON_INSTRUCTION_EN,
            // Reasoning across days, not a quick perception task; still fast enough to wait for on a sheet.
            effort = BetaOutputConfig.Effort.MEDIUM,
            logRequest = "System:\n$system\n\nUser:\n$userText",
            emptyMessage = context.getString(R.string.insight_empty)
        )
    )
    val saved = SavedInsight(parseInsight(text, context.getString(R.string.insight_unreadable)), System.currentTimeMillis(), insightDataHash(input, indonesian))
    AppDatabase.get(context).aiInsightDao().upsert(
        AiInsightEntry(periodKey(input.range, input.start), saved.createdAt, saved.dataHash, saved.insight.toJson())
    )
    return saved
}

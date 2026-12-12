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

private const val SYSTEM_PROMPT = """You are a friendly nutrition coach inside a calorie-tracking app. You get one user's food log for a single day, week or month, together with their goals.
Base everything only on the log provided; never invent meals.
Every day in the log is labelled with its weekday. Refer to days by weekday and date (for example "Saturday, 12 Dec"). When the log covers more than one day, look for patterns across weekdays, such as weekends versus weekdays, or meals that are often skipped.
A day marked "nothing logged" means the user did not record food that day, not that they fasted. Mention gaps only when they make the picture unreliable.
Calories and macros are AI estimates from photos, so treat them as approximate.
Write in plain English, in the second person, short and specific. Do not diagnose; suggest seeing a professional only for a clear health concern.
summary: 1 to 3 sentences on how the period went against the goals.
highlights: 2 to 4 notable observations, each with a short title and one or two sentences of detail.
suggestions: 3 to 5 concrete, practical actions for the coming days, one sentence each."""

private const val JSON_INSTRUCTION = """Reply with only a JSON object with these keys: summary (string), highlights (array of objects with title and detail (strings)), and suggestions (array of strings)."""

// English names on purpose: the prompt is English whatever the device language.
private fun format(pattern: String, millis: Long) = SimpleDateFormat(pattern, Locale.ENGLISH).format(Date(millis))

private fun periodWord(range: AnalysisRange) = range.name.lowercase()

/**
 * The food log as the AI reads it. Pure, so it can be unit tested.
 * Days after today are left out (they haven't happened); a past day without entries says "nothing logged".
 */
fun insightPrompt(input: InsightInput): String = buildString {
    val (range, start, end, today, entries, goals, body) = input
    val last = addDays(end, -1)
    when (range) {
        AnalysisRange.Day -> appendLine("Period: one day, ${format("EEEE, d MMM yyyy", start)}")
        AnalysisRange.Week -> appendLine("Period: one week, ${format("EEEE, d MMM yyyy", start)} to ${format("EEEE, d MMM yyyy", last)}")
        AnalysisRange.Month -> appendLine("Period: one month, ${format("MMMM yyyy", start)}")
    }
    appendLine("Today is ${format("EEEE, d MMM yyyy", today)}.")
    appendLine("Daily calorie goal: ${goals.kcal} kcal")
    appendLine("Daily protein goal: ${goals.proteinG} g")
    appendLine("Weight: ${body.weightKg} kg, target weight: ${body.targetWeightKg} kg, activity level: ${body.activity}")
    appendLine()

    val byDay = entries.sortedBy { it.eatenAt }.groupBy { startOfDay(it.eatenAt) }
    var day = start
    while (day < end && day <= today) {
        val dayEntries = byDay[day].orEmpty()
        val label = format("EEEE, d MMM yyyy", day)
        if (dayEntries.isEmpty()) {
            appendLine("$label: nothing logged")
        } else {
            appendLine(
                "$label: ${dayEntries.sumOf { it.kcal }} kcal total " +
                    "(protein ${dayEntries.sumOf { it.proteinG }} g, carbs ${dayEntries.sumOf { it.carbsG }} g, fat ${dayEntries.sumOf { it.fatG }} g)"
            )
            dayEntries.forEach {
                appendLine("- ${format("HH:mm", it.eatenAt)} ${it.mealType}: ${it.name}, ${it.kcal} kcal (P ${it.proteinG} g, C ${it.carbsG} g, F ${it.fatG} g)")
            }
        }
        day = addDays(day, 1)
    }
    if (end > addDays(today, 1)) appendLine("(Days after today are not included yet.)")
}.trimEnd()

/**
 * Changes when the meals, goals or body settings change, but not when a new empty day passes,
 * so a saved insight is only marked out of date when the user's data really changed.
 */
fun insightDataHash(input: InsightInput): String {
    val data = buildString {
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

private const val UNREADABLE = "The AI's answer couldn't be read. Try again."

/** Reads the AI's JSON answer; tolerant of code fences and missing lists. */
fun parseInsight(text: String): AiInsight {
    val json = runCatching { JSONObject(extractJsonObject(text)) }.getOrElse { throw AiException(UNREADABLE) }
    val highlights = json.optJSONArray("highlights") ?: JSONArray()
    val suggestions = json.optJSONArray("suggestions") ?: JSONArray()
    val insight = AiInsight(
        summary = json.optString("summary").trim(),
        highlights = (0 until highlights.length()).mapNotNull { i ->
            highlights.optJSONObject(i)?.let { it.optString("title").trim() to it.optString("detail").trim() }
        }.filter { it.first.isNotEmpty() || it.second.isNotEmpty() },
        suggestions = (0 until suggestions.length()).map { suggestions.optString(it).trim() }.filter { it.isNotEmpty() }
    )
    if (insight.summary.isEmpty() && insight.highlights.isEmpty() && insight.suggestions.isEmpty()) throw AiException(UNREADABLE)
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
    val prompt = insightPrompt(input)
    val userText = "Here is my food log. Give me recommendations for this ${periodWord(input.range)}.\n\n$prompt"
    val text = requestAiJson(
        context,
        AiRequest(
            feature = FEATURE,
            system = SYSTEM_PROMPT,
            userText = userText,
            schemaName = "analysis_insights",
            schema = insightSchema(),
            jsonInstruction = JSON_INSTRUCTION,
            // Reasoning across days, not a quick perception task; still fast enough to wait for on a sheet.
            effort = BetaOutputConfig.Effort.MEDIUM,
            logRequest = "System:\n$SYSTEM_PROMPT\n\nUser:\n$userText",
            emptyMessage = "The AI didn't return recommendations. Try again."
        )
    )
    val saved = SavedInsight(parseInsight(text), System.currentTimeMillis(), insightDataHash(input))
    AppDatabase.get(context).aiInsightDao().upsert(
        AiInsightEntry(periodKey(input.range, input.start), saved.createdAt, saved.dataHash, saved.insight.toJson())
    )
    return saved
}

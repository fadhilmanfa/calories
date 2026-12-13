package com.muhammadfadhil0.calories.data

import android.content.Context
import com.muhammadfadhil0.calories.data.ai.AiException
import com.muhammadfadhil0.calories.data.ai.AiRequest
import com.muhammadfadhil0.calories.data.ai.extractJsonObject
import com.muhammadfadhil0.calories.data.ai.jsonObjectSchema
import com.muhammadfadhil0.calories.data.ai.requestAiJson
import com.muhammadfadhil0.calories.data.tampilan.isIndonesian
import com.muhammadfadhil0.calories.R
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * One component of a typed-in meal, with its nutrition for a single [unit] (one piece, one portion…),
 * so changing [quantity] just multiplies.
 */
data class EstimatedItem(
    val name: String,
    val unit: String,
    val quantity: Double,
    val gramsPerUnit: Double,
    val kcalPerUnit: Double,
    val proteinPerUnit: Double,
    val carbsPerUnit: Double,
    val fatPerUnit: Double
) {
    val grams get() = (gramsPerUnit * quantity).roundToInt()
    val kcal get() = (kcalPerUnit * quantity).roundToInt()

    /** Saved form: the quantity goes into the name because [Ingredient] has no field for it. */
    fun toIngredient() = Ingredient("$name (${formatQuantity(quantity)} ${unitLabel(unit, quantity)})", grams, kcal)
}

data class MealEstimate(val name: String, val items: List<EstimatedItem>) {
    // Summed from unrounded values so the total doesn't drift from rounding each item.
    val kcal get() = items.sumOf { it.kcalPerUnit * it.quantity }.roundToInt()
    val proteinG get() = items.sumOf { it.proteinPerUnit * it.quantity }.roundToInt()
    val carbsG get() = items.sumOf { it.carbsPerUnit * it.quantity }.roundToInt()
    val fatG get() = items.sumOf { it.fatPerUnit * it.quantity }.roundToInt()
}

/** "1", "1.5", "2" */
fun formatQuantity(q: Double): String = if (q % 1.0 == 0.0) q.toInt().toString() else q.toString()

/** "piece" → "pieces" when there is more than one. Indonesian units ("porsi", "potong") have no plural. */
fun unitLabel(unit: String, quantity: Double): String =
    if (quantity > 1.0 && unit.lowercase() in ENGLISH_UNITS) "${unit}s" else unit

private val ENGLISH_UNITS = setOf(
    "piece", "portion", "slice", "bowl", "glass", "cup", "tablespoon", "teaspoon", "plate", "serving",
    "can", "bottle", "pack", "packet", "stick", "skewer", "bar", "scoop", "handful", "spoon", "egg", "fillet"
)

// Defaults for unit tests; the app passes the texts in its own language.
private const val UNREADABLE = "We couldn't estimate this meal."
private const val NOT_FOOD = "That doesn't look like a food or drink."

private const val SYSTEM_PROMPT_EN = """You estimate the nutrition of a meal the user typed in, for a calorie-tracking app.
The user writes what they ate, in any language, for example "nasi goreng with 2 eggs" or "nasi padang rendang".
If the text is not a food or drink, set status to "not_food" and leave everything else empty.
Otherwise set status to "ok", give the meal a short, common English name, and split it into its countable components.
For each component give a natural unit (piece, portion, slice, bowl, glass, cup, tablespoon, …), the quantity the user ate (use the amount they wrote; when they don't say, assume one typical serving), and the grams, calories and protein, carbs and fat in grams for that whole quantity.
Keep component names short and in English (for example "Fried egg", "Steamed rice")."""

private const val SYSTEM_PROMPT_ID = """Kamu memperkirakan kandungan gizi makanan yang diketik pengguna, untuk aplikasi pencatat kalori.
Pengguna menulis apa yang mereka makan, dalam bahasa apa pun, misalnya "nasi goreng pakai 2 telur" atau "nasi padang rendang".
Kalau teksnya bukan makanan atau minuman, isi status dengan "not_food" dan kosongkan semua yang lain.
Selain itu, isi status dengan "ok", beri makanan itu nama yang singkat dan umum dalam bahasa Indonesia, lalu pecah menjadi komponen-komponen yang bisa dihitung.
Untuk setiap komponen, berikan satuan yang wajar dalam bahasa Indonesia (buah, porsi, potong, mangkuk, gelas, cangkir, sendok makan, …), jumlah yang dimakan pengguna (pakai jumlah yang mereka tulis; kalau tidak disebutkan, anggap satu porsi biasa), serta gram, kalori, dan protein, karbohidrat, dan lemak dalam gram untuk seluruh jumlah itu.
Tulis nama komponen secara singkat dalam bahasa Indonesia (misalnya "Telur ceplok", "Nasi putih")."""

private const val JSON_INSTRUCTION_EN = """Reply with only a JSON object with these keys: status ("ok" or "not_food"), name (string), and items (array of objects with name (string), unit (string), quantity (number), grams, kcal, protein_g, carbs_g, fat_g (numbers))."""

// Keys and enum values stay English: the parser and the schema read them.
private const val JSON_INSTRUCTION_ID = """Balas hanya dengan objek JSON dengan kunci berikut: status ("ok" atau "not_food"), name (string), dan items (array objek dengan name (string), unit (string), quantity (angka), grams, kcal, protein_g, carbs_g, fat_g (angka))."""

/** Estimates a typed-in meal with the AI chosen in Profile. Throws [AiException] with a user-facing message. */
suspend fun estimateMeal(context: Context, description: String): MealEstimate {
    // Prompt in the app's language, so names and units come back in it too.
    val indonesian = isIndonesian(context)
    val system = if (indonesian) SYSTEM_PROMPT_ID else SYSTEM_PROMPT_EN
    val userText = (if (indonesian) "Saya makan: " else "I ate: ") + description.trim()
    val unreadable = context.getString(R.string.manual_error_generic)
    val text = requestAiJson(
        context,
        AiRequest(
            feature = "Manual entry",
            system = system,
            userText = userText,
            schemaName = "meal_estimate",
            schema = estimateSchema(),
            jsonInstruction = if (indonesian) JSON_INSTRUCTION_ID else JSON_INSTRUCTION_EN,
            logRequest = "System:\n$system\n\nUser:\n$userText",
            emptyMessage = unreadable
        )
    )
    return parseEstimate(
        text,
        unreadable = unreadable,
        notFood = context.getString(R.string.manual_not_food),
        defaultUnit = if (indonesian) "porsi" else "portion"
    )
}

private fun estimateSchema(): Map<String, Any> {
    val number = mapOf("type" to "number")
    val string = mapOf("type" to "string")
    val item = jsonObjectSchema(
        mapOf(
            "name" to string, "unit" to string, "quantity" to number, "grams" to number,
            "kcal" to number, "protein_g" to number, "carbs_g" to number, "fat_g" to number
        )
    )
    return jsonObjectSchema(
        mapOf(
            "status" to mapOf("type" to "string", "enum" to listOf("ok", "not_food")),
            "name" to string,
            "items" to mapOf("type" to "array", "items" to item)
        )
    )
}

// Internal for unit tests.
internal fun parseEstimate(
    text: String,
    unreadable: String = UNREADABLE,
    notFood: String = NOT_FOOD,
    defaultUnit: String = "portion"
): MealEstimate {
    val json = runCatching { JSONObject(extractJsonObject(text)) }.getOrElse { throw AiException(unreadable) }
    if (json.optString("status") == "not_food") throw AiException(notFood)
    val arr = json.optJSONArray("items")
    val items = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
        val o = arr!!.getJSONObject(i)
        val name = o.optString("name").trim()
        // A zero quantity would make the per-unit values infinite; treat it as one serving.
        val q = o.optDouble("quantity", 1.0).takeIf { it > 0 && !it.isNaN() } ?: 1.0
        fun per(key: String) = o.optDouble(key, 0.0).takeIf { !it.isNaN() && it > 0 }?.div(q) ?: 0.0
        if (name.isEmpty()) null else EstimatedItem(
            name = name,
            unit = o.optString("unit").trim().ifEmpty { defaultUnit },
            // The stepper moves in halves, so start on a half too.
            quantity = (q * 2).roundToInt().coerceAtLeast(1) / 2.0,
            gramsPerUnit = per("grams"),
            kcalPerUnit = per("kcal"),
            proteinPerUnit = per("protein_g"),
            carbsPerUnit = per("carbs_g"),
            fatPerUnit = per("fat_g")
        )
    }
    if (items.isEmpty() || items.sumOf { it.kcalPerUnit } <= 0.0) throw AiException(unreadable)
    return MealEstimate(json.optString("name").trim().ifEmpty { items.first().name }, items)
}

// Only for @Preview.
val SAMPLE_ESTIMATE = MealEstimate(
    name = "Fried rice with egg",
    items = listOf(
        EstimatedItem("Fried rice", "plate", 1.0, 250.0, 420.0, 10.0, 62.0, 14.0),
        EstimatedItem("Fried egg", "piece", 2.0, 50.0, 90.0, 6.0, 0.5, 7.0)
    )
)

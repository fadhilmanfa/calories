package com.muhammadfadhil0.calories.data

import android.content.Context
import android.graphics.Bitmap
import com.muhammadfadhil0.calories.data.ai.AiException
import com.muhammadfadhil0.calories.data.ai.AiRequest
import com.muhammadfadhil0.calories.data.ai.MAX_IMAGE_SIDE
import com.muhammadfadhil0.calories.data.ai.extractJsonObject
import com.muhammadfadhil0.calories.data.ai.jsonObjectSchema
import com.muhammadfadhil0.calories.data.ai.requestAiJson
import com.muhammadfadhil0.calories.data.tampilan.isIndonesian
import com.muhammadfadhil0.calories.R
import org.json.JSONObject

data class Ingredient(val name: String, val grams: Int, val kcal: Int)

data class FoodAnalysis(
    val name: String,
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val items: List<Ingredient>
)

// Default for unit tests; the app passes the text in its own language.
private const val UNREADABLE_PHOTO = "We couldn't analyze this photo."

/** Why the AI turned a photo down; [wire] is the photo_status value it answers with. */
enum class PhotoProblem(val wire: String) { Unclear("unclear"), NotFood("not_food") }

/** The AI looked at the photo and asks for a new one. [tip] is its advice, possibly empty. */
class PhotoRejectedException(val problem: PhotoProblem, val tip: String) : AiException(
    when (problem) {
        PhotoProblem.Unclear -> "This photo isn't clear enough."
        PhotoProblem.NotFood -> "No food found in this photo."
    }
)

private const val SYSTEM_PROMPT_EN = """You estimate the nutrition of a meal from a single photo for a calorie-tracking app.
First judge the photo and set photo_status:
- "ok": you can tell what the dish is and roughly how much is shown. A photo that is not perfect is still "ok" if you can make a reasonable estimate.
- "unclear": there may be food, but you can't identify it or its portion with reasonable confidence, for example because the photo is blurry, too dark, overexposed, taken from too far away, cropped, or the food is mostly hidden.
- "not_food": the photo does not show food or a drink.
For "unclear" and "not_food", put one short, friendly sentence in retake_tip that tells the user what to do differently (for example "Turn on more light and hold the phone steady."), and use 0 or empty values for everything else.
For "ok", leave retake_tip empty, identify the dish and its visible components, estimate each component's portion in grams from what is in the photo, and estimate calories and macros for the whole serving shown.
Use a short, common English name for the dish (for example "Chicken satay with rice")."""

private const val SYSTEM_PROMPT_ID = """Kamu memperkirakan kandungan gizi sebuah makanan dari satu foto untuk aplikasi pencatat kalori.
Pertama, nilai fotonya dan isi photo_status:
- "ok": kamu bisa mengenali hidangannya dan kira-kira seberapa banyak porsinya. Foto yang tidak sempurna tetap "ok" kalau kamu bisa membuat perkiraan yang masuk akal.
- "unclear": mungkin ada makanan, tetapi kamu tidak bisa mengenali makanan atau porsinya dengan cukup yakin, misalnya karena foto buram, terlalu gelap, terlalu terang, diambil dari terlalu jauh, terpotong, atau makanannya sebagian besar tertutup.
- "not_food": foto tidak menampilkan makanan atau minuman.
Untuk "unclear" dan "not_food", tulis satu kalimat singkat dan ramah dalam bahasa Indonesia di retake_tip yang memberi tahu pengguna apa yang perlu dilakukan berbeda (misalnya "Nyalakan lampu yang lebih terang dan pegang HP dengan stabil."), dan isi semua nilai lainnya dengan 0 atau kosong.
Untuk "ok", kosongkan retake_tip, kenali hidangan dan komponen yang terlihat, perkirakan porsi setiap komponen dalam gram dari apa yang ada di foto, lalu perkirakan kalori dan makro untuk seluruh porsi yang terlihat.
Gunakan nama hidangan yang singkat dan umum dalam bahasa Indonesia (misalnya "Sate ayam dengan nasi"), begitu juga nama komponennya (misalnya "Nasi putih", "Telur ceplok")."""

/** Estimates a meal from its photo with the AI chosen in Profile. Throws [AiException] with a user-facing message. */
suspend fun analyzeFood(context: Context, photo: Bitmap): FoodAnalysis {
    // Prompt in the app's language, so the dish names and tips come back in it too.
    val indonesian = isIndonesian(context)
    val system = if (indonesian) SYSTEM_PROMPT_ID else SYSTEM_PROMPT_EN
    val userText = if (indonesian) "Analisis makanan ini." else "Analyze this meal."
    val unreadable = context.getString(R.string.scan_unreadable_photo)
    val text = requestAiJson(
        context,
        AiRequest(
            feature = "Food scan",
            system = system,
            userText = userText,
            image = photo,
            schemaName = "food_analysis",
            schema = analysisSchema(),
            jsonInstruction = if (indonesian) JSON_INSTRUCTION_ID else JSON_INSTRUCTION_EN,
            // Low effort (the default): this is a quick perception task and the user is waiting on the scan sheet.
            logRequest = "System:\n$system\n\nUser:\n[photo ${photo.width}×${photo.height}, sent as JPEG up to ${MAX_IMAGE_SIDE}px]\n$userText",
            emptyMessage = unreadable
        )
    )
    return parseAnalysis(text, unreadable, fallbackName = context.getString(R.string.scan_fallback_name))
}

private const val JSON_INSTRUCTION_EN = """Reply with only a JSON object with these keys: photo_status ("ok", "unclear" or "not_food"), retake_tip (string), name (string), kcal, protein_g, carbs_g, fat_g (integers), and items (array of objects with name (string), grams and kcal (integers))."""

// Keys and enum values stay English: the parser and the schema read them.
private const val JSON_INSTRUCTION_ID = """Balas hanya dengan objek JSON dengan kunci berikut: photo_status ("ok", "unclear", atau "not_food"), retake_tip (string), name (string), kcal, protein_g, carbs_g, fat_g (bilangan bulat), dan items (array objek dengan name (string), grams dan kcal (bilangan bulat))."""

private fun analysisSchema(): Map<String, Any> {
    fun obj(properties: Map<String, Any>) = jsonObjectSchema(properties)
    val integer = mapOf("type" to "integer")
    val ingredient = obj(mapOf("name" to mapOf("type" to "string"), "grams" to integer, "kcal" to integer))
    return obj(
        mapOf(
            "photo_status" to mapOf("type" to "string", "enum" to listOf("ok") + PhotoProblem.entries.map { it.wire }),
            "retake_tip" to mapOf("type" to "string"),
            "name" to mapOf("type" to "string"),
            "kcal" to integer,
            "protein_g" to integer,
            "carbs_g" to integer,
            "fat_g" to integer,
            "items" to mapOf("type" to "array", "items" to ingredient)
        )
    )
}

// Internal for unit tests.
internal fun parseAnalysis(text: String, unreadable: String = UNREADABLE_PHOTO, fallbackName: String = "Meal"): FoodAnalysis {
    val json = runCatching { JSONObject(extractJsonObject(text)) }.getOrElse { throw AiException(unreadable) }
    val status = json.optString("photo_status").ifBlank {
        // Servers without structured output may still answer in the older is_food shape.
        if (json.has("is_food") && !json.optBoolean("is_food")) "not_food" else "ok"
    }
    PhotoProblem.entries.firstOrNull { it.wire == status }?.let { problem ->
        throw PhotoRejectedException(problem, json.optString("retake_tip").trim())
    }
    val items = json.optJSONArray("items")
    return FoodAnalysis(
        name = json.optString("name").ifBlank { fallbackName },
        kcal = json.optInt("kcal"),
        proteinG = json.optInt("protein_g"),
        carbsG = json.optInt("carbs_g"),
        fatG = json.optInt("fat_g"),
        items = List(items?.length() ?: 0) { i ->
            val item = items!!.getJSONObject(i)
            Ingredient(item.optString("name"), item.optInt("grams"), item.optInt("kcal"))
        }
    )
}

// Only for @Preview.
val SAMPLE_ANALYSIS = FoodAnalysis(
    name = "Fried rice with egg",
    kcal = 520,
    proteinG = 18,
    carbsG = 68,
    fatG = 19,
    items = listOf(
        Ingredient("Rice", 200, 260),
        Ingredient("Fried egg", 50, 90),
        Ingredient("Cooking oil", 15, 130),
        Ingredient("Vegetables", 60, 40)
    )
)

val MEAL_TYPES = listOf("Breakfast", "Lunch", "Dinner", "Snack")

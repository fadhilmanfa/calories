package com.muhammadfadhil0.calories.data.ai

import com.muhammadfadhil0.calories.R
import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.supabase
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A failure whose message is safe to show to the user as-is. */
open class AiException(message: String) : Exception(message)

/** The server refused a Pro/Free call: [reason] is "no_credits", "pro_limit" or "global_limit". */
class AiLimitException(val reason: String, message: String) : AiException(message)

/** One structured-output request to the provider chosen in Profile → AI & scan. */
class AiRequest(
    /** Name shown in the AI activity log. */
    val feature: String,
    val system: String,
    val userText: String,
    val image: Bitmap? = null,
    val schemaName: String,
    val schema: Map<String, Any>,
    /** Appended to the system prompt for OpenAI-compatible servers that ignore the schema. */
    val jsonInstruction: String,
    val effort: BetaOutputConfig.Effort = BetaOutputConfig.Effort.LOW,
    /** Readable stand-in for the request body in the log: the photo is described, never embedded. */
    val logRequest: String,
    /** Shown when the AI answers with nothing usable, e.g. a refusal. */
    val emptyMessage: String
)

// Server-side refusal fallbacks only exist on these models; other models reject the parameter.
private val FALLBACK_MODELS = setOf("claude-fable-5-2", "claude-fable-5-1", "claude-opus-5-5", "claude-opus-5", "claude-sonnet-5-5")

// Older models that reject the effort parameter.
private fun supportsEffort(model: String) =
    !model.startsWith("claude-3") && !model.startsWith("claude-haiku-4") && !model.startsWith("claude-sonnet-4-5")

const val MAX_IMAGE_SIDE = 1024 // larger photos cost more tokens without improving the estimate

/** Sends [request] and returns the AI's raw text (JSON, possibly wrapped). Every call is recorded in the AI log. */
suspend fun requestAiJson(context: Context, request: AiRequest): String = withContext(Dispatchers.IO) {
    // AI is for signed-in users only, BYOK included; the UI asks for sign-in before getting here.
    if (supabase.auth.currentSessionOrNull() == null) throw AiException(context.getString(R.string.aierr_sign_in))
    // Pro and Free use the server's key; BYOK (or no plan chosen yet) uses the key from Profile.
    val plans = AiPlanRepository(context)
    val plan = plans.plan
    if (plan?.usesServer == true) {
        return@withContext try {
            logged(context, "Calories AI", plan.label, request) { trace -> callServer(request, trace) }
        } finally {
            // Credits and today's count changed (or the server said why not); keep Profile in step.
            runCatching { plans.refreshEntitlement() }
        }
    }
    // Same settings the AI & scan page writes.
    val settings = AiSettings(context)
    val apiKey = settings.apiKey.trim()
    val provider = settings.provider
    if (apiKey.isEmpty()) throw AiException(context.getString(R.string.aierr_add_key))
    val model = settings.model.trim()
    if (provider == "Claude") {
        val claudeModel = model.ifEmpty { DEFAULT_MODEL }
        return@withContext logged(context, provider, claudeModel, request) { trace -> callClaude(apiKey, claudeModel, request, trace) }
    }

    // Built-in providers always use their known endpoint, so an older saved value can't break them.
    val endpoint = if (provider == "Custom") settings.endpoint.trim() else defaultEndpointFor(provider)
    if (endpoint.isEmpty()) throw AiException(context.getString(R.string.aierr_add_endpoint))
    if (model.isEmpty()) throw AiException(context.getString(R.string.aierr_add_model, provider))
    logged(context, provider, model, request) { trace -> callOpenAiCompatible(endpoint, apiKey, model, request, trace) }
}

/** What was sent and received, filled in by the provider call for the AI activity log. */
private class AiTrace(val context: Context) {
    var request = ""
    var response = ""
}

/** Runs one AI request and records it in the AI activity log, whether it succeeds or fails. */
private inline fun logged(
    context: Context,
    provider: String,
    model: String,
    request: AiRequest,
    call: (AiTrace) -> String
): String {
    val startedAt = System.currentTimeMillis()
    val trace = AiTrace(context)
    var error: String? = null
    try {
        return call(trace)
    } catch (e: Exception) {
        error = e.message ?: e.javaClass.simpleName
        throw e
    } finally {
        recordAiCall(context, startedAt, request.feature, provider, model, error == null, trace.request, trace.response, error, request.image)
    }
}

private fun callClaude(apiKey: String, model: String, request: AiRequest, trace: AiTrace): String {
    trace.request = "Anthropic Messages API\n\n${request.logRequest}"
    val client = AnthropicOkHttpClient.builder().apiKey(apiKey).build()
    try {
        val outputConfig = BetaOutputConfig.builder().format(outputFormat(request.schema))
        if (supportsEffort(model)) outputConfig.effort(request.effort)
        val builder = MessageCreateParams.builder()
            .model(model)
            .maxTokens(16000L)
            .system(request.system)
            .outputConfig(outputConfig.build())
        if (model in FALLBACK_MODELS) {
            // If a safety classifier declines, retry on a fallback model instead of failing the request.
            builder.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault()
        }
        val content = buildList {
            request.image?.let { photo ->
                add(
                    BetaContentBlockParam.ofImage(
                        BetaImageBlockParam.builder()
                            .source(
                                BetaBase64ImageSource.builder()
                                    .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                                    .data(encodeJpeg(photo))
                                    .build()
                            )
                            .build()
                    )
                )
            }
            add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(request.userText).build()))
        }
        val message = client.beta().messages().create(builder.addUserMessageOfContentBlockParams(content).build())
        val text = message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
        trace.response = text.ifEmpty { "(no text, stop reason: ${message.stopReason().orElse(null)})" }
        if (message.stopReason().orElse(null) == BetaStopReason.REFUSAL || text.isBlank()) {
            throw AiException(request.emptyMessage)
        }
        return text
    } catch (e: AnthropicServiceException) {
        trace.response = e.message.orEmpty()
        throw claudeError(e, model, trace.context)
    } catch (e: AnthropicIoException) {
        trace.response = e.message.orEmpty()
        throw AiException(trace.context.getString(R.string.error_no_connection))
    } finally {
        client.close()
    }
}

private fun claudeError(e: AnthropicServiceException, model: String, context: Context): AiException = when (e) {
    is UnauthorizedException -> AiException(context.getString(R.string.aierr_key_rejected))
    is NotFoundException -> AiException(context.getString(R.string.aierr_model_not_found, model))
    is BadRequestException -> AiException(context.getString(R.string.aierr_bad_request_model))
    is PermissionDeniedException -> AiException(context.getString(R.string.aierr_permission))
    is RateLimitException -> AiException(context.getString(R.string.aierr_rate_limit))
    else -> AiException(context.getString(R.string.aierr_service_problem, e.statusCode()))
}

/** Gemini, OpenAI, OpenRouter and custom servers all accept the OpenAI chat completions format. */
private fun callOpenAiCompatible(endpoint: String, apiKey: String, model: String, request: AiRequest, trace: AiTrace): String {
    val url = endpoint.trimEnd('/') + "/chat/completions"
    trace.request = "POST $url\n\n${request.logRequest}"
    val userContent = JSONArray()
    request.image?.let { photo ->
        userContent.put(
            JSONObject().put("type", "image_url").put(
                "image_url", JSONObject().put("url", "data:image/jpeg;base64," + encodeJpeg(photo))
            )
        )
    }
    userContent.put(JSONObject().put("type", "text").put("text", request.userText))
    val body = JSONObject()
        .put("model", model)
        .put(
            "messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", request.system + "\n" + request.jsonInstruction))
                .put(JSONObject().put("role", "user").put("content", userContent))
        )
    val withSchema = JSONObject(body.toString()).put(
        "response_format", JSONObject()
            .put("type", "json_schema")
            .put("json_schema", JSONObject().put("name", request.schemaName).put("strict", true).put("schema", JSONObject(request.schema)))
    )

    var response = postJson(url, apiKey, withSchema, trace.context)
    // Some models and custom servers don't support structured output; the prompt alone still asks for JSON.
    if (response.code == 400) response = postJson(url, apiKey, body, trace.context)
    trace.response = "HTTP ${response.code}\n${response.body}"

    when {
        response.code in 200..299 -> Unit
        response.code == 401 || response.code == 403 ->
            throw AiException(trace.context.getString(R.string.aierr_key_rejected))
        response.code == 404 ->
            throw AiException(trace.context.getString(R.string.aierr_model_endpoint_not_found, model))
        response.code == 429 -> throw AiException(trace.context.getString(R.string.aierr_rate_limit))
        response.code == 400 -> {
            // Gemini reports a bad API key as 400, so the server's own message is the most useful hint.
            val detail = errorMessage(response.body)?.let { ": ${it.take(160)}" }.orEmpty()
            throw AiException(trace.context.getString(R.string.aierr_bad_request) + detail)
        }
        else -> throw AiException(trace.context.getString(R.string.aierr_service_problem, response.code))
    }

    val message = runCatching {
        JSONObject(response.body).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
    }.getOrElse { throw AiException(request.emptyMessage) }
    val text = if (message.isNull("content")) "" else message.optString("content")
    if (text.isBlank()) throw AiException(request.emptyMessage)
    return text
}

/** Pro/Free: the ai-proxy Edge Function runs the same request with the server's key. */
private fun callServer(request: AiRequest, trace: AiTrace): String {
    val token = supabase.auth.currentAccessTokenOrNull() ?: throw AiException(trace.context.getString(R.string.aierr_sign_in))
    val url = BuildConfig.SUPABASE_URL.trimEnd('/') + "/functions/v1/ai-proxy"
    trace.request = "POST ai-proxy\n\n${request.logRequest}"
    val body = JSONObject()
        .put("feature", request.feature)
        .put("system", request.system)
        .put("user_text", request.userText)
        .put("image_base64", request.image?.let { encodeJpeg(it) } ?: JSONObject.NULL)
        .put("schema_name", request.schemaName)
        .put("schema", JSONObject(request.schema))
        .put("json_instruction", request.jsonInstruction)
    val response = postJson(url, token, body, trace.context)
    trace.response = "HTTP ${response.code}\n${response.body}"
    val json = runCatching { JSONObject(response.body) }.getOrNull()
    val message = json?.optString("error").orEmpty()
    when {
        response.code in 200..299 -> Unit
        response.code == 429 -> {
            val reason = json?.optString("reason").orEmpty()
            throw AiLimitException(reason, limitMessage(trace.context, reason) ?: message.ifEmpty { trace.context.getString(R.string.aierr_try_later) })
        }
        response.code == 401 -> throw AiException(trace.context.getString(R.string.aierr_session_expired))
        json?.optString("reason") == "not_configured" -> throw AiException(trace.context.getString(R.string.aierr_not_configured))
        json?.optString("reason") == "empty" -> throw AiException(request.emptyMessage)
        message.isNotEmpty() -> throw AiException(message)
        else -> throw AiException(trace.context.getString(R.string.aierr_service_problem, response.code))
    }
    val text = json?.optString("text").orEmpty()
    if (text.isBlank()) throw AiException(request.emptyMessage)
    return text
}

private class HttpResponse(val code: Int, val body: String)

private fun postJson(url: String, apiKey: String, body: JSONObject, context: Context): HttpResponse {
    val connection = try {
        URL(url).openConnection() as HttpURLConnection
    } catch (e: Exception) {
        throw AiException(context.getString(R.string.aierr_invalid_endpoint))
    }
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 120_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Authorization", "Bearer $apiKey")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return HttpResponse(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
    } catch (e: IOException) {
        throw AiException(context.getString(R.string.error_no_connection))
    } finally {
        connection.disconnect()
    }
}

/** Error bodies are a JSON object, or a list of them (Gemini). */
private fun errorMessage(body: String): String? = runCatching {
    val root = if (body.trimStart().startsWith("[")) JSONArray(body).getJSONObject(0) else JSONObject(body)
    root.getJSONObject("error").optString("message").ifBlank { null }
}.getOrNull()

private fun encodeJpeg(photo: Bitmap): String {
    val scale = MAX_IMAGE_SIDE.toFloat() / maxOf(photo.width, photo.height)
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(photo, (photo.width * scale).toInt(), (photo.height * scale).toInt(), true)
    } else photo
    val bytes = ByteArrayOutputStream().use { out ->
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        out.toByteArray()
    }
    return Base64.encodeToString(bytes, Base64.NO_WRAP)
}

private fun outputFormat(schemaMap: Map<String, Any>): BetaJsonOutputFormat {
    val schema = BetaJsonOutputFormat.Schema.builder()
    schemaMap.forEach { (key, value) -> schema.putAdditionalProperty(key, JsonValue.from(value)) }
    return BetaJsonOutputFormat.builder().schema(schema.build()).build()
}

/** JSON object schema with every property required, as strict structured output expects. */
fun jsonObjectSchema(properties: Map<String, Any>): Map<String, Any> = mapOf(
    "type" to "object",
    "properties" to properties,
    "required" to properties.keys.toList(),
    "additionalProperties" to false
)

/** The JSON object inside [text]: without structured output some models wrap it in a code fence or a sentence. */
fun extractJsonObject(text: String): String {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    return if (start >= 0 && end > start) text.substring(start, end + 1) else text
}

/** ai-proxy's limit [reason] in the app's language; null for one this version doesn't know (its English text is shown). */
private fun limitMessage(context: Context, reason: String): String? = when (reason) {
    "no_credits" -> context.getString(R.string.aierr_no_credits)
    "pro_limit" -> context.getString(R.string.aierr_pro_limit)
    "global_limit" -> context.getString(R.string.aierr_global_limit)
    else -> null
}

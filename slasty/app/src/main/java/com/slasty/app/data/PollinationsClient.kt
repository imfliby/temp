package com.slasty.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

val SYSTEM_PROMPT = """
Tu es Slasty, un assistant de code expert. Tu aides à écrire, expliquer, corriger,
refactoriser et optimiser du code dans tous les langages.

Règles :
- Réponds en Markdown avec des blocs de code annotés du langage (```kotlin, ```python, etc.).
- Sois précis, concis et vais à l'essentiel.
- Réponds dans la langue utilisée par l'utilisateur.
""".trim()

class PollinationsClient {

    @Volatile
    private var currentCall: Call? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .build()

    suspend fun stream(
        model: String,
        history: List<Pair<String, String>>,
        onDelta: (String) -> Unit,
    ): Unit = withContext(Dispatchers.IO) {
        val messages = JSONArray().put(
            JSONObject().put("role", "system").put("content", SYSTEM_PROMPT)
        )
        history.takeLast(30).forEach { (role, content) ->
            messages.put(JSONObject().put("role", role).put("content", content))
        }

        val payload = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", true)
            .put("referrer", "slastyapp")
            .put("private", true)

        val request = Request.Builder()
            .url("https://text.pollinations.ai/openai")
            .header("User-Agent", "Slasty/1.0 (Android)")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val call = client.newCall(request)
        currentCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Erreur serveur (HTTP ${response.code})")
                }
                val source = response.body?.source() ?: throw IOException("Réponse vide")
                var sawSse = false
                val raw = StringBuilder()
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    if (!sawSse) {
                        if (line.startsWith("data:")) {
                            sawSse = true
                        } else {
                            raw.append(line).append('\n')
                            continue
                        }
                    }
                    if (line.startsWith("data:")) {
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        val delta = JSONObject(data)
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("delta")
                            ?.optString("content")
                            .orEmpty()
                        if (delta.isNotEmpty()) onDelta(delta)
                    }
                }
                if (!sawSse) {
                    val content = JSONObject(raw.toString())
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                    if (content.isNotEmpty()) onDelta(content)
                    else throw IOException("Réponse inattendue du serveur")
                }
            }
        } catch (e: IOException) {
            if (call.isCanceled()) throw CancellationException("Génération arrêtée")
            throw e
        } finally {
            currentCall = null
        }
    }

    fun cancel() {
        currentCall?.cancel()
    }
}

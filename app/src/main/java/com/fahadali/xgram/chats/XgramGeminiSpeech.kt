/*
 * This file is a part of XGram, a fork of Telegram X
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.fahadali.xgram.chats

import android.util.Base64
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * XGram: voice messages turned into text by Google's Gemini with the user's own API key. The voice file (Telegram's
 * OGG/Opus) goes inline in one generateContent request straight from the phone to Google.
 */
object XgramGeminiSpeech {
  /** Inline requests are capped at 20 MB, and base64 makes the file a third bigger. */
  private const val MAX_BYTES = 14L * 1024 * 1024

  private const val PROMPT = "Transcribe this voice message word for word, in the language or languages it is spoken in " +
    "(do not translate). Add punctuation and paragraph breaks. Reply with the transcript only, with no comments, labels " +
    "or timestamps. If nobody speaks in it, reply with an empty message."

  private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(150, TimeUnit.SECONDS)
      .writeTimeout(60, TimeUnit.SECONDS)
      .callTimeout(180, TimeUnit.SECONDS)
      .build()
  }

  fun interface Result {
    /** Exactly one of [text] (may be empty: no speech) and [error] is set. Called on a background thread. */
    fun onResult(text: String?, error: String?)
  }

  @JvmStatic
  fun transcribe(path: String, mimeType: String?, key: String, model: String, result: Result) {
    val name = Lang.getString(R.string.XgramSpeechGemini)
    if (key.any { it != '\t' && it !in ' '..'~' }) {
      result.onResult(null, name + ": " + Lang.getString(R.string.XgramXDriveCloudBadKey))
      return
    }
    val file = File(path)
    if (file.length() > MAX_BYTES) {
      result.onResult(null, Lang.getString(R.string.XgramSpeechGeminiTooLong))
      return
    }
    val request = try {
      val audio = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
      val mime = mimeType?.takeIf { it.startsWith("audio/") } ?: "audio/ogg"
      val parts = JSONArray()
        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", mime).put("data", audio)))
        .put(JSONObject().put("text", PROMPT))
      val body = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
        .put("generationConfig", JSONObject().put("temperature", 0).put("maxOutputTokens", 32768))
      Request.Builder()
        .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        .header("x-goog-api-key", key)
        .post(body.toString().toRequestBody(JSON_TYPE))
        .build()
    } catch (t: Throwable) {
      // An unreadable file, or a model name that can't be part of an address
      result.onResult(null, name + ": " + (t.message ?: t.javaClass.simpleName))
      return
    }
    client.newCall(request).enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        result.onResult(null, name + ": " + (e.message ?: e.javaClass.simpleName))
      }

      override fun onResponse(call: Call, response: Response) {
        val code = response.code
        val text = try {
          response.use { it.body?.string() ?: "" }
        } catch (e: IOException) {
          result.onResult(null, name + ": " + (e.message ?: e.javaClass.simpleName))
          return
        }
        val json = try {
          JSONObject(text)
        } catch (t: Throwable) {
          null
        }
        if (code !in 200..299) {
          val message = json?.optJSONObject("error")?.optString("message")?.takeIf { it.isNotEmpty() } ?: text.take(160)
          result.onResult(null, "$name: $message (HTTP $code)")
          return
        }
        if (json == null) {
          result.onResult(null, name + ": " + Lang.getString(R.string.XgramSpeechGeminiBadAnswer))
          return
        }
        val blocked = json.optJSONObject("promptFeedback")?.optString("blockReason")
        if (!blocked.isNullOrEmpty()) {
          result.onResult(null, Lang.getString(R.string.XgramSpeechGeminiDeclined, name))
          return
        }
        val parts = json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val out = StringBuilder()
        for (i in 0 until parts.length()) {
          val part = parts.optJSONObject(i) ?: continue
          if (!part.optBoolean("thought", false)) out.append(part.optString("text"))
        }
        result.onResult(out.toString().trim(), null)
      }
    })
  }
}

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
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * XGram Catch Up: a chat's unread messages, as a numbered transcript, turned into a few cited points by Gemini with the
 * user's own API key (the one Voice to text uses). The transcript goes from the phone straight to Google.
 */
object XgramCatchUpGemini {
  private const val INSTRUCTIONS = "You catch the user up on a Telegram chat they have not read. Each line of the " +
    "transcript is one message: [n] Name: text. \"You\" is the user. Write 3 to 6 short points that tell the user " +
    "what they missed: what happened, decisions, plans and dates, questions or requests aimed at the user, and " +
    "important links or files. Put what needs the user first. Leave out small talk. Each point cites the numbers of " +
    "the lines it comes from. Write the points in the language most of the messages are written in. No intro, no " +
    "conclusion."

  private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(75, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .callTimeout(90, TimeUnit.SECONDS)
      .build()
  }

  class Point(@JvmField val text: String, @JvmField val cites: IntArray)

  fun interface Result {
    /** Exactly one of [points] and [error] is set. Called on a background thread. */
    fun onResult(points: List<Point>?, error: String?)
  }

  @JvmStatic
  fun recap(transcript: String, key: String, model: String, result: Result) =
    recap(transcript, key, listOf(model) + FALLBACKS.filter { it != model }, null, result)

  /**
   * Models tried in turn when one answers "quota exceeded" (HTTP 429). Free quotas are per model, and some models
   * have none on the free tier, so another model usually still works.
   */
  private val FALLBACKS = listOf(
    com.fahadali.xgram.XgramSettings.GEMINI_FLASH_LITE, com.fahadali.xgram.XgramSettings.GEMINI_FLASH,
    "gemini-2.5-flash-lite", "gemini-2.5-flash"
  )

  private fun recap(transcript: String, key: String, models: List<String>, firstQuotaError: String?, result: Result) {
    val model = models.first()
    val name = Lang.getString(R.string.XgramSpeechGemini)
    if (key.any { it != '\t' && it !in ' '..'~' }) {
      result.onResult(null, name + ": " + Lang.getString(R.string.XgramXDriveCloudBadKey))
      return
    }
    val schema = JSONObject()
      .put("type", "OBJECT")
      .put("properties", JSONObject().put("points", JSONObject()
        .put("type", "ARRAY")
        .put("items", JSONObject()
          .put("type", "OBJECT")
          .put("properties", JSONObject()
            .put("text", JSONObject().put("type", "STRING"))
            .put("cites", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "INTEGER"))))
          .put("required", JSONArray().put("text").put("cites")))))
      .put("required", JSONArray().put("points"))
    val body = JSONObject()
      .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", INSTRUCTIONS))))
      .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", transcript)))))
      .put("generationConfig", JSONObject()
        .put("temperature", 0.2)
        .put("maxOutputTokens", 4096)
        .put("responseMimeType", "application/json")
        .put("responseSchema", schema))
    val request = Request.Builder()
      .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
      .header("x-goog-api-key", key)
      .post(body.toString().toRequestBody(JSON_TYPE))
      .build()
    val started = System.currentTimeMillis()
    client.newCall(request).enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        org.thunderdog.challegram.Log.w(org.thunderdog.challegram.Log.TAG_MESSAGES_LOADER, "XGram catch up: Gemini failed after %d ms: %s", System.currentTimeMillis() - started, e.javaClass.simpleName)
        result.onResult(null, name + ": " + (e.message ?: e.javaClass.simpleName))
      }

      override fun onResponse(call: Call, response: Response) {
        val code = response.code
        org.thunderdog.challegram.Log.w(org.thunderdog.challegram.Log.TAG_MESSAGES_LOADER, "XGram catch up: Gemini answered HTTP %d after %d ms", code, System.currentTimeMillis() - started)
        val text = try {
          response.use { it.body?.string() ?: "" }
        } catch (e: IOException) {
          result.onResult(null, name + ": " + (e.message ?: e.javaClass.simpleName))
          return
        }
        val json = try { JSONObject(text) } catch (t: Throwable) { null }
        if (code !in 200..299) {
          val message = json?.optJSONObject("error")?.optString("message")?.takeIf { it.isNotEmpty() } ?: text.take(160)
          org.thunderdog.challegram.Log.w(org.thunderdog.challegram.Log.TAG_MESSAGES_LOADER, "XGram catch up: %s answered HTTP %d: %s", model, code, message.take(400))
          if (code == 429) {
            val quotaError = firstQuotaError ?: "$model: $message"
            if (models.size > 1) {
              recap(transcript, key, models.drop(1), quotaError, result)
            } else {
              result.onResult(null, Lang.getString(R.string.XgramCatchUpQuota, quotaError))
            }
            return
          }
          result.onResult(null, "$name: $message (HTTP $code)")
          return
        }
        if (json?.optJSONObject("promptFeedback")?.optString("blockReason").isNullOrEmpty().not()) {
          result.onResult(null, Lang.getString(R.string.XgramCatchUpDeclined, name))
          return
        }
        val parts = json?.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val out = StringBuilder()
        for (i in 0 until parts.length()) {
          val part = parts.optJSONObject(i) ?: continue
          if (!part.optBoolean("thought", false)) out.append(part.optString("text"))
        }
        val points = try {
          val array = JSONObject(out.toString().trim().removePrefix("```json").removeSuffix("```").trim()).optJSONArray("points") ?: JSONArray()
          (0 until array.length()).mapNotNull { i ->
            val point = array.optJSONObject(i) ?: return@mapNotNull null
            val pointText = point.optString("text").trim()
            if (pointText.isEmpty()) return@mapNotNull null
            val citesJson = point.optJSONArray("cites") ?: JSONArray()
            Point(pointText, IntArray(citesJson.length()) { citesJson.optInt(it) })
          }.take(8)
        } catch (t: Throwable) {
          result.onResult(null, name + ": " + Lang.getString(R.string.XgramSpeechGeminiBadAnswer))
          return
        }
        result.onResult(points, null)
      }
    })
  }
}

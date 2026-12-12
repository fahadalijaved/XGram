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

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import com.fahadali.xgram.XgramSettings
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.thunderdog.challegram.Log
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Catch Up's Gemini voice: Gemini's speech models (with the user's key) read the recap. The whole recap is one
 * request; the pauses between points are found in the audio afterwards, so the reader knows when each point starts.
 * Recent audio stays in memory, so a replay starts at once.
 */
object XgramCatchUpVoice {
  /** Gemini's 30 voices and how Google describes each. */
  @JvmField
  val VOICES = arrayOf(
    "Zephyr" to "Bright", "Puck" to "Upbeat", "Charon" to "Informative", "Kore" to "Firm", "Fenrir" to "Excitable",
    "Leda" to "Youthful", "Orus" to "Firm", "Aoede" to "Breezy", "Callirrhoe" to "Easy-going", "Autonoe" to "Bright",
    "Enceladus" to "Breathy", "Iapetus" to "Clear", "Umbriel" to "Easy-going", "Algieba" to "Smooth", "Despina" to "Smooth",
    "Erinome" to "Clear", "Algenib" to "Gravelly", "Rasalgethi" to "Informative", "Laomedeia" to "Upbeat", "Achernar" to "Soft",
    "Alnilam" to "Firm", "Schedar" to "Even", "Gacrux" to "Mature", "Pulcherrima" to "Forward", "Achird" to "Friendly",
    "Zubenelgenubi" to "Casual", "Vindemiatrix" to "Gentle", "Sadachbia" to "Lively", "Sadaltager" to "Knowledgeable", "Sulafat" to "Warm"
  )

  const val SAMPLE_RATE = 24000

  class Audio(@JvmField val pcm: ByteArray, @JvmField val sampleRate: Int) {
    val durationMs: Long get() = pcm.size / 2 * 1000L / sampleRate
  }

  fun interface Result {
    /** Exactly one of [audio] and [error] is set. Called on a background thread. */
    fun onResult(audio: Audio?, error: String?)
  }

  private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).callTimeout(150, TimeUnit.SECONDS).build()
  }
  private val worker = Executors.newSingleThreadExecutor()
  private val cache = object : LinkedHashMap<String, Audio>(4, .75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Audio>?) = size > 4
  }

  @JvmStatic
  fun voiceName(voice: String): String {
    val described = VOICES.firstOrNull { it.first == voice }?.second
    return if (described != null) "$voice · $described" else voice
  }

  @JvmStatic
  fun speedStyle(speed: Int): String = when (speed) {
    XgramSettings.CATCHUP_SPEED_SLOW -> "speaking calmly and a little slowly"
    XgramSettings.CATCHUP_SPEED_FAST -> "speaking briskly, a bit faster than usual"
    else -> ""
  }

  /**
   * The audio for [text]: from memory or the phone's cache when it was made before with the same voice and speed (by
   * any voice model), else from Gemini. Google's free tier allows only about 10 voice requests a day per voice model,
   * so when [model] is out of quota the other voice model is tried, and a model that ran out isn't asked again until
   * Google resets the quota (midnight Pacific time).
   */
  @JvmStatic
  fun synthesize(text: String, key: String, voice: String, model: String, speed: Int, result: Result) {
    val cacheKey = "$voice|$speed|$text"
    synchronized(cache) { cache[cacheKey] }?.let { result.onResult(it, null); return }
    worker.execute {
      readCached(cacheKey)?.let { audio ->
        synchronized(cache) { cache[cacheKey] = audio }
        result.onResult(audio, null)
        return@execute
      }
      val models = listOf(model) + MODELS.filter { it != model }
      var error: String? = null
      var audio: Audio? = null
      var quotaOut = true
      for (m in models) {
        if (System.currentTimeMillis() < outUntil(m)) continue
        val started = System.currentTimeMillis()
        try {
          audio = try {
            interactions(text, key, voice, m, speedStyle(speed))
          } catch (e: NotThere) {
            generateContent(text, key, voice, m, speedStyle(speed)) // an older endpoint, for keys or regions without the new one
          }
        } catch (e: QuotaOut) {
          markOut(m)
          error = e.message
        } catch (t: Throwable) {
          quotaOut = false
          error = t.message ?: t.javaClass.simpleName
        }
        Log.w(Log.TAG_MESSAGES_LOADER, "XGram catch up: Gemini voice %s/%s took %d ms, %d ms of audio, error: %s", m, voice, System.currentTimeMillis() - started, audio?.durationMs ?: 0L, error ?: "none")
        if (audio != null) break
        if (!quotaOut) break
      }
      if (audio != null && audio.pcm.isNotEmpty()) {
        synchronized(cache) { cache[cacheKey] = audio }
        writeCached(cacheKey, audio)
        result.onResult(audio, null)
      } else if (quotaOut) {
        result.onResult(null, Lang.getString(R.string.XgramCatchUpVoiceQuota))
      } else {
        result.onResult(null, Lang.getString(R.string.XgramSpeechGemini) + ": " + (error ?: Lang.getString(R.string.XgramCatchUpVoiceEmpty)))
      }
    }
  }

  private val MODELS = listOf(XgramSettings.CATCHUP_TTS_FLASH, XgramSettings.CATCHUP_TTS_FLASH_LITE)

  /** Out of quota until the next midnight in California, when Google resets daily quotas. */
  private fun markOut(model: String) {
    val pacific = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/Los_Angeles"))
    pacific.add(java.util.Calendar.DAY_OF_YEAR, 1)
    pacific.set(java.util.Calendar.HOUR_OF_DAY, 0)
    pacific.set(java.util.Calendar.MINUTE, 1)
    pacific.set(java.util.Calendar.SECOND, 0)
    prefs().edit().putLong("out_$model", pacific.timeInMillis).apply()
  }

  private fun outUntil(model: String): Long = prefs().getLong("out_$model", 0L)

  /** True when every Gemini voice model is out of quota today: Listen goes straight to the phone's voice. */
  @JvmStatic
  fun allOutOfQuota(): Boolean = MODELS.all { System.currentTimeMillis() < outUntil(it) }

  private fun prefs() = org.thunderdog.challegram.tool.UI.getAppContext().getSharedPreferences("xgram_catchup_voice", android.content.Context.MODE_PRIVATE)

  // The phone's cache: recaps heard before play again without asking Gemini (a few dozen kept, oldest removed)

  private fun cacheFile(cacheKey: String): java.io.File {
    val digest = java.security.MessageDigest.getInstance("SHA-1").digest(cacheKey.toByteArray()).joinToString("") { "%02x".format(it) }
    val dir = java.io.File(org.thunderdog.challegram.tool.UI.getAppContext().cacheDir, "catchup_voice")
    dir.mkdirs()
    return java.io.File(dir, "$digest.pcm")
  }

  private fun readCached(cacheKey: String): Audio? = try {
    val file = cacheFile(cacheKey)
    if (file.length() > 8) {
      val bytes = file.readBytes()
      file.setLastModified(System.currentTimeMillis())
      Audio(bytes.copyOfRange(4, bytes.size), le32(bytes, 0))
    } else null
  } catch (t: Throwable) {
    null
  }

  private fun writeCached(cacheKey: String, audio: Audio) {
    try {
      val file = cacheFile(cacheKey)
      val rate = audio.sampleRate
      file.outputStream().use {
        it.write(byteArrayOf(rate.toByte(), (rate shr 8).toByte(), (rate shr 16).toByte(), (rate shr 24).toByte()))
        it.write(audio.pcm)
      }
      file.parentFile?.listFiles()?.sortedByDescending { it.lastModified() }?.drop(40)?.forEach { it.delete() }
    } catch (t: Throwable) {
      Log.e(Log.TAG_MESSAGES_LOADER, "XGram catch up: couldn't keep the voice", t)
    }
  }

  private class NotThere(message: String) : Exception(message)
  private class QuotaOut(message: String) : Exception(message)

  private fun post(url: String, key: String, body: JSONObject): JSONObject {
    val request = Request.Builder().url(url).header("x-goog-api-key", key).post(body.toString().toRequestBody(JSON_TYPE)).build()
    client.newCall(request).execute().use { response ->
      val text = response.body?.string() ?: ""
      val json = try { JSONObject(text) } catch (t: Throwable) { null }
      if (!response.isSuccessful) {
        val message = json?.optJSONObject("error")?.optString("message")?.takeIf { it.isNotEmpty() } ?: text.take(160)
        if (response.code == 404) throw NotThere(message)
        if (response.code == 429) throw QuotaOut(message)
        throw Exception("$message (HTTP ${response.code})")
      }
      return json ?: throw Exception("not JSON")
    }
  }

  private fun interactions(text: String, key: String, voice: String, model: String, style: String): Audio {
    val content = JSONObject().put("type", "text").put("text", text)
    if (style.isNotEmpty()) {
      content.put("annotations", JSONArray().put(JSONObject().put("type", "speech_metadata").put("style", style)))
    }
    val body = JSONObject()
      .put("model", model)
      .put("input", JSONArray().put(JSONObject().put("type", "user_input").put("content", JSONArray().put(content))))
      .put("response_format", JSONObject().put("type", "audio"))
      .put("generation_config", JSONObject().put("speech_config", JSONArray().put(JSONObject().put("voice", voice))))
    val json = post("https://generativelanguage.googleapis.com/v1beta/interactions", key, body)
    val data = findAudio(json) ?: throw Exception(Lang.getString(R.string.XgramCatchUpVoiceEmpty))
    return decode(Base64.decode(data, Base64.DEFAULT))
  }

  private fun generateContent(text: String, key: String, voice: String, model: String, style: String): Audio {
    val prompt = if (style.isNotEmpty()) "Read this, $style:\n$text" else text
    val body = JSONObject()
      .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
      .put("generationConfig", JSONObject()
        .put("responseModalities", JSONArray().put("AUDIO"))
        .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
    val json = post("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent", key, body)
    val data = findAudio(json) ?: throw Exception(Lang.getString(R.string.XgramCatchUpVoiceEmpty))
    return decode(Base64.decode(data, Base64.DEFAULT))
  }

  /** The first base64 audio in the answer, wherever it sits (steps[].content[] or candidates[].content.parts[].inlineData). */
  private fun findAudio(node: Any?): String? {
    when (node) {
      is JSONObject -> {
        val type = node.optString("type")
        val mime = node.optString("mime_type", node.optString("mimeType"))
        val data = node.opt("data")
        if (data is String && data.length > 100 && (type == "audio" || mime.startsWith("audio"))) return data
        val keys = node.keys()
        while (keys.hasNext()) {
          findAudio(node.opt(keys.next()))?.let { return it }
        }
      }
      is JSONArray -> for (i in 0 until node.length()) findAudio(node.opt(i))?.let { return it }
    }
    return null
  }

  /** WAV (its data chunk and rate) or headerless 16-bit PCM at 24 kHz. */
  private fun decode(bytes: ByteArray): Audio {
    if (bytes.size > 44 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") {
      var rate = SAMPLE_RATE
      var i = 12
      while (i + 8 <= bytes.size) {
        val id = String(bytes, i, 4, Charsets.US_ASCII)
        val size = le32(bytes, i + 4)
        if (id == "fmt " && i + 16 <= bytes.size) rate = le32(bytes, i + 12)
        if (id == "data") {
          val end = if (size <= 0 || i + 8 + size > bytes.size) bytes.size else i + 8 + size
          return Audio(bytes.copyOfRange(i + 8, end), rate)
        }
        i += 8 + size + (size and 1)
      }
    }
    return Audio(bytes, SAMPLE_RATE)
  }

  private fun le32(b: ByteArray, at: Int): Int =
    (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8) or ((b[at + 2].toInt() and 0xff) shl 16) or ((b[at + 3].toInt() and 0xff) shl 24)

  /**
   * Where each of [count] parts starts, in ms: the longest quiet stretches in the audio, in order. Falls back to
   * splitting by [weights] (the parts' lengths in characters) when the audio has fewer pauses than that.
   */
  @JvmStatic
  fun partStarts(audio: Audio, count: Int, weights: IntArray): LongArray {
    val starts = LongArray(count)
    if (count <= 1) return starts
    val windowMs = 20
    val window = audio.sampleRate * windowMs / 1000
    val frames = audio.pcm.size / 2
    val loud = BooleanArray(frames / window + 1)
    var peak = 0
    for (w in loud.indices) {
      var max = 0
      var f = w * window
      val end = minOf(frames, f + window)
      while (f < end) {
        val v = Math.abs(((audio.pcm[f * 2 + 1].toInt() shl 8) or (audio.pcm[f * 2].toInt() and 0xff)).toShort().toInt())
        if (v > max) max = v
        f++
      }
      if (max > peak) peak = max
    }
    // Quiet: under 4% of the loudest window
    val threshold = maxOf(300, peak / 25)
    for (w in loud.indices) {
      var max = 0
      var f = w * window
      val end = minOf(frames, f + window)
      while (f < end) {
        val v = Math.abs(((audio.pcm[f * 2 + 1].toInt() shl 8) or (audio.pcm[f * 2].toInt() and 0xff)).toShort().toInt())
        if (v > max) max = v
        f++
      }
      loud[w] = max >= threshold
    }
    val first = loud.indexOfFirst { it }.coerceAtLeast(0)
    val last = loud.indexOfLast { it }.coerceAtLeast(first)
    // Quiet runs between the first and the last sound: (length, where the sound starts again)
    val gaps = ArrayList<Pair<Int, Int>>()
    var w = first
    while (w <= last) {
      if (!loud[w]) {
        val from = w
        while (w <= last && !loud[w]) w++
        gaps.add((w - from) to w)
      } else {
        w++
      }
    }
    val total = (last - first + 1).coerceAtLeast(1)
    val picked = gaps.filter { it.first * windowMs >= 250 }.sortedByDescending { it.first }.take(count - 1).map { it.second }.sorted()
    if (picked.size == count - 1) {
      starts[0] = first.toLong() * windowMs
      for (i in 1 until count) starts[i] = picked[i - 1].toLong() * windowMs
    } else {
      val sum = weights.sum().coerceAtLeast(1)
      var acc = 0
      for (i in 0 until count) {
        starts[i] = (first + total.toLong() * acc / sum) * windowMs
        acc += weights[i]
      }
    }
    return starts
  }

  // Try the voice (settings): a short sample with the chosen voice and speed

  private var previewPlayer: Player? = null
  private var previewSpeech: android.speech.tts.TextToSpeech? = null
  private var previewGeneration = 0

  @JvmStatic
  fun preview(context: android.content.Context) {
    org.thunderdog.challegram.tool.UI.post {
      stopPreview()
      val generation = ++previewGeneration
      val settings = XgramSettings.instance()
      val key = settings.geminiKey()
      val choice = settings.catchUpVoice()
      val gemini = choice == XgramSettings.CATCHUP_VOICE_GEMINI || (choice == XgramSettings.CATCHUP_VOICE_AUTO && key.isNotEmpty())
      if (gemini && key.isEmpty()) {
        org.thunderdog.challegram.tool.UI.showToast(R.string.XgramCatchUpVoiceNoKey, android.widget.Toast.LENGTH_LONG)
        return@post
      }
      if (gemini) {
        val voice = settings.catchUpGeminiVoice()
        org.thunderdog.challegram.tool.UI.showToast(R.string.XgramCatchUpPreparing, android.widget.Toast.LENGTH_SHORT)
        synthesize(Lang.getString(R.string.XgramCatchUpVoiceSample, voice), key, voice, settings.catchUpTtsModel(), settings.catchUpSpeed()) { audio, error ->
          org.thunderdog.challegram.tool.UI.post {
            if (generation != previewGeneration) return@post
            if (audio == null) {
              org.thunderdog.challegram.tool.UI.showToast(Lang.getString(R.string.XgramCatchUpVoiceFailed, error), android.widget.Toast.LENGTH_LONG)
              return@post
            }
            try {
              val player = Player(audio)
              previewPlayer = player
              player.play()
              org.thunderdog.challegram.tool.UI.post({ if (previewPlayer === player) stopPreview() }, audio.durationMs + 300)
            } catch (t: Throwable) {
              org.thunderdog.challegram.tool.UI.showToast(Lang.getString(R.string.XgramCatchUpVoiceFailed, t.message), android.widget.Toast.LENGTH_LONG)
            }
          }
        }
      } else {
        val speed = settings.catchUpSpeed()
        var speech: android.speech.tts.TextToSpeech? = null
        speech = XgramCatchUpReader.newSpeech(context) { status ->
          org.thunderdog.challegram.tool.UI.post {
            val tts = speech ?: return@post
            if (generation != previewGeneration) return@post
            if (status != android.speech.tts.TextToSpeech.SUCCESS) {
              org.thunderdog.challegram.tool.UI.showToast(R.string.XgramCatchUpListenFailed, android.widget.Toast.LENGTH_SHORT)
              return@post
            }
            XgramCatchUpReader.pickVoice(tts)
            tts.setSpeechRate(if (speed == XgramSettings.CATCHUP_SPEED_SLOW) .85f else if (speed == XgramSettings.CATCHUP_SPEED_FAST) 1.2f else 1f)
            tts.speak(Lang.getString(R.string.XgramCatchUpVoiceSamplePhone), android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "preview")
          }
        }
        previewSpeech = speech
      }
    }
  }

  fun interface SampleListener {
    fun onLoading(loading: Boolean)
  }

  /**
   * [voice] saying "Hey, welcome to XGram!": made by Gemini with the key once per voice and kept on the phone, so each
   * voice costs one request ever. Without a key, or when Gemini's small free voice quota is used up, Google's own
   * sample of the voice plays instead (the clips on its Text-to-Speech docs page, free and without a key).
   */
  @JvmStatic
  fun playSample(voice: String, listener: SampleListener?) {
    org.thunderdog.challegram.tool.UI.post {
      stopPreview()
      val generation = previewGeneration
      listener?.onLoading(true)
      val done: (Audio?) -> Unit = { audio ->
        org.thunderdog.challegram.tool.UI.post {
          if (generation != previewGeneration) return@post
          listener?.onLoading(false)
          if (audio == null) {
            org.thunderdog.challegram.tool.UI.showToast(R.string.XgramCatchUpSampleFailed, android.widget.Toast.LENGTH_SHORT)
            return@post
          }
          try {
            val player = Player(audio)
            previewPlayer = player
            player.play()
            org.thunderdog.challegram.tool.UI.post({ if (previewPlayer === player) stopPreview() }, audio.durationMs + 300)
          } catch (t: Throwable) {
            org.thunderdog.challegram.tool.UI.showToast(R.string.XgramCatchUpSampleFailed, android.widget.Toast.LENGTH_SHORT)
          }
        }
      }
      val settings = XgramSettings.instance()
      val key = settings.geminiKey()
      if (key.isNotEmpty() && !allOutOfQuota()) {
        synthesize(Lang.getString(R.string.XgramCatchUpVoiceWelcome), key, voice, settings.catchUpTtsModel(), XgramSettings.CATCHUP_SPEED_NORMAL) { audio, _ ->
          if (audio != null) done(audio) else worker.execute { done(googleSample(voice)) }
        }
      } else {
        worker.execute { done(googleSample(voice)) }
      }
    }
  }

  private fun googleSample(voice: String): Audio? = try {
    val file = java.io.File(java.io.File(org.thunderdog.challegram.tool.UI.getAppContext().cacheDir, "catchup_voice").apply { mkdirs() }, "sample_$voice.wav")
    if (file.length() < 1000) {
      // Google's file for Aoede is spelled "aoeda"
      val name = if (voice == "Aoede") "aoeda" else voice.lowercase(java.util.Locale.ROOT)
      val request = Request.Builder().url("https://docs.cloud.google.com/static/text-to-speech/docs/audio/chirp3-hd-$name.wav").build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw Exception("HTTP ${response.code}")
        file.writeBytes(response.body!!.bytes())
      }
    }
    decode(file.readBytes())
  } catch (t: Throwable) {
    Log.w(Log.TAG_MESSAGES_LOADER, "XGram catch up: no sample for %s: %s", voice, t.message ?: t.javaClass.simpleName)
    null
  }

  @JvmStatic
  fun stopPreview() {
    previewGeneration++
    previewPlayer?.release()
    previewPlayer = null
    previewSpeech?.let {
      it.stop()
      it.shutdown()
    }
    previewSpeech = null
  }

  /** Plays 16-bit mono PCM; [positionMs] says how far it got. */
  class Player(audio: Audio) {
    private val track: AudioTrack = AudioTrack.Builder()
      .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
      .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(audio.sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
      .setTransferMode(AudioTrack.MODE_STATIC)
      .setBufferSizeInBytes(audio.pcm.size)
      .build()
    private val rate = audio.sampleRate
    val durationMs = audio.durationMs

    init {
      track.write(audio.pcm, 0, audio.pcm.size)
    }

    fun play() = track.play()

    val positionMs: Long get() = try { track.playbackHeadPosition.toLong() * 1000L / rate } catch (t: Throwable) { durationMs }

    fun release() {
      try {
        track.stop()
      } catch (ignored: Throwable) {
      }
      track.release()
    }
  }
}

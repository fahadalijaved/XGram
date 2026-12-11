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

import com.fahadali.xgram.xdrive.XDriveNano
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.thunderdog.challegram.Log

/**
 * XGram Catch Up on the phone: Gemini Nano (Android's AICore, the model XDrive's Organize uses) recaps the transcript.
 * Nano reads only a few thousand words at a time, so the transcript goes in chunks (the newest ones when it is too
 * long), each giving a few points that keep their [n] citations. Nothing leaves the phone.
 */
object XgramCatchUpNano {
  const val UNSUPPORTED = 0
  const val DOWNLOADABLE = 1
  const val DOWNLOADING = 2
  const val AVAILABLE = 3

  /** Characters per request (Nano's input is about 4,000 tokens, the instructions included) and in all. */
  private const val CHUNK = 5000
  private const val MAX_CHUNKS = 3

  private const val INSTRUCTIONS = "These are messages from a Telegram chat the user has not read. Each line is " +
    "[n] Name: text, and \"You\" is the user. Write 2 to 4 short points about what happened: decisions, plans, " +
    "questions for the user, important links. Start each point with \"- \" and end it with the numbers of the lines " +
    "it comes from, like [3] [7]. Write in the language of the messages. Only the points.\n\n"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val CITE = Regex("\\[(\\d+)]")

  fun interface StatusResult {
    fun onStatus(status: Int)
  }

  @JvmStatic
  fun status(result: StatusResult) {
    scope.launch {
      result.onStatus(
        when (XDriveNano.status()) {
          XDriveNano.Status.AVAILABLE -> AVAILABLE
          XDriveNano.Status.DOWNLOADING -> DOWNLOADING
          XDriveNano.Status.DOWNLOADABLE -> DOWNLOADABLE
          else -> UNSUPPORTED
        }
      )
    }
  }

  /** Starts AICore's download of the model; Catch Up uses it once it is there. */
  @JvmStatic
  fun startDownload() {
    scope.launch { XDriveNano.download { _, _ -> } }
  }

  @JvmStatic
  fun recap(transcript: String, result: XgramCatchUpGemini.Result) {
    scope.launch {
      val chunks = chunks(transcript.lines().filter { it.isNotBlank() && !it.startsWith("Chat: ") })
      val started = System.currentTimeMillis()
      val points = ArrayList<XgramCatchUpGemini.Point>()
      var answered = false
      XDriveNano.warmup()
      for (chunk in chunks) {
        val answer = XDriveNano.generate(INSTRUCTIONS + chunk, 400, 60_000) ?: continue
        answered = true
        points.addAll(parse(answer))
      }
      Log.w(Log.TAG_MESSAGES_LOADER, "XGram catch up: Gemini Nano made %d points from %d chunks in %d ms", points.size, chunks.size, System.currentTimeMillis() - started)
      if (!answered) {
        result.onResult(null, org.thunderdog.challegram.core.Lang.getString(org.thunderdog.challegram.R.string.XgramCatchUpNanoFailed))
      } else {
        result.onResult(points.take(8), null)
      }
    }
  }

  /** Lines grouped into chunks of up to CHUNK characters; only the newest MAX_CHUNKS when there are more. */
  private fun chunks(lines: List<String>): List<String> {
    val chunks = ArrayList<String>()
    val b = StringBuilder()
    for (line in lines) {
      val cut = if (line.length > CHUNK / 4) line.take(CHUNK / 4) + "…" else line
      if (b.isNotEmpty() && b.length + cut.length + 1 > CHUNK) {
        chunks.add(b.toString())
        b.setLength(0)
      }
      b.append(cut).append('\n')
    }
    if (b.isNotEmpty()) chunks.add(b.toString())
    return chunks.takeLast(MAX_CHUNKS)
  }

  private fun parse(answer: String): List<XgramCatchUpGemini.Point> = answer.lines().mapNotNull { raw ->
    var line = raw.trim()
    if (line.isEmpty()) return@mapNotNull null
    line = line.removePrefix("- ").removePrefix("* ").removePrefix("• ").trim()
    val cites = CITE.findAll(line).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
    val text = CITE.replace(line, "").replace(Regex("\\s+"), " ").replace(Regex("\\s+([,.;:!?])"), "$1")
      .replace(Regex("[,;]+\\s*\\.$"), ".").trim().trimEnd(',', ';').replace(Regex("[,;]\\s*$"), "")
    if (text.length < 3) null else XgramCatchUpGemini.Point(text.replace("**", ""), cites.toIntArray())
  }
}

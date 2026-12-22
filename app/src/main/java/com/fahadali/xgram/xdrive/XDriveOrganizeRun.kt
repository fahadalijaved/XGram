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
package com.fahadali.xgram.xdrive

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.UI

/**
 * Organize with AI, one run per account, on its own: leaving its page, or XDrive, doesn't stop it (XDrive's list shows
 * how far it is). Main thread.
 */
object XDriveOrganizeRun {
  private class Run(val tdlib: Tdlib, val userId: Long) {
    val organizer = XDriveOrganizer(tdlib)
    var job: Job? = null
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private val runs = HashMap<Int, Run>()

  private fun run(tdlib: Tdlib): Run {
    val known = runs[tdlib.id()]
    if (known != null && known.tdlib === tdlib && known.userId == tdlib.myUserId()) return known
    known?.job?.cancel()
    return Run(tdlib, tdlib.myUserId()).also { runs[tdlib.id()] = it }
  }

  fun of(tdlib: Tdlib): XDriveOrganizer = run(tdlib).organizer

  fun start(tdlib: Tdlib) {
    val run = run(tdlib)
    run.job?.cancel()
    run.job = scope.launch { run.organizer.run() }
  }

  fun cancel(tdlib: Tdlib) {
    val run = run(tdlib)
    run.job?.cancel()
    run.job = null
    if (run.organizer.running) run.organizer.reset()
  }

  /** Its page closed: a run that ended (or found nothing) starts over next time; one still going goes on. */
  fun pageClosed(tdlib: Tdlib) {
    val organizer = of(tdlib)
    if (organizer.phase == XDriveOrganizer.Phase.DONE || (organizer.phase == XDriveOrganizer.Phase.REVIEW && organizer.folders.isEmpty())) {
      organizer.reset()
    }
  }

  /** Any thread: the account in this slot logged out. */
  @JvmStatic
  fun forgetAccount(accountId: Int) {
    UI.post { runs.remove(accountId)?.job?.cancel() }
  }
}

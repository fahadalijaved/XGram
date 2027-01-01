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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.fahadali.xgram.compose.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import com.fahadali.xgram.compose.ui.BarSurface
import com.fahadali.xgram.compose.ui.ClassicBarHeight
import com.fahadali.xgram.compose.ui.ClassicBarTitle
import com.fahadali.xgram.compose.ui.ClassicRowShapes
import com.fahadali.xgram.compose.ui.ClassicSwitch
import com.fahadali.xgram.compose.ui.classicLine
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.RowIcon
import com.fahadali.xgram.compose.ui.IconStyle
import com.fahadali.xgram.compose.ui.SettingsRadioRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItemShapes
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.fahadali.xgram.compose.ui.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.fahadali.xgram.compose.ui.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import com.fahadali.xgram.compose.ui.BackArrow
import com.fahadali.xgram.compose.ui.XgramLoading
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import com.fahadali.xgram.compose.ui.ModalBottomSheet
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import com.fahadali.xgram.compose.ui.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.compose.ui.xgramNoSwipeBack
import com.fahadali.xgram.xdrive.XDriveCloudConfig
import com.fahadali.xgram.xdrive.XDriveCloudProvider
import com.fahadali.xgram.xdrive.XDriveEngine
import com.fahadali.xgram.xdrive.XDriveIcons
import com.fahadali.xgram.xdrive.XDriveItems
import com.fahadali.xgram.xdrive.XDriveNano
import com.fahadali.xgram.xdrive.XDriveOrganizeRun
import com.fahadali.xgram.xdrive.XDriveOrganizer
import com.fahadali.xgram.xdrive.XDriveProposedFolder
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.tool.Strings

/**
 * Organize with AI, a page of its own: how to sort (Gemini Nano on the phone, a cloud AI, or the rules), getting Nano
 * ready, the reading and sorting, the proposed folders to look through (rename, switch off, leave items out), then
 * everything goes in at once. The work is the account's ([XDriveOrganizeRun]): leaving the page doesn't stop it.
 */
@Composable
fun XDriveOrganizePage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  val organizer = remember(tdlib) { XDriveOrganizeRun.of(tdlib) }
  LaunchedEffect(organizer) { if (organizer.nanoStatus == null) organizer.checkNano() }
  DisposableEffect(tdlib) {
    onDispose { XDriveOrganizeRun.pageClosed(tdlib) }
  }
  val topInset = with(LocalDensity.current) { host.topInset.toDp() }
  val bottomInset = with(LocalDensity.current) { host.navigationInset.toDp() }
  val motion = MaterialTheme.motionScheme
  val cs = MaterialTheme.colorScheme
  Surface(color = cs.surfaceContainer, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().then(if (isClassic) Modifier else Modifier.padding(top = topInset))) {
      if (isClassic) BarSurface {
        Row(
          Modifier.fillMaxWidth().onGloballyPositioned { host.reportAppBarBottom(it.boundsInRoot().bottom.roundToInt()) }
            .padding(top = topInset).height(ClassicBarHeight).padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { host.back() }) { BackArrow(str(R.string.XgramXDriveBack)) }
          ClassicBarTitle(str(R.string.XgramXDriveOrganize), null, Modifier.weight(1f))
        }
      } else TopAppBar(
        title = { Text(str(R.string.XgramXDriveOrganize), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
          IconButton(onClick = { host.back() }) { BackArrow(str(R.string.XgramXDriveBack)) }
        },
        windowInsets = WindowInsets(0),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        modifier = Modifier.onGloballyPositioned { host.reportAppBarBottom(it.boundsInRoot().bottom.roundToInt()) }
      )
      AnimatedContent(
        targetState = if (organizer.running && organizer.phase != XDriveOrganizer.Phase.CONSENT) XDriveOrganizer.Phase.SORTING else organizer.phase,
        transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
        label = "organizePhase",
        modifier = Modifier.weight(1f)
      ) { phase ->
        when (phase) {
          XDriveOrganizer.Phase.READY -> ReadyStep(organizer, bottomInset) { XDriveOrganizeRun.start(tdlib) }
          XDriveOrganizer.Phase.REVIEW -> ReviewStep(host, organizer, bottomInset, onCancel = { host.back() }) { organizer.apply() }
          XDriveOrganizer.Phase.CONSENT -> ConsentStep(organizer, bottomInset)
          XDriveOrganizer.Phase.DONE -> DoneStep(organizer) { host.back() }
          else -> WorkingStep(organizer) { XDriveOrganizeRun.cancel(tdlib) }
        }
      }
    }
  }
}

/** What the organizer is doing, in words (the sheet and Home's card). */
@Composable
internal fun organizeStatus(organizer: XDriveOrganizer): String = when {
  // "Use quick rules now" was tapped: said at once, while the AI's step winds down
  organizer.skipNano && organizer.nanoStep != XDriveOrganizer.NanoStep.NONE -> str(R.string.XgramXDriveSwitchingToRules)
  // Nothing goes on until the user says what may be sent
  organizer.phase == XDriveOrganizer.Phase.CONSENT -> str(R.string.XgramXDriveConsentWaiting, organizer.aiName)
  organizer.phase == XDriveOrganizer.Phase.PREPARING && organizer.nanoStep == XDriveOrganizer.NanoStep.DOWNLOADING ->
    if (organizer.downloadTotal > 0) {
      str(R.string.XgramXDriveNanoDownloadingSize, Strings.buildSize(organizer.downloaded), Strings.buildSize(organizer.downloadTotal))
    } else {
      str(R.string.XgramXDriveNanoDownloading)
    }
  organizer.phase == XDriveOrganizer.Phase.PREPARING -> str(R.string.XgramXDriveNanoStarting)
  organizer.phase == XDriveOrganizer.Phase.READING -> str(R.string.XgramXDriveReadingNow, itemCount(organizer.readCount))
  organizer.nanoStep == XDriveOrganizer.NanoStep.NAMING -> str(R.string.XgramXDriveAiNaming, organizer.aiName)
  organizer.nanoStep == XDriveOrganizer.NanoStep.SORTING -> str(R.string.XgramXDriveAiSorting, organizer.aiName, organizer.sortDone, organizer.sortTotal)
  else -> str(R.string.XgramXDriveSortingNow)
}

/** How far along it is (0 to 1), or null: no way to tell. */
internal fun organizeProgress(organizer: XDriveOrganizer): Float? = when {
  organizer.skipNano && organizer.nanoStep != XDriveOrganizer.NanoStep.NONE -> null
  organizer.phase == XDriveOrganizer.Phase.PREPARING && organizer.nanoStep == XDriveOrganizer.NanoStep.DOWNLOADING && organizer.downloadTotal > 0 ->
    (organizer.downloaded.toFloat() / organizer.downloadTotal).coerceIn(0f, 1f)
  organizer.nanoStep == XDriveOrganizer.NanoStep.SORTING && organizer.sortTotal > 0 -> organizer.sortDone.toFloat() / organizer.sortTotal
  else -> null
}

/** A turning Expressive shape with the sparkles on it: the organizer's mark. */
@Composable
private fun Mark(size: Int) {
  val c = MaterialTheme.colorScheme
  if (isClassic) {
    Icon(tgxIcon(R.drawable.baseline_auto_awesome_24), contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp).size(56.dp))
    return
  }
  val turn = rememberInfiniteTransition(label = "markTurn")
  val rotation by turn.animateFloat(0f, 360f, infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart), label = "markRotation")
  Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
    Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = rotation }.clip(MaterialShapes.Cookie12Sided.toShape()).background(c.primaryContainer))
    Icon(tgxIcon(R.drawable.baseline_auto_awesome_24), contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size((size * 0.42f).dp))
  }
}

@Composable
private fun ReadyStep(organizer: XDriveOrganizer, bottomInset: androidx.compose.ui.unit.Dp, onStart: () -> Unit) {
  val nano = organizer.nanoStatus
  var cloudSheet by remember { mutableStateOf(false) }
  if (cloudSheet) {
    CloudSheet(organizer, bottomInset) { cloudSheet = false }
  }
  Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = if (isClassic) 0.dp else 20.dp, vertical = 8.dp)) {
      item {
        Column(Modifier.fillMaxWidth().padding(horizontal = if (isClassic) 20.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Mark(120)
          Spacer(Modifier.height(20.dp))
          Text(str(R.string.XgramXDriveOrganizeTitle), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
          Spacer(Modifier.height(8.dp))
          Text(str(R.string.XgramXDriveOrganizeText), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
          Spacer(Modifier.height(24.dp))
        }
      }
      item {
        val nanoText = when (nano) {
          null -> str(R.string.XgramXDriveEngineChecking)
          XDriveNano.Status.AVAILABLE -> str(R.string.XgramXDriveEngineNanoReady)
          XDriveNano.Status.DOWNLOADABLE, XDriveNano.Status.DOWNLOADING -> str(R.string.XgramXDriveEngineNanoDownload)
          XDriveNano.Status.UNSUPPORTED -> str(R.string.XgramXDriveEngineNanoNo)
        }
        EngineOption(
          title = str(R.string.XgramXDriveEngineNano), text = nanoText, icon = R.drawable.baseline_auto_awesome_24,
          selected = organizer.engine == XDriveEngine.NANO, enabled = nano != null && nano != XDriveNano.Status.UNSUPPORTED, index = 0, count = 3
        ) { organizer.engine = XDriveEngine.NANO }
        if (!isClassic) Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
        val cloud = organizer.cloud
        EngineOption(
          title = str(R.string.XgramXDriveEngineCloud),
          text = if (cloud != null) str(R.string.XgramXDriveEngineCloudSet, cloud.name, cloud.model) else str(R.string.XgramXDriveEngineCloudInfo),
          icon = R.drawable.baseline_cloud_24,
          selected = organizer.engine == XDriveEngine.CLOUD, enabled = true, index = 1, count = 3,
          action = if (cloud != null) str(R.string.XgramXDriveCloudChange) else null,
          onAction = { cloudSheet = true }
        ) { if (cloud != null) organizer.engine = XDriveEngine.CLOUD else cloudSheet = true }
        if (!isClassic) Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
        EngineOption(
          title = str(R.string.XgramXDriveEngineRules), text = str(R.string.XgramXDriveEngineRulesInfo), icon = R.drawable.baseline_tune_24,
          selected = organizer.engine == XDriveEngine.RULES, enabled = true, index = 2, count = 3
        ) { organizer.engine = XDriveEngine.RULES }
      }
    }
    Button(
      onClick = onStart,
      enabled = nano != null || organizer.engine == XDriveEngine.RULES,
      modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp + bottomInset).heightIn(min = 56.dp),
      contentPadding = ButtonDefaults.contentPaddingFor(56.dp)
    ) {
      Icon(tgxIcon(R.drawable.baseline_auto_awesome_24), contentDescription = null, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(10.dp))
      Text(str(R.string.XgramXDriveOrganizeStart), style = MaterialTheme.typography.titleMedium)
    }
  }
}

/** A row's corners in its group; square in the classic design. */
@Composable
private fun rowShapes(index: Int, count: Int): ListItemShapes = if (isClassic) ClassicRowShapes else ListItemDefaults.segmentedShapes(index = index, count = count)

@Composable
private fun EngineOption(
  title: String, text: String, icon: Int, selected: Boolean, enabled: Boolean, index: Int, count: Int,
  action: String? = null, onAction: (() -> Unit)? = null, onClick: () -> Unit
) {
  val c = MaterialTheme.colorScheme
  SegmentedListItem(
    selected = selected,
    onClick = onClick,
    shapes = rowShapes(index, count),
    enabled = enabled,
    modifier = Modifier.semantics { role = Role.RadioButton }.classicLine(index < count - 1),
    leadingContent = {
      if (isClassic) RowIcon(icon, IconStyle.CIRCLE, enabled = enabled) else Box(Modifier.size(44.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(if (selected) c.primary else c.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(icon), contentDescription = null, tint = if (selected) c.onPrimary else c.onSurfaceVariant, modifier = Modifier.size(22.dp))
      }
    },
    supportingContent = {
      Column {
        Text(text)
        if (action != null && onAction != null) {
          TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 0.dp)) { Text(action) }
        }
      }
    },
    trailingContent = { RadioButton(selected = selected, onClick = null, enabled = enabled) },
    colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceBright, selectedContainerColor = c.secondaryContainer, selectedContentColor = if (isClassic) c.onSurface else c.onSecondaryContainer),
    content = { Text(title) }
  )
}

@Composable
private fun WorkingStep(organizer: XDriveOrganizer, onCancel: () -> Unit) {
  val step = organizer.nanoStep
  Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    XgramLoading(Modifier.size(120.dp))
    Spacer(Modifier.height(28.dp))
    Text(organizeStatus(organizer), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    val progress = organizeProgress(organizer)
    if (progress != null) {
      LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(.7f))
    } else {
      LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth(.7f))
    }
    if (step == XDriveOrganizer.NanoStep.DOWNLOADING) {
      Spacer(Modifier.height(20.dp))
      Text(str(R.string.XgramXDriveNanoDownloadingInfo), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(12.dp))
    Text(str(R.string.XgramXDriveKeepsGoing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(28.dp))
    if (step != XDriveOrganizer.NanoStep.NONE) {
      FilledTonalButton(onClick = { organizer.useRulesNow() }, enabled = !organizer.skipNano) {
        Icon(tgxIcon(R.drawable.baseline_tune_24), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(str(R.string.XgramXDriveUseRulesNow))
      }
    }
    TextButton(onClick = onCancel) { Text(str(R.string.Cancel)) }
  }
}

@Composable
private fun ReviewStep(host: XgramComposeHost, organizer: XDriveOrganizer, bottomInset: androidx.compose.ui.unit.Dp, onCancel: () -> Unit, onApply: () -> Unit) {
  val folders = organizer.folders
  if (folders.isEmpty()) {
    val note = organizer.note
    // Centred when it fits, scrolls when it doesn't (a long error note with large fonts on a short screen)
    BoxWithConstraints(Modifier.fillMaxSize()) {
    Column(
      Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(top = 8.dp, bottom = 8.dp + bottomInset),
      verticalArrangement = Arrangement.Center
    ) {
      if (note != null) {
        // The AI failed and the rules found nothing: why it failed, and a way back to fix it (another engine, the key)
        AiNote(note, Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(12.dp))
        Text(
          str(R.string.XgramXDriveNothingFound), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp)
        )
        Spacer(Modifier.height(20.dp))
        FilledTonalButton(onClick = { organizer.startOver() }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(str(R.string.XgramXDriveStartOver)) }
      } else {
        EmptyNote(str(R.string.XgramXDriveNothingToSort))
      }
      TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(str(R.string.XgramXDriveClose)) }
    }
    }
    return
  }
  val total = folders.filter { it.enabled }.sumOf { it.count }
  val folderCount = folders.count { it.enabled && it.count > 0 }
  // Which proposals show what goes in: their items are rows of the list itself (no long column inside one row)
  val open = remember { mutableStateMapOf<Int, Boolean>() }
  val classic = isClassic
  val c = MaterialTheme.colorScheme
  Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = if (classic) 0.dp else 16.dp, vertical = 8.dp)) {
      item(key = "head") {
        Column(Modifier.padding(horizontal = if (classic) 16.dp else 4.dp, vertical = 4.dp)) {
          Text(
            str(R.string.XgramXDriveReviewTitle, Lang.plural(R.string.xFolders, folderCount.toLong()), itemCount(total)),
            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() }
          )
          Spacer(Modifier.height(6.dp))
          Text(str(R.string.XgramXDriveReviewInfo), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
          val note = organizer.note
          if (note != null) {
            Spacer(Modifier.height(10.dp))
            AiNote(note)
          }
          if (organizer.unsortedLeft > 0) {
            Spacer(Modifier.height(4.dp))
            Text(str(R.string.XgramXDriveReviewLeft, itemCount(organizer.unsortedLeft)), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
          }
          Spacer(Modifier.height(6.dp))
        }
      }
      for (folder in folders) {
        val expanded = open[folder.id] == true
        item(key = "p" + folder.id) {
          ProposalCard(host, organizer, folder, expanded, { open[folder.id] = !expanded }, Modifier.animateItem().padding(top = 10.dp))
        }
        if (expanded) {
          val list = folder.items
          items(list.size, key = { "p" + folder.id + ":" + list[it].id }) { i ->
            val message = list[i]
            val left = folder.left.contains(message.id)
            SegmentedListItem(
              checked = !left,
              onCheckedChange = { keep -> if (keep) folder.left.remove(message.id) else folder.left.add(message.id) },
              shapes = rowShapes(i, list.size),
              modifier = Modifier.animateItem().padding(top = if (classic) 0.dp else ListItemDefaults.SegmentedGap).classicLine(i < list.size - 1),
              leadingContent = { XDriveThumb(message, Modifier.size(40.dp).clip(RoundedCornerShape(if (classic) 4.dp else 10.dp)), iconSize = 18) },
              supportingContent = { Text(XDriveItems.shownSubtitle(message), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              trailingContent = { Checkbox(checked = !left, onCheckedChange = null) },
              colors = ListItemDefaults.segmentedColors(containerColor = c.surfaceBright),
              content = { Text(XDriveItems.shownTitle(message), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
          }
        }
      }
    }
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp + bottomInset)) {
      Button(
        onClick = onApply,
        enabled = total > 0,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        contentPadding = ButtonDefaults.contentPaddingFor(56.dp)
      ) {
        Text(str(R.string.XgramXDriveReviewApply, itemCount(total)), style = MaterialTheme.typography.titleMedium)
      }
      // The proposal thrown away: back to how to sort (another engine, a fixed key) for a new run
      TextButton(onClick = { organizer.startOver() }, modifier = Modifier.fillMaxWidth()) {
        Text(str(R.string.XgramXDriveStartOver))
      }
    }
  }
}

/** Why the AI didn't do all the sorting ([XDriveOrganizer.note]), on a tertiary container. */
@Composable
private fun AiNote(note: String, modifier: Modifier = Modifier) {
  val c = MaterialTheme.colorScheme
  Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(if (isClassic) 4.dp else 20.dp)).background(c.tertiaryContainer).padding(14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(tgxIcon(R.drawable.baseline_info_24), contentDescription = null, tint = c.onTertiaryContainer, modifier = Modifier.size(20.dp))
    Text(note, style = MaterialTheme.typography.bodyMedium, color = c.onTertiaryContainer, modifier = Modifier.padding(start = 12.dp))
  }
}

/** A proposed folder: its badge and name (tap to rename), how many go in, on or off, a glance at what goes in. */
@Composable
private fun ProposalCard(host: XgramComposeHost, organizer: XDriveOrganizer, folder: XDriveProposedFolder, expanded: Boolean, onExpand: () -> Unit, modifier: Modifier) {
  val c = MaterialTheme.colorScheme
  Column(modifier.fillMaxWidth().clip(RoundedCornerShape(if (isClassic) 0.dp else 28.dp)).background(if (folder.enabled) c.surfaceBright else c.surfaceContainerLow)) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
      // Switched off: its name and badge fade, the switch itself stays clear
      Row(Modifier.weight(1f).alpha(if (folder.enabled) 1f else .55f), verticalAlignment = Alignment.CenterVertically) {
        FolderBadge(folder.emoji, XDriveIcons.drawableOf(folder.icon), 48.dp)
        Column(
          Modifier.weight(1f).padding(horizontal = 14.dp).clickable(onClickLabel = str(R.string.XgramXDriveRename)) {
            host.prompt(PromptSpec(title = Lang.getString(R.string.XgramXDriveRename), hint = Lang.getString(R.string.XgramXDriveFolderName), initial = folder.name) { text ->
              // Renamed, it goes into the user's folder of that name, or a new one (not the folder it was proposed for)
              if (text.isNotBlank()) organizer.rename(folder, text.trim())
            })
          }
        ) {
          Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Text(
            itemCount(folder.count) + if (folder.existingId != null) " · " + str(R.string.XgramXDriveReviewExisting) else "",
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
          )
        }
      }
      val view = androidx.compose.ui.platform.LocalView.current
      val onToggle: (Boolean) -> Unit = {
        folder.enabled = it
        com.fahadali.xgram.XgramHaptics.toggle(view, it) // the switch's haptic (Pixel apps)
      }
      if (isClassic) {
        Box(Modifier.size(54.dp, 48.dp).toggleable(folder.enabled, role = Role.Switch, onValueChange = onToggle), contentAlignment = Alignment.Center) { ClassicSwitch(folder.enabled, true) }
      } else {
        Switch(checked = folder.enabled, modifier = Modifier.xgramNoSwipeBack(), onCheckedChange = onToggle)
      }
    }
    val corner = if (isClassic) 4.dp else 12.dp
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(folder.items.take(12), key = { it.id }) { message ->
        XDriveThumb(message, Modifier.size(44.dp).clip(RoundedCornerShape(corner)), iconSize = 20)
      }
    }
    TextButton(onClick = onExpand, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp)) {
      Text(if (expanded) str(R.string.XgramXDriveHideItems) else str(R.string.XgramXDriveShowItems))
    }
  }
}

@Composable
private fun DoneStep(organizer: XDriveOrganizer, onSeeFolders: () -> Unit) {
  val c = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { shown = true }
  Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    AnimatedVisibility(shown, enter = scaleIn(motion.slowSpatialSpec(), initialScale = 0.3f) + fadeIn(motion.defaultEffectsSpec())) {
      if (isClassic) Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, tint = c.primary, modifier = Modifier.size(56.dp)) else Box(Modifier.size(128.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(56.dp))
      }
    }
    Spacer(Modifier.height(28.dp))
    Text(str(R.string.XgramXDriveDoneTitle), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(
      str(R.string.XgramXDriveDoneText, itemCount(organizer.movedCount), Lang.plural(R.string.xFolders, organizer.folders.count { it.enabled && it.count > 0 }.toLong())),
      style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(28.dp))
    Button(onClick = onSeeFolders, modifier = Modifier.heightIn(min = 56.dp), contentPadding = ButtonDefaults.contentPaddingFor(56.dp)) {
      Text(str(R.string.XgramXDriveSeeFolders), style = MaterialTheme.typography.titleMedium)
    }
  }
}

/** Before anything goes to the cloud: what, how much, where, and a few lines exactly as they would be sent. */
@Composable
private fun ConsentStep(organizer: XDriveOrganizer, bottomInset: androidx.compose.ui.unit.Dp) {
  val c = MaterialTheme.colorScheme
  Column(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
      item {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
          if (isClassic) Icon(tgxIcon(R.drawable.baseline_cloud_24), contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp).size(56.dp)) else Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.tertiaryContainer), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(R.drawable.baseline_cloud_24), contentDescription = null, tint = c.onTertiaryContainer, modifier = Modifier.size(40.dp))
          }
          Spacer(Modifier.height(20.dp))
          Text(str(R.string.XgramXDriveConsentTitle, organizer.aiName), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
          Spacer(Modifier.height(10.dp))
          Text(
            str(R.string.XgramXDriveConsentText, itemCount(organizer.consentCount), organizer.aiName),
            style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, textAlign = TextAlign.Center
          )
          Spacer(Modifier.height(20.dp))
        }
      }
      item {
        Text(str(R.string.XgramXDriveConsentSample), style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.padding(bottom = 8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (isClassic) 4.dp else 20.dp)).background(c.surfaceContainerHigh).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          for (line in organizer.consentSample) {
            Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp + bottomInset)) {
      Button(onClick = { organizer.answerConsent(true) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), contentPadding = ButtonDefaults.contentPaddingFor(56.dp)) {
        Text(str(R.string.XgramXDriveConsentSend), style = MaterialTheme.typography.titleMedium)
      }
      TextButton(onClick = { organizer.answerConsent(false) }, modifier = Modifier.fillMaxWidth()) {
        Text(str(R.string.XgramXDriveConsentRules))
      }
    }
  }
}

/** Setting up the cloud AI: the provider (connected toggle buttons), the user's key, the model, a base URL for OpenAI-compatible. */
@Composable
private fun CloudSheet(organizer: XDriveOrganizer, bottomInset: androidx.compose.ui.unit.Dp, onDismiss: () -> Unit) {
  val settings = com.fahadali.xgram.XgramSettings.instance()
  var provider by remember { mutableStateOf(XDriveCloudProvider.of(settings.xdriveAiProvider()) ?: XDriveCloudProvider.CLAUDE) }
  // The key in a secure field: hidden as typed, kept out of the keyboard's learning
  val keyField = remember(provider) { TextFieldState(settings.xdriveAiKey(provider.id)) }
  var showKey by remember { mutableStateOf(false) }
  val key = keyField.text.toString().trim()
  var model by remember(provider) { mutableStateOf(settings.xdriveAiModel(provider.id).ifEmpty { provider.defaultModel }) }
  var baseUrl by remember { mutableStateOf(settings.xdriveAiBaseUrl().ifEmpty { XDriveCloudConfig.OPENAI_BASE_URL }) }
  val saved = remember(provider) { settings.xdriveAiKey(provider.id).isNotEmpty() }
  // What OkHttp couldn't send (a typo in the address, a stray character in the key) is said here, not found mid-sort
  val keyOk = XDriveCloudConfig.isSendableKey(key)
  val urlOk = provider != XDriveCloudProvider.OPENAI || XDriveCloudConfig.isValidBaseUrl(baseUrl)
  // Fully open (Save is never below the edge), and Save or Remove slide it away as a swipe does
  val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
    Column(
      Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(str(R.string.XgramXDriveCloudTitle), style = MaterialTheme.typography.titleLarge)
      if (isClassic) Column(Modifier.fillMaxWidth()) {
        for (p in XDriveCloudProvider.entries) SettingsRadioRow(str(p.title), null, selected = p == provider, shapes = ClassicRowShapes) { provider = p }
      } else Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), modifier = Modifier.fillMaxWidth()) {
        val all = XDriveCloudProvider.entries
        all.forEachIndexed { i, p ->
          ToggleButton(
            checked = p == provider,
            onCheckedChange = { provider = p },
            modifier = Modifier.weight(1f),
            shapes = when (i) {
              0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
              all.size - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
              else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
          ) {
            Text(str(p.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
      Text(str(provider.keyHelp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      OutlinedSecureTextField(
        state = keyField,
        label = { Text(str(R.string.XgramXDriveCloudKey)) },
        textObfuscationMode = if (showKey) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        isError = !keyOk,
        supportingText = if (keyOk) null else { { Text(str(R.string.XgramXDriveCloudKeyInvalid)) } },
        trailingIcon = {
          IconButton(onClick = { showKey = !showKey }) {
            Icon(tgxIcon(R.drawable.baseline_visibility_24), contentDescription = str(if (showKey) R.string.XgramXDriveHideKey else R.string.XgramXDriveShowKey))
          }
        },
        modifier = Modifier.fillMaxWidth()
      )
      OutlinedTextField(
        value = model, onValueChange = { model = it.trim() }, singleLine = true,
        label = { Text(str(R.string.XgramXDriveCloudModel)) },
        modifier = Modifier.fillMaxWidth()
      )
      if (provider == XDriveCloudProvider.OPENAI) {
        OutlinedTextField(
          value = baseUrl, onValueChange = { baseUrl = it.trim() }, singleLine = true,
          label = { Text(str(R.string.XgramXDriveCloudBaseUrl)) },
          // Empty is only unfinished; a written one that can't be called is pointed out
          isError = !urlOk && baseUrl.isNotEmpty(),
          supportingText = if (urlOk || baseUrl.isEmpty()) null else { { Text(str(R.string.XgramXDriveCloudUrlInvalid)) } },
          modifier = Modifier.fillMaxWidth()
        )
      }
      Text(str(R.string.XgramXDriveCloudKeyInfo), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Button(
        onClick = {
          settings.setXdriveAi(provider.id, key, model, if (provider == XDriveCloudProvider.OPENAI) baseUrl else null)
          organizer.cloudChanged()
          organizer.engine = XDriveEngine.CLOUD
          close()
        },
        enabled = key.isNotEmpty() && keyOk && model.isNotEmpty() && urlOk,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        contentPadding = ButtonDefaults.contentPaddingFor(56.dp)
      ) {
        Text(str(R.string.Save), style = MaterialTheme.typography.titleMedium)
      }
      if (saved) {
        TextButton(onClick = {
          settings.removeXdriveAi(provider.id)
          organizer.cloudChanged()
          close()
        }, modifier = Modifier.fillMaxWidth()) {
          Text(str(R.string.XgramXDriveCloudRemove), color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}

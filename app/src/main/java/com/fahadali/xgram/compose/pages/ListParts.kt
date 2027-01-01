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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.fahadali.xgram.compose.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import com.fahadali.xgram.compose.ui.BarSurface
import com.fahadali.xgram.compose.ui.ClassicBarTitle
import com.fahadali.xgram.compose.ui.barHeight
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import com.fahadali.xgram.compose.ui.MenuGroupGap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.BackArrow
import com.fahadali.xgram.compose.ui.SlideMenuRows
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import kotlin.math.roundToInt
import org.thunderdog.challegram.R

// What From chats and Downloads share: the bar with the search in it, and the menu of a held row.

private val BAR_HEIGHT = 72.dp

/** Back, the page's [name] with [detail] under it and its [actions]; or the search. */
@Composable
internal fun SearchTopBar(
  host: XgramComposeHost, name: String, detail: String?, hint: String,
  searching: Boolean, query: String, onQuery: (String) -> Unit, onCloseSearch: () -> Unit, actions: @Composable () -> Unit
) {
  val motion = MaterialTheme.motionScheme
  val keyboard = LocalSoftwareKeyboardController.current
  val classic = isClassic
  BarSurface { AnimatedContent(
    targetState = searching,
    modifier = Modifier.onGloballyPositioned { host.reportAppBarBottom(it.boundsInRoot().bottom.roundToInt()) }
      .fillMaxWidth().padding(top = with(LocalDensity.current) { host.topInset.toDp() }).height(barHeight(BAR_HEIGHT)),
    transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
    label = "searchTopBar"
  ) { isSearch ->
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      if (isSearch || host.canGoBack) {
        IconButton(onClick = { if (isSearch) onCloseSearch() else host.back() }) { BackArrow(str(R.string.XgramXDriveBack)) }
      } else {
        Spacer(Modifier.width(12.dp))
      }
      if (isSearch) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
          focus.requestFocus()
          keyboard?.show()
        }
        Row(Modifier.weight(1f).height(56.dp).background(cs.surfaceContainerHigh, CircleShape).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          if (!classic) {
            Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = null, tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
          }
          Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(hint, style = type.bodyLarge, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
              value = query, onValueChange = onQuery, singleLine = true,
              textStyle = type.bodyLarge.copy(color = cs.onSurface), cursorBrush = SolidColor(cs.primary),
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
              modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
          }
          if (query.isNotEmpty()) {
            IconButton(onClick = { onQuery("") }) { Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.Clear), tint = cs.onSurfaceVariant) }
          }
        }
        if (!classic) Spacer(Modifier.width(12.dp))
      } else if (classic) {
        ClassicBarTitle(name, detail, Modifier.weight(1f))
        actions()
      } else {
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
          Text(
            name, style = type.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
            autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = type.titleLarge.fontSize, stepSize = .5.sp) // a long name beside two buttons on a narrow screen
          )
          if (detail != null) Text(detail, style = type.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
      }
    }
  } }
}

/** While the page searches, back and the swipe back close the search first. */
@Composable
internal fun SearchBack(host: XgramComposeHost, key: Any, searching: Boolean, onClose: () -> Unit) {
  DisposableEffect(searching) {
    if (searching) {
      host.setBackConsumer(onClose)
      host.noSwipeBack(key, NO_SWIPE_ANYWHERE)
    }
    onDispose {
      host.setBackConsumer(null)
      host.noSwipeBack(key, null)
    }
  }
}

/** Scrolling what was found hides the keyboard. */
@Composable
internal fun rememberHidesKeyboard(searching: Boolean): NestedScrollConnection {
  val keyboard = LocalSoftwareKeyboardController.current
  val isOn by rememberUpdatedState(searching)
  return remember(keyboard) {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (isOn && source == NestedScrollSource.UserInput && available.y != 0f) keyboard?.hide()
        return Offset.Zero
      }
    }
  }
}

internal class RowOption(val title: Int, val icon: Int, val destructive: Boolean = false, val onClick: () -> Unit)

/** A row's options in [groups]; the finger that held the row can go on to one of them ([slide]). */
@Composable
internal fun RowMenu(groups: List<List<RowOption>>, expanded: Boolean, slide: SlideMenuRows, onDismiss: () -> Unit) {
  val error = MaterialTheme.colorScheme.error
  DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
    groups.forEachIndexed { g, options ->
      if (g > 0) MenuGroupGap()
      DropdownMenuGroup(shapes = MenuDefaults.groupShape(g, groups.size), containerColor = menuContainerColor) {
        options.forEachIndexed { i, option ->
          val row = slide.row {
            onDismiss()
            option.onClick()
          }
          DropdownMenuItem(
            onClick = { row.onClick() }, modifier = row.modifier, interactionSource = row.interactions,
            text = { if (option.destructive) Text(str(option.title), color = error) else Text(str(option.title)) }, shape = MenuDefaults.itemShape(i, options.size).shape,
            leadingIcon = { if (option.destructive) Icon(tgxIcon(option.icon), null, tint = error) else Icon(tgxIcon(option.icon), null) }
          )
        }
      }
    }
  }
}

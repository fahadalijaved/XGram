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
package com.fahadali.xgram.editor

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fahadali.xgram.appearance.XgramFrost
import com.fahadali.xgram.compose.XgramComposeFlags
import com.fahadali.xgram.compose.XgramComposeOwner
import com.fahadali.xgram.compose.theme.XgramM3Theme
import com.fahadali.xgram.compose.ui.s
import me.vkryl.android.widget.FrameLayoutFix
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang

/**
 * The controls of the photo editor's text editor ([XgramTextEditor]) with Expressive design, as the photo editor's own
 * ([XgramEditorPanel]): close and Done at the top ([topBar]), and above the keyboard a card with the fonts, each written in
 * itself, the color dots, how the text is drawn (plain, outlined, on a background) and its alignment. This view is the card.
 */
@SuppressLint("ViewConstructor")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
class XgramTextPanel(context: Context, private val editor: View, private val host: Host) : FrameLayoutFix(context) {
  interface Host {
    fun onTextCancel()
    fun onTextDone()
    fun onTextFont(font: Int)
    fun onTextStyle(style: Int)
    fun onTextAlign(align: Int)
    fun onTextColor(color: Int)
  }

  companion object {
    private const val CARD = 168f
    private const val CARD_SHORT = 64f

    @JvmStatic
    fun cardDp(isShort: Boolean): Float = (if (isShort) CARD_SHORT else CARD) + 8f
  }

  var font by mutableIntStateOf(XgramTextLayer.FONT_FLEX)
  var style by mutableIntStateOf(XgramTextLayer.STYLE_PLAIN)
  var align by mutableIntStateOf(XgramTextLayer.ALIGN_CENTER)
  var color by mutableIntStateOf(0xffffffff.toInt())
  /** One row that scrolls, with close and Done in it: a short window, or a tall keyboard. */
  var isShort by mutableStateOf(false)
  private var isMixing by mutableStateOf(false)
  private var hue by mutableStateOf(0f)

  private val isGlass = XgramFrost.on(context)
  private val owner = XgramComposeOwner()
  val topBar: ComposeView = newView { TopBar() }

  init {
    addView(newView { Card() }, FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    owner.moveTo(Lifecycle.State.RESUMED)
  }

  /** Back, while a color is being mixed: to the color dots. */
  fun closeMixer(): Boolean {
    val wasMixing = isMixing
    isMixing = false
    return wasMixing
  }

  private fun newView(content: @Composable () -> Unit): ComposeView {
    XgramComposeFlags.ensure()
    return ComposeView(context).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owner.lifecycle))
      setViewTreeLifecycleOwner(owner)
      setViewTreeViewModelStoreOwner(owner)
      setViewTreeSavedStateRegistryOwner(owner)
      setContent {
        CompositionLocalProvider(LocalLayoutDirection provides if (Lang.rtl()) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalGlass provides if (isGlass) editor else null) {
          XgramM3Theme(dark = true, themeVersion = 0) { content() }
        }
      }
    }
  }

  fun destroy() {
    owner.destroy()
  }

  @Composable
  private fun Done() {
    Button(onClick = host::onTextDone, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(48.dp), contentPadding = PaddingValues(horizontal = 22.dp)) {
      Text(s(R.string.Done), style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
  }

  /** At the places of the photo editor's own. */
  @Composable
  private fun TopBar() {
    Row(Modifier.fillMaxWidth().height(XgramEditorPanel.TOP.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      RoundButton(R.drawable.baseline_close_24, s(R.string.Cancel), corners = ALL_ROUND, onClick = host::onTextCancel)
      Spacer(Modifier.weight(1f))
      Done()
    }
  }

  @Composable
  private fun Card() {
    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
      Surface(
        modifier = Modifier
          .padding(horizontal = 12.dp)
          .widthIn(max = if (isShort) 840.dp else 520.dp)
          .fillMaxWidth()
          .height(if (isShort) CARD_SHORT.dp else CARD.dp)
          .pointerInput(Unit) { }
          .editorSurface(RoundedCornerShape(28.dp), MaterialTheme.colorScheme.surfaceContainer, .66f), // the photo is dimmed around it
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface
      ) {
        val motion = MaterialTheme.motionScheme
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
          if (isShort) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
              RoundButton(R.drawable.baseline_close_24, s(R.string.Cancel), corners = ALL_ROUND, onClick = host::onTextCancel)
              Box(Modifier.weight(1f)) { Pages(true) }
              Done()
            }
          } else {
            AnimatedContent(isMixing, transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) }, label = "xgramTextCard") { mixing ->
              if (mixing) Mixer(false) else Looks()
            }
          }
        }
      }
    }
  }

  @Composable
  private fun Pages(short: Boolean) {
    if (isMixing) {
      Mixer(short)
    } else {
      ShortCard {
        Fonts(Modifier.width(300.dp))
        ColorDots(color, Modifier.width(340.dp), onOwn = { isMixing = true }, onPick = ::pick)
        Styles(Modifier.width(132.dp))
        Aligns(Modifier.width(132.dp))
      }
    }
  }

  private fun pick(argb: Int) {
    color = argb
    hue = hueOf(argb)
    host.onTextColor(argb)
  }

  @Composable
  private fun Mixer(short: Boolean) {
    ColorMixer(color, hue, short, onPick = { argb, picked ->
      color = argb
      hue = picked
      host.onTextColor(argb)
    }, onDone = { isMixing = false })
  }

  @Composable
  private fun Looks() {
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Fonts(Modifier.fillMaxWidth())
      ColorDots(color, Modifier.fillMaxWidth(), onOwn = { isMixing = true }, onPick = ::pick)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Styles(Modifier.weight(1f))
        Aligns(Modifier.weight(1f))
      }
    }
  }

  @Composable
  private fun Fonts(modifier: Modifier) {
    val fonts = XgramTextLayer.FONTS
    ConnectedRow(modifier) {
      fonts.forEachIndexed { index, it ->
        val label: Int
        val name: Int
        when (it) {
          XgramTextLayer.FONT_ROUNDED -> { label = R.string.XgramEditorFontRounded; name = R.string.XgramFontRounded }
          XgramTextLayer.FONT_SERIF -> { label = R.string.XgramEditorFontSerif; name = R.string.XgramEditorFontSerif }
          XgramTextLayer.FONT_MONO -> { label = R.string.XgramEditorFontMono; name = R.string.XgramEditorFontMonoFull }
          else -> { label = R.string.XgramEditorFontSans; name = R.string.XgramFontFlex }
        }
        GroupButton(index, fonts.size, font == it, s(name), Modifier.weight(if (it == XgramTextLayer.FONT_ROUNDED) 1.35f else 1f), onClick = { font = it; host.onTextFont(it) }) {
          Text(s(label), fontFamily = familyOf(it), fontSize = 14.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }

  @Composable
  private fun familyOf(font: Int): FontFamily = remember(font) { FontFamily(Typeface(XgramTextLayer.typeface(font))) }

  /** The letter as the text will be drawn. */
  @Composable
  private fun Styles(modifier: Modifier) {
    val styles = intArrayOf(XgramTextLayer.STYLE_PLAIN, XgramTextLayer.STYLE_OUTLINE, XgramTextLayer.STYLE_BUBBLE)
    val names = intArrayOf(R.string.XgramEditorStylePlain, R.string.XgramEditorStyleOutline, R.string.XgramEditorStyleBubble)
    ConnectedRow(modifier) {
      styles.forEachIndexed { index, it ->
        GroupButton(index, styles.size, style == it, s(R.string.XgramEditorTextStyle, s(names[index])), Modifier.weight(1f), onClick = { style = it; host.onTextStyle(it) }) {
          val content = LocalContentColor.current
          val letter = TextStyle(fontFamily = familyOf(font), fontSize = 18.sp)
          when (it) {
            XgramTextLayer.STYLE_OUTLINE -> Icon(painterResource(R.drawable.xgram_editor_text_outline), contentDescription = null, modifier = Modifier.size(24.dp)) // the font's own outline crosses itself
            XgramTextLayer.STYLE_BUBBLE -> Box(Modifier.size(24.dp).background(content, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
              Text("A", style = letter.copy(fontSize = 15.sp), color = if (style == it) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
            }
            else -> Text("A", style = letter)
          }
        }
      }
    }
  }

  @Composable
  private fun Aligns(modifier: Modifier) {
    val aligns = intArrayOf(XgramTextLayer.ALIGN_START, XgramTextLayer.ALIGN_CENTER, XgramTextLayer.ALIGN_END)
    val rtl = Lang.rtl()
    val names = intArrayOf(if (rtl) R.string.XgramEditorAlignRight else R.string.XgramEditorAlignLeft, R.string.XgramEditorAlignCenter, if (rtl) R.string.XgramEditorAlignLeft else R.string.XgramEditorAlignRight)
    ConnectedRow(modifier) {
      aligns.forEachIndexed { index, it ->
        GroupButton(index, aligns.size, align == it, s(R.string.XgramEditorTextAlign, s(names[index])), Modifier.weight(1f), onClick = { align = it; host.onTextAlign(it) }) {
          val content = LocalContentColor.current
          Canvas(Modifier.size(20.dp)) {
            // Four lines at the side the text goes to; the canvas isn't mirrored right to left, so its sides are
            val gap = size.height / 5f
            floatArrayOf(1f, .62f, .86f, .5f).forEachIndexed { line, part ->
              val width = size.width * part
              val left = when (index) {
                1 -> (size.width - width) / 2f
                0 -> if (rtl) size.width - width else 0f
                else -> if (rtl) 0f else size.width - width
              }
              val y = gap * (line + 1)
              drawLine(content, Offset(left, y), Offset(left + width, y), 2.dp.toPx(), StrokeCap.Round)
            }
          }
        }
      }
    }
  }
}

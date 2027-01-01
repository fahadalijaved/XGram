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

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.DeadObjectException
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import android.util.SparseArray
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.fahadali.xgram.compose.ui.BarSurface
import com.fahadali.xgram.compose.ui.EmptyShape
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.barHeight
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.pdf.Highlight
import androidx.pdf.PdfDocument
import androidx.pdf.PdfPasswordException
import androidx.pdf.PdfPoint
import androidx.pdf.PdfRect
import androidx.pdf.SandboxedPdfLoader
import androidx.pdf.content.ExternalLink
import androidx.pdf.selection.ContextMenuComponent
import androidx.pdf.view.PdfView
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.BackArrow
import com.fahadali.xgram.compose.ui.XgramLoading
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.files.XgramPdf
import com.fahadali.xgram.files.XgramSaveFolder
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.thunderdog.challegram.Log
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.data.TD
import org.thunderdog.challegram.telegram.TdlibUi
import org.thunderdog.challegram.ui.ShareController

/** A PDF file (the page's data: XgramPdf): its pages, search in it, a page by its number, and its password when it has one. */
@Composable
fun PdfPage() {
  val host = LocalXgramHost.current
  val file = remember { XgramPdf.file(host.data) } ?: return
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    PdfReader(host, file)
  }
}

private sealed interface PdfState {
  data object Loading : PdfState
  class Locked(val isWrong: Boolean) : PdfState
  data object Failed : PdfState
  class Shown(val document: PdfDocument, private val connections: PdfConnections) : PdfState {
    fun close() {
      document.close()
      connections.release() // the library forgets its service when that just restarts
    }
  }
}

/** A place where the searched words are: a line of them, or a few when they go over its end. */
private class PdfMatch(val page: Int, val bounds: List<RectF>)

/** Search and text selection came to phones with an update of Android's PDF part; passwords too. */
private fun readsText(): Boolean =
  Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13

/** What the bar and the pages share. */
@Stable
private class PdfReaderState {
  var view by mutableStateOf<PdfView?>(null)
  var page by mutableIntStateOf(0)
  var isLoaded by mutableStateOf(false)

  var isSearching by mutableStateOf(false)
  var query by mutableStateOf("")
  var matches by mutableStateOf<List<PdfMatch>>(emptyList())
  var current by mutableStateOf<PdfMatch?>(null)
  /** The whole file was looked through. */
  var isSearched by mutableStateOf(false)

  fun closeSearch() {
    isSearching = false
    query = ""
  }

  fun step(by: Int) {
    if (matches.isEmpty()) return
    val index = matches.indexOf(current)
    current = matches[if (index == -1) 0 else (index + by).mod(matches.size)]
  }
}

@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun PdfReader(host: XgramComposeHost, file: File) {
  val cs = MaterialTheme.colorScheme
  val density = LocalDensity.current
  val reader = remember { PdfReaderState() }
  var state by remember { mutableStateOf<PdfState>(PdfState.Loading) }
  var password by remember { mutableStateOf<String?>(null) }
  var attempt by remember { mutableIntStateOf(0) }
  LaunchedEffect(attempt) {
    state = PdfState.Loading
    state = openPdf(host.activity.applicationContext, file, password)
  }
  DisposableEffect(Unit) {
    onDispose { (state as? PdfState.Shown)?.close() }
  }
  val document = (state as? PdfState.Shown)?.document
  Surface(color = cs.surfaceContainer, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      BarSurface {
        Row(
          Modifier.fillMaxWidth().onGloballyPositioned { host.reportAppBarBottom(it.boundsInRoot().bottom.roundToInt()) }
            .padding(top = with(density) { host.topInset.toDp() }).heightIn(min = barHeight(64.dp)).padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (reader.isSearching && document != null) SearchBar(host, reader) else TitleBar(host, reader, file, document)
        }
      }
      // The pages go on behind the navigation bar; the keyboard pushes them up
      val keyboard = with(density) { (host.bottomInset - host.navigationInset).coerceAtLeast(0).toDp() }
      Box(Modifier.fillMaxSize().padding(bottom = keyboard), contentAlignment = Alignment.Center) {
        when (val shown = state) {
          is PdfState.Shown -> {
            PdfPages(host, reader, shown.document)
            PdfSearch(reader, shown.document)
            if (!reader.isLoaded) FirstPageLoading()
            if (reader.isSearching && reader.isSearched && reader.matches.isEmpty()) {
              Text(
                str(R.string.NothingFound), style = MaterialTheme.typography.labelLarge, color = cs.inverseOnSurface,
                modifier = Modifier.align(Alignment.BottomCenter)
                  .padding(bottom = with(density) { host.navigationInset.toDp() } + 24.dp)
                  .background(cs.inverseSurface, CircleShape).padding(horizontal = 20.dp, vertical = 12.dp)
                  .semantics { liveRegion = LiveRegionMode.Polite }
              )
            }
          }
          is PdfState.Loading -> XgramLoading(Modifier.size(64.dp))
          is PdfState.Locked -> Message(host, R.drawable.baseline_lock_24, str(R.string.XgramPdfLocked), null) {
            Password(shown.isWrong) {
              password = it
              attempt++
            }
          }
          is PdfState.Failed -> Message(host, R.drawable.baseline_description_24, str(R.string.XgramPdfFailed), str(R.string.XgramPdfFailedInfo)) {
            Button(onClick = { XgramPdf.openOutside(host.activity, file) }) { Text(str(R.string.OpenInExternalApp)) }
          }
        }
      }
    }
  }
}

/** Until the first page is there. One that can't be drawn says so by itself, so this doesn't go on forever. */
@Composable
private fun FirstPageLoading() {
  var isLong by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(10_000)
    isLong = true
  }
  if (!isLong) XgramLoading(Modifier.size(64.dp))
}

// Opening

/** Reading it takes a service of its own; without an answer from it for this long, something is wrong with the file. */
private const val OPEN_TIMEOUT = 30_000L

@RequiresApi(Build.VERSION_CODES.P)
private suspend fun openPdf(context: Context, file: File, password: String?): PdfState {
  val connections = PdfConnections(context)
  var source: ParcelFileDescriptor? = null
  var isOpen = false
  try {
    val descriptor = withContext(Dispatchers.IO) { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }
    source = descriptor
    // Apart from this coroutine: a call into the service can hang on a bad file, and nothing can cancel it. Letting go
    // of the service, below, ends it
    val opening = CoroutineScope(Dispatchers.IO).async { SandboxedPdfLoader(connections).openDocument(Uri.fromFile(file), descriptor, password) }
    val document = try {
      withTimeout(OPEN_TIMEOUT) { opening.await() }
    } catch (e: CancellationException) {
      opening.cancel()
      throw e
    }
    if (document.pageCount <= 0) {
      document.close()
      return PdfState.Failed
    }
    isOpen = true
    return PdfState.Shown(document, connections)
  } catch (e: PdfPasswordException) {
    // Without the newer PDF part of Android there is no way to hand over a password
    return if (readsText()) PdfState.Locked(password != null) else PdfState.Failed
  } catch (e: TimeoutCancellationException) {
    Log.w("PDF: no answer from the reader")
    return PdfState.Failed
  } catch (e: CancellationException) {
    throw e
  } catch (t: Throwable) {
    Log.w("PDF: cannot open", t)
    return PdfState.Failed
  } finally {
    if (!isOpen) {
      connections.release()
      try {
        source?.close()
      } catch (ignored: IOException) { }
    }
  }
}

/** The library leaves its service running after a wrong password or a damaged file; this lets go of it. */
private class PdfConnections(context: Context) : ContextWrapper(context) {
  private val bound = LinkedHashSet<ServiceConnection>()

  override fun getApplicationContext(): Context = this

  override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
    synchronized(bound) { bound.add(conn) }
    if (!super.bindService(service, conn, flags)) {
      throw DeadObjectException("No PDF service") // the one that the library expects when it starts it again
    }
    return true
  }

  override fun unbindService(conn: ServiceConnection) {
    if (synchronized(bound) { bound.remove(conn) }) {
      super.unbindService(conn)
    }
  }

  fun release() {
    val left = synchronized(bound) { bound.toList().also { bound.clear() } }
    for (connection in left) {
      try {
        super.unbindService(connection)
      } catch (t: Throwable) {
        Log.w("PDF: cannot let go of the service", t)
      }
    }
  }
}

// The pages

/** A PDF's links open like any other link in XGram, after asking: what they say and where they go can differ. */
private val LINK_KINDS = setOf("http", "https", "mailto", "tel", "tg")

@Composable
private fun PdfPages(host: XgramComposeHost, reader: PdfReaderState, document: PdfDocument) {
  val cs = MaterialTheme.colorScheme
  val context = LocalContext.current
  val isDark = host.isDark
  // The library's view asks for a Material theme
  val themed = remember(context, isDark) { ContextThemeWrapper(context, if (isDark) R.style.XgramPdfDark else R.style.XgramPdfLight) }
  val bottom = host.navigationInset
  val handle = cs.secondaryContainer.toArgb()
  val lines = cs.onSecondaryContainer.toArgb()
  val label = cs.surfaceContainerHighest.toArgb()
  val dress = { view: PdfView ->
    if (view.paddingBottom != bottom) view.setPadding(0, 0, 0, bottom)
    val old = view.fastScrollVerticalThumbDrawable as? PdfHandle
    if (old == null || old.color != handle || old.lines != lines) {
      val scale = view.resources.displayMetrics.density
      view.fastScrollVerticalThumbDrawable = PdfHandle(scale, handle, lines)
      view.fastScrollPageIndicatorBackgroundDrawable = GradientDrawable().apply {
        val height = (32 * scale).roundToInt()
        setColor(label)
        cornerRadius = height / 2f
        setSize(height, height)
      }
    }
  }
  // The library draws with threads of its own that it never ends, and an error in one of them would close the app
  val scope = remember(themed) {
    CoroutineScope(Dispatchers.IO.limitedParallelism(5) + SupervisorJob() + CoroutineExceptionHandler { _, e -> Log.w("PDF: cannot draw", e) })
  }
  val canBeSaved = remember { XgramPdf.canBeSaved(host.data) }
  key(themed) {
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = {
        val start = reader.page // the theme changed: back to where it was
        reader.isLoaded = false
        val pages = PdfView(themed).apply {
          XgramPdf.useScope(this, scope)
          clipToPadding = false
          verticalPageSpacing = PAGE_GAP
          if (!canBeSaved) {
            addSelectionMenuItemPreparer(object : PdfView.SelectionMenuItemPreparer {
              override fun onPrepareSelectionMenuItems(components: MutableList<ContextMenuComponent>) = components.clear()
            })
          }
          setLinkClickListener(object : PdfView.LinkClickListener {
            override fun onLinkClicked(externalLink: ExternalLink): Boolean {
              val uri = externalLink.uri
              val kind = uri.scheme?.lowercase()
              if (kind == null || kind in LINK_KINDS) {
                host.tdlib.ui().openUrl(host.controller, uri.toString(), TdlibUi.UrlOpenParameters().requireOpenPrompt())
              }
              return true
            }
          })
          addOnFirstContentLoadListener(PdfView.OnFirstContentLoadListener {
            reader.isLoaded = true
            if (start > 0) showPage(start)
          })
          addOnViewportChangedListener(object : PdfView.OnViewportChangedListener {
            override fun onViewportChanged(firstVisiblePage: Int, visiblePagesCount: Int, pageLocations: SparseArray<RectF>, zoomLevel: Float) {
              if (reader.isLoaded) reader.page = middlePage(pageLocations, height / 2f, firstVisiblePage)
            }
          })
          dress(this) // before the file: the handle's size is read once, with it
          pdfDocument = document
          reader.view = this
        }
        // A page that can't be drawn is told in a snackbar. It goes into the nearest view with this id and takes its
        // theme from there: the app's own isn't a Material one, and it would crash
        FrameLayout(themed).apply {
          id = android.R.id.content
          addView(pages, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
      },
      update = { frame -> dress(frame.getChildAt(0) as PdfView) },
      onRelease = { frame ->
        val view = frame.getChildAt(0) as PdfView
        if (reader.view === view) reader.view = null
        view.setLinkClickListener(null)
        scope.cancel()
      }
    )
  }
  // A finger on the pages moves them, not the whole page
  DisposableEffect(reader) {
    host.noSwipeBack(reader) {
      reader.view?.let {
        val place = IntArray(2)
        it.getLocationInWindow(place)
        Rect(place[0], place[1], place[0] + it.width, place[1] + it.height)
      }
    }
    onDispose { host.noSwipeBack(reader, null) }
  }
}

/** Between two pages, in the file's own units: it grows and shrinks with them. */
private const val PAGE_GAP = 5

/** The library puts the page in the middle: of one that is higher than the screen, the top would be missing. */
private fun PdfView.showPage(page: Int) {
  scrollToPage(page)
  val top = pdfToViewPoint(PdfPoint(page, 0f, 0f))?.y ?: return
  if (top < 0f) scrollBy(0, top.roundToInt())
}

/** The page in the middle of the screen: the one that is read. */
private fun middlePage(places: SparseArray<RectF>, middle: Float, first: Int): Int {
  var best = first
  var distance = Float.MAX_VALUE
  for (i in 0 until places.size()) {
    val place = places.valueAt(i)
    val away = if (middle in place.top..place.bottom) 0f else minOf(abs(place.top - middle), abs(place.bottom - middle))
    if (away < distance) {
      distance = away
      best = places.keyAt(i)
    }
  }
  return best
}

/** The handle at the edge that goes through the pages, in the app's colors. */
private class PdfHandle(private val density: Float, val color: Int, val lines: Int) : Drawable() {
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val rect = RectF()
  private var strength = 255

  override fun getIntrinsicWidth(): Int = (36 * density).roundToInt()

  override fun getIntrinsicHeight(): Int = (48 * density).roundToInt()

  override fun draw(canvas: Canvas) {
    val radius = bounds.height() / 2f
    paint.color = color
    paint.alpha = strength
    val save = canvas.save()
    canvas.clipRect(bounds)
    rect.set(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right + radius, bounds.bottom.toFloat())
    canvas.drawRoundRect(rect, radius, radius, paint)
    canvas.restoreToCount(save)
    paint.color = lines
    paint.alpha = strength
    val half = 6 * density
    val thick = density
    for (side in intArrayOf(-1, 1)) {
      val y = bounds.exactCenterY() + side * 3 * density
      val x = bounds.exactCenterX() + 2 * density
      rect.set(x - half, y - thick, x + half, y + thick)
      canvas.drawRoundRect(rect, thick, thick, paint)
    }
  }

  override fun setAlpha(alpha: Int) {
    if (strength != alpha) {
      strength = alpha
      invalidateSelf()
    }
  }

  override fun setColorFilter(filter: ColorFilter?) {
    paint.colorFilter = filter
  }

  @Deprecated("Deprecated in Java")
  override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

// Search

/** Looked through a few pages at a time, from the one that is open; more places than this only slow it down. */
private const val SEARCH_PAGES = 8
private const val MOST_MATCHES = 2000

/** Marked on a page and the few around it. PDF pages are white in every theme, so these colors are too. */
private const val NEAR_PAGES = 4
private const val MATCH_COLOR = 0xFFFFF176.toInt()
private const val CURRENT_COLOR = 0xFFFFB74D.toInt()

@Composable
private fun PdfSearch(reader: PdfReaderState, document: PdfDocument) {
  val words = reader.query.trim()
  LaunchedEffect(document, words) {
    reader.matches = emptyList()
    reader.current = null
    reader.isSearched = false
    if (words.isEmpty()) return@LaunchedEffect
    delay(250) // still typing
    val start = reader.page.coerceIn(0, document.pageCount - 1)
    var before = emptyList<PdfMatch>()
    var after = emptyList<PdfMatch>()
    try {
      for (range in chunks(start, document.pageCount) + chunks(0, start)) {
        val results = withContext(Dispatchers.IO) { document.searchDocument(words, range) }
        val found = ArrayList<PdfMatch>()
        for (page in range) {
          results.get(page)?.forEach { if (it.bounds.isNotEmpty()) found.add(PdfMatch(page, it.bounds)) }
        }
        if (found.isEmpty()) continue
        if (range.first >= start) after = after + found else before = before + found
        reader.matches = before + after
        if (reader.current == null) reader.current = found[0]
        if (reader.matches.size >= MOST_MATCHES) break
      }
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      Log.w("PDF: cannot search", t)
    }
    reader.isSearched = true
  }
  val view = reader.view
  val current = reader.current
  LaunchedEffect(view, current) {
    val line = current?.bounds?.firstOrNull()
    if (view != null && current != null && line != null) view.scrollToPosition(PdfPoint(current.page, line.centerX(), line.centerY()))
  }
  LaunchedEffect(view, reader.matches, current, reader.page, reader.isLoaded) {
    if (view == null || !reader.isLoaded) return@LaunchedEffect
    val marks = ArrayList<Highlight>()
    for (match in reader.matches) {
      if (abs(match.page - reader.page) > NEAR_PAGES) continue
      for (line in match.bounds) {
        marks.add(Highlight(PdfRect(match.page, line), if (match === current) CURRENT_COLOR else MATCH_COLOR))
      }
    }
    try {
      view.setHighlights(marks)
    } catch (e: IllegalStateException) {
      Log.w("PDF: cannot mark", e)
    }
  }
}

private fun chunks(from: Int, to: Int): List<IntRange> = (from until to step SEARCH_PAGES).map { it until minOf(it + SEARCH_PAGES, to) }

// The bar

@Composable
private fun TitleBar(host: XgramComposeHost, reader: PdfReaderState, file: File, document: PdfDocument?) {
  val cs = MaterialTheme.colorScheme
  val pages = document?.pageCount ?: 0
  val goTo = {
    host.prompt(PromptSpec(title = Lang.getString(R.string.XgramPdfGoTo), hint = "1–$pages", confirm = Lang.getString(R.string.Open), number = true) { typed ->
      typed.toIntOrNull()?.let { reader.view?.showPage((it - 1).coerceIn(0, pages - 1)) }
    })
  }
  IconButton(onClick = { host.back() }) { BackArrow(str(R.string.XgramXDriveBack)) }
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(
      Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
        .then(if (pages > 1) Modifier.clickable(role = Role.Button, onClickLabel = str(R.string.XgramPdfGoTo), onClick = goTo) else Modifier)
        .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      Text(remember { XgramPdf.name(host.data) }, style = if (isClassic) MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp) else MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.semantics { heading() })
      if (pages > 0) {
        Text(str(R.string.XgramPdfPage, reader.page + 1, pages), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1)
      }
    }
    if (document != null && remember { readsText() }) {
      IconButton(onClick = { reader.isSearching = true }) { Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = str(R.string.Search)) }
    }
    Menu(host, file, if (pages > 1) goTo else null)
  }
}

@Composable
private fun Menu(host: XgramComposeHost, file: File, onGoTo: (() -> Unit)?) {
  var isOpen by remember { mutableStateOf(false) }
  val canBeSaved = remember { XgramPdf.canBeSaved(host.data) }
  val items = ArrayList<Triple<Int, String, () -> Unit>>()
  if (onGoTo != null) items.add(Triple(R.drawable.baseline_description_24, str(R.string.XgramPdfGoTo), onGoTo))
  if (canBeSaved) {
    items.add(Triple(R.drawable.baseline_forward_24, str(R.string.Share)) {
      ShareController(host.activity, host.tdlib).apply { setArguments(ShareController.Args(file, XgramPdf.TYPE)) }.show()
    })
    items.add(Triple(R.drawable.baseline_file_download_24, str(XgramSaveFolder.menu(XgramSaveFolder.FILES, R.string.SaveToDownloads))) {
      TD.saveToDownloads(file, XgramPdf.TYPE, XgramPdf.name(host.data))
    })
  }
  items.add(Triple(R.drawable.baseline_open_in_browser_24, str(R.string.OpenInExternalApp)) { XgramPdf.openOutside(host.activity, file) })
  Box {
    IconButton(onClick = { isOpen = true }) { Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = str(R.string.XgramXDriveMore)) }
    DropdownMenuPopup(expanded = isOpen, onDismissRequest = { isOpen = false }) {
      DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1), containerColor = menuContainerColor) {
        items.forEachIndexed { index, (icon, title, action) ->
          DropdownMenuItem(
            onClick = {
              isOpen = false
              action()
            },
            text = { Text(title) },
            shape = MenuDefaults.itemShape(index, items.size).shape,
            leadingIcon = { Icon(tgxIcon(icon), null) }
          )
        }
      }
    }
  }
}

@Composable
private fun SearchBar(host: XgramComposeHost, reader: PdfReaderState) {
  val cs = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  val keyboard = LocalSoftwareKeyboardController.current
  val focus = remember { FocusRequester() }
  val isNarrow = LocalConfiguration.current.screenWidthDp < 420
  DisposableEffect(Unit) {
    host.setBackConsumer { reader.closeSearch() }
    onDispose { host.setBackConsumer(null) }
  }
  LaunchedEffect(Unit) {
    runCatching { focus.requestFocus() }
    keyboard?.show()
  }
  IconButton(onClick = {
    keyboard?.hide()
    reader.closeSearch()
  }) { BackArrow(str(R.string.XgramXDriveBack)) }
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(
      Modifier.weight(1f).height(48.dp).background(cs.surfaceContainerHighest, CircleShape).padding(start = 16.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        if (reader.query.isEmpty()) Text(str(R.string.Search), style = type.bodyLarge, color = cs.onSurfaceVariant, maxLines = 1)
        BasicTextField(
          value = reader.query,
          onValueChange = { reader.query = it },
          singleLine = true,
          textStyle = type.bodyLarge.copy(color = cs.onSurface),
          cursorBrush = SolidColor(cs.primary),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
          modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
      }
      if (reader.query.isNotEmpty()) {
        val index = reader.matches.indexOf(reader.current)
        if (index != -1) {
          val place = str(R.string.XofY, index + 1, reader.matches.size)
          Text(
            "${index + 1}/${reader.matches.size}", style = type.labelMedium, color = cs.onSurfaceVariant, maxLines = 1,
            modifier = Modifier.padding(start = 8.dp, end = if (isNarrow) 12.dp else 0.dp).semantics {
              contentDescription = place
              liveRegion = LiveRegionMode.Polite
            }
          )
        } else if (!reader.isSearched) {
          XgramLoading(Modifier.padding(start = 8.dp).size(24.dp))
        }
        // On a narrow screen the words need the room
        if (index == -1 || !isNarrow) {
          IconButton(onClick = {
            reader.query = ""
            runCatching { focus.requestFocus() }
            keyboard?.show()
          }) { Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.Clear), tint = cs.onSurfaceVariant) }
        }
      } else {
        Spacer(Modifier.size(12.dp))
      }
    }
    val hasMore = reader.matches.size > 1
    IconButton(onClick = {
      keyboard?.hide()
      reader.step(-1)
    }, enabled = hasMore) { Icon(tgxIcon(R.drawable.baseline_keyboard_arrow_up_24), contentDescription = str(R.string.XgramPdfPrevious)) }
    IconButton(onClick = {
      keyboard?.hide()
      reader.step(1)
    }, enabled = hasMore) { Icon(tgxIcon(R.drawable.baseline_keyboard_arrow_down_24), contentDescription = str(R.string.XgramPdfNext)) }
  }
}

// Instead of the pages

@Composable
private fun Message(host: XgramComposeHost, icon: Int, title: String, text: String?, content: @Composable () -> Unit) {
  val cs = MaterialTheme.colorScheme
  Column(
    Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState())
      .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 24.dp + with(LocalDensity.current) { host.navigationInset.toDp() }),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    if (isClassic) EmptyShape(icon) else Box(Modifier.size(88.dp).background(cs.secondaryContainer, RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(icon), contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(40.dp))
    }
    Spacer(Modifier.height(4.dp))
    Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(4.dp))
    content()
  }
}

@Composable
private fun Password(isWrong: Boolean, onDone: (String) -> Unit) {
  var value by remember { mutableStateOf("") }
  var isVisible by remember { mutableStateOf(false) }
  val focus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  val done = {
    if (value.isNotEmpty()) {
      keyboard?.hide()
      onDone(value)
    }
  }
  LaunchedEffect(Unit) {
    runCatching { focus.requestFocus() }
    keyboard?.show()
  }
  OutlinedTextField(
    value = value,
    onValueChange = { value = it },
    label = { Text(str(R.string.login_Password)) },
    singleLine = true,
    isError = isWrong && value.isEmpty(),
    supportingText = if (isWrong && value.isEmpty()) ({ Text(str(R.string.XgramPdfWrong)) }) else null,
    visualTransformation = if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { done() }),
    trailingIcon = {
      IconButton(onClick = { isVisible = !isVisible }) {
        Icon(
          tgxIcon(if (isVisible) R.drawable.baseline_eye_off_24 else R.drawable.baseline_visibility_24),
          contentDescription = str(if (isVisible) R.string.XgramPdfHidePassword else R.string.XgramPdfShowPassword)
        )
      }
    },
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().focusRequester(focus)
  )
  Button(onClick = done, enabled = value.isNotEmpty()) { Text(str(R.string.Open)) }
}

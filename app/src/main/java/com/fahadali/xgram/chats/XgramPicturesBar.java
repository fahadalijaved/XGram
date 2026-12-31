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
package com.fahadali.xgram.chats;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramIconPack;
import com.fahadali.xgram.appearance.XgramM3Chat;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.chats.XgramPictureDrafts.Waiting;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.attach.CustomItemAnimator;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.MessagesController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.MathUtils;
import tgx.td.Td;

/**
 * XGram: the photos and videos of the message that is being written, above the message box: the reply, the pictures and the
 * text are there as they will go, and Send sends them as one message. They come from the attach menu (Add to message). A tap
 * opens one in the photo editor, a hold and a drag moves it, × takes it out, + adds more. They stay with their chat, also
 * when the app closes, as its draft does ({@link XgramPictureDrafts}).
 * <p>
 * Expressive design: a card of the chat's card group (as {@link XgramUndoSendBar}), 12dp pictures and a tonal + of its own
 * shape. Otherwise Telegram X's look: a full-width bar on the filling color, like the reply bar.
 */
@SuppressLint("ViewConstructor")
public final class XgramPicturesBar extends FrameLayoutFix implements FactorAnimator.Target {
  private static final float TILE_DP = 72f, SPACE_DP = 6f, PADDING_DP = 8f, REMOVE_DP = 36f;
  /** XgramM3Chat.CardDrawable insets the card 1dp at the top and the bottom; below it a 6dp gap to the message box. */
  private static final float M3_CARD_INSETS_DP = 2f, M3_GAP_DP = 5f;

  /** Whether pictures wait in this message box: its bar is made only then. */
  public static boolean isWaiting (Tdlib tdlib, long chatId, @Nullable TdApi.MessageTopic topic, boolean scheduled) {
    return XgramPictureDrafts.has(tdlib, XgramPictureDrafts.key(tdlib, chatId, topic, scheduled));
  }

  private final MessagesController owner;
  private final boolean m3;
  private final int barHeight;
  private final View content;
  private final RecyclerView list;
  private final Adapter adapter = new Adapter();
  private final BoolAnimator visible = new BoolAnimator(0, this,
    XgramAppMotion.interpClamped(XgramExpressive.SPATIAL_DEFAULT, AnimatorUtils.DECELERATE_INTERPOLATOR),
    XgramAppMotion.duration(XgramExpressive.SPATIAL_DEFAULT, 200L));

  private String key;
  private Waiting waiting = new Waiting();
  private boolean searchHidden;

  public XgramPicturesBar (@NonNull Context context, @NonNull MessagesController owner) {
    super(context);
    this.owner = owner;
    this.m3 = XgramExpressive.isEnabled();

    list = new RecyclerView(context);
    list.setLayoutManager(new LinearLayoutManager(context, RecyclerView.HORIZONTAL, Lang.rtl()));
    list.setPadding(Screen.dp(PADDING_DP - SPACE_DP / 2f), Screen.dp(PADDING_DP), Screen.dp(PADDING_DP - SPACE_DP / 2f), Screen.dp(PADDING_DP));
    list.setClipToPadding(false);
    list.setOverScrollMode(OVER_SCROLL_NEVER);
    list.setItemAnimator(new CustomItemAnimator(AnimatorUtils.DECELERATE_INTERPOLATOR, 180L));
    list.setAdapter(adapter);
    new ItemTouchHelper(new Mover()).attachToRecyclerView(list);
    list.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    final int height = Screen.dp(TILE_DP) + Screen.dp(PADDING_DP) * 2;
    if (m3) {
      final FrameLayoutFix card = new FrameLayoutFix(context);
      final int cardHeight = height + Screen.dp(M3_CARD_INSETS_DP);
      final android.widget.FrameLayout.LayoutParams params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, cardHeight, Gravity.TOP);
      params.leftMargin = params.rightMargin = XgramM3Chat.fieldStart();
      card.setLayoutParams(params);
      card.setBackground(new GlassCard(card));
      card.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
      card.setClipToOutline(true);
      owner.addThemeInvalidateListener(card);
      card.addView(list);
      addView(card);
      content = card;
      barHeight = cardHeight + Screen.dp(M3_GAP_DP);
    } else {
      ViewSupport.setThemedBackground(list, ColorId.filling, owner);
      addView(list);
      content = list;
      barHeight = height;
    }
    content.setAlpha(0f);
    content.setClickable(true); // the messages under it get no taps
    setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barHeight));
    setVisibility(View.INVISIBLE);
  }

  /**
   * The bar's place ends at the bottom of the window, which with no keyboard is nearer than the bar is high: its height
   * stays, or it lost its lower part and the wallpaper showed between it and the message box.
   */
  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(barHeight, MeasureSpec.EXACTLY));
  }

  /** The card's colour, or with Frosted bars on the messages behind it, blurred, as the message box under it. */
  private static final class GlassCard extends android.graphics.drawable.Drawable {
    private final XgramM3Chat.CardDrawable card = new XgramM3Chat.CardDrawable();
    private final com.fahadali.xgram.appearance.XgramFrost.Panel frost;
    private final android.graphics.Path shape = new android.graphics.Path();
    private final android.graphics.RectF bounds = new android.graphics.RectF();

    GlassCard (View view) {
      this.frost = new com.fahadali.xgram.appearance.XgramFrost.Panel(view).insidePopup();
    }

    @Override
    protected void onBoundsChange (@NonNull android.graphics.Rect rect) {
      card.setBounds(rect);
      shape.rewind();
      card.addTo(shape, rect.left, rect.top, rect.width(), rect.height());
      shape.computeBounds(bounds, true);
    }

    @Override
    public void draw (@NonNull Canvas c) {
      if (bounds.isEmpty() || !frost.draw(c, shape, bounds, XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH))) {
        card.draw(c);
      }
    }

    @Override
    public void getOutline (@NonNull android.graphics.Outline outline) {
      card.getOutline(outline);
    }

    @Override
    public void setAlpha (int alpha) { }

    @Override
    public void setColorFilter (@Nullable android.graphics.ColorFilter colorFilter) { }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return android.graphics.PixelFormat.TRANSLUCENT;
    }
  }

  // The chat

  /** The message box is this chat's now: its own pictures come back. */
  public void open (long chatId, @Nullable TdApi.MessageTopic topic, boolean scheduled) {
    key = XgramPictureDrafts.key(owner.tdlib(), chatId, topic, scheduled);
    final Waiting found = XgramPictureDrafts.get(owner.tdlib(), key);
    waiting = found != null ? found : new Waiting();
    isTextInBox = false;
    refresh();
  }

  /** The message box shows the text that came back with the pictures. */
  private boolean isTextInBox;

  /** Text that came back with the pictures and isn't in the message box yet. It stays with them until {@link #onTextSaved()}. */
  @Nullable
  public TdApi.FormattedText takeText () {
    if (isTextInBox) {
      return null;
    }
    isTextInBox = waiting.text != null;
    return waiting.text;
  }

  /** The message box's text is the chat's draft now. */
  public void onTextSaved () {
    if (isTextInBox) {
      isTextInBox = false;
      waiting.text = null;
      keep();
    }
  }

  /** Whether {@link #takeText()} began as the message box's own text, so it takes its place. */
  public boolean textWasBox () {
    return waiting.textWasBox;
  }

  public boolean isOpen () {
    return key != null;
  }

  /**
   * This chat is in front again: opened once more over itself, its pictures may have been sent or changed there. True: they
   * were, and the tiles show what waits now.
   */
  public boolean sync () {
    final Waiting now = key != null ? XgramPictureDrafts.get(owner.tdlib(), key) : null;
    if (key == null || (now != null ? now == waiting && isInSync() : waiting.files.isEmpty())) {
      return false;
    }
    waiting = now != null ? now : new Waiting();
    refresh();
    return true;
  }

  /** The tiles show what waits now. */
  private void refresh () {
    adapter.items = new ArrayList<>(waiting.files);
    adapter.notifyDataSetChanged();
  }

  /** Whether the tiles are what waits; not while the bar leaves with what was sent or taken out. */
  private boolean isInSync () {
    return adapter.items.equals(waiting.files);
  }

  private void keep () {
    if (key != null) {
      XgramPictureDrafts.keep(owner.tdlib(), key, waiting);
    }
  }

  public boolean isEmpty () {
    return waiting.files.isEmpty();
  }

  @NonNull
  public ImageGalleryFile[] files () {
    return waiting.files.toArray(new ImageGalleryFile[0]);
  }

  public boolean asAlbum () {
    return waiting.asAlbum;
  }

  public boolean hasSpoiler () {
    return waiting.spoiler;
  }

  public void setSpoiler (boolean spoiler) {
    if (waiting.spoiler != spoiler) {
      waiting.spoiler = spoiler;
      if (!waiting.files.isEmpty()) {
        keep();
      }
    }
  }

  /** Adds {@code files} at the end, those that aren't in the message yet. */
  public void add (@NonNull List<ImageGalleryFile> files, boolean asAlbum, boolean spoiler) {
    final boolean isInSync = isInSync();
    waiting.asAlbum = asAlbum;
    waiting.spoiler = waiting.files.isEmpty() ? spoiler : waiting.spoiler || spoiler;
    final int from = waiting.files.size();
    final boolean changed = XgramPictureDrafts.add(waiting, files);
    final int added = waiting.files.size() - from;
    keep();
    if (!isInSync || from == 0 || changed) {
      refresh(); // the first ones, with the + of their own; or the ones that were sent are still on their way out
    } else if (added > 0) {
      adapter.items.addAll(waiting.files.subList(from, from + added));
      adapter.notifyItemRangeInserted(from, added);
      adapter.notifyItemRangeChanged(0, from, Boolean.TRUE);
      list.smoothScrollToPosition(waiting.files.size()); // the new ones, with the + after them
    }
  }

  private void remove (int index) {
    if (index < 0 || index >= waiting.files.size() || !isInSync()) {
      return;
    }
    waiting.files.remove(index);
    keep();
    if (!waiting.files.isEmpty()) {
      adapter.items.remove(index);
      adapter.notifyItemRemoved(index);
      adapter.notifyItemRangeChanged(0, waiting.files.size(), Boolean.TRUE);
    } // else the last one leaves with the bar (onFactorChangeFinished)
    owner.xgramOnPicturesChanged();
  }

  /** What the photo editor made of {@code file}: itself, or a file baked of it. */
  public void replace (@NonNull ImageGalleryFile file, @NonNull ImageGalleryFile with) {
    final int index = waiting.files.indexOf(file);
    if (index != -1) {
      final boolean isInSync = isInSync();
      waiting.files.set(index, with);
      if (isInSync) {
        adapter.items.set(index, with);
        adapter.notifyItemChanged(index);
      }
    }
    if (waiting.borrower == file && file != with) {
      file.setCaption(waiting.own);
      waiting.borrower = with; // its caption came along
    }
    if (index != -1) {
      with.xgramOnEdited();
      keep();
    }
  }

  // The caption. The text is the message box's; a picture has it as its caption only while the photo editor shows it, and
  // on its way out. It is asked back before anything else happens, so it is never in both places

  /** {@code file} has {@code text}, the message box's, as its caption until {@link #returnCaption()} or {@link #clear()}. */
  public void lendCaption (@NonNull ImageGalleryFile file, @Nullable TdApi.FormattedText text) {
    final TdApi.FormattedText empty = new TdApi.FormattedText("", new TdApi.TextEntity[0]), own = file.getCaption(false, false);
    waiting.borrower = file;
    waiting.own = own != null ? own : empty;
    waiting.lent = text != null ? text : empty;
    file.setCaption(waiting.lent);
  }

  /** The picture has its own caption again. Returns what became of the text it was lent, null: nothing. */
  @Nullable
  public TdApi.FormattedText returnCaption () {
    final ImageGalleryFile file = waiting.borrower;
    if (file == null) {
      return null;
    }
    final TdApi.FormattedText now = Td.trim(file.getCaption(false, false)), lent = Td.trim(waiting.lent);
    file.setCaption(waiting.own);
    waiting.borrower = null;
    if (Td.isEmpty(now) ? Td.isEmpty(lent) : !Td.isEmpty(lent) && Td.equalsTo(now, lent)) {
      return null;
    }
    return now != null ? now : new TdApi.FormattedText("", new TdApi.TextEntity[0]);
  }

  /** The photo editor is gone: what it changed is kept. */
  public void onEditorClosed () {
    if (!waiting.files.isEmpty()) {
      keep();
    }
  }

  /** They were sent, with the text they were lent: here, and in this chat's other message boxes further back. */
  public void clear () {
    waiting.files.clear();
    waiting.borrower = null;
    waiting.text = null;
    waiting.asAlbum = true;
    waiting.spoiler = false;
    keep();
    // The tiles stay until the bar is gone (onFactorChangeFinished): an empty card would slide out otherwise
  }

  /** The chat closes: what waits stays for the next time. */
  public void reset () {
    visible.setValue(false, false);
    waiting = new Waiting();
    isTextInBox = false;
    key = null;
    refresh();
    updateVisibility();
  }

  // The bar's place, as XgramUndoSendBar's

  public int barHeight () {
    return barHeight;
  }

  /** How far the bar pushes up what is above the message box right now. */
  public float visibleHeight () {
    return barHeight * visible.getFloatValue();
  }

  public void setShown (boolean isShown, boolean animated) {
    visible.setValue(isShown, animated && !XgramMotion.reduce());
    if (!isShown && visible.getFloatValue() == 0f && !isInSync()) {
      refresh();
    }
    updateVisibility();
  }

  public void applyPosition (float translationY, float searchVisibility) {
    setTranslationY(translationY);
    setAlpha(MathUtils.clamp(searchVisibility));
    final boolean hidden = searchVisibility <= 0f;
    if (searchHidden != hidden) {
      searchHidden = hidden;
      updateVisibility();
    }
  }

  private void updateVisibility () {
    final boolean show = !searchHidden && (visible.getValue() || visible.getFloatValue() > 0f);
    final int visibility = show ? View.VISIBLE : View.INVISIBLE;
    if (getVisibility() != visibility) {
      setVisibility(visibility);
    }
  }

  @Override
  protected void dispatchDraw (@NonNull Canvas c) {
    if (m3 && owner.xgramUnderBox() == 0) {
      // Over a solid message box the card stands on the box's surface: a line of the messages showed between the two
      final int alpha = Math.round(255f * MathUtils.clamp(visible.getFloatValue()));
      c.drawRect(0f, content.getHeight() / 2f, getWidth(), getHeight(), Paints.fillingPaint(XgramExpressive.withAlpha(XgramExpressive.color(XgramExpressive.SURFACE), alpha / 255f)));
    }
    super.dispatchDraw(c);
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    content.setAlpha(MathUtils.clamp(factor));
    owner.xgramOnUndoBarMoved();
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
    if (finalFactor == 0f && !isInSync()) {
      refresh();
    }
    updateVisibility();
  }

  /** A finger here scrolls the pictures, it doesn't close the chat. */
  public boolean isUnder (float windowY) {
    if (getVisibility() != View.VISIBLE) {
      return false;
    }
    final int top = Views.getLocationInWindow(content)[1];
    return windowY >= top && windowY < top + content.getHeight();
  }

  /** Where a picture is, for the photo editor that opens from it; null: scrolled out of sight. */
  @Nullable
  public View findTile (@NonNull ImageGalleryFile file) {
    final int index = adapter.items.indexOf(file);
    final RecyclerView.ViewHolder holder = index != -1 ? list.findViewHolderForAdapterPosition(index) : null;
    return holder != null ? holder.itemView : null;
  }

  public static float tileCorner () {
    return Screen.dp(XgramExpressive.isEnabled() ? XgramExpressive.CORNER_M : 6f);
  }

  // Moving them

  private final class Mover extends ItemTouchHelper.Callback {
    private boolean moved;

    @Override
    public int getMovementFlags (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
      return holder.itemView instanceof Tile && waiting.files.size() > 1 && isInSync() ? makeMovementFlags(ItemTouchHelper.START | ItemTouchHelper.END, 0) : 0;
    }

    @Override
    public boolean canDropOver (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder current, @NonNull RecyclerView.ViewHolder target) {
      return target.itemView instanceof Tile;
    }

    @Override
    public boolean onMove (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
      final int a = from.getBindingAdapterPosition(), b = to.getBindingAdapterPosition();
      if (a < 0 || b < 0 || a >= waiting.files.size() || b >= waiting.files.size() || !isInSync()) {
        return false;
      }
      Collections.rotate(waiting.files.subList(Math.min(a, b), Math.max(a, b) + 1), a < b ? -1 : 1);
      Collections.rotate(adapter.items.subList(Math.min(a, b), Math.max(a, b) + 1), a < b ? -1 : 1);
      adapter.notifyItemMoved(a, b);
      recyclerView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
      moved = true;
      return true;
    }

    @Override
    public void onSwiped (@NonNull RecyclerView.ViewHolder holder, int direction) { }

    @Override
    public void onSelectedChanged (@Nullable RecyclerView.ViewHolder holder, int actionState) {
      super.onSelectedChanged(holder, actionState);
      if (holder != null && actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
        lift(holder.itemView, 1.08f);
      }
    }

    @Override
    public void clearView (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
      super.clearView(recyclerView, holder);
      lift(holder.itemView, 1f);
      if (moved) {
        moved = false;
        keep(); // in this order
        adapter.notifyItemRangeChanged(0, adapter.items.size(), Boolean.TRUE);
      }
    }

    private void lift (View view, float scale) {
      view.animate().scaleX(scale).scaleY(scale)
        .setInterpolator(XgramAppMotion.interp(XgramExpressive.SPATIAL_FAST, AnimatorUtils.DECELERATE_INTERPOLATOR))
        .setDuration(XgramMotion.reduce() ? 0L : XgramAppMotion.duration(XgramExpressive.SPATIAL_FAST, 150L))
        .start();
    }
  }

  // The pictures

  private static final int TYPE_PICTURE = 0, TYPE_ADD = 1;

  private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    /** What the tiles show: what waits, or for the moment the bar leaves, what was sent. A list of its own: another screen of this chat may change the one that waits. */
    private ArrayList<ImageGalleryFile> items = new ArrayList<>();

    @Override
    public int getItemCount () {
      return items.isEmpty() ? 0 : items.size() + 1;
    }

    @Override
    public int getItemViewType (int position) {
      return position < items.size() ? TYPE_PICTURE : TYPE_ADD;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      final View view = viewType == TYPE_ADD ? newAddButton() : new Tile(getContext());
      final RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(Screen.dp(TILE_DP), Screen.dp(TILE_DP));
      params.leftMargin = params.rightMargin = Screen.dp(SPACE_DP / 2f);
      view.setLayoutParams(params);
      final RecyclerView.ViewHolder holder = new RecyclerView.ViewHolder(view) { };
      if (view instanceof Tile) {
        final Tile tile = (Tile) view;
        tile.setOnClickListener(v -> {
          final int index = holder.getBindingAdapterPosition();
          if (index >= 0 && index < waiting.files.size() && isInSync()) {
            owner.xgramOpenPicture(waiting.files.get(index), index == 0);
          }
        });
        tile.remove.setOnClickListener(v -> remove(holder.getBindingAdapterPosition()));
      }
      return holder;
    }

    @Override
    public void onBindViewHolder (@NonNull RecyclerView.ViewHolder holder, int position) {
      if (holder.itemView instanceof Tile) {
        ((Tile) holder.itemView).set(items.get(position), position + 1, items.size());
      }
    }

    @Override
    public void onBindViewHolder (@NonNull RecyclerView.ViewHolder holder, int position, @NonNull List<Object> payloads) {
      onBindViewHolder(holder, position); // a payload only says that nothing fades: the place alone changed
    }
  }

  private View newAddButton () {
    final ImageView view = new ImageView(getContext());
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setImageResource(XgramIconPack.map(R.drawable.baseline_add_24));
    view.setContentDescription(Lang.getString(R.string.XgramPicturesMore));
    if (m3) {
      // A shape of its own among the pictures; it morphs to theirs while pressed
      XgramExpressive.attachPressMorph(view, XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER), 28f, XgramExpressive.CORNER_M).setColorRole(XgramExpressive.SECONDARY_CONTAINER);
      view.setColorFilter(XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER));
    } else {
      RippleSupport.setTransparentSelector(view);
      view.setColorFilter(Theme.getColor(ColorId.icon));
    }
    Views.setClickable(view);
    view.setOnClickListener(v -> owner.xgramAddMorePictures());
    return view;
  }

  /** The app's colors changed. */
  public void updateColors () {
    adapter.notifyDataSetChanged();
    for (int i = 0; i < list.getChildCount(); i++) {
      if (list.getChildAt(i) instanceof ImageView) {
        ((ImageView) list.getChildAt(i)).setColorFilter(m3 ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ColorId.icon));
      }
    }
  }

  private static final class Tile extends FrameLayout {
    private final ImageReceiver receiver = new ImageReceiver(this, 0);
    private final Path clip = new Path();
    final ImageView remove;
    private @Nullable String duration;
    private float durationWidth;

    Tile (Context context) {
      super(context);
      setWillNotDraw(false);
      remove = new ImageView(context);
      remove.setImageResource(XgramIconPack.map(R.drawable.baseline_close_18));
      remove.setScaleType(ImageView.ScaleType.CENTER);
      remove.setColorFilter(0xffffffff);
      remove.setContentDescription(Lang.getString(R.string.XgramAlbumRemove));
      // Its circle sits 4dp from the corner (onDraw), the taps are taken by the whole corner
      final int inset = Screen.dp(REMOVE_DP) - Screen.dp(REMOVE_CENTER) * 2;
      remove.setPadding(inset, 0, 0, inset);
      addView(remove, new FrameLayout.LayoutParams(Screen.dp(REMOVE_DP), Screen.dp(REMOVE_DP), Gravity.TOP | Gravity.RIGHT));
    }

    private static final float REMOVE_CENTER = 15f, REMOVE_RADIUS = 11f;

    void set (ImageGalleryFile file, int number, int count) {
      receiver.requestFile(file);
      duration = file.isVideo() ? Strings.buildDuration(file.getVideoDuration(true)) : null;
      durationWidth = duration != null ? durationPaint().measureText(duration) : 0f;
      setContentDescription(Lang.getString(file.isVideo() ? R.string.XgramPicturesVideo : R.string.XgramPicturesPhoto, Strings.buildCounter(number), Strings.buildCounter(count)));
      invalidate();
    }

    private static TextPaint durationPaint () {
      return Paints.getMediumTextPaint(11f, 0xffffffff, false);
    }

    @Override
    protected void onSizeChanged (int w, int h, int oldw, int oldh) {
      super.onSizeChanged(w, h, oldw, oldh);
      receiver.setBounds(0, 0, w, h);
      clip.rewind();
      clip.addRoundRect(0f, 0f, w, h, tileCorner(), tileCorner(), Path.Direction.CW);
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      receiver.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      receiver.detach();
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      if (receiver.needPlaceholder()) {
        c.drawPath(clip, Paints.fillingPaint(XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGHEST) : Theme.placeholderColor()));
      }
      c.save();
      c.clipPath(clip);
      receiver.draw(c);
      c.restore();
      c.drawCircle(getWidth() - Screen.dp(REMOVE_CENTER), Screen.dp(REMOVE_CENTER), Screen.dp(REMOVE_RADIUS), Paints.fillingPaint(0x99000000));
      if (duration != null) {
        final float pad = Screen.dp(5f), height = Screen.dp(16f), left = Screen.dp(4f), bottom = getHeight() - Screen.dp(4f);
        c.drawRoundRect(left, bottom - height, left + durationWidth + pad * 2f, bottom, height / 2f, height / 2f, Paints.fillingPaint(0x99000000));
        final TextPaint paint = durationPaint();
        c.drawText(duration, left + pad, bottom - height / 2f - (paint.ascent() + paint.descent()) / 2f, paint);
      }
    }
  }
}

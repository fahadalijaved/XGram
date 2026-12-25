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
package org.thunderdog.challegram.data;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.component.chat.MessageView;
import org.thunderdog.challegram.component.chat.MessagesManager;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.InstantViewController;
import org.thunderdog.challegram.widget.PageBlockView;

import java.util.ArrayList;
import java.util.List;

/**
 * XGram: a rich message (TdApi.MessageRichMessage, a post made of Instant View blocks) drawn the way official
 * Telegram shows it: the blocks right in the bubble (cover, title, text with its links, lists, quotes, code, photos,
 * collages, collapsible sections). Each block is Telegram X's own Instant View block, hosted by a PageBlockView that is
 * never attached to the window (it only gives the block its width, receivers and touch handling, and passes redraws
 * and relayouts on to the message). Sections open and close in place. Blocks a bubble can't host (embeds, tables,
 * audio) are left out, and an "Open" row then shows the whole post in Instant View. A post that isn't complete yet
 * (isFull == false) is completed with getFullRichMessage.
 */
public class TGMessageRichMessage extends TGMessage {
  /** The blocks' own text inset: the blocks are laid out this much wider on each side, so their text lines up with the bubble's. */
  private static final float BLOCK_INSET = PageBlockRichText.TEXT_HORIZONTAL_OFFSET;
  private static final float OPEN_ROW_HEIGHT = 44f;

  private TdApi.RichMessage richMessage;
  private TdApi.WebPageInstantView instantView;
  private final ArrayList<Entry> entries = new ArrayList<>();
  private boolean hasHiddenBlocks, hasWideTable, requestedFull;
  private int blocksWidth, contentHeight;
  private int lastStartX, lastStartY;
  private @Nullable MessageView targetView;

  private static final class Entry {
    final PageBlock block;
    final HostView host;
    int top, height;
    /** How many opened sections it is in: each is a card, with its content further in. */
    int depth;

    Entry (PageBlock block, HostView host) {
      this.block = block;
      this.host = host;
    }
  }

  /** A PageBlockView that is never attached: it hosts one block and passes redraws and relayouts on to the message. */
  private final class HostView extends PageBlockView {
    HostView (Context context, Tdlib tdlib) {
      super(context, tdlib);
    }

    @Override
    public void invalidate () {
      TGMessageRichMessage.this.invalidate();
    }

    @Override
    public void invalidate (Rect dirty) {
      TGMessageRichMessage.this.invalidate();
    }

    @Override
    public void invalidate (int l, int t, int r, int b) {
      TGMessageRichMessage.this.invalidate();
    }

    @Override
    public void postInvalidate () {
      UI.post(TGMessageRichMessage.this::invalidate);
    }

    @Override
    public void postInvalidateOnAnimation () {
      UI.post(TGMessageRichMessage.this::invalidate);
    }

    @Override
    public void requestLayout () {
      super.requestLayout();
      if (entries != null && (isLayoutBuilt() || UI.inUiThread())) { // before its first layout, in the background, that one is still to come
        scheduleRelayout();
      }
    }
  }

  public TGMessageRichMessage (MessagesManager manager, TdApi.Message msg, TdApi.MessageRichMessage content) {
    super(manager, msg);
    setRichMessage(content.message);
    if (entries.isEmpty()) {
      throw new UnsupportedOperationException(); // nothing a bubble can show: the text fallback takes over
    }
  }

  // Blocks

  private static TdApi.PageBlock[] adapt (@Nullable TdApi.PageBlock[] blocks) {
    if (blocks == null) {
      return new TdApi.PageBlock[0];
    }
    final ArrayList<TdApi.PageBlock> out = new ArrayList<>(blocks.length);
    for (TdApi.PageBlock block : blocks) {
      final TdApi.PageBlock adapted = adapt(block);
      if (adapted != null) {
        out.add(adapted);
      }
    }
    return out.toArray(new TdApi.PageBlock[0]);
  }

  private static TdApi.RichText plain (String text) {
    return new TdApi.RichTextPlain(text);
  }

  /** A heading with its level, which Instant View's two kinds of headers don't have. */
  interface Heading {
    int size ();
  }

  private static final class FirstHeading extends TdApi.PageBlockHeader implements Heading {
    FirstHeading (TdApi.RichText text) {
      super(text);
    }

    @Override
    public int size () {
      return 1;
    }
  }

  private static final class LowerHeading extends TdApi.PageBlockSubheader implements Heading {
    private final int size;

    LowerHeading (TdApi.RichText text, int size) {
      super(text);
      this.size = size;
    }

    @Override
    public int size () {
      return size;
    }
  }

  /** Buttons: a line of links in Instant View, real ones in the bubble (XgramPageBlockButtons). */
  static final class ButtonRow extends TdApi.PageBlockParagraph {
    final TdApi.InlineButton[] buttons;

    ButtonRow (TdApi.RichText asLinks, TdApi.InlineButton[] buttons) {
      super(asLinks);
      this.buttons = buttons;
    }
  }

  private void onButton (TdApi.InlineButton button) {
    if (button.type instanceof TdApi.InlineKeyboardButtonTypeUrl) {
      tdlib().ui().openUrl(controller(), ((TdApi.InlineKeyboardButtonTypeUrl) button.type).url, null);
    } else if (button.type instanceof TdApi.InlineKeyboardButtonTypeCopyText) {
      UI.copyText(((TdApi.InlineKeyboardButtonTypeCopyText) button.type).text, R.string.CopiedText);
    } else if (button.type instanceof TdApi.InlineKeyboardButtonTypeCallback) {
      tdlib().send(new TdApi.GetCallbackQueryAnswer(msg.chatId, msg.id, new TdApi.CallbackQueryPayloadData(((TdApi.InlineKeyboardButtonTypeCallback) button.type).data)), (answer, error) -> UI.post(() -> {
        if (error != null) {
          UI.showError(error);
        } else if (answer.text != null && !answer.text.isEmpty()) {
          UI.showToast(answer.text, android.widget.Toast.LENGTH_LONG);
        } else if (answer.url != null && !answer.url.isEmpty()) {
          tdlib().ui().openUrl(controller(), answer.url, null);
        }
      }));
    } else {
      UI.showToast(R.string.XgramRichButtonOther, android.widget.Toast.LENGTH_SHORT);
    }
  }

  /** A button row (rich messages): its buttons as links, side by side. */
  private static TdApi.PageBlock buttonsAsLinks (TdApi.PageBlockButtonRow row) {
    final ArrayList<TdApi.RichText> texts = new ArrayList<>();
    for (TdApi.InlineButton button : row.buttons) {
      if (!texts.isEmpty()) {
        texts.add(plain("   ·   "));
      }
      final String url = button.type instanceof TdApi.InlineKeyboardButtonTypeUrl ? ((TdApi.InlineKeyboardButtonTypeUrl) button.type).url : null;
      texts.add(url != null ? new TdApi.RichTextUrl(button.text, url, false) : button.text);
    }
    return new ButtonRow(new TdApi.RichTexts(texts.toArray(new TdApi.RichText[0])), row.buttons);
  }

  /** A slideshow (a horizontal pager in Instant View) becomes a collage, which a bubble can draw; nested blocks too. */
  private static TdApi.PageBlock adapt (TdApi.PageBlock block) {
    if (block == null) {
      return null;
    }
    switch (block.getConstructor()) {
      case TdApi.PageBlockSlideshow.CONSTRUCTOR: {
        TdApi.PageBlockSlideshow slideshow = (TdApi.PageBlockSlideshow) block;
        return new TdApi.PageBlockCollage(adapt(slideshow.blocks), slideshow.caption);
      }
      case TdApi.PageBlockDetails.CONSTRUCTOR: {
        TdApi.PageBlockDetails details = (TdApi.PageBlockDetails) block;
        return new TdApi.PageBlockDetails(details.header, adapt(details.blocks), details.isOpen);
      }
      case TdApi.PageBlockBlockQuote.CONSTRUCTOR: {
        TdApi.PageBlockBlockQuote quote = (TdApi.PageBlockBlockQuote) block;
        return new TdApi.PageBlockBlockQuote(adapt(quote.blocks), quote.credit);
      }
      case TdApi.PageBlockList.CONSTRUCTOR: {
        TdApi.PageBlockList list = (TdApi.PageBlockList) block;
        TdApi.PageBlockListItem[] items = new TdApi.PageBlockListItem[list.items.length];
        for (int i = 0; i < items.length; i++) {
          TdApi.PageBlockListItem item = list.items[i];
          items[i] = new TdApi.PageBlockListItem(item.label, adapt(item.blocks), item.hasCheckbox, item.isChecked, item.value, item.type);
        }
        return new TdApi.PageBlockList(items);
      }
      case TdApi.PageBlockCover.CONSTRUCTOR:
        return new TdApi.PageBlockCover(adapt(((TdApi.PageBlockCover) block).cover));
      // Block types newer than Telegram X's Instant View, as the nearest ones it draws
      case TdApi.PageBlockSectionHeading.CONSTRUCTOR: {
        TdApi.PageBlockSectionHeading heading = (TdApi.PageBlockSectionHeading) block;
        return heading.size <= 1 ? new FirstHeading(heading.text) : new LowerHeading(heading.text, heading.size);
      }
      case TdApi.PageBlockExpandableBlockQuote.CONSTRUCTOR: {
        TdApi.PageBlockExpandableBlockQuote quote = (TdApi.PageBlockExpandableBlockQuote) block;
        return new TdApi.PageBlockBlockQuote(adapt(quote.blocks), quote.credit);
      }
      case TdApi.PageBlockThinking.CONSTRUCTOR:
        return new TdApi.PageBlockDetails(plain("💭"), new TdApi.PageBlock[] {new TdApi.PageBlockParagraph(((TdApi.PageBlockThinking) block).text)}, false);
      case TdApi.PageBlockMathematicalExpression.CONSTRUCTOR:
        return new TdApi.PageBlockPreformatted(plain(((TdApi.PageBlockMathematicalExpression) block).expression), "latex");
      case TdApi.PageBlockDocument.CONSTRUCTOR: {
        TdApi.PageBlockDocument document = (TdApi.PageBlockDocument) block;
        final String name = document.document != null && document.document.fileName != null && !document.document.fileName.isEmpty() ? document.document.fileName : "File";
        return new TdApi.PageBlockParagraph(plain("📄 " + name));
      }
      case TdApi.PageBlockButtonRow.CONSTRUCTOR:
        return buttonsAsLinks((TdApi.PageBlockButtonRow) block);
      case TdApi.PageBlockUnsupported.CONSTRUCTOR:
        return null;
      default:
        return block;
    }
  }

  private static int modeOf (int viewType) {
    switch (viewType) {
      case ListItem.TYPE_PAGE_BLOCK:
      case ListItem.TYPE_PAGE_BLOCK_TABLE:
        return 0;
      case ListItem.TYPE_PAGE_BLOCK_MEDIA:
        return PageBlockView.MODE_IMAGE;
      case ListItem.TYPE_PAGE_BLOCK_GIF:
        return PageBlockView.MODE_GIF;
      case ListItem.TYPE_PAGE_BLOCK_COLLAGE:
        return PageBlockView.MODE_COLLAGE;
      case ListItem.TYPE_PAGE_BLOCK_AVATAR:
        return PageBlockView.MODE_AVATAR;
      default:
        return -1; // embeds, files, slideshows: Instant View only
    }
  }

  private PageBlock.XgramBubble bubble;

  private PageBlock.XgramBubble bubble () {
    if (bubble == null) {
      bubble = new PageBlock.XgramBubble(getTextColorSet(), getDecentColorSet(), this::onButton);
    }
    return bubble;
  }

  private void setRichMessage (@Nullable TdApi.RichMessage message) {
    if (message == null || message.blocks == null) {
      return;
    }
    this.richMessage = message;
    this.instantView = new TdApi.WebPageInstantView(adapt(message.blocks), 0, 2, message.isRtl, message.isFull, null);
    destroyEntries();
    hasHiddenBlocks = false;
    List<PageBlock> blocks;
    try {
      blocks = PageBlock.xgramParseForBubble(controller(), bubble(), instantView, null);
    } catch (Throwable t) {
      android.util.Log.w("XgramRich", "whole post failed, per block now: " + blockTypes(instantView.blocks), t);
      // One block Telegram X can't read must not cost the whole post: each block on its own, the bad ones left out
      blocks = new ArrayList<>();
      for (TdApi.PageBlock block : instantView.blocks) {
        try {
          blocks.addAll(PageBlock.xgramParseForBubble(controller(), bubble(), new TdApi.WebPageInstantView(new TdApi.PageBlock[] {block}, 0, 2, message.isRtl, message.isFull, null), null));
        } catch (Throwable blockError) {
          android.util.Log.w("XgramRich", "left out " + block.getClass().getSimpleName(), blockError);
          hasHiddenBlocks = true;
        }
      }
    }
    addEntries(entries.size(), blocks);
    if (entries.isEmpty()) {
      android.util.Log.w("XgramRich", "nothing drawable in " + blockTypes(instantView.blocks));
    }
    if (!message.isFull && !requestedFull) {
      requestedFull = true;
      tdlib().send(new TdApi.GetFullRichMessage(msg.chatId, msg.id), (result, error) -> {
        if (result != null) {
          runOnUiThreadOptional(() -> {
            synchronized (xgramLayoutLock) { // not while the short text is being laid out
              setRichMessage(result);
            }
            rebuildAndUpdateContent();
          });
        }
      });
    }
  }

  private void addEntries (int index, List<PageBlock> blocks) {
    for (PageBlock block : blocks) {
      if (block instanceof PageBlockSimple) {
        continue; // a page's empty space and shadows: nothing is missing without them, so no Open row because of them
      }
      int mode = modeOf(block.getRelatedViewType());
      if (mode == -1) {
        hasHiddenBlocks = true;
        continue;
      }
      HostView host = new HostView(controller().context(), tdlib());
      if (mode != 0) {
        host.initWithMode(mode);
      }
      host.setBlock(block);
      if (targetView != null) {
        host.attach();
      }
      entries.add(index++, new Entry(block, host));
    }
  }

  private void destroyEntries () {
    for (Entry entry : entries) {
      entry.host.setBlock(null);
      entry.host.performDestroy();
    }
    entries.clear();
  }

  private boolean relayoutScheduled;

  private void scheduleRelayout () {
    if (!relayoutScheduled) {
      relayoutScheduled = true;
      UI.post(() -> {
        relayoutScheduled = false;
        rebuildAndUpdateContent();
      });
    }
  }

  // Layout

  private static final float SECTION_INSET = 16f, SECTION_BOTTOM = 8f, QUOTE_INSET = 12f;
  private static final float LIST_LABEL_WIDTH = 16f, LIST_CHECKBOX_WIDTH = 26f;

  /** The section {@code entry} is in, or null. */
  private @Nullable Entry sectionOf (Entry entry) {
    Entry section = null;
    for (Entry other : entries) {
      if (other == entry) {
        break;
      }
      if (other.block.getOriginalBlock() instanceof TdApi.PageBlockDetails && entry.block.isChildOf(other.block)) {
        section = other; // the innermost is the last one
      }
    }
    return section;
  }

  /** Room for the bullets, numbers or checkbox of one list level, which start where the text around the list does. */
  private static int labelWidth (PageBlock.ListItemInfo item) {
    int width = Math.max(Screen.dp(LIST_LABEL_WIDTH), Math.round(item.list.maxLabelWidth) + Screen.dp(8f));
    for (TdApi.PageBlockListItem listItem : item.list.list.items) {
      if (listItem.hasCheckbox) {
        return Math.max(width, Screen.dp(LIST_CHECKBOX_WIDTH));
      }
    }
    return width;
  }

  private static int listIndent (Entry entry) {
    final PageBlock.ListItemInfo[] info = entry.block.getListItem();
    int indent = 0;
    if (info != null) {
      for (PageBlock.ListItemInfo item : info) {
        indent += labelWidth(item);
      }
    }
    return indent;
  }

  /** The text of list items starts at the block's left edge, that of others {@link #BLOCK_INSET} further in. */
  private static boolean isListText (Entry entry) {
    return entry.block.getListItem() != null && entry.block instanceof PageBlockRichText && !((PageBlockRichText) entry.block).xgramHasShape();
  }

  /** Photos, videos, collages and tables have no inset of their own. */
  private static boolean isFilled (Entry entry) {
    return entry.block instanceof PageBlockMedia || entry.block instanceof PageBlockTable;
  }

  /** How much a photo goes over the text's edges on each side: to where a photo message's picture is. */
  private int bleedOf (Entry entry) {
    return entry.block instanceof PageBlockMedia && entry.depth == 0 && entry.block.quoteLevel == 0 && entry.block.getListItem() == null && useBubble() && !useForward() ? getBubbleContentPadding() - xBubblePaddingSmall : 0;
  }

  private int contentWidth () {
    return blocksWidth - Screen.dp(BLOCK_INSET) * 2;
  }

  private int widthOf (Entry entry) {
    final int width = contentWidth() - Screen.dp(SECTION_INSET) * 2 * entry.depth - listIndent(entry);
    if (isFilled(entry)) {
      return width + bleedOf(entry) * 2 - (entry.block.quoteLevel > 0 ? Screen.dp(QUOTE_INSET) * 2 : 0);
    }
    return width + Screen.dp(BLOCK_INSET) * (isListText(entry) ? 1 : 2);
  }

  private int leftOf (Entry entry, int startX) {
    final int left = startX + Screen.dp(SECTION_INSET) * entry.depth + listIndent(entry);
    if (isFilled(entry)) {
      return left - bleedOf(entry) + (entry.block.quoteLevel > 0 ? Screen.dp(QUOTE_INSET) : 0);
    }
    return isListText(entry) ? left : left - Screen.dp(BLOCK_INSET);
  }

  /** The bullets, numbers or checkboxes of a list item's first block. */
  private void drawListLabels (Canvas c, Entry entry, int startX, int top) {
    final PageBlock.ListItemInfo[] info = entry.block.getListItem();
    if (info == null) {
      return;
    }
    int right = startX + Screen.dp(SECTION_INSET) * entry.depth + listIndent(entry);
    final int labelTop = top + entry.block.getBulletTop();
    for (int i = info.length - 1; i >= 0; i--) {
      final PageBlock.ListItemInfo item = info[i];
      if (item.firstBlock != null && item.firstBlock != entry.block) {
        break;
      }
      final int x = right - labelWidth(item);
      final TdApi.PageBlockListItem listItem = item.list.list.items[item.itemIndex];
      if (listItem.hasCheckbox) {
        drawCheckbox(c, x, labelTop + TGMessage.xgramTextStyleProvider(0).getTextSizeInPixels() * .62f, listItem.isChecked);
      } else {
        item.label.draw(c, x, x, 0, labelTop, null, 1f);
      }
      right = x;
    }
  }

  private static @Nullable android.graphics.Paint checkPaint;

  /** Material's checkbox, 18dp: outlined, or filled in the accent color with a check. */
  private void drawCheckbox (Canvas c, float left, float centerY, boolean isChecked) {
    if (checkPaint == null) {
      checkPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
      checkPaint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
      checkPaint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
    }
    final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    final float size = Screen.dpf(18f), line = Screen.dpf(2f), top = centerY - size / 2f, radius = Screen.dpf(3f);
    final android.graphics.RectF rect = org.thunderdog.challegram.tool.Paints.getRectF();
    if (!isChecked) {
      checkPaint.setStyle(android.graphics.Paint.Style.STROKE);
      checkPaint.setStrokeWidth(line);
      checkPaint.setColor(getDecentColorSet().defaultTextColor());
      rect.set(left + line / 2f, top + line / 2f, left + size - line / 2f, top + size - line / 2f);
      c.drawRoundRect(rect, radius, radius, checkPaint);
      return;
    }
    checkPaint.setStyle(android.graphics.Paint.Style.FILL);
    checkPaint.setColor(expressive ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY) : org.thunderdog.challegram.theme.Theme.getColor(org.thunderdog.challegram.theme.ColorId.fillingPositive));
    rect.set(left, top, left + size, top + size);
    c.drawRoundRect(rect, radius, radius, checkPaint);
    checkPaint.setStyle(android.graphics.Paint.Style.STROKE);
    checkPaint.setStrokeWidth(line);
    checkPaint.setColor(expressive ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_PRIMARY) : org.thunderdog.challegram.theme.Theme.getColor(org.thunderdog.challegram.theme.ColorId.fillingPositiveContent));
    c.drawLine(left + size * .24f, top + size * .52f, left + size * .43f, top + size * .70f, checkPaint);
    c.drawLine(left + size * .43f, top + size * .70f, left + size * .77f, top + size * .32f, checkPaint);
  }

  @Override
  protected int getBubbleContentPadding () {
    return xBubblePadding + xBubblePaddingSmall; // as text messages have it, so their left edges line up
  }

  /** The message starts with a photo that takes the bubble's own upper corners. */
  private boolean startsWithPhoto () {
    return !entries.isEmpty() && bleedOf(entries.get(0)) > 0 && !useBubbleName() && msg.replyTo == null;
  }

  @Override
  protected void buildContent (int maxWidth) {
    blocksWidth = maxWidth + Screen.dp(BLOCK_INSET) * 2;
    hasWideTable = false;
    for (Entry entry : entries) {
      final Entry section = sectionOf(entry);
      entry.depth = section != null ? section.depth + 1 : 0;
    }
    int top = 0;
    Entry previous = null;
    for (Entry entry : entries) {
      final int width = widthOf(entry);
      entry.height = entry.block.getHeight(entry.host, width);
      entry.host.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(entry.height, View.MeasureSpec.EXACTLY));
      entry.host.layout(0, 0, width, entry.height);
      if (previous == null) {
        top -= startsWithPhoto() ? bleedOf(entry) + Screen.dp(PageBlockMedia.XGRAM_BUBBLE_MARGIN) : entry.block instanceof PageBlockRichText ? ((PageBlockRichText) entry.block).xgramOuterPadding(true) : 0;
      } else {
        top += Screen.dp(SECTION_BOTTOM) * Math.max(0, previous.depth - entry.depth); // the end of a section's card
        if (entry.depth > previous.depth) {
          top -= Screen.dp(8f); // under its section's title, which has the room of a button around it
        }
        if ((entry.block.getListItem() != null) != (previous.block.getListItem() != null)) {
          top += Screen.dp(3f); // a list keeps the distance of other blocks
        } else if (isParagraph(entry) && isParagraph(previous)) {
          top -= Screen.dp(6f); // paragraphs belong together
        }
      }
      entry.top = top;
      top += entry.height;
      if (entry.block instanceof PageBlockTable && ((PageBlockTable) entry.block).xgramTableWidth() > width) {
        hasWideTable = true; // its end is in Instant View, where it scrolls
      }
      previous = entry;
    }
    if (previous != null) {
      top += Screen.dp(SECTION_BOTTOM) * previous.depth;
      if (previous.depth == 0 && !needOpenRow() && previous.block instanceof PageBlockRichText) {
        top -= ((PageBlockRichText) previous.block).xgramOuterPadding(false);
      }
    }
    if (needOpenRow()) {
      top += Screen.dp(OPEN_ROW_HEIGHT);
    }
    contentHeight = Math.max(top, Screen.dp(20f));
  }

  private static boolean isParagraph (Entry entry) {
    return entry.block instanceof PageBlockRichText && ((PageBlockRichText) entry.block).xgramIsParagraph();
  }

  /** Something of the post isn't shown here. */
  private boolean needOpenRow () {
    return hasHiddenBlocks || hasWideTable;
  }

  @Override
  protected int getContentWidth () {
    return Math.max(0, contentWidth());
  }

  @Override
  protected int getContentHeight () {
    return contentHeight;
  }

  /** The time goes into the last line when that is plain text, as in text messages. */
  @Override
  protected int getBottomLineContentWidth () {
    final Entry last = needOpenRow() || entries.isEmpty() ? null : entries.get(entries.size() - 1);
    final int end = last != null && last.depth == 0 && last.block instanceof PageBlockRichText ? ((PageBlockRichText) last.block).xgramLastLineEnd() : -1;
    return end != -1 ? leftOf(last, 0) + end : BOTTOM_LINE_EXPAND_HEIGHT;
  }

  // Drawing

  @Override
  protected void drawContent (MessageView view, Canvas c, int startX, int startY, int maxWidth) {
    lastStartX = startX;
    lastStartY = startY;
    final int saveCount = Views.save(c);
    drawSections(c, startX, startY);
    final Rect visible = c.getClipBounds();
    for (Entry entry : entries) {
      final int top = startY + entry.top;
      if (top > visible.bottom || top + entry.height < visible.top) {
        continue;
      }
      drawListLabels(c, entry, startX, top);
      final int save = Views.save(c);
      c.translate(leftOf(entry, startX), top);
      if (entry.block instanceof PageBlockMedia) {
        final boolean isTop = entry == entries.get(0) && startsWithPhoto(), inBubble = bleedOf(entry) > 0;
        final float near = Screen.dpf(inBubble ? 4f : 10f);
        ((PageBlockMedia) entry.block).xgramSetCorners(isTop ? Math.max(near, getBubbleTopLeftRadius() - xBubblePaddingSmall) : near, isTop ? Math.max(near, getBubbleTopRightRadius() - xBubblePaddingSmall) : near, near);
      } else if (entry.block instanceof PageBlockTable) {
        c.clipRect(0, 0, widthOf(entry), entry.height);
      }
      entry.host.draw(c);
      Views.restore(c, save);
    }
    if (needOpenRow()) {
      final int rowTop = startY + contentHeight - Screen.dp(OPEN_ROW_HEIGHT);
      final String label = Lang.getString(R.string.XgramRichMessageOpen);
      final android.text.TextPaint paint = org.thunderdog.challegram.tool.Paints.getBoldPaint15(false);
      paint.setColor(org.thunderdog.challegram.theme.Theme.getColor(org.thunderdog.challegram.theme.ColorId.textLink));
      c.drawText(label, startX, rowTop + Screen.dp(OPEN_ROW_HEIGHT) / 2f + Screen.dp(5f), paint);
    }
    Views.restore(c, saveCount);
  }

  private final android.graphics.RectF sectionRect = new android.graphics.RectF();

  /** Material: a section is a card, which grows around its content when it opens. */
  private void drawSections (Canvas c, int startX, int startY) {
    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return;
    }
    for (int i = 0; i < entries.size(); i++) {
      final Entry entry = entries.get(i);
      if (!(entry.block.getOriginalBlock() instanceof TdApi.PageBlockDetails)) {
        continue;
      }
      Entry last = entry;
      for (int j = i + 1; j < entries.size() && entries.get(j).block.isChildOf(entry.block); j++) {
        last = entries.get(j);
      }
      final int inset = Screen.dp(SECTION_INSET) * entry.depth, margin = Screen.dp(3f);
      final int bottom = last == entry ? entry.top + entry.height - margin : last.top + last.height + Screen.dp(SECTION_BOTTOM) * (last.depth - entry.depth) - margin;
      sectionRect.set(startX + inset, startY + entry.top + margin, startX + contentWidth() - inset, startY + bottom);
      final float radius = Screen.dpf(entry.depth == 0 ? 14f : 10f);
      c.drawRoundRect(sectionRect, radius, radius, org.thunderdog.challegram.tool.Paints.fillingPaint(me.vkryl.core.ColorUtils.alphaColor(.07f, getTextColorSet().defaultTextColor())));
    }
  }

  @Override
  protected void onMessageAttachedToView (@NonNull MessageView view, boolean attached) {
    if (attached) {
      targetView = view;
      for (Entry entry : entries) {
        entry.host.attach();
      }
    } else if (targetView == view) {
      targetView = null;
      for (Entry entry : entries) {
        entry.host.detach();
      }
    }
  }

  @Override
  protected void onMessageContainerDestroyed () {
    super.onMessageContainerDestroyed();
    destroyEntries();
  }

  // Touches

  private @Nullable Entry touchEntry;
  private float touchStartX, touchStartY;
  private boolean touchMayClick, touchOpenRow;

  private @Nullable Entry entryAt (float x, float y) {
    final float localY = y - lastStartY;
    for (Entry entry : entries) {
      if (localY >= entry.top && localY < entry.top + entry.height) {
        return entry;
      }
    }
    return null;
  }

  private MotionEvent toBlock (MotionEvent e, Entry entry) {
    MotionEvent copy = MotionEvent.obtain(e);
    copy.offsetLocation(-leftOf(entry, lastStartX), -(lastStartY + entry.top));
    return copy;
  }

  @Override
  public boolean onTouchEvent (MessageView view, MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: {
        touchStartX = e.getX();
        touchStartY = e.getY();
        touchEntry = entryAt(e.getX(), e.getY());
        touchOpenRow = needOpenRow() && touchEntry == null && e.getY() >= lastStartY + contentHeight - Screen.dp(OPEN_ROW_HEIGHT) && e.getY() < lastStartY + contentHeight && e.getX() >= lastStartX && e.getX() < lastStartX + getContentWidth();
        touchMayClick = touchOpenRow || (touchEntry != null && touchEntry.block.isClickable());
        break;
      }
      case MotionEvent.ACTION_MOVE: {
        final int slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        if (Math.abs(e.getX() - touchStartX) > slop || Math.abs(e.getY() - touchStartY) > slop) {
          touchMayClick = false;
        }
        break;
      }
    }
    boolean handled = false;
    if (touchEntry != null) {
      MotionEvent blockEvent = toBlock(e, touchEntry);
      handled = touchEntry.block.onTouchEvent(touchEntry.host, blockEvent);
      blockEvent.recycle();
    }
    if (e.getActionMasked() == MotionEvent.ACTION_UP && touchMayClick && !handled) {
      final Entry entry = touchEntry;
      touchEntry = null;
      touchMayClick = false;
      if (touchOpenRow) {
        openInstantView();
        return true;
      }
      if (entry != null && onBlockClick(entry)) {
        return true;
      }
    }
    if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
      touchEntry = null;
      touchMayClick = false;
    }
    return handled || touchMayClick || super.onTouchEvent(view, e);
  }

  /** A tap on a clickable block: a section opens or closes in place; media opens the viewer. */
  private boolean onBlockClick (Entry entry) {
    final PageBlock block = entry.block;
    if (block.onClick(entry.host, false)) {
      return true;
    }
    if (!(block.getOriginalBlock() instanceof TdApi.PageBlockDetails) || !(block instanceof PageBlockRichText)) {
      return false;
    }
    final int index = entries.indexOf(entry);
    if (index == -1) {
      return false;
    }
    final boolean isOpen = ((PageBlockRichText) block).toggleDetailsOpened();
    if (isOpen) {
      final List<PageBlock> children;
      try {
        children = PageBlock.xgramParseForBubble(controller(), bubble(), instantView, block);
      } catch (Throwable t) {
        ((PageBlockRichText) block).toggleDetailsOpened();
        return false;
      }
      addEntries(index + 1, children);
    } else {
      int i = index + 1;
      while (i < entries.size() && entries.get(i).block.isChildOf(block)) {
        Entry child = entries.remove(i);
        child.host.setBlock(null);
        child.host.performDestroy();
      }
    }
    rebuildAndUpdateContent();
    return true;
  }

  private void openInstantView () {
    if (instantView == null) {
      return;
    }
    TdApi.LinkPreview preview = new TdApi.LinkPreview();
    String url = tdlib().tMeMessageUrl(tdlib().chatUsername(msg.chatId), msg.id);
    preview.url = url != null ? url : "";
    preview.displayUrl = preview.url;
    preview.siteName = tdlib().chatTitle(msg.chatId);
    InstantViewController c = new InstantViewController(controller().context(), tdlib());
    final InstantViewController.Args args = new InstantViewController.Args(preview, instantView, null);
    args.xgramIsMessage = true;
    c.setArguments(args);
    controller().navigateTo(c);
  }

  private static String blockTypes (TdApi.PageBlock[] blocks) {
    StringBuilder b = new StringBuilder();
    for (TdApi.PageBlock block : blocks) {
      if (b.length() > 0) {
        b.append(", ");
      }
      b.append(block != null ? block.getClass().getSimpleName() : "null");
    }
    return b.toString();
  }
}

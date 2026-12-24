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
package org.thunderdog.challegram.component.attach;

import android.content.Context;
import android.view.Gravity;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.CreatePollController;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.widget.DoneButton;

import java.util.List;

import me.vkryl.android.widget.FrameLayoutFix;

/**
 * XGram: New poll as a page of the attach sheet, as Telegram's: the whole form of CreatePollController in the sheet's own
 * list, above it a checklist and the attach menu's bots. A tap on a field opens the sheet all the way; the poll stays as
 * it is while other tabs are looked at, and closing the sheet with one started asks first.
 */
public final class MediaBottomPollController extends MediaBottomBaseController<Void> implements CreatePollController.XgramSheet {
  private final MessagesController screen;
  private CreatePollController poll;
  private DoneButton doneButton;
  private float barFactor = 1f;
  private int bottomInset, bottomInsetWithoutIme;

  public MediaBottomPollController (MediaLayout context) {
    super(context, R.string.CreatePoll);
    this.screen = context.getTarget();
  }

  @Override
  public int getId () {
    return R.id.controller_xgramAttachPoll;
  }

  @Override
  protected @ColorId int getRecyclerBackgroundColorId () {
    // The classic form is cards on the page's background
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? super.getRecyclerBackgroundColorId() : ColorId.background;
  }

  @Override
  protected boolean xgramScrollHidesKeyboard () {
    return false;
  }

  @Override
  public CharSequence getName () {
    return poll != null && poll.xgramIsQuiz() ? Lang.getString(R.string.CreateQuiz) : super.getName();
  }

  // The form's rows are as tall as what is typed in them, so the list can't be measured by its rows' types, as the other
  // pages' are (that crashed): 0 at its very top, otherwise about how far down it is

  @Override
  public int getRecyclerScrollY () {
    return recyclerView != null && recyclerView.canScrollVertically(-1) ? Math.max(1, recyclerView.computeVerticalScrollOffset()) : 0;
  }

  @Override
  public void collapseToStart () {
    final boolean scrolled = getRecyclerScrollY() > 0;
    super.collapseToStart();
    if (scrolled) {
      // "About" may leave it a little short of the top
      recyclerView.postDelayed(() -> {
        if (!isDestroyed() && !isExpanded() && !xgramIsSettling() && recyclerView.canScrollVertically(-1)) {
          recyclerView.smoothScrollToPosition(0);
        }
      }, 450L);
    }
  }

  /** The sheet leaves full height: the keyboard would stay over what is left of it, and a field that keeps its focus doesn't open the sheet again. */
  private void leaveField () {
    final View focus = recyclerView != null ? recyclerView.findFocus() : null;
    if (focus != null) {
      org.thunderdog.challegram.tool.Keyboard.hide(focus);
      focus.clearFocus();
    }
  }

  @Override
  protected View onCreateView (Context context) {
    buildContentView(false);
    setLayoutManager(new LinearLayoutManager(context(), RecyclerView.VERTICAL, false));

    final int padding = Screen.dp(4f);
    final FrameLayoutFix.LayoutParams params = FrameLayoutFix.newParams(Screen.dp(56f) + padding * 2, Screen.dp(56f) + padding * 2, (Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT) | Gravity.BOTTOM);
    params.rightMargin = params.leftMargin = params.bottomMargin = Screen.dp(16f) - padding;
    doneButton = new DoneButton(context);
    doneButton.setId(R.id.btn_done);
    addThemeInvalidateListener(doneButton);
    doneButton.setLayoutParams(params);

    poll = new CreatePollController(screen.context(), screen.tdlib());
    poll.attachToThemeListeners(getThemeListeners());
    poll.setArguments(new CreatePollController.Args(screen.getChatId(), screen.getMessageTopicId(), screen.getInputSuggestedPostInfo(null), screen));
    poll.xgramFillSheet(this);

    contentView.addView(doneButton);
    placeDoneButton();
    return contentView;
  }

  // Above the bar. (Above the navigation bar and the keyboard it moves by itself.)

  private void placeDoneButton () {
    if (doneButton != null) {
      doneButton.setTranslationY(-Math.max(0f, bottomInsetWithoutIme + MediaBottomBar.getBarHeight() * barFactor - Math.max(bottomInset, bottomInsetWithoutIme)));
    }
  }

  @Override
  protected void onUpdateBottomBarFactor (float bottomBarFactor, float counterFactor, float y) {
    super.onUpdateBottomBarFactor(bottomBarFactor, counterFactor, y);
    if (barFactor != bottomBarFactor) {
      if (barFactor == 0f) {
        leaveField();
      }
      barFactor = bottomBarFactor;
      placeDoneButton();
    }
  }

  @Override
  protected void onBottomInsetChanged (int extraBottomInset, int extraBottomInsetWithoutIme, boolean isImeInset) {
    super.onBottomInsetChanged(extraBottomInset, extraBottomInsetWithoutIme, isImeInset);
    bottomInset = extraBottomInset;
    bottomInsetWithoutIme = extraBottomInsetWithoutIme;
    if (recyclerView != null) {
      Views.applyBottomInset(recyclerView, extraBottomInset); // the field being typed in scrolls above the keyboard
    }
    placeDoneButton();
  }

  @Override
  public void onBottomBarAnimationFraction (float factor) {
    super.onBottomBarAnimationFraction(factor);
    if (doneButton != null && mediaLayout.isHidden()) {
      doneButton.setMaximumAlpha(1f - factor); // the sheet closes: Send isn't left hanging over the chat
    }
  }

  // Closing with a poll started

  boolean hasStartedPoll () {
    return poll != null && poll.xgramHasUnsavedPoll();
  }

  @Override
  public boolean showExitWarning (boolean isExitingSelection, boolean commit) {
    if (!hasStartedPoll()) {
      return false;
    }
    if (commit) {
      askToDiscard(() -> mediaLayout.onConfirmExit(false));
    }
    return true;
  }

  private void askToDiscard (Runnable discard) {
    final boolean isQuiz = poll.xgramIsQuiz();
    screen.showOptions(Lang.getString(isQuiz ? R.string.QuizDiscardPrompt : R.string.PollDiscardPrompt), new int[] {R.id.btn_done, R.id.btn_cancel},
      new String[] {Lang.getString(isQuiz ? R.string.QuizDiscard : R.string.PollDiscard), Lang.getString(R.string.Cancel)}, new int[] {ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL},
      new int[] {R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_done) {
          discard.run();
        }
        return true;
      });
  }

  @Override
  public void destroy () {
    super.destroy();
    if (poll != null && !poll.isDestroyed()) {
      poll.destroy();
    }
  }

  // CreatePollController.XgramSheet

  @Override
  public RecyclerView list () {
    return recyclerView;
  }

  @Override
  public DoneButton doneButton () {
    return doneButton;
  }

  @Override
  public ViewController<?> screen () {
    return screen;
  }

  @Override
  public void addRows (List<ListItem> items) {
    com.fahadali.xgram.chats.XgramAttachBots.addRows(screen, items);
  }

  @Override
  public boolean onRowClick (View v) {
    final Runnable action = com.fahadali.xgram.chats.XgramAttachBots.actionOf(screen, v);
    if (action == null) {
      return false;
    }
    final Runnable open = () -> {
      action.run();
      mediaLayout.hide(false);
    };
    if (hasStartedPoll()) {
      askToDiscard(open); // it goes with the sheet
    } else {
      open.run();
    }
    return true;
  }

  @Override
  public void onQuizChanged () {
    mediaLayout.xgramUpdateTitle(this);
  }

  @Override
  public void onFieldFocused () {
    if (!isExpanded() && !xgramIsSwitching()) {
      final boolean fromTop = getRecyclerScrollY() == 0;
      expandFully();
      if (fromTop) {
        recyclerView.postDelayed(this::backToTop, 450L);
      }
    }
  }

  /** The list may move up a little while the sheet opens for a field: back to its top, if the field still shows from there. */
  private void backToTop () {
    if (isDestroyed() || !isExpanded() || recyclerView.getScrollState() != RecyclerView.SCROLL_STATE_IDLE || !recyclerView.canScrollVertically(-1)) {
      return;
    }
    final View row = recyclerView.getFocusedChild();
    final int first = ((LinearLayoutManager) recyclerView.getLayoutManager()).findFirstVisibleItemPosition();
    if (row != null && first <= 1 && row.getBottom() + Screen.dp(32f) <= recyclerView.getHeight() - recyclerView.getPaddingBottom()) {
      recyclerView.smoothScrollToPosition(0);
    }
  }

  @Override
  public void openOver (ViewController<?> c) {
    mediaLayout.xgramOpenOver(c);
  }

  @Override
  public void close () {
    mediaLayout.hide(false);
  }
}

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

import android.content.Context;
import android.graphics.Rect;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.util.CharacterStyleFilter;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.FillingDecoration;
import org.thunderdog.challegram.widget.MaterialEditTextGroup;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.android.text.CodePointCountFilter;
import me.vkryl.android.text.RestrictFilter;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.Td;

/**
 * XGram: New event in the classic design, a page like New checklist ({@link XgramChecklistController}): what it is, when,
 * where and a note ({@link XgramEvents}). With Expressive design it is a dialog (XgramR5ChatPickers.showEventComposer).
 */
public final class XgramEventController extends RecyclerViewController<XgramEventController.Args> implements View.OnClickListener, SettingsAdapter.TextChangeListener {
  public static final class Args {
    final long chatId;
    final @Nullable TdApi.MessageTopic topicId;
    final @Nullable TdApi.InputSuggestedPostInfo suggestedPostInfo;
    final Callback callback;

    Args (long chatId, @Nullable TdApi.MessageTopic topicId, @Nullable TdApi.InputSuggestedPostInfo suggestedPostInfo, @NonNull Callback callback) {
      this.chatId = chatId;
      this.topicId = topicId;
      this.suggestedPostInfo = suggestedPostInfo;
      this.callback = callback;
    }
  }

  /** The chat's screen the form was opened from. */
  public interface Callback {
    boolean areScheduledOnly ();
    /** Sends it with what is set up there (a reply), or just to that chat when the screen shows another one by now. */
    void onSendEvent (long chatId, @Nullable TdApi.MessageTopic topicId, TdApi.InputMessagePoll poll, TdApi.MessageSendOptions sendOptions, RunnableData<TdApi.Message> after);
  }

  public XgramEventController (@NonNull Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramEvent;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramEventNew);
  }

  @Override
  public int getRootColorId () {
    return ColorId.background;
  }

  private SettingsAdapter adapter;
  private ListItem titleItem, whenItem, placeItem, noteItem;
  private XgramEvents.Draft draft;
  private boolean isDone;

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    final Args args = getArgumentsStrict();
    draft = XgramEvents.draft(tdlib, args.chatId, args.topicId);
    adapter = new SettingsAdapter(this) {
      @Override
      protected void modifyEditText (ListItem item, ViewGroup parent, MaterialEditTextGroup editText) {
        final boolean isNote = item == noteItem;
        editText.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | (isNote ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        Views.setSingleLine(editText.getEditText(), !isNote);
        editText.setMaxLength(maxLengthOf(item));
        editText.setAlwaysActive(true);
        editText.getEditText().setLineDisabled(true);
        if (!isNote) {
          editText.getEditText().setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_NEXT);
        }
      }

      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        if (item == whenItem) {
          view.setData(draft.millis != 0 ? XgramEvents.dateText(draft.millis) : Lang.getString(R.string.XgramBusinessNotSet));
        }
      }
    };
    adapter.setTextChangeListener(this);

    final FillingDecoration decoration = new FillingDecoration(recyclerView, this) {
      @Override
      public void getItemOffsets (@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        final int position = parent.getChildAdapterPosition(view);
        outRect.set(0, 0, 0, position != -1 && position == adapter.getItemCount() - 1 ? Screen.dp(56f) : 0); // the Send button's room
      }
    };
    decoration.addId(R.id.title);
    decoration.addId(R.id.btn_xgramEventPlace);
    decoration.addId(R.id.btn_xgramEventNote);

    final List<ListItem> items = new ArrayList<>();
    items.add(titleItem = newField(R.id.title, R.string.XgramChecklistTitle, draft.title, XgramEvents.TITLE_MAX, true));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(whenItem = new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramEventWhen, R.drawable.baseline_date_range_24, R.string.XgramEventWhen));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(placeItem = newField(R.id.btn_xgramEventPlace, R.string.XgramEventPlace, draft.place, XgramEvents.PLACE_MAX, true));
    items.add(noteItem = newField(R.id.btn_xgramEventNote, R.string.XgramEventNote, draft.note, XgramEvents.NOTE_MAX, false));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramEventInfo));

    adapter.setItems(items, false);
    recyclerView.setAdapter(adapter);
    recyclerView.addItemDecoration(decoration);
    if (draft.isReady()) {
      UI.post(() -> {
        if (!isDestroyed()) {
          checkSend(); // the button goes into the page's view, which is being made here
        }
      });
    }
  }

  private static ListItem newField (int id, int title, String text, int maxLength, boolean singleLine) {
    final InputFilter[] filters = singleLine ?
      new InputFilter[] {new CodePointCountFilter(maxLength), new CharacterStyleFilter(), new RestrictFilter(new char[] {'\n'})} :
      new InputFilter[] {new CodePointCountFilter(maxLength), new CharacterStyleFilter()};
    return new ListItem(ListItem.TYPE_EDITTEXT, id, 0, title).setInputFilters(filters).setStringValue(text);
  }

  private int maxLengthOf (ListItem item) {
    return item == titleItem ? XgramEvents.TITLE_MAX : item == placeItem ? XgramEvents.PLACE_MAX : XgramEvents.NOTE_MAX;
  }

  @Override
  public void onClick (View v) {
    if (v.getId() == R.id.btn_xgramEventWhen) {
      hideSoftwareKeyboard();
      XgramEvents.pickDate(this, draft, millis -> {
        if (!isDestroyed()) {
          draft.millis = millis;
          adapter.updateValuedSetting(whenItem);
          checkSend();
        }
      });
    }
  }

  @Override
  public void onTextChanged (int id, ListItem item, MaterialEditTextGroup v) {
    final CharSequence value = item.getCharSequenceValue();
    final String text = value != null ? value.toString() : "";
    if (item == titleItem) {
      draft.title = text;
    } else if (item == placeItem) {
      draft.place = text;
    } else if (item == noteItem) {
      draft.note = text;
    }
    checkSend();
  }

  private void checkSend () {
    if (draft.isReady()) {
      getDoneButton().setIcon(R.drawable.deproko_baseline_send_24, Screen.dp(1.5f));
    }
    getDoneButton().setIsVisible(draft.isReady(), true);
  }

  @Override
  protected void onDoneClick () {
    send(Td.newSendOptions());
  }

  /** As New checklist: the page stays until it is sent, under a date to pick too, and to the chat it was opened in. */
  private void send (TdApi.MessageSendOptions sendOptions) {
    if (getDoneButton().isInProgress() || !draft.isReady()) {
      return;
    }
    final Args args = getArgumentsStrict();
    if (sendOptions.schedulingState == null && args.callback.areScheduledOnly()) {
      tdlib.ui().showScheduleOptions(this, args.chatId, false, (modifiedSendOptions, disableMarkdown) -> {
        if (!isDestroyed()) {
          send(modifiedSendOptions);
        }
      }, sendOptions, null);
      return;
    }
    final TdApi.InputMessagePoll poll = XgramEvents.newPoll(draft);
    final CharSequence problem = XgramEvents.isTooLate(draft, sendOptions) ? Lang.getString(R.string.XgramEventTooLate) : XgramEvents.problemOf(tdlib, draft, poll, sendOptions.schedulingState != null);
    if (problem != null) {
      context().tooltipManager().builder(getDoneButton()).controller(this).show(tdlib, problem).hideDelayed();
      return;
    }
    getDoneButton().setInProgress(true);
    hideSoftwareKeyboard();
    final TdApi.MessageSendOptions finalSendOptions = Td.newSendOptions(sendOptions, args.suggestedPostInfo, tdlib.chatDefaultDisableNotifications(args.chatId));
    args.callback.onSendEvent(args.chatId, args.topicId, poll, finalSendOptions, message -> UI.post(() -> {
      if (message != null) {
        isDone = true;
        XgramEvents.forget(draft);
      }
      if (!isDestroyed()) {
        getDoneButton().setInProgress(false);
        if (message != null) {
          navigateBack();
        }
      }
    }));
  }

  // Back, as New checklist

  private boolean isStarted () {
    return !isDone && draft != null && draft.isStarted();
  }

  @Override
  public boolean canSlideBackFrom (NavigationController navigationController, float x, float y) {
    return !isStarted() && !getDoneButton().isInProgress();
  }

  @Override
  public boolean performOnBackPressed (boolean fromTop, boolean commit) {
    if (isStarted()) {
      if (commit) {
        showOptions(Lang.getString(R.string.XgramEventDiscardPrompt), new int[] {R.id.btn_done, R.id.btn_cancel}, new String[] {Lang.getString(R.string.XgramEventDiscard), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
          if (id == R.id.btn_done) {
            isDone = true;
            XgramEvents.forget(draft);
            navigateBack();
          }
          return true;
        });
      }
      return true;
    }
    return super.performOnBackPressed(fromTop, commit);
  }
}

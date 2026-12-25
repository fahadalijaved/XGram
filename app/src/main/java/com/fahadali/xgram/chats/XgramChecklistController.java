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
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.compose.XgramR5ChatPickers;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.attach.CustomItemAnimator;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Keyboard;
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

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.text.CodePointCountFilter;
import me.vkryl.android.text.RestrictFilter;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.Td;

/**
 * XGram: New checklist in the classic design, a page like Telegram X's New Poll ({@link org.thunderdog.challegram.ui.CreatePollController}):
 * the title, the tasks with Add a task under them, and what others may do. With Expressive design it is a dialog
 * ({@link XgramR5ChatPickers#showChecklistComposer}).
 */
public final class XgramChecklistController extends RecyclerViewController<XgramChecklistController.Args> implements View.OnClickListener, SettingsAdapter.TextChangeListener {
  public static final class Args {
    final long chatId;
    final @Nullable TdApi.MessageTopic topicId;
    final @Nullable TdApi.InputSuggestedPostInfo suggestedPostInfo;
    final int maxTasks, titleMax, taskMax;
    final Callback callback;

    public Args (long chatId, @Nullable TdApi.MessageTopic topicId, @Nullable TdApi.InputSuggestedPostInfo suggestedPostInfo, int maxTasks, int titleMax, int taskMax, @NonNull Callback callback) {
      this.chatId = chatId;
      this.topicId = topicId;
      this.suggestedPostInfo = suggestedPostInfo;
      this.maxTasks = maxTasks;
      this.titleMax = titleMax;
      this.taskMax = taskMax;
      this.callback = callback;
    }
  }

  /** The chat's screen the page was opened from. */
  public interface Callback {
    boolean areScheduledOnly ();
    /** Sends it with what is set up there (a reply); false: that screen shows another chat or topic by now. */
    boolean onSendChecklist (long chatId, @Nullable TdApi.MessageTopic topicId, TdApi.InputMessageChecklist checklist, TdApi.MessageSendOptions sendOptions, RunnableData<TdApi.Message> after);
  }

  /** What was written when the page was closed without asking (another chat took its place in two panes): it is back the next time. */
  private static final class Unsent {
    final int accountId;
    final long chatId;
    final @Nullable TdApi.MessageTopic topicId;
    final String title;
    final String[] tasks;
    final boolean othersAdd, othersMark;

    Unsent (int accountId, long chatId, @Nullable TdApi.MessageTopic topicId, String title, String[] tasks, boolean othersAdd, boolean othersMark) {
      this.accountId = accountId;
      this.chatId = chatId;
      this.topicId = topicId;
      this.title = title;
      this.tasks = tasks;
      this.othersAdd = othersAdd;
      this.othersMark = othersMark;
    }
  }

  private static @Nullable Unsent unsent;

  public XgramChecklistController (@NonNull Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramChecklist;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramChecklistNew);
  }

  @Override
  public int getRootColorId () {
    return ColorId.background;
  }

  private SettingsAdapter adapter;
  private FillingDecoration decoration;
  private ListItem titleItem, addItem, othersAddItem, othersMarkItem;
  private final List<ListItem> tasks = new ArrayList<>();
  /** It was sent, or thrown away: nothing to ask about or to keep. */
  private boolean isDone;

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void modifyEditText (ListItem item, ViewGroup parent, MaterialEditTextGroup editText) {
        final int itemId = item.getId();
        editText.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        Views.setSingleLine(editText.getEditText(), true);
        if (itemId == R.id.title) {
          editText.setEmptyHint(R.string.XgramChecklistTitleEmpty);
          editText.addLengthCounter(false);
          editText.setMaxLength(getArgumentsStrict().titleMax);
          editText.setAlwaysActive(true);
          editText.getEditText().setLineDisabled(true);
          editText.getEditText().setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_NEXT);
          editText.getEditText().setOnEditorActionListener((v, actionId, event) -> onNext(actionId, event, () -> focusOn(tasks.get(0))));
        } else if (itemId == R.id.optionAdd) {
          editText.setEmptyHint(R.string.XgramChecklistAdd);
          editText.getEditText().setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_NEXT);
        } else if (itemId == R.id.option) {
          editText.setEmptyHint(R.string.XgramChecklistTask);
          editText.setMaxLength(getArgumentsStrict().taskMax);
          editText.setAlwaysActive(true);
          editText.getEditText().setLineDisabled(true);
          editText.getEditText().setBackspaceListener((v, text, selectionStart, selectionEnd) -> {
            if (tasks.size() > 1 && StringUtils.isEmptyOrBlank(text)) {
              removeTask((ListItem) ((ViewGroup) v.getParent().getParent()).getTag());
              return true;
            }
            return false;
          });
          editText.getEditText().setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_NEXT);
          editText.getEditText().setOnEditorActionListener((v, actionId, event) -> onNext(actionId, event, () -> {
            // The next task, or a new one under the last
            final int index = tasks.indexOf((ListItem) ((ViewGroup) v.getParent().getParent()).getTag());
            if (index == -1 || index + 1 >= tasks.size() || !focusOn(tasks.get(index + 1))) {
              addTask();
            }
          }));
        }
      }

      @Override
      public void onFocusChanged (MaterialEditTextGroup v, boolean isFocused) {
        super.onFocusChanged(v, isFocused);
        if (isFocused && ((ViewGroup) v.getParent()).getId() == R.id.optionAdd) {
          addTask();
        }
      }

      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        view.getToggler().setRadioEnabled(item.getBoolValue(), isUpdate);
      }
    };
    adapter.setTextChangeListener(this);

    decoration = new FillingDecoration(recyclerView, this) {
      @Override
      public void getItemOffsets (@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        final int position = parent.getChildAdapterPosition(view);
        outRect.set(0, 0, 0, position != -1 && position == adapter.getItemCount() - 1 ? Screen.dp(56f) : 0); // the Send button's room
      }
    };

    final Args args = getArgumentsStrict();
    final Unsent back = unsent != null && unsent.accountId == tdlib.id() && unsent.chatId == args.chatId && Td.equalsTo(unsent.topicId, args.topicId) ? unsent : null;
    final List<ListItem> items = new ArrayList<>();
    items.add(titleItem = new ListItem(ListItem.TYPE_EDITTEXT, R.id.title, 0, R.string.XgramChecklistTitle).setInputFilters(filters(getArgumentsStrict().titleMax)));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    decoration.addId(R.id.title);

    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramChecklistTasks));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    final int firstTask = items.size();
    items.add(newTask());
    if (back != null) {
      unsent = null;
      titleItem.setStringValue(back.title);
      for (int i = 0; i < Math.min(back.tasks.length, args.maxTasks); i++) {
        if (i > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(newTask());
        }
        tasks.get(i).setStringValue(back.tasks[i]);
      }
    }
    addItem = new ListItem(ListItem.TYPE_EDITTEXT_POLL_OPTION_ADD, R.id.optionAdd).setInputFilters(new InputFilter[] {new CodePointCountFilter(0)});
    if (tasks.size() < args.maxTasks) {
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(addItem);
    }
    decoration.addRange(firstTask, items.size());
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(othersAddItem = newToggle(R.id.btn_xgramChecklistOthersAdd, R.string.XgramChecklistOthersAdd));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(othersMarkItem = newToggle(R.id.btn_xgramChecklistOthersMark, R.string.XgramChecklistOthersMark));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    if (back != null) {
      othersAddItem.setBoolValue(back.othersAdd);
      othersMarkItem.setBoolValue(back.othersMark);
    }

    adapter.setItems(items, false);
    recyclerView.setAdapter(adapter);
    recyclerView.setItemAnimator(new CustomItemAnimator(AnimatorUtils.DECELERATE_INTERPOLATOR, 180L));
    recyclerView.addItemDecoration(decoration);
    if (back != null) {
      UI.post(() -> {
        if (!isDestroyed()) {
          checkSend(); // the button goes into the page's view, which is being made here
        }
      });
    }
  }

  private boolean hadFocus;

  @Override
  public void onFocus () {
    super.onFocus();
    if (!hadFocus) {
      hadFocus = true;
      // The attach menu it was opened from is still sliding away, and takes the keyboard along
      UI.post(() -> {
        if (!isDestroyed() && isFocused() && !isStarted()) {
          focusOn(titleItem);
        }
      }, 250L);
    }
  }

  private static InputFilter[] filters (int maxLength) {
    return new InputFilter[] {new CodePointCountFilter(maxLength), new CharacterStyleFilter(), new RestrictFilter(new char[] {'\n'})};
  }

  private static ListItem newToggle (int id, @StringRes int title) {
    return new ListItem(ListItem.TYPE_RADIO_SETTING, id, 0, title).setBoolValue(true);
  }

  private ListItem newTask () {
    final ListItem task = new ListItem(ListItem.TYPE_EDITTEXT_POLL_OPTION, R.id.option).setInputFilters(filters(getArgumentsStrict().taskMax));
    tasks.add(task);
    return task;
  }

  @Override
  public void onClick (View v) {
    final int id = v.getId();
    if (id == R.id.optionAdd) {
      addTask();
    } else if (id == R.id.btn_xgramChecklistOthersAdd) {
      othersAddItem.setBoolValue(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramChecklistOthersMark) {
      othersMarkItem.setBoolValue(adapter.toggleView(v));
    }
  }

  // Tasks

  /**
   * Next on the keyboard, or Enter on a real one: that goes on when the key comes up, as the field it goes to would take
   * the key coming up for an Enter of its own.
   */
  private static boolean onNext (int actionId, @Nullable KeyEvent event, Runnable action) {
    if (actionId != EditorInfo.IME_ACTION_NEXT && (event == null || event.getKeyCode() != KeyEvent.KEYCODE_ENTER)) {
      return false;
    }
    if (event == null || event.getAction() == KeyEvent.ACTION_UP) {
      action.run();
    }
    return true;
  }

  private boolean focusOn (ListItem item) {
    final int position = adapter.indexOfView(item);
    final View row = position != -1 ? getRecyclerView().getLayoutManager().findViewByPosition(position) : null;
    if (!(row instanceof ViewGroup)) {
      return false;
    }
    Keyboard.show(((MaterialEditTextGroup) ((ViewGroup) row).getChildAt(0)).getEditText());
    return true;
  }

  private boolean isAdding;

  private boolean addTask () {
    if (isAdding || tasks.size() >= getArgumentsStrict().maxTasks) {
      return false;
    }
    final int addPosition = adapter.indexOfView(addItem);
    if (addPosition == -1) {
      return false;
    }
    isAdding = true;
    final ListItem task = newTask();
    if (tasks.size() == getArgumentsStrict().maxTasks) {
      adapter.setItem(addPosition, task); // the last one takes the place of Add a task
    } else {
      adapter.getItems().add(addPosition, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      adapter.getItems().add(addPosition, task);
      decoration.lastRange()[1] += 2;
      adapter.notifyItemRangeInserted(addPosition, 2);
    }
    UI.post(() -> {
      isAdding = false;
      if (!isDestroyed()) {
        focusOn(task);
      }
    }, 180L);
    return true;
  }

  private void removeTask (ListItem task) {
    final int index = tasks.indexOf(task);
    final int position = adapter.indexOfView(task);
    if (index == -1 || position == -1 || tasks.size() == 1) {
      return;
    }
    final ListItem next = tasks.get(index > 0 ? index - 1 : 1);
    final boolean isFocused = focusOn(next); // the keyboard stays
    tasks.remove(index);
    if (adapter.indexOfView(addItem) != -1) {
      decoration.lastRange()[1] -= 2;
      adapter.removeRange(position, 2); // with the separator under it
    } else if (index == tasks.size()) {
      adapter.setItem(position, addItem); // there is room for one more again
    } else {
      adapter.removeRange(position, 2);
      final int last = adapter.indexOfView(tasks.get(tasks.size() - 1));
      adapter.getItems().add(last + 1, addItem);
      adapter.getItems().add(last + 1, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      adapter.notifyItemRangeInserted(last + 1, 2);
    }
    if (!isFocused) { // it is scrolled out of sight
      getRecyclerView().scrollToPosition(adapter.indexOfView(next));
      UI.post(() -> {
        if (!isDestroyed()) {
          focusOn(next);
        }
      }, 60L);
    }
    checkSend();
  }

  // Send

  @Override
  public void onTextChanged (int id, ListItem item, MaterialEditTextGroup v) {
    checkSend();
  }

  private static String textOf (ListItem item) {
    final CharSequence text = item != null ? item.getCharSequenceValue() : null;
    return text != null ? text.toString().trim() : "";
  }

  private String[] writtenTasks () {
    final List<String> texts = new ArrayList<>(tasks.size());
    for (ListItem task : tasks) {
      final String text = textOf(task);
      if (!text.isEmpty()) {
        texts.add(text);
      }
    }
    return texts.toArray(new String[0]);
  }

  private void checkSend () {
    final boolean canSend = !textOf(titleItem).isEmpty() && writtenTasks().length > 0;
    if (canSend) {
      getDoneButton().setIcon(R.drawable.deproko_baseline_send_24, Screen.dp(1.5f));
    }
    getDoneButton().setIsVisible(canSend, true);
  }

  @Override
  protected void onDoneClick () {
    send(Td.newSendOptions());
  }

  /** As Telegram X's New Poll: the page stays until it is sent, under a date to pick too, and to the chat it was opened in. */
  private void send (TdApi.MessageSendOptions sendOptions) {
    final String title = textOf(titleItem);
    final String[] texts = writtenTasks();
    if (isDone || getDoneButton().isInProgress() || title.isEmpty() || texts.length == 0) {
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
    final TdApi.InputMessageChecklist checklist = newChecklist(title, texts, othersAddItem.getBoolValue(), othersMarkItem.getBoolValue());
    CharSequence problem = tdlib.getSlowModeRestrictionText(args.chatId, sendOptions.schedulingState);
    if (problem == null) {
      problem = tdlib.getRestrictionText(tdlib.chat(args.chatId), checklist);
    }
    if (problem != null) {
      context().tooltipManager().builder(getDoneButton()).controller(this).show(tdlib, problem).hideDelayed();
      return;
    }
    getDoneButton().setInProgress(true);
    hideSoftwareKeyboard();
    final RunnableData<TdApi.Message> after = message -> runOnUiThreadOptional(() -> {
      getDoneButton().setInProgress(false);
      if (message != null) {
        isDone = true;
        navigateBack();
      }
    });
    final TdApi.MessageSendOptions finalSendOptions = Td.newSendOptions(sendOptions, args.suggestedPostInfo, tdlib.chatDefaultDisableNotifications(args.chatId));
    if (!args.callback.onSendChecklist(args.chatId, args.topicId, checklist, finalSendOptions, after)) {
      tdlib.sendMessage(args.chatId, args.topicId, null, finalSendOptions, checklist, after);
    }
  }

  public static TdApi.InputMessageChecklist newChecklist (String title, String[] tasks, boolean othersCanAdd, boolean othersCanMark) {
    final TdApi.InputChecklistTask[] items = new TdApi.InputChecklistTask[tasks.length];
    for (int i = 0; i < tasks.length; i++) {
      items[i] = new TdApi.InputChecklistTask(i + 1, new TdApi.FormattedText(tasks[i], new TdApi.TextEntity[0]));
    }
    return new TdApi.InputMessageChecklist(new TdApi.InputChecklist(new TdApi.FormattedText(title, new TdApi.TextEntity[0]), items, othersCanAdd, othersCanMark));
  }

  @Override
  public void destroy () {
    if (titleItem != null && isStarted() && !getDoneButton().isInProgress()) {
      unsent = new Unsent(tdlib.id(), getArgumentsStrict().chatId, getArgumentsStrict().topicId, textOf(titleItem), writtenTasks(), othersAddItem.getBoolValue(), othersMarkItem.getBoolValue());
    }
    super.destroy();
  }

  // Back

  private boolean isStarted () {
    return !isDone && (!textOf(titleItem).isEmpty() || writtenTasks().length > 0);
  }

  @Override
  public boolean canSlideBackFrom (NavigationController navigationController, float x, float y) {
    return !isStarted() && !getDoneButton().isInProgress();
  }

  @Override
  public boolean performOnBackPressed (boolean fromTop, boolean commit) {
    if (isStarted()) {
      if (commit) {
        showOptions(Lang.getString(R.string.XgramChecklistDiscardPrompt), new int[] {R.id.btn_done, R.id.btn_cancel}, new String[] {Lang.getString(R.string.XgramChecklistDiscard), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
          if (id == R.id.btn_done) {
            isDone = true;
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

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

import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.attach.AvatarPickerManager;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.widget.MaterialEditTextGroup;

import me.vkryl.core.StringUtils;

/**
 * What only you see about a contact, on all your devices (Telegram's own, as in the official app): a note on the
 * profile, and a photo of your own for them. A photo can be suggested to them too; then they decide.
 */
public final class XgramContactNote {
  private XgramContactNote () { }

  public static boolean canHave (Tdlib tdlib, @Nullable TdApi.User user) {
    return user != null && TD.isContact(user) && !tdlib.isSelfUserId(user.id) && user.type.getConstructor() == TdApi.UserTypeRegular.CONSTRUCTOR;
  }

  public static @Nullable String text (@Nullable TdApi.UserFullInfo info) {
    return info != null && info.note != null && !StringUtils.isEmpty(info.note.text) ? info.note.text : null;
  }

  /** Writes or changes the note; empty takes it away. */
  public static void edit (ViewController<?> c, TdApi.User user, @Nullable TdApi.UserFullInfo info) {
    final Tdlib tdlib = c.tdlib();
    final String now = text(info);
    final MaterialEditTextGroup input = c.openInputAlert(
      Lang.getString(R.string.XgramNoteAbout, TD.getUserName(user)), Lang.getString(R.string.XgramNoteHint), R.string.Save, R.string.Cancel, now, (view, result) -> {
        final String text = result.trim();
        if (text.equals(now != null ? now : "")) {
          return true;
        }
        tdlib.send(new TdApi.SetUserNote(user.id, new TdApi.FormattedText(text, new TdApi.TextEntity[0])), (ok, error) -> {
          if (error != null) {
            UI.showError(error);
          } else {
            UI.showToast(text.isEmpty() ? R.string.XgramNoteRemoved : R.string.XgramNoteSaved, Toast.LENGTH_SHORT);
          }
        });
        return true;
      }, true);
    if (input != null) {
      tdlib.send(new TdApi.GetOption("user_note_text_length_max"), (option, error) -> {
        final long max = option instanceof TdApi.OptionValueInteger ? ((TdApi.OptionValueInteger) option).value : 0;
        if (max > 0) {
          UI.post(() -> input.setMaxLength((int) max));
        }
      });
      input.getEditText().setInputType(EditorInfo.TYPE_CLASS_TEXT | EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES | EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE);
      input.getEditText().setSelection(input.getEditText().length());
    }
  }

  /** The photo's menu: one that only you see, one they are asked to use, or theirs again. */
  public static void openPhoto (ViewController<?> c, AvatarPickerManager picker, TdApi.User user, @Nullable TdApi.UserFullInfo info) {
    final boolean hasOwn = info != null && info.personalPhoto != null;
    final ViewController.Options.Builder b = new ViewController.Options.Builder().info(Lang.getString(R.string.XgramOwnPhotoInfo, TD.getUserName(user)));
    b.item(new ViewController.OptionItem(R.id.btn_xgramOwnPhotoSet, Lang.getString(hasOwn ? R.string.XgramOwnPhotoOther : R.string.XgramOwnPhotoSet), ViewController.OptionColor.NORMAL, R.drawable.baseline_image_24));
    b.item(new ViewController.OptionItem(R.id.btn_xgramOwnPhotoSuggest, Lang.getString(R.string.XgramOwnPhotoSuggest), ViewController.OptionColor.NORMAL, R.drawable.baseline_send_24));
    if (hasOwn) {
      b.item(new ViewController.OptionItem(R.id.btn_xgramOwnPhotoReset, Lang.getString(R.string.XgramOwnPhotoReset), ViewController.OptionColor.NORMAL, R.drawable.baseline_replay_24));
    }
    c.showOptions(b.build(), (view, id) -> {
      if (id == R.id.btn_xgramOwnPhotoReset) {
        c.tdlib().send(new TdApi.SetUserPersonalProfilePhoto(user.id, null), c.tdlib().typedOkHandler());
      } else {
        picker.xgramPickForUser(user.id, id == R.id.btn_xgramOwnPhotoSuggest);
      }
      return true;
    });
  }
}

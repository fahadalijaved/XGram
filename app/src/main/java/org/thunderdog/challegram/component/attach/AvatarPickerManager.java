/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 09/02/2024 at 18:34
 */
package org.thunderdog.challegram.component.attach;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.MediaCollectorDelegate;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.core.Media;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.filegen.PhotoGenerationInfo;
import org.thunderdog.challegram.filegen.SimpleGenerationInfo;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.mediaview.AvatarPickerMode;
import org.thunderdog.challegram.mediaview.MediaViewController;
import org.thunderdog.challegram.navigation.EditHeaderView;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.util.OptionDelegate;

import java.io.File;

import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableData;

public class AvatarPickerManager extends MediaLayoutManager {
  public static final int MODE_PROFILE = 0;
  public static final int MODE_PROFILE_PUBLIC = 1;
  public static final int MODE_CHAT = 2;
  public static final int MODE_NON_CREATED = 3;
  public static final int MODE_COMMUNITY = 4; // XGram: a community's photo

  public AvatarPickerManager (ViewController<?> context) {
    super(context);
  }

  public void showMenuForProfile (@Nullable MediaCollectorDelegate delegate, boolean isPublic) {
    final ViewController.Options.Builder b = new ViewController.Options.Builder();

    final TdApi.User user = tdlib.myUser();
    final TdApi.UserFullInfo userFullInfo = tdlib.myUserFull();

    final long profilePhotoToDelete = isPublic ?
      (userFullInfo != null && userFullInfo.publicPhoto != null ? userFullInfo.publicPhoto.id : 0) :
      (user != null && user.profilePhoto != null ? user.profilePhoto.id : 0);

    if (profilePhotoToDelete != 0 && !isPublic) {
      b.item(new ViewController.OptionItem(R.id.btn_open, Lang.getString(R.string.Open),
        ViewController.OptionColor.NORMAL, R.drawable.baseline_visibility_24));
    }

    b.item(new ViewController.OptionItem(R.id.btn_changePhotoGallery, Lang.getString(isPublic ? R.string.SetPublicPhoto : R.string.SetProfilePhoto),
      ViewController.OptionColor.NORMAL, R.drawable.baseline_image_24));
    if (!isPublic) {
      // XGram: an emoji on a gradient, or a video, as the photo, like official Telegram
      b.item(new ViewController.OptionItem(R.id.btn_xgramEmojiAvatar, Lang.getString(R.string.XgramEmojiAvatar),
        ViewController.OptionColor.NORMAL, R.drawable.baseline_emoticon_outline_24));
      b.item(new ViewController.OptionItem(R.id.btn_xgramVideoAvatar, Lang.getString(R.string.XgramVideoAvatar),
        ViewController.OptionColor.NORMAL, R.drawable.baseline_videocam_24));
    }

    final Runnable deleteRunnable = () -> showDeletePhotoConfirm(() -> deleteProfilePhoto(profilePhotoToDelete));
    if (profilePhotoToDelete != 0 && !isPublic) {
      b.item(new ViewController.OptionItem(R.id.btn_changePhotoDelete, Lang.getString(R.string.Delete),
        ViewController.OptionColor.RED, R.drawable.baseline_delete_24));
    }

    showOptions(b.build(), (itemView, id) -> {
      if (id == R.id.btn_open) {
        MediaViewController.openFromProfile(context, user, delegate);
      } else if (id == R.id.btn_changePhotoGallery) {
        openMediaView(AvatarPickerMode.PROFILE, f -> onProfilePhotoReceived(f, isPublic),
          profilePhotoToDelete != 0 ? Lang.getString(isPublic ? R.string.RemovePublicPhoto : R.string.RemoveProfilePhoto) : null,
          ColorId.textNegative, deleteRunnable);
      } else if (id == R.id.btn_changePhotoDelete) {
        deleteRunnable.run();
      } else if (id == R.id.btn_xgramEmojiAvatar) {
        com.fahadali.xgram.compose.XgramEmojiAvatar.start(context);
      } else if (id == R.id.btn_xgramVideoAvatar) {
        com.fahadali.xgram.compose.XgramVideoAvatar.start(context);
      }
      return true;
    });
  }

  public void showMenuForChat (TdApi.Chat chat, MediaCollectorDelegate delegate, boolean allowOpenPhoto) {
    if (chat == null) {
      return;
    }

    final boolean isBot = tdlib.canEditBotChat(chat.id);
    final boolean isChannel = tdlib.isChannel(chat.id);
    ViewController.Options.Builder b = new ViewController.Options.Builder();

    if (chat.photo != null && allowOpenPhoto) {
      b.item(new ViewController.OptionItem(R.id.btn_open, Lang.getString(R.string.Open),
        ViewController.OptionColor.NORMAL, R.drawable.baseline_visibility_24));
    }

    b.item(new ViewController.OptionItem(R.id.btn_changePhotoGallery, Lang.getString(isBot ? R.string.SetBotPhoto : isChannel ? R.string.SetChannelPhoto : R.string.SetGroupPhoto),
      ViewController.OptionColor.NORMAL, R.drawable.baseline_image_24));

    final boolean canDelete = chat.photo != null;
    showOptions(b.build(), (itemView, id) -> {
      if (id == R.id.btn_open) {
        if (chat.photo != null && !TD.isFileEmpty(chat.photo.small)) {
          MediaViewController.openFromChat(context, chat, delegate);
        }
      } else if (id == R.id.btn_changePhotoGallery) {
        @AvatarPickerMode int mode = isBot ? AvatarPickerMode.BOT : isChannel ? AvatarPickerMode.CHANNEL : AvatarPickerMode.GROUP;
        openMediaView(mode, f -> onChatPhotoReceived(f, chat.id),
          canDelete ? Lang.getString(isBot ? R.string.RemoveBotPhoto : isChannel ? R.string.RemoveChannelPhoto : R.string.RemoveGroupPhoto) : null, ColorId.textNegative, () -> showDeletePhotoConfirm(() -> setChatPhoto(chat.id, null)));
      }
      return true;
    });
  }

  public void showMenuForNonCreatedChat (EditHeaderView headerView, boolean isChannel) {
    ViewController.Options.Builder b = new ViewController.Options.Builder();

    b.item(new ViewController.OptionItem(R.id.btn_changePhotoGallery, Lang.getString(isChannel ? R.string.SetChannelPhoto : R.string.SetGroupPhoto),
      ViewController.OptionColor.NORMAL, R.drawable.baseline_image_24));

    final boolean canDelete = headerView.getImageFile() != null;
    showOptions(b.build(), (itemView, id) -> {
      if (id == R.id.btn_changePhotoGallery) {
        openMediaView(isChannel ? AvatarPickerMode.CHANNEL : AvatarPickerMode.GROUP, headerView::setPhoto,
          canDelete ? Lang.getString(isChannel ? R.string.RemoveChannelPhoto : R.string.RemoveGroupPhoto) : null, ColorId.textNegative, () -> showDeletePhotoConfirm(() -> headerView.setPhoto(null)));
      }
      return true;
    });
  }

  /** XGram: a photo for a contact that only the user sees, or one the contact is asked to use (XgramContactNote). */
  public void xgramPickForUser (long userId, boolean isSuggestion) {
    openMediaView(AvatarPickerMode.PROFILE, file -> Media.instance().post(() -> {
      final TdApi.InputFileGenerated inputFile = PhotoGenerationInfo.newFile(file);
      UI.post(() -> {
        UI.showToast(R.string.UploadingPhotoWait, Toast.LENGTH_SHORT);
        final TdApi.InputChatPhoto photo = new TdApi.InputChatPhotoStatic(inputFile);
        if (isSuggestion) {
          tdlib.send(new TdApi.SuggestUserProfilePhoto(userId, photo), (ok, error) -> {
            if (error != null) {
              UI.showError(error);
            } else {
              UI.showToast(R.string.XgramOwnPhotoSuggested, Toast.LENGTH_SHORT);
            }
          });
        } else {
          tdlib.send(new TdApi.SetUserPersonalProfilePhoto(userId, photo), tdlib.typedOkHandler());
        }
      });
    }), null, 0, null);
  }

  // XGram: a community has no chat, so its photo is picked by community id
  public void xgramShowMenuForCommunity (long communityId, boolean hasPhoto) {
    openMediaView(AvatarPickerMode.GROUP, f -> xgramOnCommunityPhotoReceived(f, communityId),
      hasPhoto ? Lang.getString(R.string.DeletePhoto) : null, ColorId.textNegative, () -> showDeletePhotoConfirm(() -> xgramSetCommunityPhoto(communityId, null)));
  }

  private void xgramOnCommunityPhotoReceived (ImageGalleryFile file, long communityId) {
    Media.instance().post(() -> {
      final TdApi.InputFileGenerated inputFile = PhotoGenerationInfo.newFile(file);
      UI.post(() -> xgramSetCommunityPhoto(communityId, inputFile));
    });
  }

  private void xgramSetCommunityPhoto (long communityId, @Nullable TdApi.InputFileGenerated inputFile) {
    if (inputFile != null) {
      UI.showToast(R.string.UploadingPhotoWait, Toast.LENGTH_SHORT);
    }
    TdApi.InputChatPhoto photo = inputFile != null ? new TdApi.InputChatPhotoStatic(inputFile) : null;
    tdlib.send(new TdApi.SetCommunityPhoto(communityId, photo), tdlib.typedOkHandler());
  }

  private void showDeletePhotoConfirm (Runnable onConfirm) {
    context.showConfirm(Lang.getString(R.string.RemovePhotoConfirm), Lang.getString(R.string.Delete), R.drawable.baseline_delete_24, ViewController.OptionColor.RED, () -> {
      onConfirm.run();
      if (currentMediaLayout != null) {
        currentMediaLayout.hide(false);
      }
    });
  }

  private void showOptions (ViewController.Options options, OptionDelegate delegate) {
    if (options.items.length == 1 && options.items[0].id == R.id.btn_changePhotoGallery) {
      delegate.onOptionItemPressed(null, R.id.btn_changePhotoGallery);
      return;
    }

    context.showOptions(options, delegate);
  }


  /* Picker */

  private void openMediaView (@AvatarPickerMode int avatarPickerMode, RunnableData<ImageGalleryFile> callback, String customButtonText, @ColorId int customButtonColorId, Runnable customButtonCallback) {
    waitPermissionsForOpen(hasMedia -> {
      final MediaLayout mediaLayout = new MediaLayout(context) {
        @Override
        public int getCameraButtonOffset () {
          return StringUtils.isEmpty(customButtonText) ? 0 : com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? Screen.dp(64f) : super.getCameraButtonOffset(); // XGram: its own bar's height
        }
      };
      mediaLayout.setAvatarPickerMode(avatarPickerMode);
      mediaLayout.init(MediaLayout.MODE_AVATAR_PICKER, null);
      mediaLayout.setCallback(singleMediaCallback(callback));
      if (!hasMedia) {
        mediaLayout.setNoMediaAccess();
      }


      if (!StringUtils.isEmpty(customButtonText) && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        // XGram M3E: "Remove photo" is a sentence-case filled tonal button in errorContainer, centred on the sheet
        // color (no full-width uppercase bar)
        android.widget.FrameLayout bar = new android.widget.FrameLayout(context.context());
        // the sheet's color; with Frosted bars on the photos that scroll under it shine through
        com.fahadali.xgram.appearance.XgramExpressive.MorphDrawable barColor = new com.fahadali.xgram.appearance.XgramExpressive.MorphDrawable(0, com.fahadali.xgram.appearance.XgramExpressive.CORNER_NONE, com.fahadali.xgram.appearance.XgramExpressive.CORNER_NONE);
        barColor.setColorRole(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_LOW);
        barColor.setFrostedOverPage(bar);
        me.vkryl.android.ViewUtils.setBackground(bar, barColor);
        context.addThemeInvalidateListener(bar);
        com.fahadali.xgram.appearance.XgramM3Sheets.FilledButton button = new com.fahadali.xgram.appearance.XgramM3Sheets.FilledButton(context.context(),
          com.fahadali.xgram.appearance.XgramExpressive.ERROR_CONTAINER, com.fahadali.xgram.appearance.XgramExpressive.ON_ERROR_CONTAINER);
        button.setText(customButtonText);
        button.setOnClickListener(v -> customButtonCallback.run());
        bar.addView(button, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(com.fahadali.xgram.appearance.XgramM3Sheets.BUTTON_HEIGHT), Gravity.CENTER));
        mediaLayout.setCustomBottomBar(bar);
        bar.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(64f), Gravity.BOTTOM));
      } else if (!StringUtils.isEmpty(customButtonText)) {
        TextView button = Views.newTextView(context.context(), 16, Theme.getColor(customButtonColorId), Gravity.CENTER, Views.TEXT_FLAG_BOLD | Views.TEXT_FLAG_HORIZONTAL_PADDING);
        context.addThemeTextColorListener(button, customButtonColorId);

        button.setText(Lang.uppercase(customButtonText));
        button.setOnClickListener(v -> customButtonCallback.run());

        RippleSupport.setSimpleWhiteBackground(button, context);
        Views.setClickable(button);

        mediaLayout.setCustomBottomBar(button);
        button.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(55f), Gravity.BOTTOM));
      }

      openingMediaLayout = true;
      mediaLayout.preload(() -> {
        if (context.isFocused() && !context.isDestroyed()) {
          mediaLayout.show();
        }
        openingMediaLayout = false;
      }, 300L);

      currentMediaLayout = mediaLayout;
    });
  }


  /* Callbacks */    // FIXME: video and webp file checks

  private void onProfilePhotoReceived (ImageGalleryFile file, boolean isPublic) {
    Media.instance().post(() -> {
      final TdApi.InputFileGenerated inputFile = PhotoGenerationInfo.newFile(file);
      UI.post(() -> setProfilePhoto(inputFile, isPublic));
    });
  }

  private void onChatPhotoReceived (ImageGalleryFile file, long chatId) {
    Media.instance().post(() -> {
      final TdApi.InputFileGenerated inputFile = PhotoGenerationInfo.newFile(file);
      UI.post(() -> setChatPhoto(chatId, inputFile));
    });
  }


  /* Activity Result */   // TODO: show editor

  public boolean handleActivityResult (int requestCode, int resultCode, Intent data, int mode, @Nullable TdApi.Chat chat, @Nullable EditHeaderView headerView) {
    return handleActivityResult(requestCode, resultCode, data, mode, chat, headerView, 0); // XGram: no community
  }

  // XGram: communityId is used by MODE_COMMUNITY only
  public boolean handleActivityResult (int requestCode, int resultCode, Intent data, int mode, @Nullable TdApi.Chat chat, @Nullable EditHeaderView headerView, long communityId) {
    if (resultCode != Activity.RESULT_OK) {
      return false;
    }

    if (requestCode == Intents.ACTIVITY_RESULT_IMAGE_CAPTURE) {
      File image = Intents.takeLastOutputMedia();
      if (image != null) {
        U.addToGallery(image);
        handleActivitySetPhoto(image.getPath(), mode, chat, headerView, communityId); // XGram
      }
      return true;
    } else if (requestCode == Intents.ACTIVITY_RESULT_GALLERY) {
      if (data == null) {
        UI.showToast("Error", Toast.LENGTH_SHORT);
        return false;
      }

      final Uri image = data.getData();
      if (image != null) {
        String imagePath = U.resolveSharedFilePath(image);
        if (imagePath != null) {
          if (imagePath.endsWith(".webp")) {
            UI.showToast("Webp is not supported for profile photos", Toast.LENGTH_LONG);
            return false;
          }
          handleActivitySetPhoto(imagePath, mode, chat, headerView, communityId); // XGram
        }
      }
      return true;
    }
    return false;
  }

  private void handleActivitySetPhoto (String path, int mode, @Nullable TdApi.Chat chat, @Nullable EditHeaderView headerView, long communityId) { // XGram: communityId
    if (mode == MODE_COMMUNITY) { // XGram
      if (communityId != 0) {
        xgramSetCommunityPhoto(communityId, new TdApi.InputFileGenerated(path, SimpleGenerationInfo.makeConversion(path), 0));
      }
    } else if (mode == MODE_PROFILE || mode == MODE_PROFILE_PUBLIC) {
      setProfilePhoto(new TdApi.InputFileGenerated(path, SimpleGenerationInfo.makeConversion(path), 0), mode == MODE_PROFILE_PUBLIC);
    } else if (mode == MODE_CHAT && chat != null) {
      setChatPhoto(chat.id, new TdApi.InputFileGenerated(path, SimpleGenerationInfo.makeConversion(path), 0));
    } else if (mode == MODE_NON_CREATED && headerView != null) {
      U.toGalleryFile(new File(path), false, headerView::setPhoto);
    }
  }


  /* Setters */

  private void setProfilePhoto (TdApi.InputFileGenerated inputFile, boolean isPublic) {
    UI.showToast(R.string.UploadingPhotoWait, Toast.LENGTH_SHORT);
    tdlib.client().send(new TdApi.SetProfilePhoto(new TdApi.InputChatPhotoStatic(inputFile), isPublic), tdlib.profilePhotoHandler());
  }

  private void deleteProfilePhoto (long profilePhotoId) {
    tdlib.send(new TdApi.DeleteProfilePhoto(profilePhotoId), tdlib.typedOkHandler());
  }

  private void setChatPhoto (long chatId, @Nullable TdApi.InputFileGenerated inputFile) {
    if (inputFile != null) {
      UI.showToast(R.string.UploadingPhotoWait, Toast.LENGTH_SHORT);
    }
    TdApi.InputChatPhoto chatPhoto = inputFile != null ? new TdApi.InputChatPhotoStatic(inputFile) : null;
    TdApi.Function<TdApi.Ok> function;
    if (tdlib.canEditBotChat(chatId)) {
      function = new TdApi.SetBotProfilePhoto(tdlib.chatUserId(chatId), chatPhoto);
    } else {
      function = new TdApi.SetChatPhoto(chatId, chatPhoto);
    }
    tdlib.send(function, tdlib.typedOkHandler());
  }
}

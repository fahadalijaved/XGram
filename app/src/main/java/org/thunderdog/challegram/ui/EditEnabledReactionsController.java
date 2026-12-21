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
 */
package org.thunderdog.challegram.ui;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewParent;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.attach.GridSpacingItemDecoration;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.component.base.TogglerView;
import org.thunderdog.challegram.component.sticker.StickerSmallView;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.data.TGReaction;
import org.thunderdog.challegram.navigation.ReactionsOverlayView;
import org.thunderdog.challegram.telegram.ChatListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.widget.CheckBoxView;
import org.thunderdog.challegram.widget.ReactionCheckboxSettingsView;
import org.thunderdog.challegram.widget.SliderWrapView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.Td;
import tgx.td.TdConstants;

public class EditEnabledReactionsController extends EditBaseController<EditEnabledReactionsController.Args> implements View.OnClickListener, StickerSmallView.StickerMovementCallback, ChatListener {

  public static final int TYPE_ENABLED_REACTIONS = 0;
  public static final int TYPE_QUICK_REACTION = 1;
  /** XGram: Double tap reaction (Messages > Gestures): one choice, the account's default reaction (TdApi.SetDefaultReactionType). */
  public static final int TYPE_XGRAM_DOUBLE_TAP = 2;

  public static class Args {
    public TdApi.Chat chat;
    public int type;

    public Args (TdApi.Chat chat, int type) {
      this.chat = chat;
      this.type = type;
    }
  }

  private SettingsAdapter adapter;
  private TdApi.Chat chat;
  private int type;

  private TdApi.ChatAvailableReactions availableReactions;
  private final Set<String> enabledReactions = new HashSet<>();
  private final List<String> quickReactions = new ArrayList<>();
  // XGram: Double tap reaction: the account's default reaction as picked here, and the custom emoji of the installed
  // sets (Premium only), keys as TD.makeReactionKey
  private TdApi.ReactionType xgramDefaultReaction;
  private final List<String> xgramCustomEmoji = new ArrayList<>();
  private static final int XGRAM_CUSTOM_EMOJI_LIMIT = 200; // GetCustomEmojiStickers takes up to 200 at once

  public EditEnabledReactionsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  private boolean reactionsFetched;

  @Override
  public boolean needAsynchronousAnimation () {
    return !reactionsFetched;
  }

  @Override
  public long getAsynchronousAnimationTimeout (boolean fastAnimation) {
    return 500l;
  }

  @Override
  public void setArguments (EditEnabledReactionsController.Args args) {
    super.setArguments(args);
    this.chat = args.chat;
    this.type = args.type;
  }

  @Override
  public int getId () {
    return R.id.controller_enabledReactions;
  }

  private void updateAvailableReactions (@NonNull TdApi.ChatAvailableReactions availableReactions) {
    this.availableReactions = availableReactions;
    this.enabledReactions.clear();
    switch (availableReactions.getConstructor()) {
      case TdApi.ChatAvailableReactionsAll.CONSTRUCTOR:
        break;
      case TdApi.ChatAvailableReactionsSome.CONSTRUCTOR: {
        TdApi.ChatAvailableReactionsSome some = (TdApi.ChatAvailableReactionsSome) availableReactions;
        for (TdApi.ReactionType reactionType : some.reactions) {
          this.enabledReactions.add(TD.makeReactionKey(reactionType));
        }
        break;
      }
      default: {
        Td.assertChatAvailableReactions_21c76ded();
        throw Td.unsupported(availableReactions);
      }
    }
  }

  @Override
  protected void onCreateView (Context context, FrameLayoutFix contentView, RecyclerView recyclerView) {
    switch (type) {
      case TYPE_ENABLED_REACTIONS: {
        updateAvailableReactions(chat.availableReactions);
        break;
      }
      case TYPE_QUICK_REACTION: {
        String[] quickReactions = Settings.instance().getQuickReactions(tdlib);
        this.quickReactions.addAll(Arrays.asList(quickReactions));
        break;
      }
      case TYPE_XGRAM_DOUBLE_TAP: {
        xgramDefaultReaction = com.fahadali.xgram.chats.XgramDoubleTapReaction.current(tdlib); // XGram
        break;
      }
    }

    adapter = new SettingsAdapter(this) {
      @Override
      protected void setSliderValues (ListItem item, SliderWrapView view) {
        super.setSliderValues(item, view);
        view.setShowOnlyValue(item.getId() == R.id.reactions_limit);
      }

      @Override
      protected void onSliderValueChanged (ListItem item, SliderWrapView view, int value, int oldValue) {
        if (item.getId() == R.id.reactions_limit) {
          int maxReactionCount = value + 1;
          switch (availableReactions.getConstructor()) {
            case TdApi.ChatAvailableReactionsAll.CONSTRUCTOR: {
              ((TdApi.ChatAvailableReactionsAll) availableReactions).maxReactionCount = maxReactionCount;
              break;
            }
            case TdApi.ChatAvailableReactionsSome.CONSTRUCTOR: {
              ((TdApi.ChatAvailableReactionsSome) availableReactions).maxReactionCount = maxReactionCount;
              break;
            }
            default: {
              Td.assertChatAvailableReactions_21c76ded();
              throw Td.unsupported(availableReactions);
            }
          }
        }
      }

      @Override
      protected void setValuedSetting (ListItem item, SettingView v, boolean isUpdate) {
        v.setDrawModifier(item.getDrawModifier());
        int viewId = v.getId();
        if (viewId == R.id.reactions_enabled) {
          CheckBoxView view = v.findCheckBox();
          if (view != null) {
            int enabledCount = availableReactions == null ? 0 : availableReactions.getConstructor() == TdApi.ChatAvailableReactionsSome.CONSTRUCTOR ? ((TdApi.ChatAvailableReactionsSome) availableReactions).reactions.length : Integer.MAX_VALUE;
            if (enabledCount == 0) {
              v.setName(R.string.ReactionsDisabled);
              view.setChecked(false, isUpdate);
            } else if (enabledCount == Integer.MAX_VALUE) {
              v.setName(Lang.getMarkdownString(EditEnabledReactionsController.this, R.string.ReactionsEnabledAll));
              view.setChecked(true, isUpdate);
            } else {
              v.setName(Lang.pluralBold(R.string.ReactionsEnabled, enabledCount));
              view.setChecked(true, isUpdate);
            }
            view.setPartially(enabledCount != 0 && enabledCount != Integer.MAX_VALUE, isUpdate);
          }
        } else if (viewId == R.id.btn_quick_reaction_enabled) {
          TogglerView view = v.getToggler();
          if (view != null) {
            view.setRadioEnabled(!quickReactions.isEmpty(), isUpdate);
          }
        }
      }

      @Override
      protected void setReaction (ListItem item, int position, ReactionCheckboxSettingsView userView, boolean isUpdate) {
        final String reactionKey = String.valueOf(item.getString());
        final TdApi.ReactionType reactionType = TD.toReactionType(reactionKey);
        final TGReaction reactionsObj = tdlib.getReaction(reactionType);
        userView.getStickerSmallView().setStickerMovementCallback(EditEnabledReactionsController.this);
        userView.getStickerSmallView().setTag(reactionsObj);
        if (reactionsObj != null) {
          userView.setReaction(reactionsObj);
          if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
            userView.xgramSetLocked(needPremiumRestriction() && reactionsObj.isPremium()); // XGram M3E r6: the lock badge
          }
          if (type == TYPE_ENABLED_REACTIONS) {
            if (availableReactions == null) {
              userView.setChecked(false, isUpdate);
            } else {
              switch (availableReactions.getConstructor()) {
                case TdApi.ChatAvailableReactionsAll.CONSTRUCTOR: {
                  userView.setChecked(true, isUpdate);
                  break;
                }
                case TdApi.ChatAvailableReactionsSome.CONSTRUCTOR: {
                  userView.setChecked(enabledReactions.contains(reactionKey), isUpdate);
                  break;
                }
                default: {
                  Td.assertChatAvailableReactions_21c76ded();
                  throw Td.unsupported(availableReactions);
                }
              }
            }
          } else if (type == TYPE_QUICK_REACTION) {
            int index = quickReactions.indexOf(reactionKey);
            userView.setNumber(index >= 0 ? index + 1 : index, isUpdate);
          } else if (type == TYPE_XGRAM_DOUBLE_TAP) {
            userView.setChecked(reactionKey.equals(TD.makeReactionKey(xgramDefaultReaction)), isUpdate); // XGram: one choice
          }
        }
      }

      @Override
      public void onBindViewHolder (SettingHolder holder, int position) {
        super.onBindViewHolder(holder, position);
        if (holder.getItemViewType() == ListItem.TYPE_HEADER_WITH_ACTION) {
          ImageView imageView = (ImageView) ((FrameLayoutFix) holder.itemView).getChildAt(1);
          imageView.setColorFilter(Theme.getColor(ColorId.text));
          holder.itemView.setOnClickListener((v) -> {
            imageView.performClick();
          });
        }
      }
    };

    GridLayoutManager manager = new GridLayoutManager(context, 4);
    manager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
      @Override
      public int getSpanSize (int position) {
        int type = adapter.getItemViewType(position);
        return (type == ListItem.TYPE_REACTION_CHECKBOX) ? 1 : 4;
      }
    });

    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      recyclerView.addItemDecoration(new XgramReactionGrid(adapter, manager.getSpanSizeLookup())); // XGram M3E r6
    } else {
    GridSpacingItemDecoration decoration = new GridSpacingItemDecoration(4, Screen.dp(3f), true, true, true);
    decoration.setNeedDraw(true, ListItem.TYPE_REACTION_CHECKBOX);
    decoration.setDrawColorId(ColorId.filling);
    decoration.setSpanSizeLookup(manager.getSpanSizeLookup());
    recyclerView.addItemDecoration(decoration);
    }
    recyclerView.setItemAnimator(null);
    recyclerView.setLayoutManager(manager);
    recyclerView.setAdapter(adapter);
    addThemeInvalidateListener(recyclerView);
    recyclerView.setOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrolled (@NonNull RecyclerView recyclerView, int dx, int dy) {
        context().reactionsOverlayManager().addOffset(0, -dy);
      }
    });

    context().reactionsOverlayManager();

    tdlib.ensureEmojiReactionsAvailable(emojiReactionsFetched -> {
      Runnable after = () -> {
        this.reactionsFetched = true;
        buildCells();
        executeScheduledAnimation();
      };
      if (type == TYPE_ENABLED_REACTIONS) {
        tdlib.ensureReactionsAvailable(chat.availableReactions, customReactionsFetched ->
          executeOnUiThreadOptional(after)
        );
      } else if (type == TYPE_XGRAM_DOUBLE_TAP) {
        xgramLoadCustomEmoji(after); // XGram: Premium's custom emoji, and a custom emoji default reaction
      } else {
        executeOnUiThreadOptional(after);
      }
    });
  }

  private ListItem toggleItem, limitItem;

  private List<ListItem> limitItems () {
    int currentValue = getMaxNumberOfReactionsPerPost();
    String[] sliderItems = new String[TdConstants.MAX_NUMBER_OF_REACTIONS_PER_POST];
    int index = sliderItems.length - 1;
    for (int i = 0; i < sliderItems.length; i++) {
      sliderItems[i] = Lang.plural(R.string.xReactionsLimit, i + 1);
      if (currentValue == i + 1) {
        index = i;
      }
    }
    boolean isChannel = tdlib.isChannelChat(chat);
    return Arrays.asList(
      new ListItem(ListItem.TYPE_HEADER, 0, 0, isChannel ? R.string.ReactionsLimitChannel : R.string.ReactionsLimitChat),
      new ListItem(ListItem.TYPE_SHADOW_TOP),
      limitItem = new ListItem(ListItem.TYPE_SLIDER, R.id.reactions_limit).setSliderInfo(sliderItems, index),
      new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
      new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, isChannel ? R.string.ReactionsLimitChannelDesc : R.string.ReactionsLimitChatDesc), false)
    );
  }

  private void buildCells () {
    ArrayList<ListItem> items = new ArrayList<>();
    if (type == TYPE_ENABLED_REACTIONS) {
      items.add(toggleItem = new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.reactions_enabled, 0, R.string.ReactionsDisabled, R.id.reactions_enabled, isToggleSelected()));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.ReactionsDisabledDesc), false));
      items.addAll(limitItems());
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    } else if (type == TYPE_QUICK_REACTION) {
      items.add(toggleItem = new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_quick_reaction_enabled, 0, R.string.QuickReactionEnable, isToggleSelected()));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.QuickReactionEnableDesc), false));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    } else if (type == TYPE_XGRAM_DOUBLE_TAP) {
      // XGram: Double tap reaction: the emoji reactions first, a custom emoji default that is not listed below (set with
      // Premium, or in another app) at their start
      items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      final String defaultKey = TD.makeReactionKey(xgramDefaultReaction);
      if (xgramDefaultReaction.getConstructor() == TdApi.ReactionTypeCustomEmoji.CONSTRUCTOR && !xgramCustomEmoji.contains(defaultKey)) {
        TGReaction reaction = tdlib.getReaction(xgramDefaultReaction, false);
        if (reaction != null) {
          items.add(new ListItem(ListItem.TYPE_REACTION_CHECKBOX, R.id.btn_enabledReactionsCheckboxGroup, 0, reaction.key, false));
        }
      }
    }

    if (type == TYPE_ENABLED_REACTIONS && availableReactions.getConstructor() == TdApi.ChatAvailableReactionsSome.CONSTRUCTOR) {
      TdApi.ReactionType[] someReactions = ((TdApi.ChatAvailableReactionsSome) availableReactions).reactions;
      for (TdApi.ReactionType reactionType : someReactions) {
        if (reactionType.getConstructor() == TdApi.ReactionTypeCustomEmoji.CONSTRUCTOR) {
          TGReaction reaction = tdlib.getReaction(reactionType);
          if (reaction != null) {
            items.add(new ListItem(ListItem.TYPE_REACTION_CHECKBOX, R.id.btn_enabledReactionsCheckboxGroup, 0, reaction.key, false));
          }
        }
      }
    }

    Set<String> activeEmojiReactions = tdlib.getActiveEmojiReactions();
    if (activeEmojiReactions != null) {
      for (String activeEmojiReaction : activeEmojiReactions) {
        TGReaction reaction = tdlib.getReaction(new TdApi.ReactionTypeEmoji(activeEmojiReaction));
        if (reaction != null) {
          items.add(new ListItem(ListItem.TYPE_REACTION_CHECKBOX, R.id.btn_enabledReactionsCheckboxGroup, 0, reaction.key, false));
        }
      }
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    if (type == TYPE_XGRAM_DOUBLE_TAP) {
      xgramAddCustomEmoji(items); // XGram: Double tap reaction, what it is, then Premium's custom emoji
    }

    /* TODO: custom reactions
    List<TGReaction> premiumReactions = tdlib.getOnlyPremiumReactions();
    if (!premiumReactions.isEmpty()) {
      if (!needPremiumRestriction()) {
        items.add(new ListItem(ListItem.TYPE_HEADER, R.id.reactions_premium_locked, 0, R.string.PremiumReactions));
      } else {
        items.add(new ListItem(ListItem.TYPE_HEADER_WITH_ACTION, R.id.reactions_premium_locked, R.drawable.baseline_lock_16, R.string.PremiumReactions));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      for (TGReaction reaction : premiumReactions) {
        items.add(new ListItem(ListItem.TYPE_REACTION_CHECKBOX, R.id.btn_enabledReactionsCheckboxGroup, 0, reaction.reaction.reaction, false));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }*/

    adapter.setItems(items, true);
  }

  private boolean needPremiumRestriction () {
    return (type == TYPE_QUICK_REACTION || type == TYPE_XGRAM_DOUBLE_TAP) && !tdlib.hasPremium(); // XGram: Double tap reaction too
  }

  // XGram: Double tap reaction (TYPE_XGRAM_DOUBLE_TAP)

  /**
   * XGram: Double tap reaction: with Premium, the custom emoji of the installed sets (GetStickers with no query) as
   * reactions, a custom emoji default reaction first; without it, only a custom emoji default (set while it had
   * Premium, shown locked). {@code after} runs on the UI thread once they are loaded.
   */
  private void xgramLoadCustomEmoji (Runnable after) {
    final TdApi.ReactionType defaultReaction = xgramDefaultReaction;
    final boolean isCustomDefault = defaultReaction.getConstructor() == TdApi.ReactionTypeCustomEmoji.CONSTRUCTOR;
    if (!tdlib.hasPremium()) {
      if (isCustomDefault) {
        tdlib.ensureReactionsAvailable(new TdApi.ChatAvailableReactionsSome(new TdApi.ReactionType[] {defaultReaction}, 0), loaded -> executeOnUiThreadOptional(after));
      } else {
        executeOnUiThreadOptional(after);
      }
      return;
    }
    tdlib.send(new TdApi.GetStickers(new TdApi.StickerTypeCustomEmoji(), "", XGRAM_CUSTOM_EMOJI_LIMIT, 0), (stickers, error) -> {
      final java.util.LinkedHashSet<String> keys = new java.util.LinkedHashSet<>();
      if (isCustomDefault) {
        keys.add(TD.makeReactionKey(defaultReaction));
      }
      if (stickers != null) {
        for (TdApi.Sticker sticker : stickers.stickers) {
          if (keys.size() >= XGRAM_CUSTOM_EMOJI_LIMIT) {
            break;
          }
          if (sticker.fullType instanceof TdApi.StickerFullTypeCustomEmoji) {
            keys.add(TD.makeReactionKey(new TdApi.ReactionTypeCustomEmoji(((TdApi.StickerFullTypeCustomEmoji) sticker.fullType).customEmojiId)));
          }
        }
      }
      final Runnable done = () -> {
        xgramCustomEmoji.clear();
        xgramCustomEmoji.addAll(keys);
        after.run();
      };
      if (keys.isEmpty()) {
        executeOnUiThreadOptional(done);
      } else {
        tdlib.ensureReactionsAvailable(keys.toArray(new String[0]), loaded -> executeOnUiThreadOptional(done));
      }
    });
  }

  /** XGram: Double tap reaction: the note on what it is, then the custom emoji (Premium) as a grid of their own. */
  private void xgramAddCustomEmoji (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramDoubleTapReactionInfo));
    final List<ListItem> cells = new ArrayList<>();
    for (String key : xgramCustomEmoji) {
      TGReaction reaction = tdlib.getReaction(TD.toReactionType(key), false);
      if (reaction != null) {
        cells.add(new ListItem(ListItem.TYPE_REACTION_CHECKBOX, R.id.btn_enabledReactionsCheckboxGroup, 0, reaction.key, false));
      }
    }
    if (!cells.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramDoubleTapReactionCustomEmoji));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.addAll(cells);
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
  }

  private void showPremiumLockTooltip (View v) {
    context().tooltipManager().builder(v).show(tdlib, Lang.getMarkdownString(this, R.string.PremiumReactionsLocked));
  }

  private void showQuickReactionsLimit (View v) {
    context().tooltipManager().builder(v).show(tdlib, Lang.getString(R.string.QuickReactionsLimit));
  }

  @Override
  protected void onTranslationChanged (float newTranslationX) {
    context().reactionsOverlayManager().setControllerTranslationX((int) newTranslationX);
  }

  private TdApi.ChatAvailableReactions buildAvailableReactions () {
    TdApi.ReactionType[] availableReactions = new TdApi.ReactionType[enabledReactions.size()];
    int index = 0;
    for (String enabledReaction : enabledReactions) {
      availableReactions[index] = TD.toReactionType(enabledReaction);
      index++;
    }
    return new TdApi.ChatAvailableReactionsSome(availableReactions, getMaxNumberOfReactionsPerPost());
  }

  private boolean isToggleSelected () {
    switch (type) {
      case TYPE_ENABLED_REACTIONS:
        return !enabledReactions.isEmpty() || availableReactions.getConstructor() == TdApi.ChatAvailableReactionsAll.CONSTRUCTOR;
      case TYPE_QUICK_REACTION:
        return !quickReactions.isEmpty();
    }
    return false;
  }

  private int getMaxNumberOfReactionsPerPost () {
    if (type == TYPE_ENABLED_REACTIONS) {
      switch (availableReactions.getConstructor()) {
        case TdApi.ChatAvailableReactionsAll.CONSTRUCTOR:
          return ((TdApi.ChatAvailableReactionsAll) availableReactions).maxReactionCount;
        case TdApi.ChatAvailableReactionsSome.CONSTRUCTOR:
          return ((TdApi.ChatAvailableReactionsSome) availableReactions).maxReactionCount;
        default:
          Td.assertChatAvailableReactions_21c76ded();
          throw Td.unsupported(availableReactions);
      }
    }
    throw new IllegalStateException();
  }

  @Override
  public void onClick (View v) {
    final int viewId = v.getId();

    if (viewId == R.id.reactions_premium_locked && needPremiumRestriction()) {
      showPremiumLockTooltip(v);
    }

    if (viewId == R.id.reactions_enabled) {
      enabledReactions.clear();
      switch (availableReactions.getConstructor()) {
        case TdApi.ChatAvailableReactionsAll.CONSTRUCTOR: {
          // Disable all reactions
          availableReactions = new TdApi.ChatAvailableReactionsSome(new TdApi.ReactionType[0], ((TdApi.ChatAvailableReactionsAll) availableReactions).maxReactionCount);
          break;
        }
        case TdApi.ChatAvailableReactionsSome.CONSTRUCTOR: {
          // Enable all reactions
          availableReactions = new TdApi.ChatAvailableReactionsAll(((TdApi.ChatAvailableReactionsSome) availableReactions).maxReactionCount);
          break;
        }
        default: {
          Td.assertChatAvailableReactions_21c76ded();
          throw Td.unsupported(availableReactions);
        }
      }

      toggleItem.setSelected(isToggleSelected());
      adapter.updateAllValuedSettingsById(R.id.btn_enabledReactionsCheckboxGroup);
      adapter.updateValuedSettingById(R.id.reactions_enabled);
    }

    if (viewId == R.id.btn_quick_reaction_enabled) {
      if (quickReactions.isEmpty()) {
        quickReactions.add(tdlib.defaultEmojiReaction());
      } else {
        quickReactions.clear();
      }
      toggleItem.setSelected(isToggleSelected());
      updateQuickReactionsSettings();
      adapter.updateAllValuedSettingsById(R.id.btn_enabledReactionsCheckboxGroup);
      adapter.updateValuedSettingById(R.id.btn_quick_reaction_enabled);
    }

    if (v instanceof ReactionCheckboxSettingsView) {
      ReactionCheckboxSettingsView reactionView = (ReactionCheckboxSettingsView) v;
      TGStickerObj sticker = reactionView.getSticker();
      TdApi.ReactionType reactionType = sticker != null ? sticker.getReactionType() : null;
      TGReaction tgReaction = tdlib.getReaction(reactionType);
      if (tgReaction != null) {
        boolean checked = false;
        switch (type) {
          case TYPE_ENABLED_REACTIONS: {
            switch (availableReactions.getConstructor()) {
              case TdApi.ChatAvailableReactionsAll.CONSTRUCTOR: {
                enabledReactions.clear();
                for (ListItem item : adapter.getItems()) {
                  if (item.getId() == R.id.btn_enabledReactionsCheckboxGroup) {
                    String reactionKey = item.getString().toString();
                    if (!tgReaction.key.equals(reactionKey)) {
                      enabledReactions.add(reactionKey);
                    }
                  }
                }
                break;
              }
              case TdApi.ChatAvailableReactionsSome.CONSTRUCTOR: {
                if (!enabledReactions.remove(tgReaction.key)) {
                  checked = true;
                  enabledReactions.add(tgReaction.key);
                }
                break;
              }
              default: {
                Td.assertChatAvailableReactions_21c76ded();
                throw Td.unsupported(availableReactions);
              }
            }
            availableReactions = buildAvailableReactions();

            toggleItem.setSelected(isToggleSelected());
            adapter.updateAllValuedSettingsById(R.id.btn_enabledReactionsCheckboxGroup);
            adapter.updateValuedSettingById(R.id.reactions_enabled);
            break;
          }
          case TYPE_QUICK_REACTION: {
            if (!quickReactions.remove(tgReaction.key)) {
              if (!needPremiumRestriction()|| !tgReaction.isPremium()) {
                if (quickReactions.size() < 4) {
                  checked = true;
                  quickReactions.add(tgReaction.key);
                } else {
                  showQuickReactionsLimit(v);
                }
              } else {
                showPremiumLockTooltip(v);
              }
            }
            updateQuickReactionsSettings();

            toggleItem.setSelected(isToggleSelected());

            adapter.updateAllValuedSettingsById(R.id.btn_enabledReactionsCheckboxGroup);
            adapter.updateValuedSettingById(R.id.btn_quick_reaction_enabled);
            break;
          }
          case TYPE_XGRAM_DOUBLE_TAP: {
            // XGram: Double tap reaction, one choice: it becomes the account's default reaction at once (and back, if
            // Telegram refuses it)
            if (needPremiumRestriction() && tgReaction.isPremium()) {
              showPremiumLockTooltip(v);
            } else if (!Td.equalsTo(xgramDefaultReaction, tgReaction.type)) {
              final TdApi.ReactionType previous = xgramDefaultReaction;
              final TdApi.ReactionType picked = tgReaction.type;
              xgramDefaultReaction = picked;
              checked = true;
              // XGram: and the first quick reaction (Quick reactions in swipes), the same choice
              final String pickedKey = TD.makeReactionKey(picked);
              final ArrayList<String> quick = new ArrayList<>();
              quick.add(pickedKey);
              for (String key : Settings.instance().getQuickReactions(tdlib)) {
                if (!pickedKey.equals(key)) {
                  quick.add(key);
                }
              }
              while (quick.size() > 4) { // the quick reactions' limit
                quick.remove(quick.size() - 1);
              }
              Settings.instance().setQuickReactions(quick.toArray(new String[0]));
              tdlib.xgramSetDefaultReactionType(picked, isSet -> {
                if (!isSet && !isDestroyed() && Td.equalsTo(xgramDefaultReaction, picked)) {
                  xgramDefaultReaction = previous;
                  adapter.updateAllValuedSettingsById(R.id.btn_enabledReactionsCheckboxGroup);
                }
              });
              adapter.updateAllValuedSettingsById(R.id.btn_enabledReactionsCheckboxGroup);
            }
            break;
          }
        }

        if (checked) {
          RunnableData<TGStickerObj> act = (overlaySticker) -> {
            int[] positionCords = new int[2];
            v.getLocationOnScreen(positionCords);
            positionCords[0] += v.getMeasuredWidth() / 2;
            positionCords[1] += Screen.dp(40);
            context().reactionsOverlayManager().addOverlay(new ReactionsOverlayView.ReactionInfo(context().reactionsOverlayManager())
              .setSticker(overlaySticker, true)
              .setUseDefaultSprayAnimation(overlaySticker.isCustomReaction())
              .setPosition(new Rect(
              positionCords[0] - Screen.dp(50),
              positionCords[1] - Screen.dp(50),
              positionCords[0] + Screen.dp(50),
              positionCords[1] + Screen.dp(50)
            )));
          };
          TGStickerObj overlaySticker = tgReaction.newAroundAnimationSicker();
          if (overlaySticker != null && !Config.TEST_GENERIC_REACTION_EFFECTS) {
            act.runWithData(overlaySticker);
          } else {
            tdlib.pickRandomGenericOverlaySticker(genericOverlayEffectSticker -> {
              if (genericOverlayEffectSticker != null) {
                TGStickerObj stickerObj = new TGStickerObj(tdlib, genericOverlayEffectSticker, null, genericOverlayEffectSticker.fullType)
                  .setReactionType(tgReaction.type);
                executeOnUiThreadOptional(() ->
                  act.runWithData(stickerObj)
                );
              }
            });
          }
        }
      }
    }
  }

  private void updateEnabledReactions () {
    tdlib.send(new TdApi.SetChatAvailableReactions(chat.id, availableReactions), tdlib.typedOkHandler());
  }

  private void checkEnabledReactions (TdApi.ChatAvailableReactions availableReactions) {
    updateAvailableReactions(availableReactions);
    adapter.updateAllValuedSettingsById(R.id.btn_enabledReactionsCheckboxGroup);
    adapter.updateValuedSettingById(R.id.reactions_enabled);
  }

  @Override
  public CharSequence getName () {
    if (type == TYPE_ENABLED_REACTIONS)
      return Lang.getString(R.string.Reactions);
    else if (type == TYPE_XGRAM_DOUBLE_TAP)
      return Lang.getString(R.string.XgramDoubleTapReaction); // XGram
    else
      return Lang.getString(R.string.QuickReaction);
  }

  @Override
  protected int getRecyclerBackgroundColorId () {
    return ColorId.background;
  }

  @Override
  public void onChatAvailableReactionsUpdated (long chatId, TdApi.ChatAvailableReactions availableReactions) {
    tdlib.ui().post(() -> {
      if (chat.id == chatId) {
        checkEnabledReactions(availableReactions);
      }
    });
  }


  @Override
  public void onFocus () {
    super.onFocus();
    if (chat != null) {
      subscribeToUpdates(chat.id);
    }
  }

  @Override
  public void onBlur () {
    super.onBlur();
    if (chat != null && type == TYPE_ENABLED_REACTIONS) {
      updateEnabledReactions();
      unsubscribeFromUpdates(chat.id);
    }
  }

  public void subscribeToUpdates (long chatId) {
    tdlib.listeners().subscribeToChatUpdates(chatId, this);
  }

  public void unsubscribeFromUpdates (long chatId) {
    tdlib.listeners().unsubscribeFromChatUpdates(chatId, this);
  }

  private void updateQuickReactionsSettings () {
    final String[] previous = Settings.instance().getQuickReactions(tdlib);
    Settings.instance().setQuickReactions(quickReactions.toArray(new String[0]));
    // XGram: Quick reaction and Double tap reaction are one choice: the first quick reaction becomes the account's
    // default reaction, which a double tap sends (it went on sending ❤️ with 👍 picked here)
    if (!quickReactions.isEmpty() && (previous == null || previous.length == 0 || !quickReactions.get(0).equals(previous[0]))) {
      tdlib.xgramSetDefaultReactionType(TD.toReactionType(quickReactions.get(0)), null);
    }
  }

  // StickerView Callback


  @Override
  public TGReaction getReactionForPreview (StickerSmallView v) {
    Object tag = v.getTag();
    if (tag instanceof TGReaction) {
      return (TGReaction) tag;
    }
    return null;
  }

  @Override
  public boolean onStickerClick (StickerSmallView view, View clickView, TGStickerObj sticker, boolean isMenuClick, TdApi.MessageSendOptions sendOptions) {
    onClick(((View) view.getParent()));
    return false;
  }

  @Override
  public long getStickerOutputChatId () {
    return 0;
  }

  @Override
  public void setStickerPressed (StickerSmallView view, TGStickerObj sticker, boolean isPressed) {
  }

  @Override
  public boolean canFindChildViewUnder (StickerSmallView view, int recyclerX, int recyclerY) {
    return false;
  }

  @Override
  public boolean needsLongDelay (StickerSmallView view) {
    return false;
  }


  @Override
  public boolean needShowButtons () {
    return false;
  }

  @Override
  public StickerSmallView getStickerViewUnder (StickerSmallView v, int x, int y) {
    View view = recyclerView.findChildViewUnder(x, y);
    if (view instanceof ReactionCheckboxSettingsView) {
      return ((ReactionCheckboxSettingsView) view).getStickerSmallView();
    }
    return null;
  }

  @Override
  public int getStickerViewLeft (StickerSmallView v) {
    ViewParent parent = v.getParent();
    if (parent instanceof View) {
      return ((View) parent).getLeft();
    }
    return -1;
  }

  @Override
  public int getStickerViewTop (StickerSmallView v) {
    ViewParent parent = v.getParent();
    if (parent instanceof View) {
      return ((View) parent).getTop();
    }
    return -1;
  }

  @Override
  public int getStickersListTop () {
    return Views.getLocationInWindow(recyclerView)[1];
  }

  @Override
  public int getViewportHeight () {
    return -1;
  }

  /**
   * XGram M3E r6: the reaction grid as one surfaceBright group with 16dp corners, 16dp from the list's sides with 8dp
   * inside it, its four columns of tiles 4dp apart (each tile is the cell's own background, see
   * ReactionCheckboxSettingsView). The offsets are given on top of the shared list decoration's (16dp sides and the
   * 2dp row gap), which it takes back for these cells. Nothing is allocated while drawing.
   */
  private static final class XgramReactionGrid extends RecyclerView.ItemDecoration {
    private static final int SPAN_COUNT = 4;
    private static final float PANEL_PADDING = 8f, TILE_GAP = 2f;

    private final SettingsAdapter adapter;
    private final GridLayoutManager.SpanSizeLookup lookup;
    private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.RectF rect = new android.graphics.RectF();

    XgramReactionGrid (SettingsAdapter adapter, GridLayoutManager.SpanSizeLookup lookup) {
      this.adapter = adapter;
      this.lookup = lookup;
    }

    private boolean isCell (int position) {
      return position >= 0 && position < adapter.getItemCount() && adapter.getItemViewType(position) == ListItem.TYPE_REACTION_CHECKBOX;
    }

    @Override
    public void getItemOffsets (@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
      outRect.set(0, 0, 0, 0);
      final int position = parent.getChildAdapterPosition(view);
      if (!isCell(position)) {
        return;
      }
      final boolean shared = com.fahadali.xgram.appearance.XgramExpressive.hasListDecoration(parent);
      final int sharedSide = shared ? Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.LIST_INSET) : 0;
      final int sharedTop = shared && position > 0 && com.fahadali.xgram.appearance.XgramExpressive.isRowType(adapter.getItemViewType(position - 1)) ? Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.LIST_GAP) : 0;

      final int width = parent.getWidth() > 0 ? parent.getWidth() : parent.getMeasuredWidth();
      final int available = width - parent.getPaddingLeft() - parent.getPaddingRight();
      if (available <= 0) {
        return;
      }
      final boolean rtl = parent.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
      final int span = lookup.getSpanIndex(position, SPAN_COUNT);
      final int column = rtl ? SPAN_COUNT - 1 - span : span;
      final float contentStart = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.LIST_INSET + PANEL_PADDING);
      final float cellWidth = (available - contentStart * 2f) / SPAN_COUNT;
      final float spanWidth = available / (float) SPAN_COUNT;
      final float gap = Screen.dp(TILE_GAP);
      final float left = contentStart + column * cellWidth + gap - column * spanWidth;
      final float right = (column + 1) * spanWidth - (contentStart + (column + 1) * cellWidth - gap);

      // the first and the last row get the panel's own padding above and below
      final int firstCell = firstCellOf(position);
      final boolean firstRow = position - firstCell < SPAN_COUNT;
      final boolean lastRow = isLastRow(position, firstCell);
      outRect.left = Math.round(left) - sharedSide;
      outRect.right = Math.round(right) - sharedSide;
      outRect.top = Math.round(gap + (firstRow ? Screen.dp(PANEL_PADDING) : 0)) - sharedTop;
      outRect.bottom = Math.round(gap + (lastRow ? Screen.dp(PANEL_PADDING) : 0));
    }

    private int firstCellOf (int position) {
      int first = position;
      while (isCell(first - 1)) {
        first--;
      }
      return first;
    }

    private boolean isLastRow (int position, int firstCell) {
      int last = position;
      while (isCell(last + 1)) {
        last++;
      }
      return (position - firstCell) / SPAN_COUNT == (last - firstCell) / SPAN_COUNT;
    }

    @Override
    public void onDraw (@NonNull android.graphics.Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
      // One panel per run of cells: a page can have two grids with rows between them (Double tap reaction: the emoji
      // reactions, then a note, a header and the custom emoji). Children are in adapter order.
      float top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
      int minPosition = Integer.MAX_VALUE, maxPosition = -1;
      final int childCount = parent.getChildCount();
      for (int i = 0; i < childCount; i++) {
        View child = parent.getChildAt(i);
        int position = parent.getChildAdapterPosition(child);
        if (!isCell(position)) {
          if (maxPosition != -1 && position != RecyclerView.NO_POSITION) {
            drawPanel(c, parent, top, bottom, minPosition, maxPosition);
            top = Float.MAX_VALUE;
            bottom = -Float.MAX_VALUE;
            minPosition = Integer.MAX_VALUE;
            maxPosition = -1;
          }
          continue;
        }
        final float ty = child.getTranslationY();
        top = Math.min(top, child.getTop() + ty);
        bottom = Math.max(bottom, child.getBottom() + ty);
        minPosition = Math.min(minPosition, position);
        maxPosition = Math.max(maxPosition, position);
      }
      if (maxPosition != -1) {
        drawPanel(c, parent, top, bottom, minPosition, maxPosition);
      }
    }

    private void drawPanel (android.graphics.Canvas c, RecyclerView parent, float top, float bottom, int minPosition, int maxPosition) {
      final float corner = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_L);
      final float padding = Screen.dp(PANEL_PADDING) + Screen.dp(TILE_GAP);
      // a group running past the list's top or bottom keeps its corners off screen
      top = isCell(minPosition - 1) ? -corner : top - padding;
      bottom = isCell(maxPosition + 1) ? parent.getHeight() + corner : bottom + padding;
      final float inset = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.LIST_INSET);
      rect.set(parent.getPaddingLeft() + inset, top, parent.getWidth() - parent.getPaddingRight() - inset, bottom);
      paint.setColor(com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_BRIGHT));
      c.drawRoundRect(rect, corner, corner, paint);
    }
  }
}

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
 * File created on 27/07/2017
 */
package org.thunderdog.challegram.ui;

import android.content.Context;
import android.view.View;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.dialogs.SearchManager;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.TelegramViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;

import me.vkryl.android.widget.FrameLayoutFix;

public class HashtagController extends TelegramViewController<String> {
  public HashtagController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  /** XGram: public posts with the hashtag, from any public chat, instead of the user's chats. */
  private boolean xgramPublicPosts;

  public HashtagController xgramSetPublicPosts (boolean publicPosts) {
    this.xgramPublicPosts = publicPosts;
    return this;
  }

  /** XGram: posts from public channels with the query's words (Telegram's post search), not only hashtags. */
  private boolean xgramPostSearch;

  public static HashtagController xgramCreatePostSearch (Context context, Tdlib tdlib, String query) {
    HashtagController c = new HashtagController(context, tdlib);
    c.xgramPostSearch = true;
    c.setArguments(query);
    return c;
  }

  /** XGram: the hashtag's page: the user's chats and public posts, as two tabs. */
  public static org.thunderdog.challegram.navigation.ViewController<?> xgramCreate (Context context, Tdlib tdlib, String hashtag) {
    HashtagController own = new HashtagController(context, tdlib);
    own.setArguments(hashtag);
    HashtagController publicPosts = new HashtagController(context, tdlib).xgramSetPublicPosts(true);
    publicPosts.setArguments(hashtag);
    org.thunderdog.challegram.navigation.ViewController<?>[] pages = {own, publicPosts};
    return new SimpleViewPagerController(context, tdlib, pages, new String[] {
      org.thunderdog.challegram.core.Lang.getString(R.string.XgramHashtagYourChats),
      org.thunderdog.challegram.core.Lang.getString(R.string.XgramHashtagPublicPosts)
    }, true) {
      @Override
      public void onFocus () {
        super.onFocus();
        for (int i = 0; i < pages.length; i++) {
          org.thunderdog.challegram.navigation.ViewController<?> page = getCachedControllerForPosition(i);
          if (page != null) {
            page.onFocus();
          }
        }
      }

      @Override
      public void onBlur () {
        super.onBlur();
        for (int i = 0; i < pages.length; i++) {
          org.thunderdog.challegram.navigation.ViewController<?> page = getCachedControllerForPosition(i);
          if (page != null) {
            page.onBlur();
          }
        }
      }
    };
  }

  @Override
  protected int getChatMessagesSearchTitle () {
    return xgramPublicPosts || xgramPostSearch ? R.string.XgramHashtagPublicPosts : super.getChatMessagesSearchTitle();
  }

  @Override
  public int getId () {
    return R.id.controller_hashtag;
  }

  @Override
  public CharSequence getName () {
    return getArgumentsStrict();
  }

  @Override
  protected int getHeaderColorId () {
    return ColorId.filling;
  }

  @Override
  protected int getHeaderIconColorId () {
    return ColorId.headerLightIcon;
  }

  @Override
  protected int getHeaderTextColorId () {
    return ColorId.text;
  }

  @Override
  protected String getChatSearchInitialQuery () {
    return getArgumentsStrict();
  }

  @Override
  protected int getBackButton () {
    return BackHeaderButton.TYPE_BACK;
  }

  @Override
  protected int getChatSearchFlags () {
    return SearchManager.FLAG_NEED_MESSAGES | SearchManager.FLAG_NO_CHATS | (xgramPublicPosts ? SearchManager.FLAG_PUBLIC_TAG : 0) | (xgramPostSearch ? SearchManager.FLAG_PUBLIC_POSTS : 0);
  }

  @Override
  protected View onCreateView (Context context) {
    FrameLayoutFix wrapView = new FrameLayoutFix(context);
    wrapView.addView(generateChatSearchView(null));
    return wrapView;
  }

  @Override
  public View getViewForApplyingOffsets () {
    return getChatSearchView();
  }
}

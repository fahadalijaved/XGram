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
package com.fahadali.xgram.appearance;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.unsorted.AppContext;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Telegram X's bundled English names things In Title Case. With Expressive design the names in the list below read as
 * Material's: "Copy Version" is "Copy version", in menus, sheets, buttons and pages alike (Lang asks here for every bundled
 * string). Translations aren't touched, and sentences, theme names and people's names aren't in the list. Any thread.
 */
public final class XgramSentenceCase {
  private XgramSentenceCase () { }

  /** Words that keep their capital. All capitals (GIF, QR) stay as they are anyway. */
  private static final Set<String> KEEP = new HashSet<>(Arrays.asList(
    "Telegram", "X", "XGram", "English", "Android", "Google", "Play", "WebView", "Fragment", "Markdown", "Premium", "Stars", "Star", "YouTube", "Bluetooth", "Material", "Dolby", "Wi", "Fi"
  ));

  /** English texts XGram changed (where a setting is now): the ones on Telegram's servers still name Telegram X's own place. */
  private static final Set<Integer> REWORDED = new HashSet<>(Arrays.asList(
    R.string.DisableAutoNightModeDesc, R.string.ThemeInstallHint, R.string.ThemeSectionRadios_info, R.string.InternalStorage, R.string.RootDirectory, R.string.SendReminder,
    R.string.EditPrivacyHint, R.string.ArchiveStickerSet, R.string.ArchiveEmojiSet, R.string.SessionTerminateTtl // the last one was cut off
  ));

  private static final int[] NAMES = {
    // Sentences that name something
    R.string.DisableAutoNightMode, R.string.DisableAutoNightModeDesc, R.string.WhoCanSeePhone, R.string.LastSeenTitle,
    R.string.PrivacyLastSeenNobodyExcept, R.string.PrivacyLastSeenContacts, R.string.PrivacyLastSeenContactsExcept,
    R.string.PrivacyLastSeenEverybodyExcept, R.string.MyContactsAndPremium, R.string.SaveXToGallery_one, R.string.SaveXToGallery_other,
    R.string.XPhotoSaved_one, R.string.XPhotoSaved_other, R.string.XVideoSaved_one, R.string.XVideoSaved_other, R.string.SavedXGifToGallery_one,
    R.string.SavedXGifToGallery_other, R.string.SaveXToDownloads_one, R.string.SaveXToDownloads_other, R.string.SaveXToMusic_one,
    R.string.SaveXToMusic_other, R.string.BrushSize, R.string.WrongLayout,
    R.string.EventLogInfoTitle, R.string.AddFolderAndJoinXChats_one, R.string.AddFolderAndJoinXChats_other, R.string.DeleteFolderAndLeaveXChats_one,
    R.string.DeleteFolderAndLeaveXChats_other, R.string.SharingLiveLocationToChats_one, R.string.SharingLiveLocationToChats_other,
    R.string.StopLiveLocationInfo, R.string.StopLiveLocationInfoX, R.string.SecretLinkPreviewAlert, R.string.InstantViewUnsupported,
    R.string.InstantViewUnavailable, R.string.InstantViewError, R.string.InstantViewSectionUnsupported, R.string.EraseDatabaseWarn,
    R.string.EraseDatabaseWarn2, R.string.DataSaverDesc, R.string.CustomHelp, R.string.AutoInstantViewDesc, R.string.LocalDatabaseExcuse,
    R.string.SignOutHint2, R.string.SignOutAltHint2, R.string.ChangePasscodeInfo, R.string.PasscodeRequireForCallsInfo, R.string.PublicPhotoHint,
    R.string.EnabledPasswordText, R.string.LoginPasswordText, R.string.CheckYourVerificationEmail, R.string.AbortPasswordConfirm,
    R.string.AggressiveAntiSpamDesc, R.string.MapPreviewProviderHint, R.string.IncognitoKeyboardInfo, R.string.SecretPasscodeInfo,
    R.string.TransferOwnershipSecurityPasswordNeeded, R.string.ReminderCheckTfaPasswordDescription, R.string.RestorePasswordResetPasswordOk,
    R.string.AutoLockInstantWarn, R.string.GiveawayWinnersSelected, R.string.EnableProxyAlertHint, R.string.ChatSuggestionsDisabled,
    R.string.HideFolderInfo2, R.string.HideArchiveFolderInfo, R.string.ConvertToBroadcastGroupHint, R.string.ConvertToBroadcastGroupAlertText,
    R.string.LocationAlertLiveLocation, R.string.PinTooMuchWarn_one, R.string.PinTooMuchWarn_other, R.string.PasskeysPasscodeInfo,
    // Names
    R.string.AbortPassword, R.string.ActionRead, R.string.ActiveDevices, R.string.AdOpenApp, R.string.AdOpenBot, R.string.AdOpenChannel,
    R.string.AdOpenPost, R.string.AdOpenWebsite, R.string.AddAccount, R.string.AddContact, R.string.AddHttpProxy, R.string.AddMember,
    R.string.AddMtprotoProxy, R.string.AddSocks5Proxy, R.string.AddToFavorites, R.string.AddWebProxy, R.string.AdditionalInviteLinks,
    R.string.AdminRights, R.string.AggressiveAntiSpam, R.string.AllowBotsAndMiniApps, R.string.AllowNotifications, R.string.AlwaysAllow,
    R.string.AlwaysShareWith, R.string.AnimalsAndNature, R.string.AnimatedEmoji, R.string.AnimatedSticker, R.string.AnimatedStickers,
    R.string.AnonymousAdmin, R.string.AppLogs, R.string.AppUpdates, R.string.ApplicationFolder, R.string.ApplicationFolderExternal,
    R.string.ApproveNewMembers, R.string.ArchiveAsFolder, R.string.ArchiveChat, R.string.ArchiveHide, R.string.ArchiveNonContacts,
    R.string.ArchivePin, R.string.ArchiveRead, R.string.ArchiveSettings, R.string.ArchiveTitle, R.string.ArchiveTitleList,
    R.string.AskAQuestion, R.string.AttachAudio, R.string.AttachLiveLocation, R.string.AudioUnknownArtist, R.string.AutoInstantView,
    R.string.AutoNightMode, R.string.AutoNightSystem, R.string.AvatarsInReactions, R.string.BadgeCounter, R.string.BadgeCounterArchive,
    R.string.BadgeCounterMessages, R.string.BadgeCounterMuted, R.string.BanMember, R.string.BatmanTransitions, R.string.BigEmoji,
    R.string.BigReactions, R.string.BlockBot, R.string.BlockedSenders, R.string.BotUsername, R.string.CallAgain, R.string.CallBack,
    R.string.CallBrandingIncoming, R.string.CallMessageIncomingDeclined, R.string.CallMessageOutgoingMissed, R.string.CallOngoingIncoming,
    R.string.CallOngoingOutgoing, R.string.CallProblemAppChannelAction, R.string.CallProblemBackgroundAction, R.string.CallProblemChannelAction,
    R.string.CallProblemOngoingChannelAction, R.string.CallSettingsReset, R.string.Camera, R.string.CameraGrid, R.string.CameraKeepMedia,
    R.string.CameraRatio, R.string.CameraRatioFull, R.string.CameraSettings, R.string.CameraType, R.string.CameraVolume,
    R.string.CancelAccountReset, R.string.CategoryGroup, R.string.CategoryMain, R.string.ChangeEmailPromptButton, R.string.ChangeEmailResend,
    R.string.ChangePasscode, R.string.ChangePassword, R.string.ChangeRecoveryEmail, R.string.ChannelGroupRemove, R.string.ChannelLink,
    R.string.ChannelName, R.string.ChannelPrivate, R.string.ChannelPublic, R.string.ChannelRestrictions, R.string.ChannelShowAuthors,
    R.string.ChannelSignMessages, R.string.ChannelSilentBroadcast, R.string.ChargeForMessages, R.string.ChatBackground,
    R.string.ChatBackgroundApply, R.string.ChatBackgroundPreview, R.string.ChatBackgroundView, R.string.ChatContentPinned,
    R.string.ChatContentProtected, R.string.ChatContentRoundVideo, R.string.ChatContentVoice, R.string.ChatFolderAddChats,
    R.string.ChatFolderChangeIcon, R.string.ChatFolders, R.string.ChatHistory, R.string.ChatLinkRemove, R.string.ChatLinkView,
    R.string.ChatListStyle, R.string.ChatMode, R.string.ChatPermissions,
    R.string.ChatStyleBubbles, R.string.ChatStyleBubblesChannel, R.string.ChatsAndContacts, R.string.ChildAbuse,
    R.string.ClearRecentEmojiAction, R.string.ClearRecentEmojiStatuses, R.string.ClearRecentReactionsAction, R.string.ClearRecentStickers,
    R.string.ClearSavedMessages, R.string.CloudPause, R.string.CloudResume, R.string.ColorRemoveDone, R.string.ColorTheme,
    R.string.ColorTypeHSLA, R.string.ColorTypeRGBA, R.string.ConfirmationCode, R.string.ConvertToBroadcastGroup,
    R.string.ConvertToBroadcastGroupButton, R.string.CopyReportData, R.string.CopyVersion, R.string.CreateANewLink, R.string.CreateAnInviteLink,
    R.string.CreateLink, R.string.CreateNewFolder, R.string.CreatePoll, R.string.CreateQuiz, R.string.CustomVibrations, R.string.DataSaver,
    R.string.DataSettings, R.string.DebugLogFiles, R.string.DebugLogSize, R.string.DebugLogTags, R.string.DebugLogcat, R.string.DebugVerbosity,
    R.string.DeleteAllRevokedLinks, R.string.DeleteAndStop, R.string.DeleteEntry, R.string.DeleteFolder, R.string.DeleteThread,
    R.string.DirectMessages, R.string.DisablePassword, R.string.DiscardAudioMessageTitle, R.string.DiscardVideoMessageTitle,
    R.string.DisconnectWebsiteAction, R.string.DismissAllPinned, R.string.DoubleShort, R.string.DroppedPin, R.string.DynamicEmojiPackOrder,
    R.string.DynamicStickerPackOrder, R.string.EditAdmin, R.string.EditAdminAnonymous, R.string.EditAdminGroupDeleteMessages,
    R.string.EditAdminPostMessages, R.string.EditAdminPublic, R.string.EditAdminRights, R.string.EditAdminTag, R.string.EditBot,
    R.string.EditBotUsername, R.string.EditChannelRestrictions, R.string.EditFolder, R.string.EditFolders, R.string.EditGroup,
    R.string.EditGroupRestrictions, R.string.EditMemberTag, R.string.EditOwnerAnonymous, R.string.EditOwnerPublic, R.string.EditOwnerTag,
    R.string.EditPrivacy, R.string.EditPrivacyAudio, R.string.EditPrivacyCall, R.string.EditPrivacyCallP2P, R.string.EditPrivacyChatInvite,
    R.string.EditPrivacyChatInviteGroup, R.string.EditPrivacyForward, R.string.EditPrivacyFreeMessages, R.string.EditPrivacyGifts,
    R.string.EditPrivacyGlobal, R.string.EditPrivacyPhoneNumber, R.string.EditPrivacyPhoto, R.string.EditPrivacyReadDate,
    R.string.EditPrivacyStatus, R.string.EditPrivacyVoice, R.string.EditUserRestrictions, R.string.EditUsername, R.string.Emoji,
    R.string.EmojiCurrent, R.string.EmojiPacks, R.string.EmojiSets, R.string.EmojiUpdate, R.string.EncryptionKey, R.string.EnterPassword,
    R.string.EraseDatabase, R.string.EventLog, R.string.EventNewContact2, R.string.EventScheduledMessage, R.string.ExcludeChats,
    R.string.Experiment_ForceAltPushService, R.string.Experiment_NoEdgeToEdge, R.string.Experiment_PeerIds, R.string.FileName,
    R.string.FilterByEmoji, R.string.FindingByPhoneNumber, R.string.FolderActionExcludeChats, R.string.FolderActionIncludeChats,
    R.string.FolderExcludedChats, R.string.FolderIncludedChats, R.string.FolderLink, R.string.FoodDrink, R.string.FoundPlaces,
    R.string.GeneratingLink, R.string.GettingLinkInfo, R.string.GifHasBeenSavedToGallery, R.string.GiftFromUnknown, R.string.GiftLinkActivated,
    R.string.GiveawayLearnMore, R.string.GiveawayPrizes, R.string.GiveawayUnclaimedPrize, R.string.GiveawayWinnersSelectionDateHeader,
    R.string.GlobalSearch, R.string.GroupChannelUnlink, R.string.GroupInfo, R.string.GroupLink, R.string.GroupPrivate, R.string.GroupPublic,
    R.string.GroupRestrictions, R.string.GroupsAndChannels, R.string.GroupsInCommon, R.string.HideAllChats, R.string.HideFolder,
    R.string.HideMembers, R.string.HideReadTime, R.string.HideSecret, R.string.HoldToPreview, R.string.HttpProxy, R.string.Icons,
    R.string.IconsCurrent, R.string.IconsUpdate, R.string.IllegalDrugs, R.string.InAppUpdates, R.string.InChannels, R.string.InChatSound,
    R.string.InGroups, R.string.InPrivateChats, R.string.IncludeChats, R.string.IncludeDismissed, R.string.IncognitoKeyboard,
    R.string.IncomingCall, R.string.InlineBot, R.string.InstallGooglePlayServices, R.string.InstantView, R.string.InvalidLocalisation,
    R.string.InviteContacts, R.string.InviteFriends, R.string.InviteLink, R.string.InviteLinkActionAccept,
    R.string.InviteLinkActionAcceptChannel, R.string.InviteLinkActionDeclineAction, R.string.InviteLinkActionWrite,
    R.string.InviteLinkAdminApproval, R.string.InviteLinkAdminName, R.string.InviteLinkCopy, R.string.InviteLinkDelete, R.string.InviteLinkEdit,
    R.string.InviteLinkLimitedByUsersItem, R.string.InviteLinkManage, R.string.InviteLinkRequests, R.string.InviteLinks, R.string.JoinChannel,
    R.string.JoinChat, R.string.JunkFiles, R.string.KeepMedia, R.string.LanguageChange, R.string.LanguageDelete, R.string.LanguageInstall,
    R.string.LastSeen, R.string.LaunchApp, R.string.LaunchAppCheckUpdate, R.string.LaunchAppEraseDatabase, R.string.LinkGroupConfirmDone,
    R.string.LinkGroupConfirmOverrideDone, R.string.LinkGroupTitle, R.string.LinkPreview, R.string.LinkedChannel, R.string.LinkedGroup,
    R.string.LiveLocations, R.string.LoadingPlaces, R.string.LocalDatabase, R.string.LocalFolder, R.string.LocalNetworkAppInfo,
    R.string.LocalizationCreateTitle, R.string.LocalizationEdit, R.string.LocalizationEditConfirmDiscard, R.string.LocalizationEditConfirmSave,
    R.string.LocalizationExit, R.string.LocalizationView, R.string.LogFiles, R.string.LoginEmail, R.string.LoopAnimatedStickers,
    R.string.ManageChannel, R.string.ManageGroup, R.string.MapPreviewProvider, R.string.MapPreviewProviderNone, R.string.MarkFolderAsRead,
    R.string.MediaAndFiles, R.string.Mentions, R.string.MenuBirthdateEdit, R.string.MenuBirthdatePrivacy, R.string.MenuBirthdateSet,
    R.string.MessageContentPreview, R.string.MessageLifetime, R.string.MessagePreview, R.string.MessageSeenNobody,
    R.string.MessageSeenNobodyListened, R.string.MessageSeenNobodyPlayed, R.string.MissedCall, R.string.MobileUsage, R.string.MoreLanguages,
    R.string.MtprotoProxy, R.string.MuteNonContacts, R.string.MyContacts, R.string.NearbyPlaces, R.string.NetworkUsage, R.string.NeverAllow,
    R.string.NeverShareWith, R.string.NewChannel, R.string.NewChat, R.string.NewFolder, R.string.NewGroup, R.string.NewMessages,
    R.string.NewNumber, R.string.NewSecretChat, R.string.NewSecretChatWith, R.string.NightMode, R.string.NoFiles, R.string.NoFilter,
    R.string.NoMusic, R.string.NoOtherSessions, R.string.NoPhotos, R.string.NoVideoMessages, R.string.NoVideos, R.string.NoVoiceMessages,
    R.string.NotificationChannelIncomingCallScreen, R.string.NotificationChannelIncomingCalls, R.string.NotificationChannelOngoingCalls,
    R.string.NotificationChannelPlayback, R.string.NotificationImportance, R.string.NotificationLockedTitle,
    R.string.NotificationsUnblockInSystem, R.string.OnMobileNetwork, R.string.OnRoaming, R.string.OpenArchive, R.string.OpenBot,
    R.string.OpenChannel, R.string.OpenChat, R.string.OpenCloudChat, R.string.OpenGroup, R.string.OpenMap, R.string.OpenMessage,
    R.string.OpenProfile, R.string.OpenStickerSet, R.string.OpenSupergroup, R.string.Optimizing, R.string.OtherChats, R.string.OtherDevices,
    R.string.OtherWebSessions, R.string.OutgoingCall, R.string.OutgoingCallBusy, R.string.PasscodeInvalidGesture,
    R.string.PasscodeInvalidPassword, R.string.PasscodeInvalidPattern, R.string.PasscodeItem, R.string.PasscodeRequireForCalls,
    R.string.PasscodeTitle, R.string.PasskeyAdd, R.string.PasskeyCreate, R.string.PasskeyDelete, R.string.PasskeyNoProvider,
    R.string.PasswordRecovery, R.string.PasteCustomEmoji, R.string.PersonalDetails, R.string.PhoneCall, R.string.PhoneNumber,
    R.string.PhoneNumberChange, R.string.PhotoHasBeenSavedToGallery, R.string.PinnedMessages, R.string.PlaceSearchError, R.string.PlayListAdd,
    R.string.PlayListHighlight, R.string.PlayListPlayNext, R.string.PlayListRestore, R.string.PlayListReverse, R.string.PollAnonymous,
    R.string.PollDiscard, R.string.PollQuestionEmpty, R.string.PollResults, R.string.PollResultsTitle, R.string.PollSettingAdding,
    R.string.PollSettingCountries, R.string.PollSettingDuration, R.string.PollSettingHideResults, R.string.PollSettingMembers,
    R.string.PollSettingMultiple, R.string.PollSettingQuiz, R.string.PollSettingRevoting, R.string.PollSettingShowVoters,
    R.string.PollSettingShuffle, R.string.PrimaryInviteLink, R.string.PrimaryInviteLinkMenu, R.string.Prioritize, R.string.Privacy,
    R.string.PrivacyAudioTitle, R.string.PrivacyCallsP2PTitle2, R.string.PrivacyDeleteCloudDrafts, R.string.PrivacyForwardLinkTitle,
    R.string.PrivacyGiftsTitle, R.string.PrivacyLastSeenEverybody, R.string.PrivacyLastSeenNobody, R.string.PrivacyMessagePreview,
    R.string.PrivacyPaymentsClear, R.string.PrivacyPhotoTitle, R.string.PrivacyPolicy, R.string.PrivacySettings,
    R.string.PrivacyVoiceVideoTitle, R.string.PrivateChat, R.string.PrivateChats, R.string.PrivateChatsMentions,
    R.string.ProxyCheckAutomaticallyConfirm, R.string.ProxyNone, R.string.ProxySaveForLater, R.string.PsaForward, R.string.PsaForwardCovid,
    R.string.PublicPhoto, R.string.PublicPhotoNoSet, R.string.PushServices, R.string.QuickReaction, R.string.QuickReactionEnable,
    R.string.QuizAnonymous, R.string.QuizDiscard, R.string.QuizResults, R.string.QuizResultsTitle, R.string.RecentStickers,
    R.string.RecommendedFolders, R.string.ReduceMotion, R.string.ReminderActionChangePhoneNumber, R.string.ReminderActionLearnMore,
    R.string.ReminderActionVerifyPassword, R.string.ReminderAddPasskeyHide, R.string.ReminderCheckTfaPasswordHide,
    R.string.ReminderSetBirthdateHide, R.string.ReminderSetLoginEmailHide, R.string.RemoveBotPhoto, R.string.RemoveChannelPhoto,
    R.string.RemoveFolder, R.string.RemoveFromFavorites, R.string.RemoveGroupPhoto, R.string.RemoveLanguage, R.string.RemoveMessageFee,
    R.string.RemoveProfilePhoto, R.string.RemovePublicPhoto, R.string.RepeatNotifications, R.string.ReplaceImage, R.string.ReplaceVideo,
    R.string.ReportAd, R.string.ReportFalsePositive, R.string.RequestJoinChannel, R.string.RequestJoinGroup,
    R.string.RequirePasscodeToAnswerDisabled, R.string.ResetNotifications, R.string.RestrictBotsAndMiniApps, R.string.RestrictSaving,
    R.string.RestrictedContent, R.string.RetractVote, R.string.RevokeLink, R.string.RevokedInviteLinks, R.string.RightAddNewAdmins,
    R.string.RightBanUsers, R.string.RightChangeChannelInfo, R.string.RightChangeGroupInfo, R.string.RightEditMessages,
    R.string.RightInviteViaLink, R.string.RightPinMessages, R.string.RightSendAudio, R.string.RightSendDocs, R.string.RightSendMedia,
    R.string.RightSendPhoto, R.string.RightSendVideo, R.string.RightSendVideoNote, R.string.RightSendVoiceNote, R.string.RightStoriesDelete,
    R.string.RightStoriesEdit, R.string.RightStoriesPost, R.string.RightSwipeEdgeAnimation, R.string.RightTags, R.string.RightTagsOwn,
    R.string.RingtoneSystemDefault, R.string.RingtoneTelegramCall, R.string.RoamingUsage, R.string.RtlLayout, R.string.SaveOutgoingPhotos,
    R.string.SaveToDownloads, R.string.SaveToGallery, R.string.SaveToMusic, R.string.SavedMessages, R.string.ScanQRFullTitle,
    R.string.ScheduledMessage, R.string.ScheduledMessages, R.string.ScreenCapture, R.string.SdCard, R.string.SearchPeople,
    R.string.SecretChatId, R.string.SecretChats, R.string.SecretWebPage, R.string.SelectAll, R.string.SelectChat, R.string.SelectChats,
    R.string.SelectEmojiStatus, R.string.SelectMuted, R.string.SelectUnread, R.string.SelfDestructPhoto, R.string.SelfDestructVideo,
    R.string.SelfDestructVideoNote, R.string.SelfDestructVoiceNote, R.string.SendByEnter, R.string.SendCurrentLocation, R.string.SendNow,
    R.string.SensitiveContent, R.string.SessionAttempt, R.string.SessionAttemptDetails, R.string.SessionCalls, R.string.SessionDetails,
    R.string.SessionFirstLogin, R.string.SessionIP, R.string.SessionLastLogin, R.string.SessionSecretChats, R.string.SessionSnapshot,
    R.string.SessionSnapshots, R.string.SessionTerminatesCustomAlertTitle, R.string.SessionsIncompleteTitle, R.string.SessionsTitle,
    R.string.SetAsAdmin, R.string.SetBotPhoto, R.string.SetChannelPhoto, R.string.SetGroupPhoto, R.string.SetProfilePhoto,
    R.string.SetPublicPhoto, R.string.SetRecoveryEmail, R.string.SetUpUsername, R.string.SettingsAndThemes, R.string.ShareBtnBot,
    R.string.ShareBtnLanguage, R.string.ShareBtnLink, R.string.ShareBtnMessage, R.string.ShareBtnPost, R.string.ShareBtnProxy,
    R.string.ShareBtnStickerSet, R.string.ShareCallLogs, R.string.ShareContact, R.string.ShareCustomEmoji, R.string.ShareFolder,
    R.string.ShareLink, R.string.ShareLiveLocation, R.string.ShareNotificationError, R.string.SharePhoneNumber, R.string.SharePhoneNumberAction,
    R.string.ShowInChat, R.string.ShowOtherChats, R.string.ShowPinnedList, R.string.ShowSecret, R.string.SignOutAltChangeNumber,
    R.string.SignOutAltClearCache, R.string.SignOutAltHelp, R.string.SignOutAltPasscode, R.string.SimilarBots, R.string.SimilarChannels,
    R.string.SizeUnit, R.string.SlowMode, R.string.SmileysAndPeople, R.string.Socks5Proxy, R.string.SponsoredInfoAction,
    R.string.StartMessaging, R.string.StatsChartIv, R.string.StatsMessageInfo, R.string.StatsMessagePublishDate,
    R.string.StatsMessageSharesPrivate, R.string.StatsMessageSharesPublic, R.string.StatsMessageSignature, R.string.StatsMessageViewCount,
    R.string.StatsNotifications, R.string.StatsRecentPosts, R.string.StatsShares, R.string.StatsViews, R.string.StickerPacks,
    R.string.StickersAndEmoji, R.string.StopAllLocationSharings, R.string.StopLiveLocation, R.string.StopLiveLocationShort, R.string.StopPoll,
    R.string.StopQuiz, R.string.StopSharingLiveLocation, R.string.StorageUsage, R.string.SuggestAnimatedEmoji, R.string.SuggestContacts,
    R.string.SuggestContactsDone, R.string.SymbolsAndObjects, R.string.SyncContacts, R.string.SyncContactsDelete,
    R.string.SyncContactsDeleteButton, R.string.SyncLearnMore, R.string.SystemNotificationSettings, R.string.TabVideoMessagesLong,
    R.string.TakePhoto, R.string.TakeVideo, R.string.TdlibLogs, R.string.TerminateAllSessions, R.string.TerminateAllWebSessions,
    R.string.TermsOfService, R.string.TestMode, R.string.TextFormatCodeHighlighted, R.string.TextFormatLink, R.string.TextSize,
    R.string.TextSizeReset, R.string.TextSizeScaleDisable, R.string.TextSizeScaleEnable, R.string.ThemeAdvancedEdit, R.string.ThemeCalcTitle,
    R.string.ThemeCategoryIV, R.string.ThemeColorFormat, R.string.ThemeCopy, R.string.ThemeCreate, R.string.ThemeCreateTitle,
    R.string.ThemeEditName, R.string.ThemeEditWallpaper, R.string.ThemeExportAddAuthorTitle, R.string.ThemeRemoveConfirm,
    R.string.ThemeSectionAttach, R.string.ThemeSectionPlayer, R.string.ThemeSettings, R.string.ThemeWallpaper, R.string.ThisDevice,
    R.string.ToolsCopyString, R.string.ToolsOpenOnPlatform, R.string.ToolsShowToast, R.string.TransferOwnershipChannel,
    R.string.TransferOwnershipGroup, R.string.TransferOwnershipPasswordAlert, R.string.TransferOwnershipSecurityAlert, R.string.TravelAndPlaces,
    R.string.Tweaks, R.string.TwoStepVerification, R.string.UnarchiveChat, R.string.UnknownTrack, R.string.UnpinAll, R.string.UseHqRoundVideos,
    R.string.UseInAppBrowser, R.string.UseSystemFonts, R.string.UserRestrictions, R.string.UserRestrictionsEmbedLinks,
    R.string.UserRestrictionsReactToMessages, R.string.UserRestrictionsRead, R.string.UserRestrictionsSend, R.string.UserRestrictionsSendPolls,
    R.string.UserRestrictionsSendStickers, R.string.UsernamesBot, R.string.UsernamesChannel, R.string.UsernamesChat, R.string.UsernamesMy,
    R.string.VideoHasBeenSavedToGallery, R.string.ViewAdminRights, R.string.ViewPackPreview, R.string.ViewPhoto, R.string.ViewPollResults,
    R.string.ViewQuizResults, R.string.ViewRestrictions, R.string.ViewSourceCode, R.string.ViewSourceCodeChanges, R.string.ViewStats,
    R.string.ViewThread, R.string.VoiceCalls, R.string.VoipBranding, R.string.VoipBusy, R.string.VoipInCallBranding,
    R.string.VoipOfflineAirplaneTitle, R.string.VoipUseLessData, R.string.WebProxy, R.string.WebProxyProceed, R.string.WebSessionsTitle,
    R.string.WiFiUsage, R.string.YourEmail, R.string.YourPassword, R.string.YourPhone, R.string.ZoomOut, R.string.passcode_biometrics,
    R.string.passcode_fingerprint, R.string.passcode_passcodeInvisibility, R.string.pickFromGallery, R.string.returnToChannel,
    R.string.returnToGroup, R.string.slideToCancel
  };

  private static final class Names { // made with the first text asked for, then only read
    static final Set<Integer> SET = new HashSet<>(NAMES.length * 2);
    static {
      for (int name : NAMES) {
        SET.add(name);
      }
    }
  }

  /** Whether {@link #of} changes the bundled string of {@code res}. */
  public static boolean applies (@StringRes int res) {
    return XgramExpressive.isEnabled() && Names.SET.contains(res);
  }

  /** {@code text}: the bundled string of {@code res}. */
  @NonNull
  public static String of (@StringRes int res, @NonNull String text) {
    return XgramExpressive.isEnabled() && Names.SET.contains(res) ? lower(text) : text;
  }

  /** {@code text}: what Telegram's servers have for {@code res}, in English often the same as the bundled one. */
  @NonNull
  public static String ofCloud (@StringRes int res, @NonNull String text, @Nullable String packId) {
    if (REWORDED.contains(res) && Lang.getBuiltinLanguagePackId().equals(packId)) {
      return of(res, AppContext.get().getString(res));
    }
    return XgramExpressive.isEnabled() && Names.SET.contains(res) && isBundled(res, text) ? lower(text) : text;
  }

  /** Whether {@code text} (from Lang) is the bundled English of {@code res}, in either case, and not a translation. */
  public static boolean isBundled (@StringRes int res, @NonNull String text) {
    final String bundled = AppContext.get().getString(res);
    return text.equals(bundled) || text.equals(lower(bundled));
  }

  /** "Peer-to-Peer in Calls": "Peer-to-peer in calls". What follows a full stop, a colon, a new line or a ">" starts a sentence. */
  private static String lower (String text) {
    final StringBuilder b = new StringBuilder(text);
    boolean starts = true;
    int i = 0;
    while (i < text.length()) {
      if (!isLetter(text.charAt(i))) {
        final char c = text.charAt(i);
        if (c == '\n' || c == '>' || (c == '.' || c == '!' || c == '?' || c == ':') && i + 1 < text.length() && text.charAt(i + 1) == ' ') {
          starts = true;
        }
        i++;
        continue;
      }
      int end = i;
      while (end < text.length() && isLetter(text.charAt(end))) {
        end++;
      }
      if (!starts && isCapitalized(text, i, end) && !KEEP.contains(text.substring(i, end)) && !startsPath(text, i, end)) {
        b.setCharAt(i, Character.toLowerCase(text.charAt(i)));
      }
      starts = false;
      i = end;
    }
    return b.toString();
  }

  /** The "Settings" of "later in Settings > Appearance". */
  private static boolean startsPath (String text, int start, int end) {
    if (!"Settings".equals(text.substring(start, end))) {
      return false;
    }
    int i = end;
    while (i < text.length() && (text.charAt(i) == ' ' || text.charAt(i) == '\u00a0')) {
      i++;
    }
    return i < text.length() && text.charAt(i) == '>';
  }

  private static boolean isLetter (char c) {
    return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '\'';
  }

  /** "Name", not "ID", "Wi" of a name in {@link #KEEP} or "a". */
  private static boolean isCapitalized (String text, int start, int end) {
    if (text.charAt(end - 1) == '\'') {
      end--; // Authors'
    }
    if (end - start < 2 || text.charAt(start) < 'A' || text.charAt(start) > 'Z') {
      return false;
    }
    for (int i = start + 1; i < end; i++) {
      if (text.charAt(i) < 'a' || text.charAt(i) > 'z') {
        return false;
      }
    }
    return true;
  }
}

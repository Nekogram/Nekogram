package org.telegram.messenger;

import android.content.SharedPreferences;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tlgen.*;
import org.telegram.utils.server.config.AbsentPolicy;
import org.telegram.utils.server.config.ConfigBoolean;
import org.telegram.utils.server.config.ConfigDouble;
import org.telegram.utils.server.config.ConfigFloat;
import org.telegram.utils.server.config.ConfigInt;
import org.telegram.utils.server.config.ConfigLong;
import org.telegram.utils.server.config.ConfigLongSet;
import org.telegram.utils.server.config.ConfigRegistry;
import org.telegram.utils.server.config.ConfigString;
import org.telegram.utils.server.config.ConfigStringSet;
import org.telegram.utils.server.config.ConfigTime;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;

/**
 * The keys of help.getAppConfig, one instance per account. Ranges: commissions are permille (0..1000), amounts and
 * rates can't be negative, limits and lengths are at least 1 (a key used as an array size or a first index is
 * bounded on both sides).
 * <p>
 * New help.getAppConfig keys are added here, not to MessagesController.applyAppConfig: a field built through the
 * key type's builder (org.telegram.utils.server.config), read as config.x.get(). A key that needs an action on
 * change gets a listener; it runs after the config is saved.
 */
public class AppGlobalConfig {
    private final ConfigRegistry registry = new ConfigRegistry();
    private final int account;

    public AppGlobalConfig(int account) {
        this.account = account;
    }

    /** For defaults that differ between the test and the production servers; read when a default is needed. */
    private boolean isTestBackend() {
        return ConnectionsManager.getInstance(account).isTestBackend();
    }

    public final ConfigInt starsPaidMessagesChannelAmountDefault = ConfigInt.builder().name("stars_paid_messages_channel_amount_default").defaultValue(10).range(0, Integer.MAX_VALUE).build(registry);

    public final ConfigInt starsSuggestedPostCommissionPermille = ConfigInt.builder().name("stars_suggested_post_commission_permille").defaultValue(850).range(0, 1000).build(registry);
    public final ConfigInt starsSuggestedPostAmountMin = ConfigInt.builder().name("stars_suggested_post_amount_min").defaultValue(5).range(0, Integer.MAX_VALUE).build(registry);
    public final ConfigInt starsSuggestedPostAmountMax = ConfigInt.builder().name("stars_suggested_post_amount_max").defaultValue(100000).range(0, Integer.MAX_VALUE).build(registry);

    public final ConfigInt tonSuggestedPostCommissionPermille = ConfigInt.builder().name("ton_suggested_post_commission_permille").defaultValue(850).range(0, 1000).build(registry);

    public final ConfigTime starsSuggestedPostAgeMin = ConfigTime.builder().name("stars_suggested_post_age_min").unit(TimeUnit.SECONDS).defaultValue(86400).build(registry);
    public final ConfigTime starsSuggestedPostFutureMin = ConfigTime.builder().name("stars_suggested_post_future_min").unit(TimeUnit.SECONDS).defaultValue(300).build(registry);
    public final ConfigTime starsSuggestedPostFutureMax = ConfigTime.builder().name("stars_suggested_post_future_max").unit(TimeUnit.SECONDS).defaultValue(2678400).build(registry);

    public final ConfigDouble tonUsdRate = ConfigDouble.builder().name("ton_usd_rate").defaultValue(3).range(0, Double.MAX_VALUE).build(registry);

    public final ConfigString starsRatingLearnMoreUrl = ConfigString.builder().name("stars_rating_learnmore_url").defaultValue("https://telegram.org/blog/telegram-stars").build(registry);
    public final ConfigBoolean needAgeVideoVerification = ConfigBoolean.builder().name("need_age_video_verification").build(registry);

    public final ConfigInt starsStarGiftResaleCommissionPermille = ConfigInt.builder().name("stars_stargift_resale_commission_permille").defaultValue(800).range(0, 1000).build(registry);
    public final ConfigInt tonStarGiftResaleCommissionPermille = ConfigInt.builder().name("ton_stargift_resale_commission_permille").defaultValue(800).range(0, 1000).build(registry);
    public final ConfigInt starsStarGiftResaleAmountMin = ConfigInt.builder().name("stars_stargift_resale_amount_min").defaultValue(125).range(0, Integer.MAX_VALUE).build(registry);
    public final ConfigInt starsStarGiftResaleAmountMax = ConfigInt.builder().name("stars_stargift_resale_amount_max").defaultValue(35000).range(0, Integer.MAX_VALUE).build(registry);
    public final ConfigLong tonStarGiftResaleAmountMin = ConfigLong.builder().name("ton_stargift_resale_amount_min").defaultValue(10_000_000L).range(0, Long.MAX_VALUE).build(registry);
    public final ConfigLong tonStarGiftResaleAmountMax = ConfigLong.builder().name("ton_stargift_resale_amount_max").defaultValue(10_000_000_000_000L).range(0, Long.MAX_VALUE).build(registry);

    /** The server sends this one only while it is on, never as false: without the key Fragment lots are off. */
    public final ConfigBoolean stargiftsFragmentResaleEnabled = ConfigBoolean.builder().name("stargifts_fragment_resale_enabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /** Standalone fixed price sale contracts (layer 234): new listings; the catalog lists them with the TON ones. Off while the key is absent. */
    public final ConfigBoolean stargiftsFixedSaleEnabled = ConfigBoolean.builder().name("stargifts_fixed_sale_enabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /**
     * The market's "For Stars" / "For TON" filters: "default" shown and picked when the catalog opens, "visible" shown
     * but not picked, "hidden" not shown. Read through {@link #resaleFilterMode}. A key that didn't come means
     * "default" (the server's rule for these two), so a mode set earlier doesn't outlive its key.
     */
    public final ConfigString stargiftsStarsResale = ConfigString.builder().name("stargifts_stars_resale").defaultValue(RESALE_FILTER_DEFAULT).ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigString stargiftsTonResale = ConfigString.builder().name("stargifts_ton_resale").defaultValue(RESALE_FILTER_DEFAULT).ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    public static final String RESALE_FILTER_DEFAULT = "default";
    public static final String RESALE_FILTER_VISIBLE = "visible";
    public static final String RESALE_FILTER_HIDDEN = "hidden";

    /** {@link #RESALE_FILTER_DEFAULT}, {@link #RESALE_FILTER_VISIBLE} or {@link #RESALE_FILTER_HIDDEN}; an unknown value counts as default. */
    public static String resaleFilterMode(ConfigString key) {
        final String value = key.get();
        return RESALE_FILTER_VISIBLE.equals(value) || RESALE_FILTER_HIDDEN.equals(value) ? value : RESALE_FILTER_DEFAULT;
    }
    /** Whether the Gift Market is in the settings menu; tg://gifts links open it either way. Hidden while the key is absent. */
    public final ConfigBoolean stargiftsMergedResaleEnabled = ConfigBoolean.builder().name("stargifts_merged_resale_enabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /** How many collections the market searches at once (payments.getResaleStarGiftsMerged). */
    public final ConfigInt stargiftsMergedResaleCollectionsLimit = ConfigInt.builder().name("stargifts_merged_resale_collections_limit").defaultValue(5).range(1, Integer.MAX_VALUE).build(registry);
    /**
     * A listing for Stars can be paid with Grams from the built-in wallet (payments.buyStarGiftOnchain on a Stars
     * lot: the payment is credited as Stars that buy the gift). Per user; off while the key is absent.
     */
    public final ConfigBoolean starsResaleTonTopupEnabled = ConfigBoolean.builder().name("stars_resale_ton_topup_enabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean stargiftsCraftMintedFirstSource = ConfigBoolean.builder().name("stargifts_craft_minted_first_source").build(registry);

    /** account.reportSimBindDiagnostics accepts events from this account (scope, official API ID, cohort). Off while the key is absent. */
    public final ConfigBoolean simBindDiagnostics = ConfigBoolean.builder().name("sim_bind_diagnostics").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /** SIM binding UI and on-device checks of this account; enforcement follows the server state, never this flag. */
    public final ConfigBoolean simBindEnabled = ConfigBoolean.builder().name("sim_bind_enabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /** Flow C (native proof) is available. */
    public final ConfigBoolean simBindNative = ConfigBoolean.builder().name("sim_bind_native").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /** Dialing prefixes without "+" whose auth.sendCode needs a SIM snapshot; comes before the login too. */
    public final ConfigStringSet simBindPhonePrefixes = ConfigStringSet.builder().name("sim_bind_phone_prefixes").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /** Seconds between repeated explanatory prompts; an explicit Verify is never limited by it. */
    public final ConfigInt simBindPromptInterval = ConfigInt.builder().name("sim_bind_prompt_interval").defaultValue(86400).range(0, Integer.MAX_VALUE).ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    public final ConfigInt stargiftsCollectionsLimit = ConfigInt.builder().name("stargifts_collections_limit").defaultValue(100).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt stargiftsCollectionGiftsLimit = ConfigInt.builder().name("stargifts_collection_gifts_limit").defaultValue(100).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt storiesAlbumsLimit = ConfigInt.builder().name("stories_albums_limit").defaultValue(100).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt storiesAlbumStoriesLimit = ConfigInt.builder().name("stories_album_stories_limit").defaultValue(100).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigTime messageTypingDraftTtl = ConfigTime.builder().name("message_typing_draft_ttl").unit(TimeUnit.SECONDS).defaultValue(30).build(registry);

    public final ConfigTime groupCallMessageTtl = ConfigTime.builder().name("group_call_message_ttl").unit(TimeUnit.SECONDS).defaultValue(10).build(registry);
    public final ConfigInt groupCallMessageLengthLimit = ConfigInt.builder().name("group_call_message_length_limit").defaultValue(128).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigInt contactNoteLengthLimit = ConfigInt.builder().name("contact_note_length_limit").defaultValue(128).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigInt passkeysAccountPasskeysMax = ConfigInt.builder().name("passkeys_account_passkeys_max").defaultValue(5).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigBoolean settingsDisplayPasskeys = ConfigBoolean.builder().name("settings_display_passkeys").defaultValue(BuildVars.DEBUG_VERSION).build(registry);

    // call audio device module: "java" (default), "opensles" or "auto", see voip.CallAudioDevice
    public final ConfigString callAudioDevice = ConfigString.builder().name("android_call_audio_device").defaultValue("java").build(registry);

    // group call engine: "reference" (default) or "custom" to roll back, see voip.GroupCallEngine
    public final ConfigString groupCallEngine = ConfigString.builder().name("android_group_call_engine").defaultValue("reference").build(registry);

    // Opus DRED in calls, see voip.OpusDred. The loss figure group senders give libopus, as on iOS: false or 0 sends
    // no DRED, true is 25, a number is that percent; absent is 25.
    public final ConfigInt groupCallDredLoss = ConfigInt.builder().name("group_call_dred_loss").defaultValue(25).range(0, 100).acceptBoolean(25).ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    // Kill switch for group listeners: true and they ignore DRED (NetEq's own concealment, as before).
    public final ConfigBoolean groupCallDredReceiveKillswitch = ConfigBoolean.builder().name("android_killswitch_disable_group_call_dred_receive").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    // Kill switch for all of Opus DRED on Android: true and no call gets the weights (1:1 and group calls run exactly as
    // without DRED, sending and receiving) and the weights are not downloaded.
    public final ConfigBoolean callDredKillswitch = ConfigBoolean.builder().name("android_killswitch_disable_call_dred").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    public final ConfigBoolean disableBlurInLightTheme = ConfigBoolean.builder().name("android_disable_blur_in_light_theme").build(registry);
    public final ConfigBoolean disableBlurInDarkTheme = ConfigBoolean.builder().name("android_disable_blur_in_dark_theme").build(registry);

    public final ConfigTime noForwardsRequestExpirePeriod = ConfigTime.builder().name("no_forwards_request_expire_period").unit(TimeUnit.SECONDS).defaultValue(86400).build(registry);
    public final ConfigTime pollClosePeriodMax = ConfigTime.builder().name("poll_close_period_max").unit(TimeUnit.SECONDS).defaultValue(86400 * 30).build(registry);

    public final ConfigString musicSearchUsername = ConfigString.builder().name("music_search_username").build(registry);

    public final ConfigInt pollAnswersMax = ConfigInt.builder().name("poll_answers_max").defaultValue(12).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt pollCountriesMax = ConfigInt.builder().name("poll_countries_max").defaultValue(12).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt pollAnswerLengthMax = ConfigInt.builder().name("poll_answer_length_max").defaultValue(100).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt pollQuestionLengthMax = ConfigInt.builder().name("poll_question_length_max").defaultValue(255).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt pollSolutionLengthMax = ConfigInt.builder().name("poll_solution_length_max").defaultValue(200).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt pollCaptionLengthMax = ConfigInt.builder().name("poll_caption_length_max").defaultValue(300).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigTime pollAnswerDeletePeriod = ConfigTime.builder().name("poll_answer_delete_period").unit(TimeUnit.SECONDS).defaultValue(300).build(registry);

    public final ConfigInt botsCreateLimitDefault = ConfigInt.builder().name("bots_create_limit_default").defaultValue(20).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt botsCreateLimitPremium = ConfigInt.builder().name("bots_create_limit_premium").defaultValue(40).range(1, Integer.MAX_VALUE).build(registry);
    /** 0 is a real value here: no additional usernames. */
    public final ConfigInt botAdditionalUsernamesLimit = ConfigInt.builder().name("bot_additional_usernames_limit").defaultValue(2).range(0, Integer.MAX_VALUE).build(registry);

    public final ConfigString phoneCountryIso2 = ConfigString.builder().name("phone_country_iso2").defaultValue("en").build(registry);

    /** The size of the examples array, whose first item is always filled. */
    public final ConfigInt aicomposeToneExamplesNum = ConfigInt.builder().name("aicompose_tone_examples_num").defaultValue(3).range(1, 10).build(registry);
    public final ConfigInt aicomposeToneTitleLengthMax = ConfigInt.builder().name("aicompose_tone_title_length_max").defaultValue(12).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt aicomposeTonePromptLengthMax = ConfigInt.builder().name("aicompose_tone_prompt_length_max").defaultValue(1024).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt aicomposeToneSavedLimitDefault = ConfigInt.builder().name("aicompose_tone_saved_limit_default").defaultValue(5).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt aicomposeToneSavedLimitPremium = ConfigInt.builder().name("aicompose_tone_saved_limit_premium").defaultValue(20).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigBoolean messagePrimaryEditedDate = ConfigBoolean.builder().name("message_primary_edited_date").build(registry);

    public final ConfigInt richMessageLengthLimit = ConfigInt.builder().name("rich_message_length_limit").defaultValue(32_768).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt richMessageMaxBlocks = ConfigInt.builder().name("rich_message_max_blocks").defaultValue(500).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt richMessageMaxDepth = ConfigInt.builder().name("rich_message_max_depth").defaultValue(16).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt richMessageMaxMedia = ConfigInt.builder().name("rich_message_max_media").defaultValue(50).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt richMessageMaxTableCols = ConfigInt.builder().name("rich_message_max_table_cols").defaultValue(20).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigString richMessagePosting = ConfigString.builder().name("rich_message_posting").defaultValue("premium").build(registry);

    /** On-device speech recognition (dictation, live transcript, live captions, local transcription): "premium" | "enabled" | "disabled". */
    public final ConfigString speechToText = ConfigString.builder().name("speech_to_text").defaultValue("enabled").build(registry);

    /** The News main tab (in place of Contacts, and of the optional Calls tab): "premium" | "enabled" | "disabled". */
    public final ConfigString newsFeed = ConfigString.builder().name("news_feed").defaultValue("premium").build(registry);
    /** Without Premium: For you's posts may be translated automatically. */
    public final ConfigBoolean feedTranslationsModeNoPremium = ConfigBoolean.builder().name("feed_translations_mode_nopremium").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    /** Without Premium: a channel opened from a translated News post goes on translated, the post and those around it. */
    public final ConfigBoolean feedTranslationsNeighborsNoPremium = ConfigBoolean.builder().name("feed_translations_neighbors_nopremium").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    public final ConfigInt communityPeersLimit = ConfigInt.builder().name("community_peers_limit").defaultValue(100).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt communityBotPeersLimit = ConfigInt.builder().name("community_bot_peers_limit").defaultValue(100).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigInt messageLengthLimitDefault = ConfigInt.builder().name("message_length_limit_default").defaultValue(4096).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt messageLengthLimitPremium = ConfigInt.builder().name("message_length_limit_premium").defaultValue(8192).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigInt quickReplyMessagesLimit = ConfigInt.builder().name("quick_reply_messages_limit").defaultValue(20).range(1, Integer.MAX_VALUE).build(registry);
    public final ConfigInt ephemeralWelcomeMessagesMax = ConfigInt.builder().name("ephemeral_welcome_messages_max").defaultValue(5).range(1, Integer.MAX_VALUE).build(registry);

    public final ConfigBoolean starsSpendTopUpInvoiceDisabled = ConfigBoolean.builder().name("stars_spend_topup_invoice_disabled").build(registry);

    public final ConfigStringSet botAllowedSuffixes = ConfigStringSet.builder().name("bot_allowed_suffixes").defaultValue(Collections.singleton("bot")).build(registry);

    /** The built-in wallet: switched off by leaving the key out, so an absent key is the default. */
    public final ConfigBoolean walletAvailable = ConfigBoolean.builder().name("wallet_available").defaultValue(BuildVars.DEBUG_VERSION).ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean walletPaidMessageRecipientMessageAmountCheck = ConfigBoolean.builder().name("wallet_paid_message_recipient_message_amount_check").defaultValue(true).build(registry);
    public final ConfigLong walletTransferMinNanos = ConfigLong.builder().name("wallet_transfer_min_nanos").defaultValue(100_000_000).range(0, Long.MAX_VALUE).build(registry);
    public final ConfigLong walletGaslessMinNanos = ConfigLong.builder().name("wallet_gasless_min_nanos").defaultValue(100_000_000).range(0, Long.MAX_VALUE).build(registry);
    public final ConfigStringSet walletCardBgGifts = ConfigStringSet.builder().name("wallet_card_bg_gifts").build(registry);
    /** Gram staking in the wallet: sent only while the wallet is ready, an absent key hides it. */
    public final ConfigBoolean walletStaking = ConfigBoolean.builder().name("wallet_staking").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    public final ConfigLongSet agentBotIds = ConfigLongSet.builder().name("agent_bot_ids").build(registry);

    // Kill switch for message widgets (messageMediaWidget): true and the client runs no widget code at all
    // (WidgetSandboxSession#disabledByConfig). Kept across restarts; turned back on only by an explicit false.
    public final ConfigBoolean widgetsDisabled = ConfigBoolean.builder().name("widgets_disabled").build(registry);
    // How many isolated processes message widgets run in (WidgetRemoteEngine): 1 puts every widget in one process,
    // more gives each widget its own up to that many (Android 10+, not on low-RAM devices).
    public final ConfigInt widgetsProcesses = ConfigInt.builder().name("widgets_processes").defaultValue(6).range(1, 8).build(registry);

    // Kill switch for the download improvements (FileLoadOperation's download byte budget): true turns them off.
    // Off again when a config comes without the key.
    public final ConfigBoolean downloadImprovementKillswitch = ConfigBoolean.builder().name("android_download_improvement_killswitch").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    // Kill switch for .pkpass previews in chat (PkPassLoader): true and the client neither parses nor draws passes,
    // they are shown as plain documents. Kept across restarts; turned back on only by an explicit false.
    public final ConfigBoolean pkpassPreviewDisabled = ConfigBoolean.builder().name("pkpass_preview_disabled").build(registry);

    // The new round video options (shapes, two cameras). While it is off or the key is absent, rounds are recorded as
    // in secret chats, a circle from one camera, and sent without display_metadata. Received rounds are played with
    // theirs either way.
    public final ConfigBoolean roundVideoEffectsEnabled = ConfigBoolean.builder().name("round_video_effects_enabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    /* Moved from MessagesController.applyAppConfig, saved under the same preference names. Keys reset by its
     * resetAppConfig are RESET_TO_DEFAULT here. */

    public final ConfigLong boostsPerSentGift = ConfigLong.builder().name("boosts_per_sent_gift").defaultValue(3).build(registry);
    public final ConfigLong giveawayBoostsPerPremium = ConfigLong.builder().name("giveaway_boosts_per_premium").defaultValue(4).build(registry);
    public final ConfigLong giveawayPeriodMax = ConfigLong.builder().name("giveaway_period_max").defaultValue(7).build(registry);
    public final ConfigLong giveawayAddPeersMax = ConfigLong.builder().name("giveaway_add_peers_max").defaultValue(10).build(registry);
    public final ConfigLong giveawayCountriesMax = ConfigLong.builder().name("giveaway_countries_max").defaultValue(10).build(registry);
    public final ConfigBoolean giftTextFieldIcon = ConfigBoolean.builder().name("premium_gift_text_field_icon").storageKey("giftTextFieldIcon").build(registry);
    public final ConfigBoolean giftAttachMenuIcon = ConfigBoolean.builder().name("premium_gift_attach_menu_icon").storageKey("giftAttachMenuIcon").build(registry);
    public final ConfigBoolean uploadMarkupVideo = ConfigBoolean.builder().name("upload_markup_video").storageKey("uploadMarkupVideo").defaultValue(true).build(registry);
    public final ConfigString premiumBotUsername = ConfigString.builder().name("premium_bot_username").storageKey("premiumBotUsername").build(registry);
    public final ConfigInt verifyAgeMin = ConfigInt.builder().name("verify_age_min").storageKey("verifyAgeMin").defaultValue(18).build(registry);
    public final ConfigString premiumInvoiceSlug = ConfigString.builder().name("premium_invoice_slug").storageKey("premiumInvoiceSlug").build(registry);
    public final ConfigBoolean filtersEnabled = ConfigBoolean.builder().name("dialog_filters_enabled").storageKey("filtersEnabled").build(registry);
    public final ConfigString youtubePipType = ConfigString.builder().name("youtube_pip").storageKey("youtubePipType").defaultValue("disabled").build(registry);
    public final ConfigBoolean qrLoginCamera = ConfigBoolean.builder().name("qr_login_camera").storageKey("qrLoginCamera").defaultValue(true).build(registry);
    public final ConfigBoolean saveGifsWithStickers = ConfigBoolean.builder().name("save_gifs_with_stickers").storageKey("saveGifsWithStickers").build(registry);
    public final ConfigBoolean autoarchiveAvailable = ConfigBoolean.builder().name("autoarchive_setting_available").storageKey("autoarchiveAvailable").build(registry);
    public final ConfigInt groupCallVideoMaxParticipants = ConfigInt.builder().name("groupcall_video_participants_max").storageKey("groipCallVideoMaxParticipants").defaultValue(30).build(registry);
    public final ConfigInt chatReadMarkSizeThreshold = ConfigInt.builder().name("chat_read_mark_size_threshold").storageKey("chatReadMarkSizeThreshold").defaultValue(100).build(registry);
    public final ConfigInt chatReadMarkExpirePeriod = ConfigInt.builder().name("chat_read_mark_expire_period").storageKey("chatReadMarkExpirePeriod").defaultValue(7 * 86400).build(registry);
    public final ConfigInt pmReadDateExpirePeriod = ConfigInt.builder().name("pm_read_date_expire_period").storageKey("pmReadDateExpirePeriod").defaultValue(7 * 86400).build(registry);
    public final ConfigBoolean suggestStickersApiOnly = ConfigBoolean.builder().name("stickers_emoji_suggest_only_api").storageKey("suggestStickersApiOnly").build(registry);
    public final ConfigInt ringtoneSizeMax = ConfigInt.builder().name("ringtone_size_max").storageKey("ringtoneSizeMax").defaultValue(1024_00).build(registry);
    public final ConfigInt ringtoneDurationMax = ConfigInt.builder().name("ringtone_duration_max").storageKey("ringtoneDurationMax").defaultValue(5).build(registry);
    public final ConfigInt savedGifsLimitDefault = ConfigInt.builder().name("saved_gifs_limit_default").storageKey("savedGifsLimitDefault").defaultValue(200).build(registry);
    public final ConfigInt savedGifsLimitPremium = ConfigInt.builder().name("saved_gifs_limit_premium").storageKey("savedGifsLimitPremium").defaultValue(400).build(registry);
    public final ConfigInt stickersFavedLimitDefault = ConfigInt.builder().name("stickers_faved_limit_default").storageKey("stickersFavedLimitDefault").defaultValue(5).build(registry);
    public final ConfigInt stickersFavedLimitPremium = ConfigInt.builder().name("stickers_faved_limit_premium").storageKey("stickersFavedLimitPremium").defaultValue(200).build(registry);
    public final ConfigInt maxPinnedDialogsCountDefault = ConfigInt.builder().name("pinned_dialogs_count_max_default").storageKey("maxPinnedDialogsCountDefault").defaultValue(5).build(registry);
    public final ConfigInt maxPinnedDialogsCountPremium = ConfigInt.builder().name("pinned_dialogs_count_max_premium").storageKey("maxPinnedDialogsCountPremium").defaultValue(5).build(registry);
    public final ConfigInt dialogFiltersLimitDefault = ConfigInt.builder().name("dialog_filters_limit_default").storageKey("dialogFiltersLimitDefault").defaultValue(10).build(registry);
    public final ConfigInt dialogFiltersLimitPremium = ConfigInt.builder().name("dialog_filters_limit_premium").storageKey("dialogFiltersLimitPremium").defaultValue(20).build(registry);
    public final ConfigInt dialogFiltersChatsLimitDefault = ConfigInt.builder().name("dialog_filters_chats_limit_default").storageKey("dialogFiltersChatsLimitDefault").defaultValue(100).build(registry);
    public final ConfigInt dialogFiltersChatsLimitPremium = ConfigInt.builder().name("dialog_filters_chats_limit_premium").storageKey("dialogFiltersChatsLimitPremium").defaultValue(200).build(registry);
    public final ConfigInt dialogFiltersPinnedLimitDefault = ConfigInt.builder().name("dialog_filters_pinned_limit_default").storageKey("dialogFiltersPinnedLimitDefault").defaultValue(5).build(registry);
    public final ConfigInt dialogFiltersPinnedLimitPremium = ConfigInt.builder().name("dialog_filters_pinned_limit_premium").storageKey("dialogFiltersPinnedLimitPremium").defaultValue(10).build(registry);
    public final ConfigInt publicLinksLimitPremium = ConfigInt.builder().name("channels_public_limit_premium").storageKey("publicLinksLimitPremium").defaultValue(20).build(registry);
    public final ConfigInt captionLengthLimitDefault = ConfigInt.builder().name("caption_length_limit_default").storageKey("captionLengthLimitDefault").defaultValue(1024).build(registry);
    public final ConfigInt captionLengthLimitPremium = ConfigInt.builder().name("caption_length_limit_premium").storageKey("captionLengthLimitPremium").defaultValue(4096).build(registry);
    public final ConfigInt storyCaptionLengthLimitDefault = ConfigInt.builder().name("story_caption_length_limit_default").storageKey("storyCaptionLengthLimit").defaultValue(200).build(registry);
    public final ConfigInt storyCaptionLengthLimitPremium = ConfigInt.builder().name("story_caption_length_limit_premium").storageKey("storyCaptionLengthLimitPremium").defaultValue(2048).build(registry);
    public final ConfigInt aboutLengthLimitDefault = ConfigInt.builder().name("about_length_limit_default").storageKey("aboutLengthLimitDefault").defaultValue(70).build(registry);
    public final ConfigInt aboutLengthLimitPremium = ConfigInt.builder().name("about_length_limit_premium").storageKey("aboutLengthLimitPremium").defaultValue(140).build(registry);
    public final ConfigInt reactionsUserMaxDefault = ConfigInt.builder().name("reactions_user_max_default").storageKey("reactionsUserMaxDefault").defaultValue(1).build(registry);
    public final ConfigInt reactionsUserMaxPremium = ConfigInt.builder().name("reactions_user_max_premium").storageKey("reactionsUserMaxPremium").defaultValue(3).build(registry);
    public final ConfigInt reactionsInChatMax = ConfigInt.builder().name("reactions_in_chat_max").storageKey("reactionsInChatMax").defaultValue(3).build(registry);
    public final ConfigInt forumUpgradeParticipantsMin = ConfigInt.builder().name("forum_upgrade_participants_min").storageKey("forumUpgradeParticipantsMin").defaultValue(200).build(registry);
    public final ConfigInt topicsPinnedLimit = ConfigInt.builder().name("topics_pinned_limit").storageKey("topicsPinnedLimit").defaultValue(3).build(registry);
    public final ConfigInt telegramAntispamGroupSizeMin = ConfigInt.builder().name("telegram_antispam_group_size_min").storageKey("telegramAntispamGroupSizeMin").defaultValue(100).build(registry);
    public final ConfigInt hiddenMembersGroupSizeMin = ConfigInt.builder().name("hidden_members_group_size_min").storageKey("hiddenMembersGroupSizeMin").defaultValue(100).build(registry);
    public final ConfigInt chatlistUpdatePeriod = ConfigInt.builder().name("chatlist_update_period").storageKey("chatlistUpdatePeriod").defaultValue(3600).build(registry);
    public final ConfigInt checkResetLangpack = ConfigInt.builder().name("android_check_reset_langpack").storageKey("checkResetLangpack").build(registry);
    public final ConfigInt chatlistInvitesLimitDefault = ConfigInt.builder().name("chatlist_invites_limit_default").storageKey("chatlistInvitesLimitDefault").defaultValue(3).build(registry);
    public final ConfigInt storyExpiringLimitDefault = ConfigInt.builder().name("story_expiring_limit_default").storageKey("storyExpiringLimitDefault").defaultValue(50).build(registry);
    public final ConfigInt storyExpiringLimitPremium = ConfigInt.builder().name("story_expiring_limit_premium").storageKey("storyExpiringLimitPremium").defaultValue(100).build(registry);
    public final ConfigInt storiesSuggestedReactionsLimitDefault = ConfigInt.builder().name("stories_suggested_reactions_limit_default").storageKey("storiesSuggestedReactionsLimitDefault").defaultValue(1).build(registry);
    public final ConfigInt storiesSuggestedReactionsLimitPremium = ConfigInt.builder().name("stories_suggested_reactions_limit_premium").storageKey("storiesSuggestedReactionsLimitPremium").defaultValue(5).build(registry);
    public final ConfigInt storiesSentWeeklyLimitDefault = ConfigInt.builder().name("stories_sent_weekly_limit_default").storageKey("storiesSentWeeklyLimitDefault").defaultValue(7).build(registry);
    public final ConfigInt storiesSentWeeklyLimitPremium = ConfigInt.builder().name("stories_sent_weekly_limit_premium").storageKey("storiesSentWeeklyLimitPremium").defaultValue(70).build(registry);
    public final ConfigInt storiesSentMonthlyLimitDefault = ConfigInt.builder().name("stories_sent_monthly_limit_default").storageKey("storiesSentMonthlyLimitDefault").defaultValue(30).build(registry);
    public final ConfigInt storiesSentMonthlyLimitPremium = ConfigInt.builder().name("stories_sent_monthly_limit_premium").storageKey("storiesSentMonthlyLimitPremium").defaultValue(300).build(registry);
    public final ConfigInt chatlistJoinedLimitDefault = ConfigInt.builder().name("chatlists_joined_limit_default").storageKey("chatlistJoinedLimitDefault").defaultValue(2).build(registry);
    public final ConfigInt stargiftsMessageLengthMax = ConfigInt.builder().name("stargifts_message_length_max").storageKey("stargiftsMessageLengthMax").defaultValue(255).build(registry);
    public final ConfigBoolean disableBotFullscreenBlur = ConfigBoolean.builder().name("bot_fullscreen_blur_disable").storageKey("disableBotFullscreenBlur").build(registry);
    public final ConfigString tonBlockchainExplorerUrl = ConfigString.builder().name("ton_blockchain_explorer_url").storageKey("tonBlockchainExplorerUrl").defaultValue("https://tonviewer.com/").build(registry);
    public final ConfigLong starsPaidMessageAmountMax = ConfigLong.builder().name("stars_paid_message_amount_max").storageKey("starsPaidMessageAmountMax").defaultValue(10_000L).build(registry);
    public final ConfigInt starsPaidMessageCommissionPermille = ConfigInt.builder().name("stars_paid_message_commission_permille").storageKey("starsPaidMessageCommissionPermille").defaultValue(850).build(registry);
    public final ConfigInt stargiftsPinnedToTopLimit = ConfigInt.builder().name("stargifts_pinned_to_top_limit").storageKey("stargiftsPinnedToTopLimit").defaultValue(6).build(registry);
    public final ConfigBoolean starsPaidMessagesAvailable = ConfigBoolean.builder().name("stars_paid_messages_available").storageKey("starsPaidMessagesAvailable").defaultValue(true).build(registry);
    public final ConfigBoolean enableGiftsInProfile = ConfigBoolean.builder().name("enable_gifts_in_profile").storageKey("enableGiftsInProfile").defaultValue(true).build(registry);
    public final ConfigString storiesEntities = ConfigString.builder().name("stories_entities").storageKey("storiesEntities").defaultValue("premium").build(registry);
    public final ConfigBoolean storiesExportNopublicLink = ConfigBoolean.builder().name("stories_export_nopublic_link").storageKey("storiesExportNopublicLink").build(registry);
    public final ConfigInt quoteLengthMax = ConfigInt.builder().name("quote_length_max").storageKey("quoteLengthMax").defaultValue(1024).build(registry);
    public final ConfigBoolean giveawayGiftsPurchaseAvailable = ConfigBoolean.builder().name("giveaway_gifts_purchase_available").storageKey("giveawayGiftsPurchaseAvailable").build(registry);
    public final ConfigInt transcribeAudioTrialDurationMax = ConfigInt.builder().name("transcribe_audio_trial_duration_max").storageKey("transcribeAudioTrialDurationMax").defaultValue(300).build(registry);
    public final ConfigInt recommendedChannelsLimitDefault = ConfigInt.builder().name("recommended_channels_limit_default").storageKey("recommendedChannelsLimitDefault").defaultValue(10).build(registry);
    public final ConfigInt recommendedChannelsLimitPremium = ConfigInt.builder().name("recommended_channels_limit_premium").storageKey("recommendedChannelsLimitPremium").defaultValue(100).build(registry);
    public final ConfigInt boostsChannelLevelMax = ConfigInt.builder().name("boosts_channel_level_max").storageKey("boostsChannelLevelMax").defaultValue(100).build(registry);
    public final ConfigInt channelRestrictSponsoredLevelMin = ConfigInt.builder().name("channel_restrict_sponsored_level_min").storageKey("channelRestrictSponsoredLevelMin").defaultValue(30).build(registry);
    public final ConfigInt channelAutotranslationLevelMin = ConfigInt.builder().name("channel_autotranslation_level_min").storageKey("channelAutotranslationLevelMin").defaultValue(3).build(registry);
    public final ConfigInt channelBgIconLevelMin = ConfigInt.builder().name("channel_bg_icon_level_min").storageKey("channelBgIconLevelMin").defaultValue(1).build(registry);
    public final ConfigInt channelProfileIconLevelMin = ConfigInt.builder().name("channel_profile_bg_icon_level_min").storageKey("channelProfileIconLevelMin").defaultValue(1).build(registry);
    public final ConfigInt channelEmojiStatusLevelMin = ConfigInt.builder().name("channel_emoji_status_level_min").storageKey("channelEmojiStatusLevelMin").defaultValue(1).build(registry);
    public final ConfigInt groupCustomWallpaperLevelMin = ConfigInt.builder().name("group_custom_wallpaper_level_min").storageKey("groupCustomWallpaperLevelMin").defaultValue(1).build(registry);
    public final ConfigInt groupTranscribeLevelMin = ConfigInt.builder().name("group_transcribe_level_min").storageKey("groupTranscribeLevelMin").defaultValue(1).build(registry);
    public final ConfigInt quickRepliesLimit = ConfigInt.builder().name("quick_replies_limit").storageKey("quickRepliesLimit").defaultValue(10).build(registry);
    public final ConfigInt groupWallpaperLevelMin = ConfigInt.builder().name("group_wallpaper_level_min").storageKey("groupWallpaperLevelMin").defaultValue(1).build(registry);
    public final ConfigInt groupEmojiStatusLevelMin = ConfigInt.builder().name("group_emoji_status_level_min").storageKey("groupEmojiStatusLevelMin").defaultValue(1).build(registry);
    public final ConfigInt groupEmojiStickersLevelMin = ConfigInt.builder().name("group_emoji_stickers_level_min").storageKey("groupEmojiStickersLevelMin").defaultValue(1).build(registry);
    public final ConfigInt groupProfileBgIconLevelMin = ConfigInt.builder().name("group_profile_bg_icon_level_min").storageKey("groupProfileBgIconLevelMin").defaultValue(1).build(registry);
    public final ConfigInt channelWallpaperLevelMin = ConfigInt.builder().name("channel_wallpaper_level_min").storageKey("channelWallpaperLevelMin").defaultValue(1).build(registry);
    public final ConfigInt channelCustomWallpaperLevelMin = ConfigInt.builder().name("channel_custom_wallpaper_level_min").storageKey("channelCustomWallpaperLevelMin").defaultValue(1).build(registry);
    public final ConfigInt savedDialogsPinnedLimitDefault = ConfigInt.builder().name("saved_dialogs_pinned_limit_default").storageKey("savedDialogsPinnedLimitDefault").defaultValue(4).build(registry);
    public final ConfigInt savedDialogsPinnedLimitPremium = ConfigInt.builder().name("saved_dialogs_pinned_limit_premium").storageKey("savedDialogsPinnedLimitPremium").defaultValue(6).build(registry);
    public final ConfigInt uploadPremiumSpeedupNotifyPeriod = ConfigInt.builder().name("upload_premium_speedup_notify_period").storageKey("uploadPremiumSpeedupNotifyPeriod2").defaultValue(3600).build(registry);
    public final ConfigInt introTitleLengthLimit = ConfigInt.builder().name("intro_title_length_limit").storageKey("introTitleLengthLimit").defaultValue(32).build(registry);
    public final ConfigInt introDescriptionLengthLimit = ConfigInt.builder().name("intro_description_length_limit").storageKey("introDescriptionLengthLimit").defaultValue(72).build(registry);
    public final ConfigInt businessChatLinksLimit = ConfigInt.builder().name("business_chat_links_limit").storageKey("businessChatLinksLimit").defaultValue(100).build(registry);
    public final ConfigBoolean newNoncontactPeersRequirePremiumWithoutOwnpremium = ConfigBoolean.builder().name("new_noncontact_peers_require_premium_without_ownpremium").storageKey("newNoncontactPeersRequirePremiumWithoutOwnpremium").build(registry);
    public final ConfigString premiumManageSubscriptionUrl = ConfigString.builder().name("premium_manage_subscription_url").storageKey("premiumManageSubscriptionUrl").defaultValue(ApplicationLoader.isStandaloneBuild() ? "https://t.me/premiumbot?start=status" : "https://play.google.com/store/account/subscriptions?sku=telegram_premium&package=org.telegram.messenger").build(registry);
    public final ConfigInt storiesPinnedToTopCountMax = ConfigInt.builder().name("stories_pinned_to_top_count_max").storageKey("storiesPinnedToTopCountMax").defaultValue(3).build(registry);
    public final ConfigLong starsRevenueWithdrawalMin = ConfigLong.builder().name("stars_revenue_withdrawal_min").storageKey("starsRevenueWithdrawalMin").defaultValue(1000).build(registry);
    public final ConfigLong starsPaidPostAmountMax = ConfigLong.builder().name("stars_paid_post_amount_max").storageKey("starsPaidPostAmountMax").defaultValue(10_000).build(registry);
    public final ConfigInt botPreviewMediasMax = ConfigInt.builder().name("bot_preview_medias_max").storageKey("botPreviewMediasMax").defaultValue(10).build(registry);
    public final ConfigString tonProxyAddress = ConfigString.builder().name("ton_proxy_address").storageKey("tonProxyAddress").defaultValue("magic.org").build(registry);
    public final ConfigString weatherSearchUsername = ConfigString.builder().name("weather_search_username").storageKey("weatherSearchUsername").defaultValue("izweatherbot").build(registry);
    public final ConfigBoolean storyWeatherPreload = ConfigBoolean.builder().name("story_weather_preload").storageKey("storyWeatherPreload").defaultValue(true).build(registry);
    public final ConfigBoolean starsGiftsEnabled = ConfigBoolean.builder().name("stars_gifts_enabled").storageKey("starsGiftsEnabled").defaultValue(true).build(registry);
    public final ConfigBoolean stargiftsBlocked = ConfigBoolean.builder().name("stargifts_blocked").storageKey("stargiftsBlocked").defaultValue(true).build(registry);
    public final ConfigLong starsPaidReactionAmountMax = ConfigLong.builder().name("stars_paid_reaction_amount_max").storageKey("starsPaidReactionAmountMax").defaultValue(10_000L).build(registry);
    public final ConfigLong starsSubscriptionAmountMax = ConfigLong.builder().name("stars_subscription_amount_max").storageKey("starsSubscriptionAmountMax").defaultValue(2500L).build(registry);
    public final ConfigBoolean sponsoredLinksInappAllow = ConfigBoolean.builder().name("sponsored_links_inapp_allow").storageKey("sponsoredLinksInappAllow").build(registry);
    public final ConfigBoolean starrefProgramAllowed = ConfigBoolean.builder().name("starref_program_allowed").storageKey("starrefProgramAllowed").build(registry);
    public final ConfigBoolean starrefConnectAllowed = ConfigBoolean.builder().name("starref_connect_allowed").storageKey("starrefConnectAllowed").build(registry);
    public final ConfigInt starrefMinCommissionPermille = ConfigInt.builder().name("starref_min_commission_permille").storageKey("starrefMinCommissionPermille").defaultValue(1).build(registry);
    public final ConfigInt starrefMaxCommissionPermille = ConfigInt.builder().name("starref_max_commission_permille").storageKey("starrefMaxCommissionPermille").defaultValue(400).build(registry);
    public final ConfigInt botVerificationDescriptionLengthLimit = ConfigInt.builder().name("bot_verification_description_length_limit").storageKey("botVerificationDescriptionLengthLimit").defaultValue(70).build(registry);
    public final ConfigBoolean callRequestsDisabled = ConfigBoolean.builder().name("call_requests_disabled").storageKey("callRequestsDisabled").build(registry);
    public final ConfigInt todoTitleLengthMax = ConfigInt.builder().name("todo_title_length_max").storageKey("todoTitleLengthMax").defaultValue(32).build(registry);
    public final ConfigInt todoItemLengthMax = ConfigInt.builder().name("todo_item_length_max").storageKey("todoItemLengthMax").defaultValue(64).build(registry);
    /** "enabled" | "alternative" | "system" | "disabled". */
    public final ConfigString translationsManualEnabled = ConfigString.builder().name("translations_manual_enabled").storageKey("translationsManualEnabled").defaultValue("enabled").build(registry);
    /** "enabled" | "alternative" | "system" | "disabled". */
    public final ConfigString translationsAutoEnabled = ConfigString.builder().name("translations_auto_enabled").storageKey("translationsAutoEnabled").defaultValue("enabled").build(registry);
    public final ConfigInt starsGroupcallMessageAmountMax = ConfigInt.builder().name("stars_groupcall_message_amount_max").storageKey("starsGroupcallMessageAmountMax").defaultValue(10_000).build(registry);
    public final ConfigLong tonStakeddiceStakeAmountMin = ConfigLong.builder().name("ton_stakedice_stake_amount_min").storageKey("tonStakeddiceStakeAmountMin").defaultValue(100000000L).build(registry);
    public final ConfigLong tonStakeddiceStakeAmountMax = ConfigLong.builder().name("ton_stakedice_stake_amount_max").storageKey("tonStakeddiceStakeAmountMax").defaultValue(50000000000L).build(registry);
    public final ConfigBoolean starsLocked = ConfigBoolean.builder().name("stars_purchase_blocked").storageKey("starsLocked").defaultValue(true).ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigString verifyAgeBotUsername = ConfigString.builder().name("verify_age_bot_username").storageKey("verifyAgeBotUsername").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigString verifyAgeCountry = ConfigString.builder().name("verify_age_country").storageKey("verifyAgeCountry").defaultValue("GB").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean getfileExperimentalParams = ConfigBoolean.builder().name("getfile_experimental_params").storageKey("getfileExperimentalParams").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean smsjobsStickyNotificationEnabled = ConfigBoolean.builder().name("smsjobs_sticky_notification_enabled").storageKey("smsjobsStickyNotificationEnabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean videoIgnoreAltDocuments = ConfigBoolean.builder().name("video_ignore_alt_documents").storageKey("videoIgnoreAltDocuments").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean channelRevenueWithdrawalEnabled = ConfigBoolean.builder().name("channel_revenue_withdrawal_enabled").storageKey("channelRevenueWithdrawalEnabled").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean showAnnualPerMonth = ConfigBoolean.builder().name("show_annual_per_month").storageKey("showAnnualPerMonth").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean canEditFactcheck = ConfigBoolean.builder().name("can_edit_factcheck").storageKey("canEditFactcheck").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigInt factcheckLengthLimit = ConfigInt.builder().name("factcheck_length_limit").storageKey("factcheckLengthLimit").defaultValue(1024).ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigLong freezeSinceDate = ConfigLong.builder().name("freeze_since_date").storageKey("freezeSinceDate").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigLong freezeUntilDate = ConfigLong.builder().name("freeze_until_date").storageKey("freezeUntilDate").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigString freezeAppealUrl = ConfigString.builder().name("freeze_appeal_url").storageKey("freezeAppealUrl").defaultValue("t.me/spambot").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);
    public final ConfigBoolean premiumLocked = ConfigBoolean.builder().name("premium_purchase_blocked").storageKey("premiumLocked").build(registry);
    public final ConfigFloat animatedEmojisZoom = ConfigFloat.builder().name("emojies_animated_zoom").storageKey("animatedEmojisZoom").defaultValue(0.625f).build(registry);

    public final ConfigLong storiesChangelogUserId = ConfigLong.builder().name("stories_changelog_user_id").defaultValue(777000).build(registry);
    public final ConfigTime stealthModeFuture = ConfigTime.builder().name("stories_stealth_future_period").storageKey("storiesStealthFuturePeriodSec").unit(TimeUnit.SECONDS).defaultValue(25 * 60).build(registry);
    public final ConfigTime stealthModePast = ConfigTime.builder().name("stories_stealth_past_period").storageKey("storiesStealthPastPeriodSec").unit(TimeUnit.SECONDS).defaultValue(5 * 60).build(registry);
    public final ConfigTime stealthModeCooldown = ConfigTime.builder().name("stories_stealth_cooldown_period").storageKey("storiesStealthCooldownPeriodSec").unit(TimeUnit.SECONDS).defaultValue(60 * 60).build(registry);
    public final ConfigInt largeQueueMaxActiveOperations = ConfigInt.builder().name("large_queue_max_active_operations_count").storageKey("largeQueueMaxActiveOperations").defaultValue(2).build(registry);
    public final ConfigInt smallQueueMaxActiveOperations = ConfigInt.builder().name("small_queue_max_active_operations_count").storageKey("smallQueueMaxActiveOperations").defaultValue(5).build(registry);

    public final ConfigInt publicLinksLimitDefault = ConfigInt.builder().name("channels_public_limit_default").defaultValue(10).build(registry);
    public final ConfigTime authorizationAutoconfirmPeriod = ConfigTime.builder().name("authorization_autoconfirm_period").storageKey("authorizationAutoconfirmPeriodSec").unit(TimeUnit.SECONDS).defaultValue(604800).build(registry);
    public final ConfigInt reactionsUniqMax = ConfigInt.builder().name("reactions_uniq_max").defaultValue(11).build(registry);
    /** Off until a config turns it on, and off again when a config comes without the key. */
    public final ConfigBoolean collectDeviceStats = ConfigBoolean.builder().name("android_collect_device_stats").ifAbsent(AbsentPolicy.RESET_TO_DEFAULT).build(registry);

    public final ConfigInt channelsLimitDefault = ConfigInt.builder().name("channels_limit_default").storageKey("channelsLimitDefault").defaultValue(500).build(registry);
    public final ConfigInt channelsLimitPremium = ConfigInt.builder().name("channels_limit_premium").storageKey("channelsLimitPremium").defaultValue(() -> 2 * channelsLimitDefault.get()).build(registry);
    public final ConfigInt uploadMaxFileParts = ConfigInt.builder().name("upload_max_fileparts_default").storageKey("uploadMaxFileParts").defaultValue((int) (FileLoader.DEFAULT_MAX_FILE_SIZE / 1024L / 512L)).build(registry);
    public final ConfigInt uploadMaxFilePartsPremium = ConfigInt.builder().name("upload_max_fileparts_premium").storageKey("uploadMaxFilePartsPremium").defaultValue(() -> uploadMaxFileParts.get() * 2).build(registry);

    public final ConfigDouble uploadPremiumSpeedupUpload = ConfigDouble.builder().name("upload_premium_speedup_upload").defaultValue(10).precision(0.01).build(registry);
    public final ConfigDouble uploadPremiumSpeedupDownload = ConfigDouble.builder().name("upload_premium_speedup_download").defaultValue(10).precision(0.01).build(registry);
    public final ConfigDouble starsUsdSellRate1000 = ConfigDouble.builder().name("stars_usd_sell_rate_x1000").defaultValue(2000).precision(0.001).build(registry);
    public final ConfigDouble starsUsdWithdrawRate1000 = ConfigDouble.builder().name("stars_usd_withdraw_rate_x1000").defaultValue(1200).precision(0.001).build(registry);

    public final ConfigInt chatlistInvitesLimitPremium = ConfigInt.builder().name("chatlist_invites_limit_premium").storageKey("chatlistInvitesLimitPremium").defaultValue(() -> isTestBackend() ? 5 : 20).build(registry);
    public final ConfigInt chatlistJoinedLimitPremium = ConfigInt.builder().name("chatlists_joined_limit_premium").storageKey("chatlistJoinedLimitPremium").defaultValue(() -> isTestBackend() ? 5 : 20).build(registry);
    public final ConfigTime stargiftsConvertPeriodMax = ConfigTime.builder().name("stargifts_convert_period_max").unit(TimeUnit.SECONDS).defaultValue(() -> isTestBackend() ? 300 : 90 * 86400).build(registry);
    public final ConfigInt conferenceCallSizeLimit = ConfigInt.builder().name("conference_call_size_limit").storageKey("conferenceCallSizeLimit").defaultValue(() -> isTestBackend() ? 5 : 100).build(registry);
    public final ConfigInt todoItemsMax = ConfigInt.builder().name("todo_items_max").storageKey("todoItemsMax").defaultValue(() -> isTestBackend() ? 10 : 30).build(registry);

    public final ConfigBoolean keepAliveService = ConfigBoolean.builder().name("keep_alive_service").storageKey("keepAliveService").build(registry);
    public final ConfigBoolean backgroundConnection = ConfigBoolean.builder().name("background_connection").storageKey("backgroundConnection").build(registry);
    public final ConfigStringSet directPaymentsCurrency = ConfigStringSet.builder().name("premium_playmarket_direct_currency_list").storageKey("directPaymentsCurrency").build(registry);

    public final ConfigStringSet authDomains = ConfigStringSet.builder().name("url_auth_domains").storageKey("authDomains").build(registry);
    public final ConfigStringSet autologinDomains = ConfigStringSet.builder().name("autologin_domains").storageKey("autologinDomains").build(registry);
    public final ConfigStringSet exportUri = ConfigStringSet.builder().name("export_regex").storageKey("exportUri2").defaultValue(new HashSet<>(Arrays.asList(
            "content://(\\d+@)?com\\.whatsapp\\.provider\\.media/export_chat/",
            "content://(\\d+@)?com\\.whatsapp\\.w4b\\.provider\\.media/export_chat/",
            "content://jp\\.naver\\.line\\.android\\.line\\.common\\.FileProvider/export-chat/",
            ".*WhatsApp.*\\.txt$",
            ".*WhatsApp.*\\.zip$"))).build(registry);
    public final ConfigStringSet exportGroupUri = ConfigStringSet.builder().name("export_group_urls").storageKey("exportGroupUri").defaultValue(Collections.singleton("@g.us/")).build(registry);
    public final ConfigStringSet exportPrivateUri = ConfigStringSet.builder().name("export_private_urls").storageKey("exportPrivateUri").defaultValue(Collections.singleton("@s.whatsapp.net/")).build(registry);

    /* * */

    public boolean apply(SharedPreferences.Editor editor, TLGen_JSONValue_jsonObject object) {
        return registry.apply(editor, object);
    }

    /** After the editor given to {@link #apply} is saved: runs the listeners of the keys it changed. */
    public void dispatchChanges() {
        registry.dispatchChanges();
    }

    /**
     * Preference names a key used before its saved type changed. An older build still reads them with the old type
     * and would crash on the new one, so they are dropped and the keys keep their values under new names.
     */
    private static final String[] RETIRED_STORAGE_KEYS = {
        "stories_stealth_future_period",
        "stories_stealth_past_period",
        "stories_stealth_cooldown_period",
        "authorization_autoconfirm_period",
        "android_mtproto_engine",
    };

    public void load(SharedPreferences preferences) {
        SharedPreferences.Editor editor = null;
        for (String key : RETIRED_STORAGE_KEYS) {
            if (preferences.contains(key)) {
                if (editor == null) {
                    editor = preferences.edit();
                }
                editor.remove(key);
            }
        }
        if (editor != null) {
            editor.apply();
        }
        registry.load(preferences);
    }

    public static AppGlobalConfig getInstance(int num) {
        return MessagesController.getInstance(num).config;
    }
}

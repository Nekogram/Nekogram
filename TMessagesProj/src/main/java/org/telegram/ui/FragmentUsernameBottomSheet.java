package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.CharacterStyle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.ForegroundColorSpanThemable;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.Components.TableView;
import org.telegram.ui.QrShare.Backdrops;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Wallet.WalletActivity;
import org.telegram.ui.Wallet.WalletSendSelectSender;
import org.telegram.ui.Wallet.WalletStakingUI;

import java.util.Random;

public class FragmentUsernameBottomSheet {

    public static final int TYPE_USERNAME = 0;
    public static final int TYPE_PHONE = 1;

    public static void open(
        Context context,
        int type,
        String name,
        TLObject owner,
        TLGen_fragment_CollectibleInfo info,
        Theme.ResourcesProvider resourcesProvider
    ) {
        if (type == TYPE_USERNAME) {
            openUsername(context, name, info, resourcesProvider);
            return;
        }
        BottomSheet sheet = new BottomSheet(context, false, resourcesProvider);
        sheet.fixNavigationBarKey(Theme.key_dialogBackground);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), 0, dp(16), 0);

        FrameLayout imageContainerView = new FrameLayout(context);
        ThemeBind.fillBackground(imageContainerView, Theme.createCircleDrawable(dp(80), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)), ThemeBind.of(Theme.key_featuredStickers_addButton), resourcesProvider);
        layout.addView(imageContainerView, LayoutHelper.createLinear(80, 80, Gravity.CENTER_HORIZONTAL, 0, 16, 0, 16));

        RLottieImageView imageView = new RLottieImageView(context);
        imageView.setScaleType(ImageView.ScaleType.CENTER);
        int sz = type == TYPE_USERNAME ? 70 : 78;
        imageView.setAnimation(type == TYPE_USERNAME ? R.raw.fragment_username : R.raw.fragment, sz, sz);
        imageView.playAnimation();
        imageView.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        if (type == TYPE_USERNAME) {
            imageView.setScaleX(0.86f);
            imageView.setScaleY(0.86f);
        } else {
            imageView.setTranslationY(dp(2));
        }
        imageContainerView.addView(imageView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));

        final String ownerName;
        if (owner instanceof TLGen_User) {
            ownerName = UserObject.getUserName((TLGen_User) owner);
        } else if (owner instanceof TLGen_Chat) {
            ownerName = ((TLGen_Chat) owner).title;
        } else {
            ownerName = "";
        }

        final String money = BillingController.getInstance().formatCurrency(info.amount, info.currency);
        final String crypto_money = BillingController.getInstance().formatCurrency(info.crypto_amount, info.crypto_currency);

        String title;
        String message;
        String link;
        if (type == TYPE_USERNAME) {
            title = LocaleController.formatString(R.string.FragmentUsernameTitle, "@" + name);
            message = LocaleController.formatString(R.string.FragmentUsernameMessage, LocaleController.formatShortDateTime(info.purchase_date), crypto_money, TextUtils.isEmpty(money) ? "" : "(" + money + ")");
            link = MessagesController.getInstance(UserConfig.selectedAccount).linkPrefix + "/" + name;
        } else if (type == TYPE_PHONE) {
            title = LocaleController.formatString(R.string.FragmentPhoneTitle, PhoneFormat.getInstance().format("+" + name));
            message = LocaleController.formatString(R.string.FragmentPhoneMessage, LocaleController.formatShortDateTime(info.purchase_date), crypto_money, TextUtils.isEmpty(money) ? "" : "(" + money + ")");
            link = PhoneFormat.getInstance().format("+" + name);
        } else {
            return;
        }

        Runnable copy = link != null ? () -> {
            AndroidUtilities.addToClipboard(link);
            if (type == TYPE_PHONE) {
                BulletinFactory.of(sheet.getContainer(), resourcesProvider).createCopyBulletin(getString(R.string.PhoneCopied)).show();
            } else {
                BulletinFactory.of(sheet.getContainer(), resourcesProvider).createCopyLinkBulletin().show();
            }
        } : null;

        CharSequence titleSpanned = AndroidUtilities.replaceSingleTag(title, copy);

        final SpannableString tonIcon = new SpannableString("TON");
        ColoredImageSpan span = new ColoredImageSpan(R.drawable.mini_gram_16);
        span.recolorDrawable = false;
        span.setWidth(dp(13));
        tonIcon.setSpan(span, 0, tonIcon.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        CharSequence messageSpanned = AndroidUtilities.replaceCharSequence("TON", AndroidUtilities.replaceTags(message), tonIcon);

        TextView headerView = new LinkSpanDrawable.LinksTextView(context);
        headerView.setTypeface(AndroidUtilities.bold());
        headerView.setGravity(Gravity.CENTER);
        ThemeBind.textColor(headerView, Theme.key_dialogTextBlack, resourcesProvider);
        ThemeBind.linkTextColor(headerView, Theme.key_windowBackgroundWhiteBlueText2, resourcesProvider);
        headerView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        headerView.setText(titleSpanned);
        layout.addView(headerView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 42, 0, 42, 0));

        FrameLayout chipLayout = new FrameLayout(context);
        ThemeBind.fillBackground(chipLayout, Theme.createRoundRectDrawable(dp(28), dp(28), Theme.getColor(Theme.key_groupcreate_spanBackground, resourcesProvider)), ThemeBind.of(Theme.key_groupcreate_spanBackground), resourcesProvider);

        BackupImageView chipAvatar = new BackupImageView(context);
        chipAvatar.setRoundRadius(dp(28));
        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(owner);
        chipAvatar.setForUserOrChat(owner, avatarDrawable);
        chipLayout.addView(chipAvatar, LayoutHelper.createFrame(28, 28, Gravity.LEFT | Gravity.TOP));

        TextView chipText = new TextView(context);
        ThemeBind.textColor(chipText, Theme.key_dialogTextBlack, resourcesProvider);
        chipText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        chipText.setSingleLine();
        chipText.setText(Emoji.replaceEmoji(ownerName, chipText.getPaint().getFontMetricsInt(), false));
        chipLayout.addView(chipText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.LEFT, 37, 0, 10, 0));

        layout.addView(chipLayout, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28, Gravity.CENTER_HORIZONTAL, 42, 10, 42, 18));

        TextView descriptionView = new TextView(context);
        descriptionView.setGravity(Gravity.CENTER);
        ThemeBind.textColor(descriptionView, Theme.key_dialogTextBlack, resourcesProvider);
        descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        descriptionView.setText(messageSpanned);
        layout.addView(descriptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 0, 32, 19));

        ButtonWithCounterView button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setText(getString(R.string.FragmentUsernameOpen), false);
        button.setOnClickListener(v -> {
            Browser.openUrl(context, info.url);
        });
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 6, 0, 6, 0));

        if (copy != null) {
            ButtonWithCounterView button2 = new ButtonWithCounterView(context, resourcesProvider).setRound().setNeutral();
            button2.setText(getString(type == TYPE_USERNAME ? R.string.FragmentUsernameCopy : R.string.FragmentPhoneCopy), false);
            button2.setOnClickListener(v -> {
                copy.run();
                sheet.dismiss();
            });
            layout.addView(button2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 6, 6, 6, 0));
        }

        sheet.setCustomView(layout);
        sheet.show();
    }

    /** The username's sheet: {@link #update} shows a newer info in the open one. */
    static class UsernameCard extends BottomSheet {
        TLGen_fragment_CollectibleInfo info;
        private Runnable updateViews;

        private UsernameCard(Context context, TLGen_fragment_CollectibleInfo info, Theme.ResourcesProvider resourcesProvider) {
            super(context, false, resourcesProvider);
            this.info = info;
        }

        void update(TLGen_fragment_CollectibleInfo info) {
            this.info = info;
            updateViews.run();
        }
    }

    /**
     * A collectible username: its card on a backdrop, its on-chain owner and where it's assigned, when and for how much it
     * was bought, and its link.
     */
    static UsernameCard openUsername(Context context, String username, TLGen_fragment_CollectibleInfo info, Theme.ResourcesProvider resourcesProvider) {
        final int currentAccount = UserConfig.selectedAccount;
        MessagesController.getInstance(currentAccount).putUsers(info.users, false);
        MessagesController.getInstance(currentAccount).putChats(info.chats, false);
        UsernameBotPayment.onInfo(currentAccount, username, info);
        final UsernameCard sheet = new UsernameCard(context, info, resourcesProvider);
        sheet.fixNavigationBarKey(Theme.key_dialogBackground);
        // the backdrop reaches the sheet's rounded top
        sheet.setApplyTopPadding(false);

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        final String link = MessagesController.getInstance(UserConfig.selectedAccount).linkPrefix + "/" + username;
        final UsernameHeaderView header = new UsernameHeaderView(context, username, info.backdrop);
        layout.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, UsernameHeaderView.HEIGHT_DP));

        final ImageView menu = new ImageView(context);
        menu.setScaleType(ImageView.ScaleType.CENTER);
        menu.setImageResource(R.drawable.ic_ab_other);
        menu.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        menu.setBackground(Theme.createSelectorDrawable(0x20FFFFFF, Theme.RIPPLE_MASK_CIRCLE_20DP));
        menu.setContentDescription(getString(R.string.AccDescrMoreOptions));
        // the sheet is low on the screen: without "down" the menu would grow up out of the button, over the sheet's top
        // the buttons need the NFT itself, to transfer it: the wallet may not have loaded it yet
        final boolean[] hasButtons = new boolean[1];
        final Runnable addButtons = () -> {
            final TL_wallet.nftItem nft = UsernameAssign.nftOf(currentAccount, username);
            if (nft == null || hasButtons[0]) return;
            hasButtons[0] = true;
            UsernameAssign.loadTargets(currentAccount, sheet);
            header.setButtons(() -> {
                final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                if (fragment == null) return;
                sheet.dismiss();
                fragment.presentFragment(new WalletSendSelectSender().setCollectible(nft));
            }, () -> UsernameAssign.pickTarget(context, currentAccount, sheet, username, sheet.info, resourcesProvider), () -> Browser.openUrl(context, info.url));
            header.getLayoutParams().height = dp(UsernameHeaderView.HEIGHT_DP + UsernameHeaderView.BUTTONS_HEIGHT_DP);
            header.requestLayout();
        };
        addButtons.run();
        if (!hasButtons[0]) {
            UsernameAssign.findInWallet(currentAccount, username, sheet, addButtons);
        }
        menu.setOnClickListener(v -> sheet.showSimpleMenu(menu, ItemOptions.makeOptions(sheet.getContainer(), resourcesProvider, menu)
            .addIf(!hasButtons[0] && UsernameAssign.isOwnedByWallet(currentAccount, username, sheet.info), R.drawable.menu_transfer, getString(R.string.FragmentUsernameAssign), () ->
                UsernameAssign.pickTarget(context, currentAccount, sheet, username, sheet.info, resourcesProvider))
            .add(R.drawable.msg_openin, getString(R.string.FragmentUsernameViewOnFragment), () -> Browser.openUrl(context, info.url))
            .setDrawScrim(false)
            .setOnTopOfScrim()
            .setDimAlpha(0), true));
        header.addView(menu, LayoutHelper.createFrame(40, 40, Gravity.TOP | Gravity.RIGHT, 0, 8, 8, 0));

        final BillingController billing = BillingController.getInstance();
        final String money = billing.formatCurrency(info.amount, info.currency, billing.getCurrencyExp(info.currency), true);
        // the server still names Grams by the old ticker; they're shown as in staking, with the Gram icon
        final boolean grams = "TON".equals(info.crypto_currency) || "GRAM".equals(info.crypto_currency);
        final SpannableStringBuilder boughtFor = new SpannableStringBuilder(grams
            ? WalletStakingUI.gramAmount(WalletStakingUI.formatGrouped(info.crypto_amount), false)
            : billing.formatCurrency(info.crypto_amount, info.crypto_currency));
        if (!TextUtils.isEmpty(money)) {
            final int from = boughtFor.length();
            boughtFor.append(" ≈").append(money);
            boughtFor.setSpan(new ForegroundColorSpanThemable(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider), from, boughtFor.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        final TableView table = new TableView(context, resourcesProvider);
        final TableView.TableRowTitle[] titleRef = new TableView.TableRowTitle[1];
        if (!TextUtils.isEmpty(info.owner_address)) {
            final String owner = info.owner_address;
            final TableRow ownerRow = StarGiftSheet.addAddressRow(table, getString(R.string.Gift2Owner), owner, 15, -.6f, resourcesProvider);
            // the title stands level with the address's first line
            final View ownerTitle = ownerRow.getChildAt(0);
            ownerTitle.setPadding(ownerTitle.getPaddingLeft(), ownerTitle.getPaddingTop() + dp(1), ownerTitle.getPaddingRight(), ownerTitle.getPaddingBottom());
            ownerRow.setOnClickListener(v -> {
                AndroidUtilities.addToClipboard(owner);
                BulletinFactory.of(sheet.getContainer(), resourcesProvider).createSimpleBulletin(R.raw.copy, getString(R.string.WalletAddressCopied)).show();
            });
        }
        table.addRow(getString(R.string.FragmentUsernamePurchased), LocaleController.formatYearMonthDay(info.purchase_date, true), titleRef, null);
        titleRef[0].setMinWidth(dp(102.33f));
        table.addRow(getString(R.string.FragmentUsernameBoughtFor), boughtFor);
        layout.addView(table, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 14, 14, 0));

        final TextView walletView = new LinkSpanDrawable.LinksTextView(context, resourcesProvider);
        walletView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        walletView.setGravity(Gravity.CENTER);
        ThemeBind.textColor(walletView, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        ThemeBind.linkTextColor(walletView, Theme.key_windowBackgroundWhiteLinkText, resourcesProvider);
        layout.addView(walletView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 12, 14, 2));

        final ButtonWithCounterView button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setText(getString(R.string.FragmentUsernameCopy), false);
        button.setOnClickListener(v -> {
            AndroidUtilities.addToClipboard(link);
            BulletinFactory.of(sheet.getContainer(), resourcesProvider).createCopyLinkBulletin().show();
        });
        layout.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 14, 14, 14, 8));

        sheet.updateViews = () -> {
            final TLGen_fragment_CollectibleInfo shown = sheet.info;
            // Only an active link names its peer; an inactive binding and an unbound username are just in the wallet.
            final long did = shown.assigned_to == null ? 0 : DialogObject.getPeerDialogId(shown.assigned_to);
            header.setAssignedTo(currentAccount, did, () -> {
                final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                if (fragment == null) return;
                sheet.dismiss();
                fragment.presentFragment(ProfileActivity.of(did));
            });
            walletView.setVisibility(shown.is_assigned_to_my_wallet ? View.VISIBLE : View.GONE);
            walletView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(shown.assigned_to == null ? R.string.FragmentUsernameInWallet : R.string.FragmentUsernameAlsoInWallet), -1, AndroidUtilities.REPLACING_TAG_TYPE_LINK, () -> {
                final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                sheet.dismiss();
                if (fragment != null && !(fragment instanceof WalletActivity)) {
                    fragment.presentFragment(new WalletActivity());
                }
            }, resourcesProvider), true));
        };
        sheet.updateViews.run();

        sheet.setCustomView(layout);
        sheet.show();
        UsernameAssign.onCardOpened(sheet, username);
        return sheet;
    }

    /**
     * The username colours by the names they have in their previews on Fragment, as the gift backdrops of the same look.
     * A username the server gives no backdrop goes through all of them.
     */
    private static final String[][] USERNAME_COLORS = {
        { "Gold", "Light Olive" },
        { "Yellow", "Amber" },
        { "Light Green", "Malachite" },
        { "Green", "Emerald" },
        { "Teal", "Pacific Cyan" },
        { "Blue", "Navy Blue" },
        { "Violet", "Electric Indigo" },
        { "Rose", "Electric Purple" },
        { "Pink", "Mexican Pink" },
        { "Red", "Fire Engine" },
        { "Dark Red", "Burgundy" },
        { "Orange", "Coral Red" },
        { "Silver", "Steel Grey" },
        { "Pine", "Pine Green" },
        { "Brown", "Chocolate" },
        { "Black", "Black" },
        { "Dark Teal", "Indigo Dye" },
        { "Deep Blue", "Neon Blue" },
        { "Deep Violet", "Grape" },
    };

    /** Centre, edge, pattern and text colours of the i-th username colour. */
    /** Center, edge, pattern and text colours of the username's header: its backdrop, or the first of the cycle. */
    static int[] headerColors(TLGen_ShareThemeBackdropOption backdrop) {
        return backdrop == null ? usernameColors(0) : backdropColors(backdrop);
    }

    static Typeface usernameTypeface() {
        return AndroidUtilities.getTypeface(UsernameHeaderView.TYPEFACE_USERNAME);
    }

    private static int[] backdropColors(TLGen_ShareThemeBackdropOption backdrop) {
        return new int[] {
            backdrop.center_color | 0xFF000000, backdrop.edge_color | 0xFF000000, backdrop.pattern_color | 0xFF000000, backdrop.text_color | 0xFF000000
        };
    }

    private static int[] usernameColors(int i) {
        final int[] colors = Backdrops.colorsOf(USERNAME_COLORS[i % USERNAME_COLORS.length][1]);
        return colors != null ? colors : new int[] { 0xFF7C8BF2, 0xFF5B5FD9, 0xFF3A3DA8, 0xFFDCE0FF };
    }

    /** "@username" over a radial backdrop with a scattered pattern of the collectibles' signs. */
    private static class UsernameHeaderView extends FrameLayout {
        static final int HEIGHT_DP = 198;
        /**
         * The buttons under the subtitle make the card this much taller and put the text this much lower, the pill takes
         * the text up a little more over them; the pattern stays.
         */
        static final int BUTTONS_HEIGHT_DP = 70;
        private static final float BUTTONS_SHIFT_DP = 9.67f, ASSIGNED_BUTTONS_SHIFT_DP = 1;
        /** The buttons' labels are smaller and stand this much higher than on a gift's card. */
        private static final float BUTTON_LABEL_SIZE_DP = 11, BUTTON_LABEL_DY_DP = -1;
        private static final float RADIUS_DP = 20;
        /** The middle of the username's letters, where the gradient is centred. */
        private static final float USERNAME_CENTER_DP = 94;
        private static final float USERNAME_TOP_DP = 61.9f, SUBTITLE_TOP_DP = 122.4f;
        /** PATTERN is laid out for the card with buttons, where everything sits this much lower. */
        private static final float PATTERN_DY_DP = -13.33f;
        /** With the "Assigned to" pill the username and the subtitle go up to make room for it under them. */
        private static final float ASSIGNED_SHIFT_DP = 15, ASSIGNED_TOP_DP = 137.3f;
        /** The font's "@" stands higher over the baseline than in the mockup: it goes down by this part of the size. */
        private static final float AT_DROP = .0375f;
        private static final float USERNAME_SIZE_DP = 38.9f;
        private static final String TYPEFACE_USERNAME = "fonts/username.ttf";
        /** As in the gift upgrade preview: the colour holds, then crossfades to the next one. */
        private static final long COLOR_HOLD = 2000, COLOR_SWITCH = 320;
        private static final long PILL_SWITCH = 320;
        private static final long TWINKLE_DURATION = 1400;
        private static final int TWINKLES_MAX = 3;

        /** Pattern sparkles that follow the username: the edge (0 left, 1 right), x from it, dp above the letters, size. */
        private static final float[] TEXT_SPARKLES = {
            0, 11.2f, 11, 6,    1, -30.5f, 11, 6,
        };

        /** x, y on a 360 × 200 card, size, icon (0 sparkle, 1 Gram, 2 crown, 3 plane, 4 star). */
        private static final float[] PATTERN = {
            150, 22, 7, 0,   210, 22, 7, 0,   120, 35, 6, 0,   240, 35, 6, 0,
            181, 42, 20, 1,  114, 56, 17, 2,  246, 56, 17, 3,  15, 59, 15, 3,
            80, 59, 6, 0,    280, 58, 6, 0,   339, 60, 15, 4,  66, 80, 15, 4,
            297, 83, 17, 2,  62, 118, 17, 3,
            299, 124, 18, 1, 45, 129, 6, 0,   316, 130, 6, 0,  27, 152, 13, 1,
            85, 148, 6, 0,   276, 148, 6, 0,  348, 152, 14, 4, 83, 168, 17, 4,
            277, 170, 15, 2, 179, 180, 15, 3,
        };

        private final Paint[] backgroundPaints = { new Paint(Paint.ANTI_ALIAS_FLAG), new Paint(Paint.ANTI_ALIAS_FLAG) };
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final Path sparkle = new Path();
        private final Matrix gradientMatrix = new Matrix();
        private final Drawable[] icons = new Drawable[5];
        private final TextView usernameView;
        private final TextView subtitleView;
        private GradientDrawable assignedBackground;
        private View assignedPill;
        private long assignedDialogId;
        /** Where the username stands in its view, and how far it and the subtitle still are from their new place. */
        private float usernameDy, textDy;
        private ValueAnimator textAnimator;
        private StarGiftSheet.TopView.Button[] buttons;
        private float contentShift;
        private final Rect letterBounds = new Rect();
        private final Rect textBounds = new Rect();
        private final RectF textArea = new RectF();

        /** No backdrop from the server: the card goes through the username colours. */
        private final boolean cycling;
        private int colorIndex;
        private int[] colors, nextColors;
        private float switchProgress;
        private int patternColor;
        private ValueAnimator switchAnimator;
        private final Runnable switchColor = this::switchColor;

        /** The sign in each pattern slot and the one it is replacing; sparkles stay. */
        private final int[] slotIcons = new int[PATTERN.length / 4];
        private final int[] previousSlotIcons = new int[PATTERN.length / 4];
        private int slotsIcon;
        private float swapProgress = 1, patternScale = 1;
        private ValueAnimator swapAnimator, scaleAnimator;
        private final OvershootInterpolator overshoot = new OvershootInterpolator(2f);

        /** Twinkling sparkles around the username: x, y, size, start time. */
        private final float[] twinkles = new float[TWINKLES_MAX * 4];
        private final long[] twinkleStart = new long[TWINKLES_MAX];
        private long nextTwinkle;

        UsernameHeaderView(Context context, String username, TLGen_ShareThemeBackdropOption backdrop) {
            super(context);
            setWillNotDraw(false);
            cycling = backdrop == null;
            colors = cycling ? usernameColors(colorIndex) : backdropColors(backdrop);
            for (int i = 0; i < slotIcons.length; ++i) {
                slotIcons[i] = (int) PATTERN[i * 4 + 3];
            }

            final int[] iconRes = { 0, R.drawable.wallet_gram_large, R.drawable.filled_crown_on, R.drawable.send_plane_24, R.drawable.star_small_inner };
            for (int i = 1; i < icons.length; ++i) {
                icons[i] = context.getResources().getDrawable(iconRes[i]).mutate();
            }
            setPatternColor(colors[2]);
            sparklePaint.setColor(Color.WHITE);

            usernameView = new TextView(context);
            usernameView.setTypeface(AndroidUtilities.getTypeface(TYPEFACE_USERNAME));
            usernameView.setTextColor(Color.WHITE);
            usernameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, USERNAME_SIZE_DP);
            usernameView.setSingleLine();
            usernameView.setGravity(Gravity.CENTER);
            final SpannableString text = new SpannableString("@" + username);
            text.setSpan(new CharacterStyle() {
                @Override
                public void updateDrawState(TextPaint tp) {
                    tp.baselineShift += Math.round(tp.getTextSize() * AT_DROP);
                }
            }, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            usernameView.setText(text);
            addView(usernameView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 0, USERNAME_TOP_DP, 0, 0));

            subtitleView = new TextView(context);
            subtitleView.setTextColor(colors[3]);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            subtitleView.setGravity(Gravity.CENTER);
            subtitleView.setText(getString(R.string.FragmentUsernameCollectible));
            addView(subtitleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 20, SUBTITLE_TOP_DP, 20, 0));
        }

        /**
         * The pill under the subtitle with the peer the username is the public link of, 0 for none. On the open card the
         * new pill crossfades with the old one, the text moves when there was none or is none anymore.
         */
        void setAssignedTo(int account, long did, Runnable onClick) {
            if (assignedDialogId == did) {
                return;
            }
            assignedDialogId = did;
            final boolean animated = isLaidOut();
            final int textTop = ((LayoutParams) subtitleView.getLayoutParams()).topMargin;
            final View oldPill = assignedPill;
            assignedPill = null;
            assignedBackground = null;
            if (oldPill != null) {
                if (animated) {
                    oldPill.setClickable(false);
                    oldPill.animate().alpha(0).scaleX(.8f).scaleY(.8f).setDuration(PILL_SWITCH).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                        .withEndAction(() -> removeView(oldPill)).start();
                } else {
                    removeView(oldPill);
                }
            }
            if (did != 0) {
                addAssignedPill(account, did, onClick);
            }
            placeText();
            requestLayout();
            if (!animated) {
                return;
            }
            if (assignedPill != null) {
                assignedPill.setAlpha(0);
                assignedPill.setScaleX(.8f);
                assignedPill.setScaleY(.8f);
                assignedPill.animate().alpha(1).scaleX(1).scaleY(1).setDuration(PILL_SWITCH).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
            }
            final float from = textDy + textTop - ((LayoutParams) subtitleView.getLayoutParams()).topMargin;
            if (textAnimator != null) {
                textAnimator.cancel();
            }
            if (from != 0) {
                setTextDy(from);
                textAnimator = ValueAnimator.ofFloat(from, 0);
                textAnimator.addUpdateListener(a -> setTextDy((float) a.getAnimatedValue()));
                textAnimator.setDuration(PILL_SWITCH);
                textAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                textAnimator.start();
            }
        }

        private void setTextDy(float dy) {
            textDy = dy;
            usernameView.setTranslationY(usernameDy + dy);
            subtitleView.setTranslationY(dy);
            invalidate();
        }

        private void addAssignedPill(int account, long did, Runnable onClick) {
            final TLObject peer = MessagesController.getInstance(account).getUserOrChat(did);
            final String name = peer instanceof TLGen_User ? UserObject.getFirstName((TLGen_User) peer) : peer instanceof TLGen_Chat ? ((TLGen_Chat) peer).title : "";

            // in whole pixels, so that the avatar is as far from the pill's left as from its top and bottom
            final int avatarSize = dp(16);
            final int avatarInset = dp(2);
            final int pillHeight = avatarSize + avatarInset * 2;

            final LinearLayout pill = new LinearLayout(getContext());
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            assignedBackground = new GradientDrawable();
            assignedBackground.setCornerRadius(pillHeight / 2f);
            assignedBackground.setColor(pillColor(colors));
            pill.setBackground(assignedBackground);
            pill.setOnClickListener(v -> onClick.run());

            final BackupImageView avatar = new BackupImageView(getContext());
            avatar.setRoundRadius(avatarSize / 2);
            final AvatarDrawable avatarDrawable = new AvatarDrawable();
            avatarDrawable.setInfo(peer);
            avatar.setForUserOrChat(peer, avatarDrawable);
            final LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(avatarSize, avatarSize);
            avatarParams.gravity = Gravity.CENTER_VERTICAL;
            avatarParams.leftMargin = avatarInset;
            pill.addView(avatar, avatarParams);

            final TextView textView = new TextView(getContext());
            textView.setTextColor(Color.WHITE);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            textView.setSingleLine();
            textView.setEllipsize(TextUtils.TruncateAt.END);
            textView.setText(Emoji.replaceEmoji(AndroidUtilities.replaceTags(LocaleController.formatString(R.string.FragmentUsernameAssignedToPeer, name)), textView.getPaint().getFontMetricsInt(), false));
            textView.setTranslationY(-dp(1));
            pill.addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 5.67f, 0, 8, 0));

            final LayoutParams pillParams = LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 32, ASSIGNED_TOP_DP, 32, 0);
            pillParams.height = pillHeight;
            addView(pill, pillParams);
            assignedPill = pill;
        }

        /** Transfer, Link to… and Sell, as the buttons on a gift's card. */
        void setButtons(Runnable transfer, Runnable assign, Runnable sell) {
            final LinearLayout layout = new LinearLayout(getContext());
            layout.setOrientation(LinearLayout.HORIZONTAL);
            final int[] icons = { R.drawable.filled_gift_transfer, R.drawable.filled_user_transfer, R.drawable.filled_gift_sell_on };
            final String[] texts = { getString(R.string.WalletTransfer), getString(R.string.FragmentUsernameAssign), getString(R.string.WalletSell) };
            final Runnable[] actions = { transfer, assign, sell };
            buttons = new StarGiftSheet.TopView.Button[icons.length];
            for (int i = 0; i < buttons.length; ++i) {
                final Runnable action = actions[i];
                buttons[i] = new StarGiftSheet.TopView.Button(getContext());
                buttons[i].set(icons[i], texts[i], false);
                buttons[i].textSize = BUTTON_LABEL_SIZE_DP;
                buttons[i].textView.setTranslationY(dp(BUTTON_LABEL_DY_DP));
                buttons[i].setBackground(Theme.createRadSelectorDrawable(pillColor(colors), 0x10FFFFFF, 16, 16));
                buttons[i].setOnClickListener(v -> action.run());
                ScaleStateListAnimator.apply(buttons[i], .075f, 1.5f);
                final LinearLayout.LayoutParams lp = LayoutHelper.createLinear(0, 56, 1, Gravity.FILL);
                lp.rightMargin = i != buttons.length - 1 ? dp(7.33f) : 0;
                layout.addView(buttons[i], lp);
            }
            addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 56, Gravity.BOTTOM, 9, 0, 9, 14));

            contentShift = BUTTONS_SHIFT_DP;
            placeText();
        }

        /** The username, the subtitle and the pill where the buttons and the pill put them. */
        private void placeText() {
            final float up = assignedPill == null ? 0 : buttons == null ? ASSIGNED_SHIFT_DP : ASSIGNED_SHIFT_DP + ASSIGNED_BUTTONS_SHIFT_DP;
            ((LayoutParams) usernameView.getLayoutParams()).topMargin = dp(USERNAME_TOP_DP + contentShift - up);
            ((LayoutParams) subtitleView.getLayoutParams()).topMargin = dp(SUBTITLE_TOP_DP + contentShift - up);
            if (assignedPill != null) {
                ((LayoutParams) assignedPill.getLayoutParams()).topMargin = dp(ASSIGNED_TOP_DP + contentShift - (buttons == null ? 0 : ASSIGNED_BUTTONS_SHIFT_DP));
            }
        }

        private void setButtonsColor(int color) {
            if (buttons == null) return;
            for (StarGiftSheet.TopView.Button button : buttons) {
                Theme.setSelectorDrawableColor(button.getBackground(), color, false);
            }
        }

        /** As the chips on a gift's backdrop. */
        private static int pillColor(int[] colors) {
            return ColorUtils.blendARGB(colors[1], colors[2], .25f);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            AndroidUtilities.cancelRunOnUIThread(switchColor);
            if (cycling) {
                AndroidUtilities.runOnUIThread(switchColor, COLOR_HOLD);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            AndroidUtilities.cancelRunOnUIThread(switchColor);
            if (switchAnimator != null) {
                switchAnimator.cancel();
            }
            if (swapAnimator != null) {
                swapAnimator.cancel();
            }
            if (scaleAnimator != null) {
                scaleAnimator.cancel();
            }
            if (textAnimator != null) {
                textAnimator.cancel();
            }
        }

        private void switchColor() {
            nextColors = usernameColors(++colorIndex);
            setGradient(1, nextColors);
            switchAnimator = ValueAnimator.ofFloat(0, 1);
            switchAnimator.addUpdateListener(a -> {
                switchProgress = (float) a.getAnimatedValue();
                setPatternColor(ColorUtils.blendARGB(colors[2], nextColors[2], switchProgress));
                subtitleView.setTextColor(ColorUtils.blendARGB(colors[3], nextColors[3], switchProgress));
                final int pill = ColorUtils.blendARGB(pillColor(colors), pillColor(nextColors), switchProgress);
                if (assignedBackground != null) {
                    assignedBackground.setColor(pill);
                }
                setButtonsColor(pill);
                invalidate();
            });
            switchAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    colors = nextColors;
                    switchProgress = 0;
                    setGradient(0, colors);
                    if (isAttachedToWindow()) {
                        AndroidUtilities.runOnUIThread(switchColor, COLOR_HOLD);
                    }
                }
            });
            switchAnimator.setDuration(COLOR_SWITCH);
            switchAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            switchAnimator.start();
            swapPattern();
        }

        /**
         * As the gift upgrade preview changes its pattern: every slot takes one new sign, the old one fading out and the new one
         * growing in with an overshoot, while the whole pattern swells out of the centre and back.
         */
        private void swapPattern() {
            final int[] signs = { 2, 3, 4 };
            int sign;
            do {
                sign = signs[Utilities.fastRandom.nextInt(signs.length)];
            } while (sign == slotsIcon);
            slotsIcon = sign;
            for (int i = 0; i < slotIcons.length; ++i) {
                previousSlotIcons[i] = slotIcons[i];
                if (slotIcons[i] != 0) {
                    slotIcons[i] = sign;
                }
            }

            if (swapAnimator != null) {
                swapAnimator.cancel();
            }
            swapAnimator = ValueAnimator.ofFloat(0, 1);
            swapAnimator.addUpdateListener(a -> {
                swapProgress = (float) a.getAnimatedValue();
                invalidate();
            });
            swapAnimator.setDuration(300);
            swapAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            swapAnimator.start();

            if (scaleAnimator != null) {
                scaleAnimator.cancel();
            }
            scaleAnimator = ValueAnimator.ofFloat(0, 1);
            scaleAnimator.addUpdateListener(a -> {
                final float x = (float) a.getAnimatedValue();
                patternScale = 1.0f + 0.6f * .125f * (float) Math.pow(2 * x - 2, 2) * x;
                invalidate();
            });
            scaleAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    patternScale = 1;
                    invalidate();
                }
            });
            scaleAnimator.setDuration(320);
            scaleAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            scaleAnimator.start();
        }

        private void setPatternColor(int color) {
            if (patternColor == color) {
                return;
            }
            patternColor = color;
            for (int i = 1; i < icons.length; ++i) {
                icons[i].setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            }
        }

        /** An elliptical gradient around the username: from the centre colour to the edge colour at the card's sides. */
        private void setGradient(int i, int[] colors) {
            final float w = Math.max(1, getWidth()), h = dp(220);
            final RadialGradient gradient = new RadialGradient(0, 0, w / 2f, colors[0], colors[1], Shader.TileMode.CLAMP);
            gradientMatrix.reset();
            gradientMatrix.postScale(1, h / w);
            gradientMatrix.postTranslate(w / 2f, dp(USERNAME_CENTER_DP + contentShift));
            gradient.setLocalMatrix(gradientMatrix);
            backgroundPaints[i].setShader(gradient);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            // a long username shrinks to the card's width keeping the top of its letters in place
            final int available = MeasureSpec.getSize(widthMeasureSpec) - dp(64);
            float size = USERNAME_SIZE_DP;
            usernameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
            final float width = usernameView.getPaint().measureText(usernameView.getText().toString());
            if (width > available && width > 0) {
                size = Math.max(20, size * available / width);
                usernameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
            }
            final Paint paint = usernameView.getPaint();
            paint.getTextBounds("k", 0, 1, letterBounds);
            final float lettersTop = -paint.getFontMetrics().top + letterBounds.top;
            usernameDy = lettersTop * (USERNAME_SIZE_DP / size - 1);
            usernameView.setTranslationY(usernameDy + textDy);
            final String text = usernameView.getText().toString();
            paint.getTextBounds(text, 0, text.length(), textBounds);
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            setGradient(0, colors);
            if (nextColors != null) {
                setGradient(1, nextColors);
            }
            final float r = dp(RADIUS_DP);
            clipPath.rewind();
            clipPath.addRoundRect(0, 0, w, h + r, r, r, Path.Direction.CW);
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            canvas.save();
            canvas.clipPath(clipPath);
            backgroundPaints[0].setAlpha(0xFF);
            canvas.drawRect(0, 0, getWidth(), getHeight(), backgroundPaints[0]);
            if (switchProgress > 0) {
                backgroundPaints[1].setAlpha((int) (0xFF * switchProgress));
                canvas.drawRect(0, 0, getWidth(), getHeight(), backgroundPaints[1]);
            }
            final float textWidth = usernameView.getPaint().measureText(usernameView.getText().toString());
            final float left = usernameView.getX() + (usernameView.getWidth() - textWidth) / 2f, right = left + textWidth;
            final float baseline = usernameView.getY() + usernameView.getBaseline();
            // the pattern gives way to a long username
            textArea.set(left + textBounds.left, baseline + textBounds.top, left + textBounds.right, baseline + textBounds.bottom);
            textArea.inset(-dp(4), -dp(4));
            // the card is drawn for a 360dp width, centred on a wider one
            final float dx = (getWidth() - dp(360)) / 2f;
            final float centerX = getWidth() / 2f, centerY = getHeight() / 2f;
            for (int i = 0; i < PATTERN.length; i += 4) {
                final float cx = dx + dp(PATTERN[i]), cy = dp(PATTERN[i + 1] + PATTERN_DY_DP), half = dp(PATTERN[i + 2]) / 2f;
                if (textArea.intersects(cx - half, cy - half, cx + half, cy + half)) {
                    continue;
                }
                // the signs fade out towards the card's sides
                final float side = Math.abs(PATTERN[i] - 180) / 180f;
                final float fade = 1f - .55f * Utilities.clamp((side - .55f) / .45f, 1, 0);
                final float x = centerX + (cx - centerX) * patternScale, y = centerY + (cy - centerY) * patternScale;
                final float r = half * patternScale;
                final int slot = i / 4;
                if (slotIcons[slot] == 0) {
                    drawSparkle(canvas, x, y, r, (int) (0x33 * fade));
                    continue;
                }
                if (swapProgress < 1) {
                    drawIcon(canvas, previousSlotIcons[slot], x, y, r, (int) (0x44 * fade * (1 - swapProgress)));
                    canvas.save();
                    final float scale = overshoot.getInterpolation(swapProgress);
                    canvas.scale(scale, scale, x, y);
                    drawIcon(canvas, slotIcons[slot], x, y, r, (int) (0x44 * fade));
                    canvas.restore();
                } else {
                    drawIcon(canvas, slotIcons[slot], x, y, r, (int) (0x44 * fade));
                }
            }
            super.dispatchDraw(canvas);
            final float lettersTop = baseline + letterBounds.top;
            for (int i = 0; i < TEXT_SPARKLES.length; i += 4) {
                final float x = (TEXT_SPARKLES[i] == 0 ? left : right) + dp(TEXT_SPARKLES[i + 1]);
                drawSparkle(canvas, x, lettersTop - dp(TEXT_SPARKLES[i + 2]), dp(TEXT_SPARKLES[i + 3]) / 2f, 0x33);
            }
            drawTwinkles(canvas, left, right, lettersTop, baseline);
            canvas.restore();
        }

        private void drawIcon(Canvas canvas, int icon, float cx, float cy, float half, int alpha) {
            final Drawable d = icons[icon];
            // the Gram's gem fills less of its box than the other signs do theirs
            final float r = icon == 1 ? half * 1.26f : half;
            d.setBounds((int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r));
            d.setAlpha(alpha);
            if (icon != 1) {
                d.draw(canvas);
                return;
            }
            // the Gram has its sparkle cut out of it
            final float size = r * 2;
            sparklePath(d.getBounds().left + size * .582f, d.getBounds().top + size * .43f, size * .143f);
            canvas.save();
            if (Build.VERSION.SDK_INT >= 26) {
                canvas.clipOutPath(sparkle);
            } else {
                canvas.clipPath(sparkle, Region.Op.DIFFERENCE);
            }
            d.draw(canvas);
            canvas.restore();
        }

        /** White sparkles flash up one by one at random places around the username, a few at a time. */
        private void drawTwinkles(Canvas canvas, float left, float right, float top, float bottom) {
            final long now = SystemClock.elapsedRealtime();
            if (now >= nextTwinkle) {
                for (int i = 0; i < TWINKLES_MAX; ++i) {
                    if (twinkleStart[i] == 0 || now - twinkleStart[i] >= TWINKLE_DURATION) {
                        placeTwinkle(i, left, right, top, bottom);
                        twinkleStart[i] = now;
                        break;
                    }
                }
                nextTwinkle = now + 350 + Utilities.fastRandom.nextInt(400);
            }
            for (int i = 0; i < TWINKLES_MAX; ++i) {
                if (twinkleStart[i] == 0) {
                    continue;
                }
                final float t = (now - twinkleStart[i]) / (float) TWINKLE_DURATION;
                if (t >= 1) {
                    continue;
                }
                final float v = (float) Math.sin(Math.PI * t);
                drawSparkle(canvas, twinkles[i * 4], twinkles[i * 4 + 1], dp(twinkles[i * 4 + 2]) / 2f * (.5f + .5f * v), (int) (0xE6 * v));
            }
            postInvalidateOnAnimation();
        }

        /** A place just off the letters: beside them mostly, sometimes over or under, apart from the other sparkles. */
        private void placeTwinkle(int index, float left, float right, float top, float bottom) {
            final Random random = Utilities.fastRandom;
            float x = 0, y = 0;
            for (int attempt = 0; attempt < 8; ++attempt) {
                if (random.nextInt(3) > 0) {
                    x = random.nextBoolean() ? left - dp(6 + random.nextFloat() * 10) : right + dp(6 + random.nextFloat() * 10);
                    y = top + (bottom - top) * random.nextFloat();
                } else {
                    x = left + (right - left) * random.nextFloat();
                    y = random.nextBoolean() ? top - dp(6 + random.nextFloat() * 8) : bottom + dp(10 + random.nextFloat() * 6);
                }
                boolean free = true;
                for (int j = 0; j < TWINKLES_MAX; ++j) {
                    if (j != index && twinkleStart[j] != 0 && Math.hypot(twinkles[j * 4] - x, twinkles[j * 4 + 1] - y) < dp(24)) {
                        free = false;
                        break;
                    }
                }
                if (free) {
                    break;
                }
            }
            twinkles[index * 4] = x;
            twinkles[index * 4 + 1] = y;
            twinkles[index * 4 + 2] = 3.5f + random.nextFloat() * 2.5f;
        }

        /** A four-pointed sparkle. */
        private void drawSparkle(Canvas canvas, float cx, float cy, float r, int alpha) {
            sparklePath(cx, cy, r);
            sparklePaint.setAlpha(alpha);
            canvas.drawPath(sparkle, sparklePaint);
        }

        private void sparklePath(float cx, float cy, float r) {
            final float w = r * .28f;
            sparkle.rewind();
            sparkle.moveTo(cx, cy - r);
            sparkle.quadTo(cx + w * .3f, cy - w * .3f, cx + r, cy);
            sparkle.quadTo(cx + w * .3f, cy + w * .3f, cx, cy + r);
            sparkle.quadTo(cx - w * .3f, cy + w * .3f, cx - r, cy);
            sparkle.quadTo(cx - w * .3f, cy - w * .3f, cx, cy - r);
        }
    }

}

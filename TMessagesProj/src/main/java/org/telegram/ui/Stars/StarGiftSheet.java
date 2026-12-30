package org.telegram.ui.Stars;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.formatDuration;
import static org.telegram.messenger.AndroidUtilities.lerp;
import static org.telegram.messenger.AndroidUtilities.randomOf;
import static org.telegram.messenger.AndroidUtilities.replaceArrows;
import static org.telegram.messenger.LocaleController.formatNumber;
import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.formatPluralStringComma;
import static org.telegram.messenger.LocaleController.formatSpannable;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.MessagesController.findUpdates;
import static org.telegram.ui.Stars.StarsController.findAttribute;
import static org.telegram.ui.Stars.StarsController.findAttributes;
import static org.telegram.ui.Stars.StarsController.showNoSupportDialog;
import static org.telegram.ui.Stars.StarsIntroActivity.addAvailabilityRow;
import static org.telegram.ui.Stars.StarsIntroActivity.replaceStars;
import static org.telegram.ui.Stars.StarsIntroActivity.replaceStarsWithPlain;
import static org.telegram.ui.Stars.StarsIntroActivity.setGiftImage;
import static org.telegram.ui.bots.AffiliateProgramFragment.percents;

import org.telegram.messenger.FileLog;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.LayoutTransition;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.graphics.BitmapShader;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.CornerPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.OvalShape;
import android.os.Build;
import android.os.Bundle;
import android.text.Layout;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewPropertyAnimator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.LongSparseArray;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.AppGlobalConfig;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.BirthdayController;
import org.telegram.messenger.BotWebViewVibrationEffect;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ChatThemeController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.messenger.GiftAuctionController;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.messenger.utils.CountdownTimer;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.messenger.utils.tlutils.TLStarGiftAttributeHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.AccountFrozenAlert;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.ActionBar.theme.ThemeKey;
import org.telegram.ui.Cells.SessionCell;
import org.telegram.ui.Cells.ShareDialogCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AnimatedEmojiSpan;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BottomSheetLayouted;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ButtonSpan;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.CompatDrawable;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EllipsizeSpanAnimator;
import org.telegram.ui.Components.FireworksOverlay;
import org.telegram.ui.Components.HorizontalRoundTabsLayout;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LinkPath;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.LoadingSpan;
import org.telegram.ui.Components.Premium.LimitPreviewView;
import org.telegram.ui.Components.Premium.LimitReachedBottomSheet;
import org.telegram.ui.Components.Premium.PremiumFeatureBottomSheet;
import org.telegram.ui.Components.RLottieDrawable;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Components.TableView;
import org.telegram.ui.Components.Text;
import org.telegram.ui.Components.TextHelper;
import org.telegram.ui.Components.ViewPagerFixed;
import org.telegram.ui.Components.spoilers.SpoilersTextView;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Gifts.OnchainGiftOffers;
import org.telegram.ui.Gifts.OnchainOfferSheet;
import org.telegram.ui.Gifts.GiftMessageBottomSheet;
import org.telegram.ui.Gifts.GiftMessageView;
import org.telegram.ui.Gifts.GiftRecipientSheet;
import org.telegram.ui.Gifts.GiftSheet;
import org.telegram.ui.Gifts.ProfileGiftsContainer;
import org.telegram.ui.Gifts.ResaleGiftsFragment;
import org.telegram.ui.GradientClip;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Gifts.OnchainGiftSale;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.Wallet.WalletActivity;
import org.telegram.ui.PremiumPreviewFragment;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.StatisticActivity;
import org.telegram.ui.Stories.DarkThemeResourceProvider;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.Stories.recorder.HintView2;
import org.telegram.ui.Stories.recorder.StoryEntry;
import org.telegram.ui.Stories.recorder.StoryRecorder;
import org.telegram.ui.TON.TONIntroActivity;
import org.telegram.ui.TwoStepVerificationActivity;
import org.telegram.ui.TwoStepVerificationSetupActivity;
import org.telegram.ui.ViewPagerActivity;
import org.telegram.ui.bots.AffiliateProgramFragment;
import org.telegram.ui.bots.BotWebViewSheet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import android.graphics.Typeface;

public class StarGiftSheet extends BottomSheetWithRecyclerListView implements NotificationCenter.NotificationCenterDelegate {

    private final long dialogId;
    private ContainerView container;
    private ViewPagerFixed viewPager;
    private FireworksOverlay fireworksOverlay;
    private final View bottomView;

    private StarGiftSheet left, right;

    private final ActionView actionView;
    private final TopView topView;

    private final LinearLayout infoLayout;
    private final LinkSpanDrawable.LinksTextView beforeTableTextView;
    private final TableView tableView;
    private final LinkSpanDrawable.LinksTextView afterTableTextView;
    private final ButtonWithCounterView button;
    /** "Send as a Gift" under Buy, see {@link #setSendAsGift}. */
    private final ButtonWithCounterView sendAsGiftButton;
    private boolean sendAsGift;
    private GiftRecipientSheet recipientPicker;
    private final FrameLayout buttonContainer;
    private final LinkSpanDrawable.LinksTextView underButtonLinkTextView;
    private final FrameLayout underButtonContainer;
    private final View buttonShadow;
    private final FrameLayout bottomBulletinContainer;
    private UpgradePricesSheet upgradeSheet;

    private boolean upgradedOnce = false;

    private final LinearLayout upgradeLayout;
    private final AffiliateProgramFragment.FeatureCell[] upgradeFeatureCells;
    private final View checkboxSeparator;
    private final LinearLayout checkboxLayout;
    private final CheckBox2 checkbox;
    private final TextView checkboxTextView;
    private final LinearLayout walletDisplayLayout;
    private final CheckBox2 walletDisplayCheckbox;

    private boolean onlyWearInfo;
    private final LinearLayout wearLayout;
    private final TextView wearTitle;
    private final TextView wearSubtitle;
    private final AffiliateProgramFragment.FeatureCell[] wearFeatureCells;

    private final LinearLayout craftLayout;
    private final AffiliateProgramFragment.FeatureCell[] craftFeatureCells;

    private boolean myProfile;
    private TLGen_SavedStarGift savedStarGift;
    private StarsController.IGiftsList giftsList;

    private MessageObject messageObject;
    private String slug;
    private TL_stars.TL_starGiftUnique slugStarGift;
    private boolean resale;
    private boolean messageObjectRepolling;
    private boolean messageObjectRepolled;
    private boolean userStarGiftRepolling;
    private boolean userStarGiftRepolled;

    private Roller roller;
    private boolean rolling;

    private Utilities.Callback<Boolean> closeParentSheet;
    public StarGiftSheet setCloseParentSheet(Utilities.Callback<Boolean> closeParentSheet) {
        this.closeParentSheet = closeParentSheet;
        return this;
    }

    public interface BoughtGiftCallback {
        void onBoughtGift(TL_stars.TL_starGiftUnique gift, long dialogId, boolean fragmentsImmediately);
    }

    private BoughtGiftCallback boughtGift;

    private boolean offerToBuyButton;

    /** A gift out of the market that is open to offers: "Offer to Buy" is the main button, not only a menu item. */
    public StarGiftSheet setOfferToBuyButton(boolean value) {
        offerToBuyButton = value;
        return this;
    }

    /** only the Gift Market calls this: its sheet layout, the content stays the same */
    public StarGiftSheet setMarketHeader(boolean value) {
        topView.marketHeader = value;
        if (value) {
            infoLayout.setPadding(infoLayout.getPaddingLeft(), dp(18), infoLayout.getPaddingRight(), infoLayout.getPaddingBottom());
            final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) tableView.getLayoutParams();
            lp.bottomMargin = dp(9.33f);
            tableView.setLayoutParams(lp);
            topView.imageView[0].setOnClickListener(v -> {
                final RLottieDrawable d = topView.imageView[0].getImageReceiver().getLottieAnimation();
                if (d == null || d.isRunning()) return;
                d.setCurrentFrame(0, false);
                d.restart();
            });
            if (topView.subtitleView[0] != null) {
                topView.subtitleView[0].setTypeface(Typeface.DEFAULT);
            }
        }
        return this;
    }

    /** small market-filter mark in the rarity pill style: accent at 13% + a 1.33 dp accent magnifier */
    private static class MarketFilterDot extends View {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);

        MarketFilterDot(Context context, int accent) {
            super(context);
            bg.setColor(Theme.multAlpha(accent, .13f));
            glyph.setColor(accent);
            glyph.setStyle(Paint.Style.STROKE);
            glyph.setStrokeWidth(dp(1.33f));
            glyph.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final float cx = getWidth() / 2f, cy = getHeight() / 2f;
            canvas.drawCircle(cx, cy, dp(10.5f), bg);
            final float lx = cx - dp(.9f), ly = cy - dp(.9f), lr = dp(3.1f);
            canvas.drawCircle(lx, ly, lr, glyph);
            final float k = (float) Math.sqrt(.5);
            canvas.drawLine(lx + lr * k + dp(.5f), ly + lr * k + dp(.5f), cx + dp(3.6f), cy + dp(3.6f), glyph);
        }
    }

    /** attribute rows filter the market */
    public interface MarketAttributeFilter {
        void onFilter(TL_stars.TL_starGiftUnique gift, TLGen_StarGiftAttribute attribute);
    }
    private MarketAttributeFilter marketAttributeFilter;

    /** Call before {@link #set}: the Model / Backdrop / Symbol rows become one-tap market filters. */
    public StarGiftSheet setMarketAttributeFilter(MarketAttributeFilter filter) {
        marketAttributeFilter = filter;
        return this;
    }

    private int marketAccentColor() {
        return Theme.getColor(Theme.key_windowBackgroundWhiteValueText, resourcesProvider);
    }

    /** keeps the rarity pill whole: "value…" + " " + pill fits the row width */
    private static void fitValueBeforePill(TextView tv, CharSequence full) {
        final int avail = tv.getWidth() - tv.getPaddingLeft() - tv.getPaddingRight();
        if (avail <= 0 || !(full instanceof Spanned)) return;
        final Spanned sp = (Spanned) full;
        final ButtonSpan[] pills = sp.getSpans(0, sp.length(), ButtonSpan.class);
        CharSequence result = full;
        if (Layout.getDesiredWidth(full, tv.getPaint()) > avail) {
            if (pills.length == 0) {
                result = TextUtils.ellipsize(full, tv.getPaint(), avail, TextUtils.TruncateAt.END);
            } else {
                final int start = Math.max(0, sp.getSpanStart(pills[0]) - 1);
                final CharSequence value = full.subSequence(0, start), suffix = full.subSequence(start, full.length());
                final float suffixW = Layout.getDesiredWidth(suffix, tv.getPaint());
                result = TextUtils.concat(TextUtils.ellipsize(value, tv.getPaint(), Math.max(0, avail - suffixW - dp(1)), TextUtils.TruncateAt.END), suffix);
            }
        }
        if (!TextUtils.equals(result, tv.getText())) tv.setText(result);
    }

    /** attribute row → market filter: whole row pressable, filter mark on the right. */
    private void decorateMarketAttributeRow(TableRow row, Runnable filter) {
        if (row == null || row.getChildCount() < 2) return;
        final View contentView = row.getChildAt(1);
        if (contentView instanceof TableView.TableRowContent) {
            final TableView.TableRowContent content = (TableView.TableRowContent) contentView;
            if (content.getChildCount() > 0 && content.getChildAt(0) instanceof TextView) {
                final TextView text = (TextView) content.getChildAt(0);
                if (text.getText() instanceof Spanned) {
                    for (ButtonSpan b : ((Spanned) text.getText()).getSpans(0, text.length(), ButtonSpan.class)) {
                        b.leadingGap = dp(1);
                        final int accent = marketAccentColor();
                        if (b.forcedColor == null) b.forcedColor = accent;
                        b.backgroundAlpha = b.forcedColor == accent ? .12f : .14f;
                    }
                    text.setText(text.getText());
                }
                text.setSingleLine(true);
                text.setMaxLines(1);
                text.setEllipsize(null);
                final CharSequence full = text.getText();
                text.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                    if (r - l != or - ol) AndroidUtilities.runOnUIThread(() -> fitValueBeforePill(text, full));
                });
            }
        }
        if (contentView instanceof ViewGroup) {
            final ViewGroup content = (ViewGroup) contentView;
            content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight() + dp(25), content.getPaddingBottom());
            content.setClipToPadding(false);
            final MarketFilterDot dot = new MarketFilterDot(getContext(), marketAccentColor());
            dot.setContentDescription(getString(R.string.GiftMarketFilterButton));
            dot.setOnClickListener(v -> row.performClick());
            ScaleStateListAnimator.apply(dot, .15f, 1.5f);
            content.addView(dot, LayoutHelper.createFrame(36, 36, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, -9, -34.5f, -9));
        }
        row.setBackground(null);
        row.setClickable(true);
        row.setOnClickListener(v -> filter.run());
    }

    public StarGiftSheet setOnBoughtGift(BoughtGiftCallback boughtGift) {
        this.boughtGift = boughtGift;
        return this;
    }

    public StarGiftSheet(Context context, int currentAccount, long dialogId, Theme.ResourcesProvider resourcesProvider) {
        this(context, currentAccount, dialogId, resourcesProvider, null);
    }

    public StarGiftSheet(Context context, int currentAccount, long dialogId, Theme.ResourcesProvider resourcesProvider, View parentDecorView) {
        super(context, null, false, false, false, resourcesProvider);
        this.currentAccount = currentAccount;
        this.dialogId = dialogId;
        topPadding = Math.max(0.05f, (float) dp(82) / (AndroidUtilities.displaySize.y + AndroidUtilities.statusBarHeight));

        occupyNavigationBar = true;
        containerView = new FrameLayout(context) {
            @Override
            public void setTranslationY(float translationY) {
                super.setTranslationY(translationY);
                if (actionView != null && actionView.getVisibility() == View.VISIBLE) {
                    actionView.invalidate();
                }
            }
        };
        container = new ContainerView(context);
        viewPager = new ViewPagerFixed(context) {
            @Override
            protected void swapViews() {
                super.swapViews();
                if (currentPosition != (hasNeighbour(false) ? 1 : 0)) {
                    final boolean r = currentPosition > (hasNeighbour(false) ? 1 : 0);
                    AndroidUtilities.runOnUIThread(() -> {
                        final TLGen_SavedStarGift gift = getNeighbourSavedGift(r);
                        if (gift != null) {
                            firstSet = true;
                            set(gift, giftsList);
                        } else {
                            final TL_stars.TL_starGiftUnique giftUnique = getNeighbourSlugGift(r);
                            if (giftUnique != null) {
                                firstSet = true;
                                set(giftUnique.slug, giftUnique, giftsList);
                            }
                        }
                        overrideNextIndex = -1;
                        if (Bulletin.getVisibleBulletin() != null) {
                            Bulletin.getVisibleBulletin().hide(false, 0);
                        }
                    });
                }
            }

            @Override
            protected void setTranslationX(View view, float tx) {
                if (getMeasuredWidth() <= 0) {
                    view.setTranslationX(tx);
//                    if (view instanceof ViewGroup && ((ViewGroup) view).getChildAt(0) instanceof ContainerView) {
//                        ((ContainerView) ((ViewGroup) view).getChildAt(0)).setDimAlpha(0);
//                    }
                    return;
                }
                final float t = Utilities.clamp(tx / getMeasuredWidth(), +1, -1);
                view.setTranslationX(tx + -t * 2 * backgroundPaddingLeft);
                view.setPivotX(t > 0 ? 0 : view.getMeasuredWidth());
                view.setCameraDistance(view.getMeasuredHeight() * 3.4f);
                view.setScaleX(1.0f - Math.abs(t * .25f));
                view.setRotationY(t * 10);
                View child = view instanceof FrameLayout && ((FrameLayout) view).getChildCount() > 0 ? ((FrameLayout) view).getChildAt(0) : null;
                if (left != null && child == left.container && left.actionView != null) {
                    left.actionView.invalidate();
                }
                if (child == container && actionView != null) {
                    actionView.invalidate();
                }
                if (right != null && child == right.container && right.actionView != null) {
                    right.actionView.invalidate();
                }
            }

            @Override
            protected float getAvailableTranslationX() {
                // setTranslationX() pulls the pages together by the side paddings: this is how far they really go
                return Math.max(1, getMeasuredWidth() - 2 * backgroundPaddingLeft);
            }

            @Override
            protected void dispatchDraw(Canvas canvas) {
                // the neighbours never show past the sheet's sides (in landscape the screen is wider than the sheet)
                canvas.save();
                canvas.clipRect(backgroundPaddingLeft, -getHeight(), getWidth() - backgroundPaddingLeft, getHeight() * 2);
                super.dispatchDraw(canvas);
                canvas.restore();
            }

            @Override
            protected boolean canScroll(MotionEvent e) {
                return currentPage == null || currentPage.is(PAGE_INFO);
            }
        };
        viewPager.setAdapter(new ViewPagerFixed.Adapter() {
            @Override
            public int getItemCount() {
                return 1 + (hasNeighbour(false) ? 1 : 0) + (hasNeighbour(true) ? 1 : 0);
            }

            @Override
            public View createView(int viewType) {
                View thisContainer;
                if (viewType == 0) {
                    setupNeighbour(false, false);
                    if (left == null) return null;
                    thisContainer = left.container;
                } else if (viewType == 1) {
                    thisContainer = container;
                } else if (viewType == 2) {
                    setupNeighbour(true, false);
                    if (right == null) return null;
                    thisContainer = right.container;
                } else return null;
                AndroidUtilities.removeFromParent(thisContainer);
                final FrameLayout frameLayout = new FrameLayout(context);
                frameLayout.addView(thisContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
                return frameLayout;
            }

            @Override
            public void bindView(View view, int position, int viewType) {
                View newContainer;
                if (viewType == 0) {
                    setupNeighbour(false, true);
                    if (left == null) return;
                    newContainer = left.container;
                } else if (viewType == 2) {
                    setupNeighbour(true, true);
                    if (right == null) return;
                    newContainer = right.container;
                } else return;
                FrameLayout parent = (FrameLayout) view;
                parent.removeAllViews();
                AndroidUtilities.removeFromParent(newContainer);
                parent.addView(newContainer);
            }

            @Override
            public int getItemViewType(int position) {
                position -= hasNeighbour(false) ? 1 : 0;
                return 1 + position;
            }
        });
        updateViewPager();
        bottomView = new View(context);
        ThemeBind.backgroundColor(bottomView, Theme.key_dialogBackground, resourcesProvider);
        final FrameLayout.LayoutParams bottomViewLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 50, Gravity.BOTTOM);
        // only under the sheet: in landscape it is narrower than the screen
        bottomViewLayoutParams.leftMargin = bottomViewLayoutParams.rightMargin = backgroundPaddingLeft;
        containerView.addView(bottomView, bottomViewLayoutParams);
        containerView.addView(viewPager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

        fixNavigationBarKey(Theme.key_dialogBackground);

        AndroidUtilities.removeFromParent(recyclerListView);
        container.addView(recyclerListView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
        // The list only holds spacers under the sheet's own content. Focused out of touch mode (typing on a keyboard in
        // a sheet opened over this one, then closing it) it got the system focus highlight over its whole area: the
        // content's background turned gray and stayed gray.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            recyclerListView.setDefaultFocusHighlightEnabled(false);
        }

        infoLayout = new LinearLayout(context) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                if (!currentPage.is(PAGE_INFO)) return false;
                return super.dispatchTouchEvent(ev);
            }
        };
        infoLayout.setOrientation(LinearLayout.VERTICAL);
        infoLayout.setPadding(backgroundPaddingLeft + dp(14), dp(16), backgroundPaddingLeft + dp(14), dp(12 + 48 + 8));
        container.addView(infoLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL_HORIZONTAL | Gravity.TOP));

        // an on-chain gift operation of the wallet: "+693.84 GRAM" and its value over the table (designs "OfferTransaction_*")
        walletAmountLayout = new LinearLayout(context);
        walletAmountLayout.setOrientation(LinearLayout.VERTICAL);
        walletAmountView = new TextView(context);
        walletAmountView.setSingleLine(true);
        walletAmountView.setGravity(Gravity.CENTER);
        walletAmountView.setIncludeFontPadding(false);
        walletAmountView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 40);
        walletAmountView.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(walletAmountView, Theme.key_featuredStickers_addButton, resourcesProvider);
        walletAmountLayout.addView(walletAmountView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, Gravity.CENTER_HORIZONTAL));
        walletUsdView = new TextView(context);
        walletUsdView.setGravity(Gravity.CENTER);
        walletUsdView.setIncludeFontPadding(false);
        walletUsdView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        ThemeBind.textColor(walletUsdView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        walletAmountLayout.addView(walletUsdView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 20, Gravity.CENTER_HORIZONTAL, 0, 3, 0, 0));
        infoLayout.addView(walletAmountLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 16));
        walletAmountLayout.setVisibility(View.GONE);

        beforeTableTextView = new LinkSpanDrawable.LinksTextView(context, resourcesProvider);
        ThemeBind.textColor(beforeTableTextView, Theme.key_dialogTextGray2, resourcesProvider);
        beforeTableTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        beforeTableTextView.setGravity(Gravity.CENTER);
        beforeTableTextView.setLineSpacing(dp(2), 1f);
        ThemeBind.linkTextColor(beforeTableTextView, Theme.key_chat_messageLinkIn, resourcesProvider);
        beforeTableTextView.setDisablePaddingsOffsetY(true);
        infoLayout.addView(beforeTableTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 4, -2, 4, 16));
        beforeTableTextView.setVisibility(View.GONE);

        tableView = new TableView(context, resourcesProvider);

        infoLayout.addView(tableView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        afterTableTextView = new LinkSpanDrawable.LinksTextView(context, resourcesProvider);
        ThemeBind.textColor(afterTableTextView, Theme.key_dialogTextGray2, resourcesProvider);
        afterTableTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        afterTableTextView.setGravity(Gravity.CENTER);
        afterTableTextView.setLineSpacing(dp(2), 1f);
        ThemeBind.linkTextColor(afterTableTextView, Theme.key_featuredStickers_addButton, resourcesProvider);
        afterTableTextView.setDisablePaddingsOffsetY(true);
        afterTableTextView.setPadding(dp(5), 0, dp(5), 0);
        infoLayout.addView(afterTableTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 4, 2, 4, 8));
        afterTableTextView.setVisibility(View.GONE);

        walletDisplayLayout = new LinearLayout(context);
        walletDisplayLayout.setPadding(dp(12), dp(8), dp(12), dp(8));
        walletDisplayLayout.setOrientation(LinearLayout.HORIZONTAL);
        ThemeBind.selectorBackground(walletDisplayLayout, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), 21, 21), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        walletDisplayCheckbox = new CheckBox2(context, 24, resourcesProvider);
        walletDisplayCheckbox.setColor(Theme.key_radioBackgroundChecked, Theme.key_checkboxDisabled, Theme.key_checkboxCheck);
        walletDisplayCheckbox.setDrawUnchecked(true);
        walletDisplayCheckbox.setChecked(false, false);
        walletDisplayCheckbox.setDrawBackgroundAsArc(10);
        walletDisplayLayout.addView(walletDisplayCheckbox, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
        final TextView walletDisplayTextView = new TextView(context);
        ThemeBind.textColor(walletDisplayTextView, Theme.key_dialogTextBlack, resourcesProvider);
        walletDisplayTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        walletDisplayTextView.setText(getString(R.string.Gift2AlsoShowInMyGifts));
        walletDisplayLayout.addView(walletDisplayTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 9, 0, 0, 0));
        infoLayout.addView(walletDisplayLayout, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, -4, 0, 4));
        ScaleStateListAnimator.apply(walletDisplayLayout, 0.025f, 1.5f);
        walletDisplayLayout.setOnClickListener(v -> toggleWalletDisplay());
        walletDisplayLayout.setVisibility(View.GONE);

        upgradeLayout = new LinearLayout(context) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                if (!currentPage.is(PAGE_UPGRADE)) return false;
                return super.dispatchTouchEvent(ev);
            }
        };
        upgradeLayout.setOrientation(LinearLayout.VERTICAL);
        upgradeLayout.setPadding(dp(4) + backgroundPaddingLeft, dp(24), dp(4) + backgroundPaddingLeft, dp(12 + 48 + 6));
        container.addView(upgradeLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL_HORIZONTAL | Gravity.TOP));

        upgradeFeatureCells = new AffiliateProgramFragment.FeatureCell[3];
        upgradeFeatureCells[0] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
        upgradeFeatureCells[0].set(R.drawable.menu_feature_unique, getString(R.string.Gift2UpgradeFeature1Title), getString(R.string.GiftsFeature1Text));
        upgradeLayout.addView(upgradeFeatureCells[0], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        upgradeFeatureCells[1] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
        upgradeFeatureCells[1].set(R.drawable.menu_feature_tradable, getString(R.string.Gift2UpgradeFeature3Title), getString(R.string.GiftsFeature2Text));
        upgradeLayout.addView(upgradeFeatureCells[1], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        upgradeFeatureCells[2] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
        upgradeFeatureCells[2].set(R.drawable.menu_wear, getString(R.string.GiftsFeature3Title), getString(R.string.GiftsFeature3Text));
        upgradeLayout.addView(upgradeFeatureCells[2], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        checkboxSeparator = new View(context);
        ThemeBind.backgroundColor(checkboxSeparator, Theme.key_divider, resourcesProvider);
        upgradeLayout.addView(checkboxSeparator, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 1.0f / AndroidUtilities.density, Gravity.FILL_HORIZONTAL, 17, -4, 17, 6));

        checkboxLayout = new LinearLayout(context);
        checkboxLayout.setPadding(dp(12), dp(8), dp(12), dp(8));
        checkboxLayout.setOrientation(LinearLayout.HORIZONTAL);
        ThemeBind.selectorBackground(checkboxLayout, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), 6, 6), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        checkbox = new CheckBox2(context, 24, resourcesProvider);
        checkbox.setColor(Theme.key_radioBackgroundChecked, Theme.key_checkboxDisabled, Theme.key_checkboxCheck);
        checkbox.setDrawUnchecked(true);
        checkbox.setChecked(false, false);
        checkbox.setDrawBackgroundAsArc(10);
        checkboxLayout.addView(checkbox, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
        checkboxTextView = new TextView(context);
        ThemeBind.textColor(checkboxTextView, Theme.key_dialogTextBlack, resourcesProvider);
        checkboxTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        checkboxTextView.setText(LocaleController.getString(R.string.Gift2AddSenderName));
        checkboxLayout.addView(checkboxTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 9, 0, 0, 0));
        upgradeLayout.addView(checkboxLayout, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 4));
        ScaleStateListAnimator.apply(checkboxLayout, 0.025f, 1.5f);

        {
            wearLayout = new LinearLayout(context) {
                @Override
                public boolean dispatchTouchEvent(MotionEvent ev) {
                    if (!currentPage.is(PAGE_WEAR)) return false;
                    return super.dispatchTouchEvent(ev);
                }
            };
            wearLayout.setOrientation(LinearLayout.VERTICAL);
            wearLayout.setPadding(dp(4) + backgroundPaddingLeft, dp(20), dp(4) + backgroundPaddingLeft, dp(12 + 48 + 6));
            container.addView(wearLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL_HORIZONTAL | Gravity.TOP));

            wearTitle = new TextView(context);
            ThemeBind.textColor(wearTitle, Theme.key_dialogTextBlack, resourcesProvider);
            wearTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            wearTitle.setGravity(Gravity.CENTER);
            wearTitle.setTypeface(AndroidUtilities.bold());
            wearLayout.addView(wearTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 20, 0, 20, 0));

            wearSubtitle = new TextView(context);
            ThemeBind.textColor(wearSubtitle, Theme.key_dialogTextBlack, resourcesProvider);
            wearSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            wearSubtitle.setGravity(Gravity.CENTER);
            wearSubtitle.setText(LocaleController.getString(R.string.Gift2WearSubtitle));
            wearLayout.addView(wearSubtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 20, 6, 20, 24));

            wearFeatureCells = new AffiliateProgramFragment.FeatureCell[3];
            wearFeatureCells[0] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
            wearFeatureCells[0].set(R.drawable.menu_feature_unique, getString(R.string.Gift2WearFeature1Title), getString(R.string.Gift2WearFeature1Text));
            wearLayout.addView(wearFeatureCells[0], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            wearFeatureCells[1] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
            wearFeatureCells[1].set(R.drawable.menu_feature_cover, getString(R.string.Gift2WearFeature2Title), getString(R.string.Gift2WearFeature2Text));
            wearLayout.addView(wearFeatureCells[1], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            wearFeatureCells[2] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
            wearFeatureCells[2].set(R.drawable.menu_verification, getString(R.string.Gift2WearFeature3Title), getString(R.string.Gift2WearFeature3Text));
            wearLayout.addView(wearFeatureCells[2], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        {
            craftLayout = new LinearLayout(context) {
                @Override
                public boolean dispatchTouchEvent(MotionEvent ev) {
                    if (!currentPage.is(PAGE_CRAFT)) return false;
                    return super.dispatchTouchEvent(ev);
                }
            };
            craftLayout.setOrientation(LinearLayout.VERTICAL);
            craftLayout.setPadding(dp(4) + backgroundPaddingLeft, dp(10), dp(4) + backgroundPaddingLeft, dp(20 + 12 + 48 + 12));
            container.addView(craftLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL_HORIZONTAL | Gravity.TOP));

            craftFeatureCells = new AffiliateProgramFragment.FeatureCell[3];
            craftFeatureCells[0] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
            craftFeatureCells[0].set(R.drawable.menu_feature_unique, getString(R.string.GiftCraftInfoFeature1Title), getString(R.string.GiftCraftInfoFeature1Text));
            craftLayout.addView(craftFeatureCells[0], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            craftFeatureCells[1] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
            craftFeatureCells[1].set(R.drawable.menu_random, getString(R.string.GiftCraftInfoFeature2Title), getString(R.string.GiftCraftInfoFeature2Text));
            craftLayout.addView(craftFeatureCells[1], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            craftFeatureCells[2] = new AffiliateProgramFragment.FeatureCell(context, resourcesProvider);
            craftFeatureCells[2].set(R.drawable.menu_feature_affect, getString(R.string.GiftCraftInfoFeature3Title), getString(R.string.GiftCraftInfoFeature3Text));
            craftLayout.addView(craftFeatureCells[2], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        infoLayout.setAlpha(1.0f);
        upgradeLayout.setAlpha(0.0f);
        wearLayout.setAlpha(0.0f);
        craftLayout.setAlpha(0.0f);

        topView = new TopView(context, resourcesProvider, this::onBackPressed, this::onMenuPressed, v -> openCrafting(true), this::onTransferClick, this::onWearPressed, this::onSharePressed, this::onResellPressed, this::onUpdatePriceClick);
        topView.craftTopView.helpButton.setOnClickListener(v -> {
            if (v.getAlpha() < 1) return;
            openCraftInfo();
        });
        topView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
        container.addView(topView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL | Gravity.TOP));
        layoutManager.setReverseLayout(reverseLayout = true);

        buttonContainer = new FrameLayout(context);
        ThemeBind.backgroundColor(buttonContainer, Theme.key_dialogBackground, resourcesProvider);

        buttonShadow = new View(context);
        ThemeBind.backgroundColor(buttonShadow, Theme.key_divider, resourcesProvider);
        buttonShadow.setAlpha(0.0f);
        buttonContainer.addView(buttonShadow, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 1.0f / AndroidUtilities.density, Gravity.FILL_HORIZONTAL | Gravity.TOP));

        button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setText(getString(R.string.OK), false);
        button.setSubText(null, false);
        final FrameLayout.LayoutParams buttonLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.FILL, 0, 12, 0, 12);
        buttonLayoutParams.leftMargin = backgroundPaddingLeft + dp(14);
        buttonLayoutParams.rightMargin = backgroundPaddingLeft + dp(14);
        buttonContainer.addView(button, buttonLayoutParams);
        container.addView(buttonContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 12 + 48 + 12, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL));

        sendAsGiftButton = new ButtonWithCounterView(context, resourcesProvider).setRound().setNeutral();
        sendAsGiftButton.setText(getString(R.string.GiftMarketSendAsGift), false);
        sendAsGiftButton.setVisibility(View.GONE);
        sendAsGiftButton.setOnClickListener(v -> openSendAsGift());
        final FrameLayout.LayoutParams sendAsGiftLayoutParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.FILL_HORIZONTAL | Gravity.TOP, 0, 12 + 48 + 8, 0, 8);
        sendAsGiftLayoutParams.leftMargin = buttonLayoutParams.leftMargin;
        sendAsGiftLayoutParams.rightMargin = buttonLayoutParams.rightMargin;
        buttonContainer.addView(sendAsGiftButton, sendAsGiftLayoutParams);

        underButtonContainer = new FrameLayout(context);
        ThemeBind.backgroundColor(underButtonContainer, Theme.key_dialogBackground, resourcesProvider);

        underButtonLinkTextView = new LinkSpanDrawable.LinksTextView(context);
        underButtonLinkTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        ThemeBind.textColor(underButtonLinkTextView, Theme.key_featuredStickers_addButton, resourcesProvider);
        ThemeBind.linkTextColor(underButtonLinkTextView, Theme.key_featuredStickers_addButton, resourcesProvider);
        underButtonLinkTextView.setGravity(Gravity.CENTER);
        underButtonContainer.addView(underButtonLinkTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 16, 8, 16, 14));
        container.addView(underButtonContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL));
        underButtonContainer.setVisibility(View.GONE);

        recyclerListView.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                container.updateTranslations();
            }
        });

        checkboxLayout.setOnClickListener(v -> {
            if (button.isLoading()) return;
            checkbox.setChecked(!checkbox.isChecked(), true);
        });

        fireworksOverlay = new FireworksOverlay(context);
        container.addView(fireworksOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        bottomBulletinContainer = new FrameLayout(context);
        bottomBulletinContainer.setPadding(backgroundPaddingLeft + dp(14 - 8), 0, backgroundPaddingLeft + dp(14 - 8), 0);
        container.addView(bottomBulletinContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 200, Gravity.FILL_HORIZONTAL | Gravity.BOTTOM, 0, 0, 0, 12 + 48));

        AndroidUtilities.removeFromParent(actionBar);
        container.addView(actionBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 6, 0));

        actionView = new ActionView(context);
        container.addView(actionView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL));

        actionView.prepareBlur(parentDecorView);
    }

    @Override
    public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        try {
            fixNavigationBarKey(Theme.key_dialogBackground);
            if (topView != null) {
                topView.updateTitleColors();
            }
            if (upgradeIconSpan != null && upgradeIconSpan.drawable instanceof UpgradeIcon) {
                ((UpgradeIcon) upgradeIconSpan.drawable).setStrokeColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
                if (button != null) {
                    button.invalidate();
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @Override
    public void setOverlayNavBarColor(int color) {
        super.setOverlayNavBarColor(color);
        // the sheet draws this background itself (bottomView), so it is only as wide as the sheet in landscape
        AndroidUtilities.setNavigationBarColor(this, Color.TRANSPARENT, false);
    }

    private final int[] heights = new int[2];
    private Adapter adapter;
    private class Adapter extends RecyclerListView.SelectionAdapter {

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return false;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new RecyclerListView.Holder(new BottomSheetLayouted.SpaceView(getContext()));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            position = heights.length - 1 - position;
            ((BottomSheetLayouted.SpaceView) holder.itemView).setHeight(heights[position], position);
        }

        @Override
        public int getItemCount() {
            return heights.length;
        }

        public void setHeights(int top, int bottom) {
            if (heights[0] != top || heights[1] != bottom) {
                heights[0] = top;
                heights[1] = bottom;
                notifyDataSetChanged();
            }
        }
    }

    private int getListPosition() {
        if (giftsList == null) return -1;
        int index;
        if (savedStarGift != null) {
            index = giftsList.indexOf(savedStarGift);
        } else if (slugStarGift != null) {
            index = giftsList.indexOf(slugStarGift);
        } else {
            return -1;
        }
        if (index >= 0) return index;
        final TL_stars.StarGift currentGift = getGift();
        for (int i = 0; i < giftsList.getLoadedCount(); ++i) {
            final Object gift = giftsList.get(i);
            if (gift instanceof TLGen_SavedStarGift) {
                if (
                    savedStarGift != null && eq(savedStarGift, (TLGen_SavedStarGift) gift) ||
                    currentGift != null && eq(currentGift, (TLGen_SavedStarGift) gift)
                ) {
                    return i;
                }
            } else if (gift instanceof TL_stars.TL_starGiftUnique) {
                if (eq(slugStarGift, (TL_stars.TL_starGiftUnique) gift)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private TLGen_SavedStarGift getNeighbourSavedGift(boolean r) {
        final int thisPosition = getListPosition();
        if (thisPosition < 0) return null;
        Object gift = null;
        int index = thisPosition + (r ? +1 : -1);
        if (overrideNextIndex >= 0 && (r ? overrideNextIndex > thisPosition : overrideNextIndex < thisPosition)) {
            index = overrideNextIndex;
        }
        if (giftsList != null && index >= 0 && index < giftsList.getLoadedCount()) {
            gift = giftsList.get(index);
        }
        if (gift instanceof TLGen_SavedStarGift) {
            return (TLGen_SavedStarGift) gift;
        }
        return null;
    }

    private TL_stars.TL_starGiftUnique getNeighbourSlugGift(boolean r) {
        final int thisPosition = getListPosition();
        if (thisPosition < 0) return null;
        Object gift = null;
        int index = thisPosition + (r ? +1 : -1);
        if (overrideNextIndex >= 0 && (r ? overrideNextIndex > thisPosition : overrideNextIndex < thisPosition)) {
            index = overrideNextIndex;
        }
        if (giftsList != null && index >= 0 && index < giftsList.getLoadedCount()) {
            gift = giftsList.get(index);
        }
        if (gift instanceof TL_stars.TL_starGiftUnique) {
            return (TL_stars.TL_starGiftUnique) gift;
        }
        return null;
    }

    private boolean hasNeighbour(boolean r) {
        return getNeighbourSavedGift(r) != null || getNeighbourSlugGift(r) != null;
    }

    private int overrideNextIndex = -1;
    private void setupNeighbour(boolean r, boolean bind) {
        int thisPosition = getListPosition();
        if (thisPosition < 0) return;
        Object gift = null;
        int index = thisPosition + (r ? +1 : -1);
        if (overrideNextIndex >= 0 && (r ? overrideNextIndex > thisPosition : overrideNextIndex < thisPosition)) {
            index = overrideNextIndex;
        }
        if (giftsList != null && index >= 0 && index < giftsList.getLoadedCount()) {
            gift = giftsList.get(index);
        }
        if (gift == null) return;
        if ((r ? right : left) != null) {
            if (gift instanceof TLGen_SavedStarGift && eq((r ? right : left).savedStarGift, (TLGen_SavedStarGift) gift)) {
                return;
            } else if (gift instanceof TL_stars.TL_starGiftUnique && eq((r ? right : left).slugStarGift, (TL_stars.TL_starGiftUnique) gift)) {
                return;
            }
        }
        StarGiftSheet sheet = new StarGiftSheet(getContext(), currentAccount, dialogId, resourcesProvider, container.getRootView()) {
            @Override
            public int getBottomInset() {
                return StarGiftSheet.this.getBottomInset();
            }
        };
        // a neighbour is laid out like this sheet, or its height jumps when it swipes in
        if (topView.marketHeader) sheet.setMarketHeader(true);
        if (marketAttributeFilter != null) sheet.setMarketAttributeFilter(marketAttributeFilter);
        if (sendAsGift) sheet.setSendAsGift(true);
        if (gift instanceof TLGen_SavedStarGift) {
            sheet.set((TLGen_SavedStarGift) gift, giftsList);
        } else if (gift instanceof TL_stars.TL_starGiftUnique) {
            final TL_stars.TL_starGiftUnique giftUnique = (TL_stars.TL_starGiftUnique) gift;
            sheet.set(giftUnique.slug, giftUnique, giftsList);
        }
        AndroidUtilities.removeFromParent(sheet.containerView);
        if (r) {
            right = sheet;
        } else {
            left = sheet;
        }
    }

    private void updateViewPager() {
        viewPager.setPosition(hasNeighbour(false) ? 1 : 0);
        viewPager.rebuild(false);
        if (giftsList != null && !hasNeighbour(true) && giftsList.getLoadedCount() < giftsList.getTotalCount()) {
            giftsList.load();
        }
    }

    public boolean eq(TL_stars.TL_starGiftUnique a, TL_stars.TL_starGiftUnique b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        return a.id == b.id || TextUtils.equals(a.slug, b.slug);
    }

    public boolean eq(TLGen_SavedStarGift a, TLGen_SavedStarGift b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a.gift == b.gift) return true;
        if (a.gift instanceof TL_stars.TL_starGiftUnique && b.gift instanceof TL_stars.TL_starGiftUnique) {
            return a.gift.id == b.gift.id;
        }
        if (a.gift instanceof TL_stars.TL_starGift && b.gift instanceof TL_stars.TL_starGift) {
            return a.gift.id == b.gift.id && a.date == b.date;
        }
        return false;
    }

    public boolean eq(TLGen_SavedStarGift a, TLGen_InputSavedStarGift input) {
        if (a == null) return false;
        if (input instanceof TLGen_InputSavedStarGift_inputSavedStarGiftUser) {
            return a.msg_id == ((TLGen_InputSavedStarGift_inputSavedStarGiftUser) input).msg_id;
        }
        if (input instanceof TLGen_InputSavedStarGift_inputSavedStarGiftChat) {
            return a.saved_id == ((TLGen_InputSavedStarGift_inputSavedStarGiftChat) input).saved_id;
        }
        if (input instanceof TLGen_InputSavedStarGift_inputSavedStarGiftSlug) {
            return a.gift != null && TextUtils.equals(a.gift.slug, ((TLGen_InputSavedStarGift_inputSavedStarGiftSlug) input).slug);
        }
        return false;
    }

    public boolean eq(TL_stars.StarGift a, TLGen_SavedStarGift b) {
        if (a == null || b == null) return false;
        if (a == b.gift) return true;
        if (a instanceof TL_stars.TL_starGiftUnique && b.gift instanceof TL_stars.TL_starGiftUnique) {
            return a.id == b.gift.id;
        }
        return false;
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.starUserGiftsLoaded);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.walletUpdate);
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starUserGiftsLoaded);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.walletUpdate);
    }

    @Override
    protected boolean shouldDrawBackground() {
        return false;
    }

    @Override
    protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
        return adapter = new Adapter();
    }

    private String title = "";
    @Override
    protected CharSequence getTitle() {
        return title;
    }

    public static boolean isMine(int currentAccount, long dialogId) {
        if (dialogId >= 0) {
            return UserConfig.getInstance(currentAccount).getClientUserId() == dialogId;
        } else {
            final TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
            return ChatObject.canUserDoAction(chat, ChatObject.ACTION_POST);
        }
    }

    public static boolean isMineWithActions(int currentAccount, long dialogId) {
        if (dialogId >= 0) {
            return UserConfig.getInstance(currentAccount).getClientUserId() == dialogId;
        } else {
            final TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
            return chat != null && chat.creator;
        }
    }

    private void openCrafting(boolean clear) {
        int can_craft_at = 0;
        if (messageObject != null) {
            if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                can_craft_at = ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).can_craft_at;
            }
        } else if (savedStarGift != null) {
            can_craft_at = savedStarGift.can_craft_at;
        }
        final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
        if (can_craft_at > now) {
            new AlertDialog.Builder(getContext(), resourcesProvider)
                .setTitle(getString(R.string.GiftCraftLaterTitle))
                .setMessage(formatString(R.string.GiftCraftLaterText, LocaleController.formatDateTime(can_craft_at, true)))
                .setPositiveButton(getString(R.string.OK), null)
                .show();
            return;
        }
        final TL_stars.TL_starGiftUnique giftUnique = getUniqueGift();
        if (giftUnique == null) return;
        if (!TextUtils.isEmpty(giftUnique.gift_address) && !MessagesController.getInstance(currentAccount).config.stargiftsCraftMintedFirstSource.get()) {
            new AlertDialog.Builder(getContext(), resourcesProvider)
                .setTitle(getString(R.string.GiftCraftCantChooseFirstTitle))
                .setMessage(getString(R.string.GiftCraftCantChooseFirst))
                .setPositiveButton(getString(R.string.OK), null)
                .show();
            return;
        }
        if (clear) {
            topView.craftTopView.setup(currentAccount, giftUnique.gift_id, giftUnique.getDocument(), giftUnique.title);
            if (canCraft()) {
                topView.craftTopView.selectGift(getUniqueGift());
            }
        }
        topView.craftTopView.setOnCraft((gifts, whenDone, onError) -> {
            prepareWalletGiftsForCraft(gifts, ready -> {
                if (!ready) {
                    onError.run();
                    return;
                }
                // closed while the gifts were moved: they stay on the profile, nothing is crafted unseen
                if (isDismissed()) return;
                if (giftsToCraft != null) {
                    giftsToCraft.detach();
                    giftsToCraft = null;
                }
    //            if (true) {
    //                AndroidUtilities.runOnUIThread(() -> {
    //                    whenDone.run(null, null);
    //                }, 250);
    //                return;
    //            }
                final TLMethod_payments_craftStarGift req = new TLMethod_payments_craftStarGift();
                for (TL_stars.StarGift gift : gifts) {
                    final TLGen_InputSavedStarGift_inputSavedStarGiftSlug i = new TLGen_InputSavedStarGift_inputSavedStarGiftSlug();
                    i.slug = gift.slug;
                    req.stargift.add(i);
                }
                ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
                    if (res != null) {
                        MessageObject messageObject = null;
                        for (TLGen_Update_updateNewMessage upd : findUpdates(res, TLGen_Update_updateNewMessage.class)) {
                            if (upd.message != null && upd.message.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                                messageObject = new MessageObject(currentAccount, upd.message, false, false);
                                break;
                            }
                        }
                        MessagesController.getInstance(currentAccount).processUpdates(res, false);
                        if (messageObject != null) {
                            final MessageObject finalMessageObject = messageObject;
                            final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) finalMessageObject.messageOwner.action;
                            final TL_stars.StarGift gift = action.gift;
                            whenDone.run(gift, messageObject != null ? () -> {
                                nextButtonCrafting = true;
                                set(finalMessageObject);
                                switchPage(PAGE_INFO, true);

                                if (fireworksOverlay != null) {
                                    fireworksOverlay.start(true);
                                }

                                StarsController.getInstance(currentAccount).invalidateBalance();
                                final StarsController.GiftsList profileGifts = StarsController.getInstance(currentAccount).getProfileGiftsList(UserConfig.getInstance(currentAccount).getClientUserId(), false);
                                if (profileGifts != null) {
                                    profileGifts.processCrafting(gifts, gift);
                                }
                            } : null);
                        } else {
                            whenDone.run(null, null);
                            StarsController.getInstance(currentAccount).invalidateBalance();
                            final StarsController.GiftsList profileGifts = StarsController.getInstance(currentAccount).getProfileGiftsList(UserConfig.getInstance(currentAccount).getClientUserId(), false);
                            if (profileGifts != null) {
                                profileGifts.processCrafting(gifts, null);
                            }
                        }
                    } else if (err != null) {
                        if ("STARGIFT_CRAFT_UNAVAILABLE".equalsIgnoreCase(err.text)) {
                            new AlertDialog.Builder(getContext(), new DarkThemeResourceProvider())
                                .setTitle(getString(R.string.GiftCraftUnavailableTitle))
                                .setMessage(AndroidUtilities.replaceTags(getString(R.string.GiftCraftUnavailableText)))
                                .setPositiveButton(getString(R.string.OK), null)
                                .show();
                        } else if (err.text != null && err.text.startsWith("STARGIFT_CRAFT_TOO_EARLY_")) {
                            final long until = ConnectionsManager.getInstance(currentAccount).getCurrentTime() + Long.parseLong(err.text.substring("STARGIFT_CRAFT_TOO_EARLY_".length()));
                            new AlertDialog.Builder(getContext(), new DarkThemeResourceProvider())
                                .setTitle(getString(R.string.GiftCraftUnavailableTitle))
                                .setMessage(AndroidUtilities.replaceTags(formatString(R.string.GiftCraftUnavailableTextTime, LocaleController.formatDateTime(until, true))))
                                .setPositiveButton(getString(R.string.OK), null)
                                .show();
                        } else {
                            getBulletinFactory().showForError(err);
                        }
                        onError.run();
                    }
                });
            });
        });
        if (giftsToCraft == null) {
            giftsToCraft = new ResaleGiftsFragment.SelectGiftSheet.State(currentAccount, giftUnique.gift_id);
            giftsToCraft.attach();
        }
        topView.craftTopView.setOnAddGift((onGift, first) -> {
            if (giftsToCraft == null) {
                giftsToCraft = new ResaleGiftsFragment.SelectGiftSheet.State(currentAccount, giftUnique.gift_id);
                giftsToCraft.attach();
            }
            final HashSet<Long> ids = new HashSet<>();
            for (int i = 0; i < topView.craftTopView.gifts.length; ++i) {
                final CraftTopView.SelectGiftView giftView = topView.craftTopView.gifts[i];
                if (giftView.getGift() != null) {
                    ids.add(giftView.getGift().id);
                }
            }
            new ResaleGiftsFragment.SelectGiftSheet(getContext(), giftUnique.title, giftsToCraft)
                .without(ids)
                .setWillBeFirst(first)
                .setActionText(AndroidUtilities.replaceTags(formatPluralString("GiftCraftSelect", 4 - ids.size())))
                .setOnSelect(gift -> {
                    onGift.run(gift);
                })
                .setOnSelectPending(gift -> {
                    onGift.run(gift);
                    final Utilities.Callback<Boolean> slot = topView.craftTopView.setPending(gift);
                    return bought -> {
                        if (bought) craftBoughtOnchainSlugs.add(gift.slug);
                        slot.run(bought);
                    };
                })
                // the craft sheet covers the fragment: its toasts above it while it is open
                .setResultBulletins(() -> isShown() ? aboveSheetBulletins() : null)
                .setOnNoWallet(() -> {
                    final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                    dismiss();
                    if (lastFragment != null) lastFragment.presentFragment(new TONIntroActivity());
                })
                .show();
        });
        topView.craftTopView.setOnClose(() -> {
            onBackPressed();
        });
        topView.craftTopView.setOnPendingTap(() -> CraftTopView.pill(aboveSheetBulletins()
            .createSimpleBulletinWithIconSize(R.raw.timer_toast, getString(R.string.GiftCraftPurchaseInProgress), 24))
            .show());
        switchPage(PAGE_CRAFTING, true);
    }

    private void openCraftInfo() {
        button.setText(getString(R.string.GiftCraftInfoButton), true);
        button.setSubText(null, true);
        button.setOnClickListener(v2 -> openCrafting(false));
        topView.setText(PAGE_CRAFT, getString(R.string.GiftCraftInfoTitle), getString(R.string.GiftCraftInfoText), null, null);
        switchPage(PAGE_CRAFT, true);
    }

    /** Gifts of the own wallet already moved to the profile for this craft. */
    private final HashSet<String> craftPreparedSlugs = new HashSet<>();
    /** Lots bought on chain for this craft: they land in the wallet, their slots still hold the lot as it was listed. */
    private final HashSet<String> craftBoughtOnchainSlugs = new HashSet<>();

    /**
     * Crafting takes profile gifts only: the craft's gifts of the own wallet are moved there first, while the craft
     * animation already runs. One at a time: each transfer is signed against the wallet's current seqno, so the next
     * waits for the chain.
     * @param whenReady true once all of them are on the profile, false as soon as one can't get there
     */
    private void prepareWalletGiftsForCraft(ArrayList<TL_stars.StarGift> gifts, Utilities.Callback<Boolean> whenReady) {
        final ArrayList<TL_stars.TL_starGiftUnique> toPrepare = new ArrayList<>();
        for (TL_stars.StarGift gift : gifts) {
            if (gift instanceof TL_stars.TL_starGiftUnique && !craftPreparedSlugs.contains(gift.slug) && (craftBoughtOnchainSlugs.contains(gift.slug) || sitsInBuiltInWallet(gift) ||
                    // the wallet's own list goes by the chain: the gift's record may still name its previous owner
                    !TextUtils.isEmpty(gift.gift_address) && GramWallet.getInstance(currentAccount).getCollectibles().has(gift.gift_address))) {
                toPrepare.add((TL_stars.TL_starGiftUnique) gift);
            }
        }
        if (toPrepare.isEmpty()) {
            whenReady.run(true);
            return;
        }
        final int[] left = { toPrepare.size() };
        final boolean[] failed = { false };
        prepareWalletGiftsForCraft(toPrepare, 0, ready -> {
            if (failed[0]) return;
            if (!ready) {
                failed[0] = true;
                whenReady.run(false);
            } else if (--left[0] == 0) {
                whenReady.run(true);
            }
        });
    }

    private void prepareWalletGiftsForCraft(ArrayList<TL_stars.TL_starGiftUnique> gifts, int index, Utilities.Callback<Boolean> onReady) {
        if (index >= gifts.size()) return;
        final TL_stars.TL_starGiftUnique gift = gifts.get(index);
        prepareWalletGiftForCraft(gift, confirmed -> {
            if (confirmed) prepareWalletGiftsForCraft(gifts, index + 1, onReady);
        }, ready -> {
            if (ready) craftPreparedSlugs.add(gift.slug);
            onReady.run(ready);
        });
    }

    /**
     * Moves a gift of the own wallet to the profile.
     * @param onConfirmed whether the transfer went through on chain (false also when it never left the wallet)
     * @param onReady whether the server has the gift on the profile, so that it can be crafted
     */
    private void prepareWalletGiftForCraft(TL_stars.TL_starGiftUnique gift, Utilities.Callback<Boolean> onConfirmed, Utilities.Callback<Boolean> onReady) {
        final int account = currentAccount;
        final GramWallet wallet = GramWallet.getInstance(account);
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final Runnable fail = () -> {
            onConfirmed.run(false);
            onReady.run(false);
        };
        final TLMethod_payments_depositStarGift req = new TLMethod_payments_depositStarGift();
        req.peer = MessagesController.getInstance(account).getInputPeer(selfId);
        req.slug = gift.slug;
        ConnectionsManager.getInstance(account).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (deposit, error) -> {
            if (deposit == null) {
                aboveSheetBulletins().showForError(error);
                fail.run();
                return;
            }
            if (wallet.getBalance() < deposit.amount) {
                new AlertDialog.Builder(getContext(), resourcesProvider)
                    .setTitle(getString(R.string.WalletNotEnoughGram))
                    .setMessage(LocaleController.formatSpannable(R.string.WalletNotEnoughGramToTransferGift, GramWallet.formatGramCapital(deposit.amount)))
                    .setNegativeButton(getString(R.string.WalletNotNow), null)
                    .setPositiveButton(getString(R.string.WalletTopUp), (di, w) -> WalletActivity.openWalletQRAlert(getContext(), account, resourcesProvider))
                    .show();
                fail.run();
                return;
            }
            wallet.depositNFT(MessagesController.getInstance(account).getUser(selfId), wallet.collectibleOf(gift), deposit, sendError -> {
                if (sendError == null) return;
                // the user closed the wallet's passcode request themselves: nothing to tell
                if (!GramWallet.isCancelled(sendError)) aboveSheetBulletins().showForError(sendError);
                fail.run();
            }, success -> {
                onConfirmed.run(success);
                if (!success) {
                    aboveSheetBulletins().createSimpleBulletin(R.raw.error, formatString(R.string.GiftOnchainFailed, gift.title + " #" + LocaleController.formatNumber(gift.num, ','))).show();
                    onReady.run(false);
                    return;
                }
                StarsController.getInstance(account).invalidateProfileGifts(selfId);
                OnchainGiftSale.syncGiftOwner(account, gift.slug, false, settled -> {
                    if (!settled) {
                        showCraftUnavailable();
                        onReady.run(false);
                        return;
                    }
                    waitForSavedGift(account, gift.slug, 0, saved -> {
                        // moved, though on the profile it may not be crafted (no can_craft_at): it stays there
                        final boolean craftable = saved != null && saved.can_craft_at != 0;
                        if (!craftable) showCraftUnavailable();
                        onReady.run(craftable);
                    });
                });
            });
        });
    }

    private static final int[] SAVED_GIFT_WAIT_MS = { 0, 2_000, 3_000, 5_000, 10_000, 15_000 };

    private void showCraftUnavailable() {
        new AlertDialog.Builder(getContext(), new DarkThemeResourceProvider())
            .setTitle(getString(R.string.GiftCraftUnavailableTitle))
            .setMessage(AndroidUtilities.replaceTags(getString(R.string.GiftCraftUnavailableText)))
            .setPositiveButton(getString(R.string.OK), null)
            .show();
    }

    /**
     * The gift's owner may already be the profile while the profile's own list doesn't have it yet, and the craft
     * looks it up there: it is ready once getSavedStarGift finds it by the same slug.
     * @param onFound the profile's record of the gift, null if it never showed up
     */
    private static void waitForSavedGift(int account, String slug, int attempt, Utilities.Callback<TLGen_SavedStarGift> onFound) {
        AndroidUtilities.runOnUIThread(() -> {
            final TLGen_InputSavedStarGift_inputSavedStarGiftSlug input = new TLGen_InputSavedStarGift_inputSavedStarGiftSlug();
            input.slug = slug;
            final TLMethod_payments_getSavedStarGift req = new TLMethod_payments_getSavedStarGift();
            req.stargift.add(input);
            ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (res instanceof TLGen_payments_SavedStarGifts && !((TLGen_payments_SavedStarGifts) res).gifts.isEmpty()) {
                    onFound.run(((TLGen_payments_SavedStarGifts) res).gifts.get(0));
                } else if (attempt + 1 < SAVED_GIFT_WAIT_MS.length) {
                    waitForSavedGift(account, slug, attempt + 1, onFound);
                } else {
                    onFound.run(null);
                }
            }));
        }, SAVED_GIFT_WAIT_MS[attempt]);
    }

    private ResaleGiftsFragment.SelectGiftSheet.State giftsToCraft;
    private void onMenuPressed(View btn) {
        final String link = getLink();
        final TL_stars.TL_starGiftUnique giftUnique = getUniqueGift();
        // in landscape the sheet is centered: popup is positioned in window coordinates
        final int[] containerLocation = new int[2];
        container.getLocationInWindow(containerLocation);
        final ItemOptions options = ItemOptions.makeOptions(container, resourcesProvider, btn)
            .addIf(getUniqueGift() != null && isMineWithActions(currentAccount, DialogObject.getPeerDialogId(getUniqueGift().owner_id)) && giftsList instanceof StarsController.GiftsList && savedStarGift != null && getInputStarGift() != null, (savedStarGift != null && savedStarGift.pinned_to_top) ? R.drawable.msg_unpin : R.drawable.msg_pin, getString((savedStarGift != null && savedStarGift.pinned_to_top) ? R.string.Gift2Unpin : R.string.Gift2Pin), () -> {
                if (savedStarGift.unsaved) {
                    savedStarGift.unsaved = false;
                    final StarsController.GiftsCollections collections = StarsController.getInstance(currentAccount).getProfileGiftCollectionsList(dialogId, false);
                    if (collections != null) {
                        collections.updateGiftsUnsaved(savedStarGift, savedStarGift.unsaved);
                    }

                    final TLMethod_payments_saveStarGift req = new TLMethod_payments_saveStarGift();
                    req.stargift = getInputStarGift();
                    req.unsave = savedStarGift.unsaved;
                    ConnectionsManager.getInstance(currentAccount).sendRequest(req, null, ConnectionsManager.RequestFlagInvokeAfter);
                }

                final boolean newPinned = !savedStarGift.pinned_to_top;
                if (((StarsController.GiftsList) giftsList).togglePinned(savedStarGift, newPinned, false)) {
                    new ProfileGiftsContainer.UnpinSheet(getContext(), dialogId, savedStarGift, resourcesProvider, this::getBulletinFactory).show();
                } else if (newPinned) {
                    getBulletinFactory()
                        .createSimpleBulletin(R.raw.ic_pin, getString(R.string.Gift2PinnedTitle), getString(R.string.Gift2PinnedSubtitle))
                        .show();
                } else {
                    getBulletinFactory()
                        .createSimpleBulletin(R.raw.ic_unpin, getString(R.string.Gift2Unpinned))
                        .show();
                }
            })
            .addIf(canCraft(), R.drawable.outline_craft, getString(R.string.GiftCraft), () -> {
                openCrafting(true);
            })
            .addIf(getUniqueGift() != null && isMineWithActions(currentAccount, DialogObject.getPeerDialogId(getUniqueGift().owner_id)) && getUniqueGift().resell_amount != null && !OnchainGiftSale.usesOnchainMarket(getUniqueGift()), R.drawable.menu_edit_price, getString(R.string.Gift2ChangePrice), () -> {
                onUpdatePriceClick(null);
            })
            .addIf(link != null, R.drawable.msg_link, getString(R.string.CopyLink), () -> {
                AndroidUtilities.addToClipboard(link);
                getBulletinFactory()
                    .createCopyLinkBulletin(false)
                    .ignoreDetach()
                    .show();
            })
            .addIf(link != null, R.drawable.msg_share, getString(R.string.ShareFile), () -> {
                onSharePressed(null);
            })
            .addIf(canOfferOnchain(), R.drawable.input_suggest_paid_24, getString(R.string.GiftOfferToBuyMenu), this::showOnchainOfferSheet)
            .addIf(walletTransaction == null && OnchainGiftOffers.canOfferOffchain(giftUnique), R.drawable.input_suggest_paid_24, getString(R.string.GiftOfferToBuyMenu), this::showGiftOfferSheet)
            .addIf(canSetAsTheme(), R.drawable.msg_colors, getString(R.string.GiftThemesSetIn), this::openSetAsTheme)
            .addIf(walletCollectible == null && myProfile && savedStarGift != null && isMine(currentAccount, dialogId), savedStarGift != null && !savedStarGift.unsaved ? R.drawable.menu_hide_from_profile : R.drawable.menu_show_on_profile, getString(savedStarGift != null && !savedStarGift.unsaved ? R.string.Gift2HideFromProfile : R.string.Gift2ShowOnProfile), this::toggleShow)
            .addIf(walletCollectible == null && canTransfer() && !OnchainGiftSale.isOnchainLot(giftUnique), R.drawable.menu_transfer, getString(R.string.Gift2TransferOption), this::openTransfer)
            // not for a lot on sale: its NFT is in the sale contract, the wallet can't send it until it is unlisted
            .addIf(walletCollectible != null || walletTransaction == null && (sitsInBuiltInWallet(giftUnique) || isMyOnchainLot(giftUnique)), R.drawable.menu_transfer, getString(R.string.Gift2TransferOption), this::openWalletTransfer)
            // one item: the server picks the kind of listing (a fixed price sale or a legacy Fragment one)
            .addIf(canSellOnchain() && !OnchainGiftSale.isOnchainLot(giftUnique), R.drawable.menu_feature_paid, getString(R.string.GiftOnchainSellMenu), this::openOnchainSell)
            .addIf(canSellOnchain() && OnchainGiftSale.isOnchainLot(giftUnique), R.drawable.menu_edit_price, getString(R.string.Gift2ChangePrice), this::openOnchainChangePrice)
            .addIf(canSellOnchain() && OnchainGiftSale.isOnchainLot(giftUnique), R.drawable.msg_delete, getString(R.string.Gift2ActionUnlist), this::openOnchainUnlist)
            .addIf(savedStarGift == null && getDialogId() != 0, R.drawable.msg_view_file, getString(R.string.Gift2ViewInProfile), this::openInProfile)
            .addIf(canDelete(), R.drawable.msg_delete, getString(R.string.Gift2DeleteOption), true, this::deleteGift)
            .setDrawScrim(false)
            .setOnTopOfScrim()
            .setDimAlpha(0)
            .translate(containerLocation[0] + backgroundPaddingLeft, -dp(2));
        showSimpleMenu(btn, options);
    }

    /** Direct TON offer on a gift that is on chain now (layer 234), paid from the built-in wallet; never with the off-chain one. */
    private boolean canOfferOnchain() {
        // not on an own gift: from the profile it has no owner_id, and the wallet's address may not be loaded yet
        // nor on a gift hosted on the own profile, whichever wallet holds its NFT
        return walletTransaction == null && OnchainGiftOffers.canOffer(currentAccount, getUniqueGift(), walletCollectible != null || isInMyWallet(getUniqueGift()) || isHostedByMe(getUniqueGift()));
    }

    private void showOnchainOfferSheet() {
        final TL_stars.TL_starGiftUnique giftUnique = getUniqueGift();
        new OnchainOfferSheet(getContext(), currentAccount, giftUnique, DialogObject.getPeerDialogId(giftUnique.owner_id), resourcesProvider, () -> {
            if (closeParentSheet != null) {
                closeParentSheet.run(false);
            }
            dismiss();
        }).show();
    }

    private void showGiftOfferSheet() {
        final TL_stars.TL_starGiftUnique giftUnique = getUniqueGift();
        new GiftOfferSheet(getContext(), currentAccount, DialogObject.getPeerDialogId(giftUnique.owner_id), giftUnique, resourcesProvider, () -> {
            if (closeParentSheet != null) {
                closeParentSheet.run(false);
            }
            dismiss();
        }).show();
    }

    private boolean canSetAsTheme() {
        final TL_stars.TL_starGiftUnique giftUnique = getUniqueGift();
        if (giftUnique == null || !giftUnique.theme_available) {
            return false;
        }

        final long owner_id = DialogObject.getPeerDialogId(giftUnique.owner_id);
        final long host_id = DialogObject.getPeerDialogId(giftUnique.host_id);
        return (
            owner_id > 0 && isMineWithActions(currentAccount, owner_id) ||
            host_id > 0 && isMineWithActions(currentAccount, host_id)
        );
    }

    private void openSetAsTheme() {
        dismiss();

        final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
        final TL_stars.TL_starGiftUnique giftUnique = getUniqueGift();
        if (lastFragment == null || giftUnique == null) return;

        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_USERS_ONLY);

        DialogsActivity fragment = new DialogsActivity(args);
        fragment.setDelegate((fragment1, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            if (dids.isEmpty()) {
                return false;
            }

            final long userId = dids.get(0).dialogId;
            final long busyBy = ChatThemeController.getInstance(currentAccount).getGiftThemeUser(giftUnique.slug);
            if (busyBy != 0 && busyBy != userId) {
                AlertsCreator.showGiftThemeApplyConfirm(getContext(), resourcesProvider, currentAccount, giftUnique, busyBy, () -> {
                    ChatThemeController.getInstance(currentAccount).setDialogTheme(userId, ThemeKey.ofGiftSlug(giftUnique.slug));
                    fragment.presentFragment(ChatActivity.of(userId), true);
                });
                return true;
            }

            ChatThemeController.getInstance(currentAccount).setDialogTheme(userId, ThemeKey.ofGiftSlug(giftUnique.slug));
            fragment.presentFragment(ChatActivity.of(userId), true);

            return true;
        });

        lastFragment.presentFragment(fragment);
    }


    private ColoredImageSpan lockSpan;
    private boolean shownWearInfo;
    private void onWearPressed(View v) {
        if (UserConfig.getInstance(currentAccount).isPremium() && (isWorn(currentAccount, getUniqueGift()) || shownWearInfo)) {
            toggleWear();
            return;
        }
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null) return;
        final long owner_id = gift.owner_id != null ? DialogObject.getPeerDialogId(gift.owner_id) : DialogObject.getPeerDialogId(gift.host_id);
        final String product = gift.title + " #" + LocaleController.formatNumber(gift.num, ',');
        wearTitle.setText(LocaleController.formatString(R.string.Gift2WearTitle, product));
        SpannableStringBuilder buttonText = new SpannableStringBuilder(getString(R.string.Gift2WearStart));
        if (!UserConfig.getInstance(currentAccount).isPremium()) {
            buttonText.append(" l");
            if (lockSpan == null) {
                lockSpan = new ColoredImageSpan(R.drawable.msg_mini_lock3);
            }
            buttonText.setSpan(lockSpan, buttonText.length() - 1, buttonText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        button.setText(buttonText, true);
        button.setSubText(null, true);
        button.setOnClickListener(v2 -> {
            shownWearInfo = true;
            toggleWear();
        });
        topView.setWearPreview(MessagesController.getInstance(currentAccount).getUserOrChat(owner_id));
        switchPage(PAGE_WEAR, true);
    }

    public StarGiftSheet setupWearPage() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null) return this;
        final long dialogId = gift.owner_id != null ? DialogObject.getPeerDialogId(gift.owner_id) : DialogObject.getPeerDialogId(gift.host_id);
        final String product = gift.title + " #" + LocaleController.formatNumber(gift.num, ',');
        wearTitle.setText(LocaleController.formatString(R.string.Gift2WearTitle, product));
        SpannableStringBuilder buttonText = new SpannableStringBuilder(getString(R.string.Gift2WearStart));
        if (dialogId == UserConfig.getInstance(currentAccount).getClientUserId() && !UserConfig.getInstance(currentAccount).isPremium()) {
            buttonText.append(" l");
            if (lockSpan == null) {
                lockSpan = new ColoredImageSpan(R.drawable.msg_mini_lock3);
            }
            buttonText.setSpan(lockSpan, buttonText.length() - 1, buttonText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        button.setText(buttonText, true);
        button.setSubText(null, true);
        button.setOnClickListener(v2 -> {
            shownWearInfo = true;
            toggleWear();
        });
        topView.setWearPreview(MessagesController.getInstance(currentAccount).getUserOrChat(dialogId));
        switchPage(PAGE_WEAR, false);
        onlyWearInfo = true;
        return this;
    }

    public static boolean isWorn(int currentAccount, TL_stars.TL_starGiftUnique gift) {
        if (gift == null) return false;
        final long dialogId = gift.owner_id != null ? DialogObject.getPeerDialogId(gift.owner_id) : DialogObject.getPeerDialogId(gift.host_id);
        if (dialogId == 0) return false;
        if (dialogId > 0) {
            final TLGen_User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
            if (user != null && user.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
                final TLRPC.TL_emojiStatusCollectible status = (TLRPC.TL_emojiStatusCollectible) user.emoji_status;
                return status.collectible_id == gift.id;
            }
        } else {
            final TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
            if (chat != null && chat.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
                final TLRPC.TL_emojiStatusCollectible status = (TLRPC.TL_emojiStatusCollectible) chat.emoji_status;
                return status.collectible_id == gift.id;
            }
        }
        return false;
    }

    public void toggleWear() {
        toggleWear(false);
    }
    public void toggleWear(boolean checkedLevel) {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null) return;
        MessagesController.getGlobalMainSettings().edit().putInt("statusgiftpage", 3).apply();
        final boolean worn = !isWorn(currentAccount, getUniqueGift());
        if (isWorn(currentAccount, getUniqueGift())) {
            MessagesController.getInstance(currentAccount).updateEmojiStatus(getDialogId(), new TLRPC.TL_emojiStatusEmpty(), null);
        } else {
            final long did = getDialogId();
            if (did >= 0) {
                if (!UserConfig.getInstance(currentAccount).isPremium()) {
                    getBulletinFactory()
                        .createSimpleBulletinDetail(R.raw.star_premium_2, AndroidUtilities.premiumText(getString(R.string.Gift2ActionWearNeededPremium), () -> {
                            new PremiumFeatureBottomSheet(getDummyFragment(), PremiumPreviewFragment.PREMIUM_FEATURE_EMOJI_STATUS, false).show();
                        }))
                        .ignoreDetach()
                        .show();
                    return;
                }
            } else if (!checkedLevel) {
                final MessagesController m = MessagesController.getInstance(currentAccount);
                button.setLoading(true);
                MessagesController.getInstance(currentAccount).getBoostsController().getBoostsStats(did, boostsStatus -> {
                    if (boostsStatus == null || boostsStatus.level >= m.config.channelEmojiStatusLevelMin.get()) {
                        button.setLoading(false);
                        toggleWear(true);
                    } else {
                        m.getBoostsController().userCanBoostChannel(did, boostsStatus, canApplyBoost -> {
                            button.setLoading(false);
                            LimitReachedBottomSheet limitReachedBottomSheet = new LimitReachedBottomSheet(getDummyFragment(), getContext(), LimitReachedBottomSheet.TYPE_BOOSTS_FOR_WEAR_COLLECTIBLE, currentAccount, resourcesProvider);
                            limitReachedBottomSheet.setCanApplyBoost(canApplyBoost);
                            limitReachedBottomSheet.setBoostsStats(boostsStatus, true);
                            limitReachedBottomSheet.setDialogId(did);
                            final TLGen_Chat channel = m.getChat(-did);
                            if (channel != null) {
                                limitReachedBottomSheet.showStatisticButtonInLink(() -> {
                                    presentFragment(StatisticActivity.create(channel));
                                });
                            }
                            limitReachedBottomSheet.show();
                        });
                    }
                });
                return;
            }
            final TLRPC.TL_inputEmojiStatusCollectible status = new TLRPC.TL_inputEmojiStatusCollectible();
            status.collectible_id = gift.id;
            MessagesController.getInstance(currentAccount).updateEmojiStatus(getDialogId(), status, gift);
        }
        topView.buttons[1].set(worn ? R.drawable.filled_crown_off : R.drawable.filled_crown_on, getString(worn ? R.string.Gift2ActionWearOff : R.string.Gift2ActionWear), true);
        if (onlyWearInfo) {
            dismiss();
            return;
        }
        final Runnable showHint = () -> showHint(AndroidUtilities.replaceTags(formatString(worn ? R.string.Gift2ActionWearDone : R.string.Gift2ActionWearOffDone, getGiftName())), ownerTextView, true);
        if (currentPage.is(PAGE_INFO)) {
            showHint.run();
        } else {
            switchPage(PAGE_INFO, true, showHint);
        }
        button.setText(getString(R.string.OK), !firstSet);
        button.setSubText(null, !firstSet);
        button.setOnClickListener(v -> onBackPressed());
    }

    private BaseFragment getDummyFragment() {
        return new BaseFragment() {
            @Override
            public int getCurrentAccount() {
                return currentAccount;
            }

            @Override
            public Context getContext() {
                return StarGiftSheet.this.getContext();
            }

            @Override
            public Activity getParentActivity() {
                Context context = getContext();
                while (context instanceof ContextWrapper) {
                    if (context instanceof Activity) {
                        return (Activity) context;
                    }
                    context = ((ContextWrapper) context).getBaseContext();
                }
                return null;
            }

            @Override
            public Dialog showDialog(Dialog dialog) {
                dialog.show();
                return dialog;
            }
        };
    }

    private ShareAlert shareAlert;
    public void onSharePressed(View btn) {
        if (shareAlert != null && shareAlert.isShown()) {
            shareAlert.dismiss();
        }
        final String link = getLink();
        shareAlert = new ShareAlert(getContext(), null, null, link, null, false, link, null, false, false, true, null, resourcesProvider) {
            { includeStoryFromMessage = true; }

            @Override
            protected void onShareStory(View cell) {
                repostStory(cell);
            }

            @Override
            protected void onSend(LongSparseArray<TLGen_Dialog> dids, int count, TLRPC.TL_forumTopic topic, boolean showToast) {
                if (!showToast) return;
                super.onSend(dids, count, topic, showToast);
                BulletinFactory bulletinFactory = getBulletinFactory();
                if (bulletinFactory != null) {
                    if (dids.size() == 1) {
                        long did = dids.keyAt(0);
                        if (did == UserConfig.getInstance(currentAccount).clientUserId) {
                            bulletinFactory.createSimpleBulletin(R.raw.saved_messages, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.LinkSharedToSavedMessages)), Bulletin.DURATION_PROLONG).hideAfterBottomSheet(false).ignoreDetach().show();
                        } else if (did < 0) {
                            TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-did);
                            bulletinFactory.createSimpleBulletin(R.raw.forward, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.LinkSharedTo, topic != null ? topic.title : chat.title)), Bulletin.DURATION_PROLONG).hideAfterBottomSheet(false).ignoreDetach().show();
                        } else {
                            TLGen_User user = MessagesController.getInstance(currentAccount).getUser(did);
                            bulletinFactory.createSimpleBulletin(R.raw.forward, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.LinkSharedTo, user.first_name)), Bulletin.DURATION_PROLONG).hideAfterBottomSheet(false).ignoreDetach().show();
                        }
                    } else {
                        bulletinFactory.createSimpleBulletin(R.raw.forward, AndroidUtilities.replaceTags(LocaleController.formatPluralString("LinkSharedToManyChats", dids.size(), dids.size()))).hideAfterBottomSheet(false).ignoreDetach().show();
                    }
                    try {
                        container.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    } catch (Exception ignored) {}
                }
            }
        };
        shareAlert.setDelegate(new ShareAlert.ShareAlertDelegate() {
            @Override
            public boolean didCopy() {
                getBulletinFactory()
                    .createCopyLinkBulletin(false)
                    .ignoreDetach()
                    .show();
                return true;
            }
        });
        shareAlert.show();
    }

    public void onUpdatePriceClick(View btn) {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null) return;
        if (OnchainGiftSale.usesOnchainMarket(gift)) {
            // onchain_sale: the on-chain methods only, never updateStarGiftPrice
            if (canSellOnchain()) {
                openOnchainChangePrice();
            } else {
                OnchainGiftSale.showError(getContext(), currentAccount, resourcesProvider, getBulletinFactory(), "STARGIFT_ONCHAIN_SALE_DISABLED", gift.fixed_sale);
            }
            return;
        }
        StarsIntroActivity.showGiftResellPriceSheet(getContext(), currentAccount, gift, null, (price, done) -> {
            final TL_stars.StarsAmount tlAmount = price.toTl();
            final TLMethod_payments_updateStarGiftPrice req = new TLMethod_payments_updateStarGiftPrice();
            req.stargift = getInputStarGift();
            req.resell_amount = tlAmount;
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                if (res instanceof TLGen_Updates) {
                    MessagesController.getInstance(currentAccount).processUpdates((TLGen_Updates) res, false);
                    AndroidUtilities.runOnUIThread(() -> {
                        gift.flags |= 16;
                        gift.resale_ton_only = price.currency == AmountUtils.Currency.TON;
                        gift.resell_amount = new ArrayList<>();
                        gift.resell_amount.add(price.convertTo(AmountUtils.Currency.STARS).toTl());
                        gift.resell_amount.add(price.convertTo(AmountUtils.Currency.TON).toTl());
                        topView.setResellPrice(price);
                        if (onGiftUpdatedListener != null) {
                            onGiftUpdatedListener.run();
                        }
                        if (done != null) {
                            done.run();
                        }
                    });
                } else if (err != null) {
                    AndroidUtilities.runOnUIThread(() -> {
                        getBulletinFactory().showForError(err);
                        if (done != null) {
                            done.run();
                        }
                    });
                }
            });
        }, resourcesProvider);
    }

    public void onResellPressed(View btn) {
        final TL_stars.TL_starGiftUnique onchainGift = getUniqueGift();
        if (OnchainGiftSale.usesOnchainMarket(onchainGift)) {
            // onchain_sale (layer 234): listed and unlisted with the on-chain methods only, minted or not, never with
            // updateStarGiftPrice; with on-chain listing off a new sale isn't possible
            if (!canSellOnchain()) {
                OnchainGiftSale.showError(getContext(), currentAccount, resourcesProvider, getBulletinFactory(), "STARGIFT_ONCHAIN_SALE_DISABLED", onchainGift.fixed_sale);
            } else if (OnchainGiftSale.isOnchainLot(onchainGift)) {
                openOnchainUnlist();
            } else {
                openOnchainSell();
            }
            return;
        }
        if (btn.getAlpha() < 0.99f) {
            cantWithBlockchainGiftAlert(1);
            return;
        }
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null) return;
        if (gift.resell_amount != null) {
            new AlertDialog.Builder(getContext(), resourcesProvider)
                .setTitle(formatString(R.string.Gift2UnlistTitle, getGiftName()))
                .setMessage(getString(R.string.Gift2UnlistText))
                .setPositiveButton(getString(R.string.Gift2ActionUnlist), (d, w) -> {
                    final Browser.Progress progress = d.makeButtonLoading(AlertDialog.BUTTON_POSITIVE);
                    progress.init();
                    final TLMethod_payments_updateStarGiftPrice req = new TLMethod_payments_updateStarGiftPrice();
                    req.stargift = getInputStarGift();
                    req.resell_amount = TL_stars.StarsAmount.ofStars(0);
                    ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                        if (res instanceof TLGen_Updates) {
                            MessagesController.getInstance(currentAccount).processUpdates((TLGen_Updates) res, false);
                            AndroidUtilities.runOnUIThread(() -> {
                                progress.end();
                                gift.flags &=~ 16;
                                gift.resale_ton_only = false;
                                gift.resell_amount = null;
                                topView.setResellPrice(AmountUtils.Amount.fromNano(0, AmountUtils.Currency.STARS));
                                if (onGiftUpdatedListener != null) {
                                    onGiftUpdatedListener.run();
                                }

                                getBulletinFactory()
                                    .createSimpleBulletin(R.raw.contact_check, LocaleController.formatString(R.string.Gift2ResaleDisable, getGiftName()))
                                    .show();
                            });
                        } else if (err != null && err.text.startsWith("STARGIFT_RESELL_TOO_EARLY_")) {
                            final long time = Long.parseLong(err.text.substring("STARGIFT_RESELL_TOO_EARLY_".length()));
                            AndroidUtilities.runOnUIThread(() -> {
                                progress.end();
                                showTimeoutAlert(getContext(), true, (int) time);
                            });
                        } else if (err != null) {
                            AndroidUtilities.runOnUIThread(() -> {
                                progress.end();
                                getBulletinFactory().showForError(err);
                            });
                        }
                    });
                })
                .setNegativeButton(getString(R.string.Cancel), (d, w) -> {

                }).show();
        } else {
            if (canResellAt() > ConnectionsManager.getInstance(currentAccount).getCurrentTime()) {
                showTimeoutAlertAt(getContext(), true, canResellAt());
                return;
            }
            StarsIntroActivity.showGiftResellPriceSheet(getContext(), currentAccount, (price, done) -> {
                final TL_stars.StarsAmount tlAmount = price.toTl();
                final TLMethod_payments_updateStarGiftPrice req = new TLMethod_payments_updateStarGiftPrice();
                req.stargift = getInputStarGift();
                req.resell_amount = tlAmount;
                ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                    if (res instanceof TLGen_Updates) {
                        MessagesController.getInstance(currentAccount).processUpdates((TLGen_Updates) res, false);
                        AndroidUtilities.runOnUIThread(() -> {
                            gift.flags |= 16;
                            gift.resale_ton_only = price.currency == AmountUtils.Currency.TON;
                            gift.resell_amount = new ArrayList<>();
                            gift.resell_amount.add(price.convertTo(AmountUtils.Currency.STARS).toTl());
                            gift.resell_amount.add(price.convertTo(AmountUtils.Currency.TON).toTl());
                            topView.setResellPrice(price);
                            if (onGiftUpdatedListener != null) {
                                onGiftUpdatedListener.run();
                            }
                            if (done != null) {
                                done.run();
                            }

                            getBulletinFactory()
                                .createSimpleBulletin(R.raw.contact_check, LocaleController.formatString(R.string.Gift2ResaleEnable, getGiftName()))
                                .show();
                        });
                    } else if (err != null && err.text.startsWith("STARGIFT_RESELL_TOO_EARLY_")) {
                        final long time = Long.parseLong(err.text.substring("STARGIFT_RESELL_TOO_EARLY_".length()));
                        AndroidUtilities.runOnUIThread(() -> {
                            showTimeoutAlert(getContext(), true, (int) time);
                            if (done != null) {
                                done.run();
                            }
                        });
                    } else if (err != null) {
                        AndroidUtilities.runOnUIThread(() -> {
                            getBulletinFactory().showForError(err);
                            if (done != null) {
                                done.run();
                            }
                        });
                    }
                });
            }, resourcesProvider);
        }
    }

    private void repostStory(View cell) {
        Activity activity = LaunchActivity.instance;
        if (activity == null) {
            return;
        }
        StoryRecorder.SourceView sourceView = null;
        if (cell instanceof ShareDialogCell) {
            sourceView = StoryRecorder.SourceView.fromShareCell((ShareDialogCell) cell);
        }
        final ArrayList<MessageObject> messageObjects = new ArrayList<>();
        if (messageObject != null) {
            messageObjects.add(messageObject);
        } else if (getGift() instanceof TL_stars.TL_starGiftUnique) {
            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
            final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) getGift();

            final TLRPC.TL_messageService message = new TLRPC.TL_messageService();
            message.peer_id = MessagesController.getInstance(currentAccount).getPeer(selfId);
            message.from_id = MessagesController.getInstance(currentAccount).getPeer(selfId);
            message.date = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
            final TLGen_MessageAction_messageActionStarGiftUnique action = new TLGen_MessageAction_messageActionStarGiftUnique();
            action.gift = gift;
            action.upgrade = true;
            message.action = action;

            final MessageObject msg = new MessageObject(currentAccount, message, false, false);
            msg.setType();
            messageObjects.add(msg);
        } else {
            return;
        }
        StoryRecorder editor = StoryRecorder.getInstance(activity, currentAccount);
        editor.setOnPrepareCloseListener((t, close, sent, did) -> {
            if (sent) {
                AndroidUtilities.runOnUIThread(() -> {
                    String chatTitle = "";
                    if (did < 0) {
                        TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-did);
                        if (chat != null) {
                            chatTitle = chat.title;
                        }
                    }
                    getBulletinFactory()
                        .createSimpleBulletin(R.raw.contact_check, AndroidUtilities.replaceTags(
                            TextUtils.isEmpty(chatTitle) ?
                                LocaleController.getString(R.string.GiftRepostedToProfile) :
                                LocaleController.formatString(R.string.GiftRepostedToChannelProfile, chatTitle)
                    )).ignoreDetach().show();
                });
                editor.replaceSourceView(null);
                if (shareAlert != null) {
                    shareAlert.dismiss();
                    shareAlert = null;
                }
            } else {
                StoryRecorder.SourceView sourceView2 = null;
                if (cell instanceof ShareDialogCell && cell.isAttachedToWindow()) {
                    sourceView2 = StoryRecorder.SourceView.fromShareCell((ShareDialogCell) cell);
                }
                editor.replaceSourceView(sourceView2);
            }
            AndroidUtilities.runOnUIThread(close);
        });
        editor.openRepost(sourceView, StoryEntry.repostMessage(messageObjects));
    }

    private void showTimeoutAlertAt(Context context, boolean resell, int availableAt) {
        showTimeoutAlert(context, resell, availableAt - ConnectionsManager.getInstance(currentAccount).getCurrentTime());
    }
    private void showTimeoutAlert(Context context, boolean resell, int timeDiff) {
        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        final FrameLayout topView = new FrameLayout(context);
        ThemeBind.fillBackground(topView, Theme.createCircleDrawable(dp(64), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)), ThemeBind.of(Theme.key_featuredStickers_addButton), resourcesProvider);
        layout.addView(topView, LayoutHelper.createLinear(64, 64, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 6, 0, 0));

        final RLottieImageView imageView = new RLottieImageView(context);
        imageView.setScaleType(ImageView.ScaleType.CENTER);
        imageView.setAnimation(R.raw.timer_3, 42, 42);
        topView.addView(imageView, LayoutHelper.createLinear(64, 64, Gravity.CENTER));
        imageView.playAnimation();

        final TextView titleView = TextHelper.makeTextView(context, 20, Theme.key_windowBackgroundWhiteBlackText, true);
        titleView.setGravity(Gravity.CENTER);
        titleView.setText(getString(resell ? R.string.Gift2ResellTimeoutTitle : R.string.Gift2TransferTimeoutTitle));
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 14, 24, 0));

        final TextView subtitleView = TextHelper.makeTextView(context, 14, Theme.key_windowBackgroundWhiteGrayText8, false);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setText(formatString(resell ? R.string.Gift2ResellTimeout : R.string.Gift2TransferTimeout, LocaleController.formatTTLString(Math.max(10, timeDiff))));
        layout.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 6, 24, 6));

        new AlertDialog.Builder(context, resourcesProvider)
            .setView(layout)
            .setPositiveButton(getString(R.string.OK), null)
            .show();
    }

    @Override
    protected int getActionBarProgressHeight() {
        return dp(12);
    }

    private class ContainerView extends FrameLayout {

        private final RectF rect = new RectF();
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        public ContainerView(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);
            setClipToPadding(false);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            if (ev.getAction() == MotionEvent.ACTION_DOWN && ev.getY() < top() && containerView.isAttachedToWindow()) {
                dismiss();
                return true;
            }
            return super.dispatchTouchEvent(ev);
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            preDrawInternal(canvas, this);
            canvas.save();

            final float top = top();
            final float r = dp(topView != null && topView.marketHeader ? 20 : 12);
            rect.set(backgroundPaddingLeft, top, getWidth() - backgroundPaddingLeft, getHeight() + r);
            backgroundPaint.setColor(getThemedColor(Theme.key_dialogBackground));
            path.rewind();
            path.addRoundRect(rect, r, r, Path.Direction.CW);
            canvas.drawPath(path, backgroundPaint);

            super.dispatchDraw(canvas);
            if (getPaddingBottom() > 0 && buttonContainer.getVisibility() == View.VISIBLE && buttonContainer.getAlpha() > 0) {
                backgroundPaint.setAlpha((int) (0xFF * buttonContainer.getAlpha()));
                canvas.drawRect(backgroundPaddingLeft, getHeight() - getPaddingBottom(), getWidth() - backgroundPaddingLeft, getHeight(), backgroundPaint);
                backgroundPaint.setAlpha(0xFF);
            }
            if (dimAlpha != 0) {
                canvas.drawColor(Theme.multAlpha(0xFF000000, dimAlpha));
            }
            updateTranslations();

            canvas.restore();
            drawView(canvas, actionBar);

            postDrawInternal(canvas, this);
        }

        private float dimAlpha = 0;
        public void setDimAlpha(float dimAlpha) {
            if ((int) (0xFF * dimAlpha) != (int) (0xFF * this.dimAlpha)) {
                this.dimAlpha = dimAlpha;
                invalidate();
            }
        }

        private void drawView(Canvas canvas, View view) {
            if (view == null || view.getVisibility() != View.VISIBLE || view.getAlpha() <= 0) return;
            if (view.getAlpha() < 1) {
                canvas.saveLayerAlpha(view.getX(), view.getY(), view.getX() + view.getMeasuredWidth(), view.getY() + view.getMeasuredHeight(), (int) (0xFF * actionBar.getAlpha()), Canvas.ALL_SAVE_FLAG);
            } else {
                canvas.save();
                canvas.clipRect(view.getX(), view.getY(), view.getX() + view.getMeasuredWidth(), view.getY() + actionBar.getMeasuredHeight());
            }
            canvas.translate(view.getX(), view.getY());
            view.draw(canvas);
            canvas.restore();
        }

        @Override
        protected boolean drawChild(@NonNull Canvas canvas, View child, long drawingTime) {
            if (child == actionBar) {
                return false;
            }
            if (child != actionView) {
                canvas.save();
                canvas.clipPath(path);
                boolean r = super.drawChild(canvas, child, drawingTime);
                canvas.restore();
                return r;
            }
            return super.drawChild(canvas, child, drawingTime);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (adapter != null) {
                adapter.setHeights(
                    topView.getFinalHeight(),
                    getBottomHeight() + (currentPage.to(PAGE_UPGRADE) && underButtonContainer.getVisibility() == View.VISIBLE ? underButtonContainer.getMeasuredHeight() : 0)
                );
            }
            onSwitchedPage();
        }

        public void updateTranslations() {
            float top = top();
            actionView.setTranslationY(top - actionView.getHeight());
            final float actionAlpha = Utilities.clamp01(AndroidUtilities.ilerp(top - actionView.getHeight(), 0, dp(32)));
            actionView.setAlpha(currentPage.at(PAGE_INFO) * actionAlpha);
            actionView.setScaleX(lerp(0.5f, 1.0f, actionAlpha));
            actionView.setScaleY(lerp(0.5f, 1.0f, actionAlpha));

            topView.setTranslationY(top);
            infoLayout.setTranslationY(top + topView.getRealHeight());
            upgradeLayout.setTranslationY(top + topView.getRealHeight());
            wearLayout.setTranslationY(top + topView.getRealHeight());
            craftLayout.setTranslationY(top + topView.getRealHeight());
            if (topBulletinContainer != null) {
                topBulletinContainer.setTranslationY(getTranslationY() - height() - AndroidUtilities.navigationBarHeight);
            }
            AndroidUtilities.updateViewVisibilityAnimated(buttonShadow, recyclerListView.canScrollVertically(1));
        }

        @Override
        public void setTranslationY(float translationY) {
            super.setTranslationY(translationY);
            if (topBulletinContainer != null) {
                topBulletinContainer.setTranslationY(getTranslationY() - height() - AndroidUtilities.navigationBarHeight);
            }
        }

        public float height() {
            float h = 0;
            h += topView.getRealHeight();
            h += currentPage.at(PAGE_INFO) * infoLayout.getMeasuredHeight();
            h += currentPage.at(PAGE_UPGRADE) * upgradeLayout.getMeasuredHeight();
            h += currentPage.at(PAGE_WEAR) * wearLayout.getMeasuredHeight();
            h += currentPage.at(PAGE_CRAFT) * craftLayout.getMeasuredHeight();
            return h;
        }

        public float top() {
            float top = Math.max(0, getHeight() - height());
            for (int i = recyclerListView.getChildCount() - 1; i >= 0; --i) {
                final View child = recyclerListView.getChildAt(i);
                int position = recyclerListView.getChildAdapterPosition(child);
                if (position < 0) continue;
                if (position == 2) {
                    top = child.getTop() + child.getTranslationY() + child.getHeight();
                    break;
                } else if (position == 1) {
                    top = child.getY();
                    break;
                } else if (position == 0) {
                    top = child.getY() - topView.getRealHeight();
                    break;
                }
            }
            top += getBottomInset() * currentPage.at(PAGE_CRAFTING);
            if (lastTop != null && currentPage != null && currentPage.progress < 1) {
                return lerp(lastTop, top, currentPage.progress);
            }
            return top;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int bottomInset = getBottomInset();
            setPadding(0, 0, 0, bottomInset);
            topView.craftTopView.setPadding(0, 0, 0, bottomInset);
            final int height = MeasureSpec.getSize(heightMeasureSpec);
            contentHeight = height;
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            for (int i = 0; i < getChildCount(); ++i) {
                View child = getChildAt(i);
                if (child instanceof HintView2) {
                    child.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(100), MeasureSpec.EXACTLY));
                } else if (child == recyclerListView) {
                    child.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height - bottomInset, MeasureSpec.EXACTLY));
                } else {
                    final int allowedHeight = child.getLayoutParams() != null && child.getLayoutParams().height == LayoutHelper.MATCH_PARENT ?
                        height : 9999;  // why 9999?

                    child.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(allowedHeight, MeasureSpec.AT_MOST));
                }
            }
            setMeasuredDimension(width, height);
            if (adapter != null) {
                adapter.setHeights(
                    topView.getFinalHeight(),
                    getBottomHeight() + (currentPage.to(PAGE_UPGRADE) && underButtonContainer.getVisibility() == View.VISIBLE ? underButtonContainer.getMeasuredHeight() : 0)
                );
            }
        }
    }

    private static class StickersRollView extends View {

        private final Theme.ResourcesProvider resourcesProvider;

        public StickersRollView(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.resourcesProvider = resourcesProvider;
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            drawSticker(canvas, a, aT, aIsFinish);
            drawSticker(canvas, b, bT, bIsFinish);
            drawSticker(canvas, c, cT, cIsFinish);
        }

        private Roller.Sticker a, b, c;
        private float aT, bT, cT;
        private boolean aIsFinish, bIsFinish, cIsFinish;

        private Roller.Background bgA, bgB, bgC;
        private float bgAT, bgBT, bgCT;
        private boolean bgAIsFinish, bgBIsFinish, bgCIsFinish;

        public void resetDrawing() {
            final boolean wasDrawing = a != null || b != null || c != null || bgA != null || bgB != null || bgC != null;
            a = b = c = null;
            aT = bT = cT = 0;
            aIsFinish = bIsFinish = cIsFinish = false;

            bgA = bgB = bgC = null;
            bgAT = bgBT = bgCT = 0;
            bgAIsFinish = bgBIsFinish = bgCIsFinish = false;

            if (wasDrawing) invalidate();
        }

        public void setDrawing(
            Roller.Sticker a, float aT, boolean aIsFinish,
            Roller.Sticker b, float bT, boolean bIsFinish,
            Roller.Sticker c, float cT, boolean cIsFinish,

            Roller.Background bgA, float bgAT, boolean bgAIsFinish,
            Roller.Background bgB, float bgBT, boolean bgBIsFinish,
            Roller.Background bgC, float bgCT, boolean bgCIsFinish
        ) {
            this.a = a;
            this.b = b;
            this.c = c;
            this.aT = aT;
            this.bT = bT;
            this.cT = cT;
            this.aIsFinish = aIsFinish;
            this.bIsFinish = bIsFinish;
            this.cIsFinish = cIsFinish;
            this.bgA = bgA;
            this.bgB = bgB;
            this.bgC = bgC;
            this.bgAT = bgAT;
            this.bgBT = bgBT;
            this.bgCT = bgCT;
            this.bgAIsFinish = bgAIsFinish;
            this.bgBIsFinish = bgBIsFinish;
            this.bgCIsFinish = bgCIsFinish;
            invalidate();
        }

        private int lastBlurRx = 0;
        private void setBlurring(int rx) {
            if (lastBlurRx == rx) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
//                if (rx < 1) {
//                    lastBlurRx = rx;
//                    setRenderEffect(null);
//                } else {
//                    setRenderEffect(RenderEffect.createBlurEffect(lastBlurRx = rx, 0, Shader.TileMode.CLAMP));
//                }
            }
        }

        public boolean hasBackgrounds() {
            return bgA != null || bgB != null || bgC != null;
        }

        private final Camera camera = new Camera();
        private void drawSticker(Canvas canvas, Roller.Sticker sticker, float t, boolean isFinish) {
            if (sticker == null) return;
            if (isFinish) {
                t = Math.max(0.5f, t);
            }

            final float wasX = sticker.imageReceiver.getImageX();
            final float wasY = sticker.imageReceiver.getImageY();
            final float wasW = sticker.imageReceiver.getImageWidth();
            final float wasH = sticker.imageReceiver.getImageHeight();
            final float wasAlpha = sticker.imageReceiver.getAlpha();

//            final float alpha = Utilities.clamp01(1f - Math.abs(t));
//            final float alpha = Utilities.clamp01((float) Math.cos(t * Math.PI / 2.0f));
//            final float alpha = Utilities.clamp01(1.0f - (float) Math.pow(Math.abs(t), 2.0f));
            final float tt = (t - 0.5f) / 1.5f;
            final float alpha = Utilities.clamp01(1.0f - Math.abs(tt));

            final float cx = getWidth() / 2.0f - tt * dp(220);
            final float cy = dp(80);

            final float scale = lerp(0.85f, 1.0f, alpha);
            final float sz = dp(160);

            canvas.save();
            canvas.translate(cx + sz / 2.0f * tt, cy);
            camera.save();
            camera.rotateY(-30.0f * tt);
            camera.applyToCanvas(canvas);
            camera.restore();
            canvas.translate(-(cx + sz / 2.0f * tt), -cy);
            sticker.imageReceiver.setImageCoords(
                cx - sz * scale / 2.0f,
                cy - sz * scale / 2.0f,
                sz * scale,
                sz * scale
            );
            sticker.imageReceiver.setAlpha(alpha);
            sticker.imageReceiver.draw(canvas);
            sticker.imageReceiver.setImageCoords(wasX, wasY, wasW, wasH);
            sticker.imageReceiver.setAlpha(wasAlpha);
            canvas.restore();
        }

        private final GradientClip clip = new GradientClip();
        private final RectF rect = new RectF();
        private void drawBackground(Canvas canvas, Roller.Background bg, float t, float width, float height, int[] textColors, int[] backgroundColors, int[] patternColors) {
            if (bg == null || bg.backgroundPaint == null) return;

            final float tt = (t - 0.5f) / 1.5f;
            final float alpha = Utilities.clamp01(1.0f - Math.abs(tt));

            final float r = Math.max(.8f * width, dp(180));
            final float cx = width / 2.0f - tt * r * 1.8f;
            final float cy = Math.min(dp(16 + 160), height) / 2.0f;

            canvas.saveLayerAlpha(cx - r, 0, cx + r, height, 0xFF, Canvas.ALL_SAVE_FLAG);

            bg.backgroundMatrix.reset();
            bg.backgroundMatrix.postTranslate(cx, cy);
            bg.backgroundGradient.setLocalMatrix(bg.backgroundMatrix);
            bg.backgroundPaint.setAlpha((int) (0xFF * alpha));
            canvas.drawRect(cx - r, 0, cx + r, height, bg.backgroundPaint);

            canvas.save();
            final float R = dp(90);
            rect.set(cx - r, 0, cx - r + R, height);
            clip.draw(canvas, rect, GradientClip.LEFT, 1.0f);
            rect.set(cx + r - R, 0, cx + r, height);
            clip.draw(canvas, rect, GradientClip.RIGHT, 1.0f);
            canvas.restore();

            canvas.restore();

            for (int i = 0; i < textColors.length; ++i) {
                final float x = i * ((float) getWidth() / (textColors.length - 1));
                final float thisAlpha = x < cx - r || x > cx + r ? 0 : Math.min(Utilities.clamp01((x - (cx - r)) / r), Utilities.clamp01(1.0f - (x - (cx + r - r)) / r));
                textColors[i] = Theme.blendOver(textColors[i], Theme.multAlpha(bg.textColor, alpha * thisAlpha));
            }
            for (int i = 0; i < backgroundColors.length; ++i) {
                final float x = i * ((float) getWidth() / (backgroundColors.length - 1));
                final float thisAlpha = x < cx - r || x > cx + r ? 0 : Math.min(Utilities.clamp01((x - (cx - r)) / r), Utilities.clamp01(1.0f - (x - (cx + r - r)) / r));
                backgroundColors[i] = Theme.blendOver(backgroundColors[i], Theme.multAlpha(bg.backgroundColor, alpha * thisAlpha));
            }
            for (int i = 0; i < patternColors.length; ++i) {
                final float x = i * ((float) getWidth() / (backgroundColors.length - 1));
                final float thisAlpha = x < cx - r || x > cx + r ? 0 : Math.min(Utilities.clamp01((x - (cx - r)) / r), Utilities.clamp01(1.0f - (x - (cx + r - r)) / r));
                patternColors[i] = Theme.blendOver(patternColors[i], Theme.multAlpha(bg.patternColor, alpha * thisAlpha));
            }
        }

        public void drawBackgrounds(Canvas canvas, float width, float height, int[] textColors, int[] backgroundColors, int[] patternColors) {
            drawBackground(canvas, bgA, bgAT, width, height, textColors, backgroundColors, patternColors);
            drawBackground(canvas, bgB, bgBT, width, height, textColors, backgroundColors, patternColors);
            drawBackground(canvas, bgC, bgCT, width, height, textColors, backgroundColors, patternColors);
        }

    }

    public static class TopView extends FrameLayout {

        private final Theme.ResourcesProvider resourcesProvider;
        public final FrameLayout imageLayout;
        private final StickersRollView imagesRollView;
        private final BackupImageView[] imageView = new BackupImageView[5];
        private final TLGen_StarGiftAttribute_starGiftAttributeModel[] imageViewAttributes = new TLGen_StarGiftAttribute_starGiftAttributeModel[3];
        private int currentImageIndex = 0;

        private final LinearLayout[] layout = new LinearLayout[5];
        private final FrameLayout.LayoutParams[] layoutLayoutParams = new FrameLayout.LayoutParams[5];

        private final GiftSheet.Ribbon ribbon;
        private final LinkSpanDrawable.LinksTextView[] titleView = new LinkSpanDrawable.LinksTextView[5];
        private final LinkSpanDrawable.LinksTextView releasedView;
        private final TextView collectionReleasedView;
        private int collectionReleasedViewColor;
        private final FrameLayout subtitleContainer;
        private final LinkSpanDrawable.LinksTextView[] subtitleView = new LinkSpanDrawable.LinksTextView[5];
        private final LinearLayout.LayoutParams[] subtitleViewLayoutParams = new LinearLayout.LayoutParams[5];
        private final GiftMessageView[] messageTextView = new GiftMessageView[5];
        private TextPaint messageTextPaint;
        private final LinearLayout buttonsLayout;
        public final Button[] buttons;
        public final Button colorButton;

        private FrameLayout userLayout;
        private BackupImageView avatarView;

        private CraftTopView craftTopView;

        private boolean hasResellPrice;
        public boolean marketHeader;
        private final TextView resellPriceView;
        private final ImageView closeView;
        private final ImageView craftView;
        public final ImageView optionsView;
        private boolean showOptions;
        private Boolean optionsViewLight;

        public void setShowOptions(boolean show) {
            showOptions = show;
            onSwitchPage(currentPage);
        }

        public static class Button extends FrameLayout {

            public ImageView imageView;
            public TextView textView;
            /** The one-line label's size; two tighter lines are a point smaller. */
            public float textSize = 12;

            public Button(Context context) {
                super(context);

                imageView = new ImageView(context);
                imageView.setScaleType(ImageView.ScaleType.CENTER);
                imageView.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
                addView(imageView, LayoutHelper.createFrame(24, 24, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 8, 0, 0));

                textView = new TextView(context);
                textView.setTypeface(AndroidUtilities.bold());
                textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                textView.setTextColor(0xFFFFFFFF);
                textView.setGravity(Gravity.CENTER);
                addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 4, 35, 4, 0));
            }

            public void set(int iconResId, CharSequence text, boolean animated) {
                if (animated) {
                    AndroidUtilities.updateImageViewImageAnimated(imageView, iconResId);
                } else {
                    imageView.setImageResource(iconResId);
                }
                textView.setText(text);
                requestLayout();
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                fitText(MeasureSpec.getSize(widthMeasureSpec) - dp(8));
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }

            // One line at textSize, else two tighter lines a point smaller, else one line scaled down.
            private void fitText(int available) {
                final CharSequence text = textView.getText();
                if (available <= 0 || TextUtils.isEmpty(text)) return;
                final LayoutParams lp = (LayoutParams) textView.getLayoutParams();
                final TextPaint paint = new TextPaint(textView.getPaint());
                paint.setTextSize(dp(textSize));
                final float width = paint.measureText(text, 0, text.length());
                float size = textSize;
                int lines = 1;
                if (width > available) {
                    paint.setTextSize(dp(textSize - 1));
                    boolean wordsFit = true;
                    for (String word : text.toString().split("\\s+")) {
                        if (paint.measureText(word) > available) {
                            wordsFit = false;
                            break;
                        }
                    }
                    final StaticLayout layout = wordsFit ? new StaticLayout(text, paint, available, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false) : null;
                    if (layout != null && layout.getLineCount() <= 2) {
                        size = textSize - 1;
                        lines = 2;
                    } else {
                        size = Math.max(8, textSize * available / width);
                    }
                }
                textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
                textView.setMaxLines(lines);
                textView.setSingleLine(lines == 1);
                textView.setLineSpacing(0, lines == 2 ? 0.85f : 1f);
                textView.setIncludeFontPadding(lines != 2);
                lp.topMargin = dp(lines == 2 ? 29 : 35);
                ((LayoutParams) imageView.getLayoutParams()).topMargin = dp(lines == 2 ? 4 : 8);
            }
        }

        private View.OnClickListener onShareClick;
        private View.OnClickListener onResellClick;
        private View.OnClickListener onUpdatePriceClick;
        public TopView(Context context, Theme.ResourcesProvider resourcesProvider, Runnable dismiss, OnClickListener onMenuClick, OnClickListener onCraftClick, OnClickListener onTransferClick, OnClickListener onWearClick, OnClickListener onShareClick, OnClickListener onResellClick, OnClickListener onUpdatePriceClick) {
            super(context);
            this.resourcesProvider = resourcesProvider;
            this.onShareClick = onShareClick;
            this.onResellClick = onResellClick;
            this.onUpdatePriceClick = onUpdatePriceClick;

            setWillNotDraw(false);

            imageLayout = new FrameLayout(context);
            for (int i = 0; i < imageView.length; ++i) {
                imageView[i] = new BackupImageView(context) {
                    @Override
                    public void setAlpha(float alpha) {
                        super.setAlpha(alpha);
                        setVisibility(alpha > 0 ? VISIBLE : INVISIBLE);
                    }
                };
                imageView[i].setLayerNum(4 | 6656);
                if (i > 0) {
                    imageView[i].getImageReceiver().setCrossfadeDuration(1);
                }
                imageLayout.addView(imageView[i], LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
                imageView[i].setAlpha(i == currentImageIndex ? 1.0f : 0.0f);
            }

            releasedView = new LinkSpanDrawable.LinksTextView(context);
            releasedView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            releasedView.setGravity(Gravity.CENTER);
            ThemeBind.textColor(releasedView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            ThemeBind.linkTextColor(releasedView, Theme.key_chat_messageLinkIn, resourcesProvider);
            releasedView.setPadding(dp(4), 0, dp(4), 0);

            collectionReleasedView = new TextView(context);
            collectionReleasedView.setOnClickListener(v -> {
                CharSequence cs = collectionReleasedView.getText();
                if (!(cs instanceof Spanned)) return;
                ClickableSpan[] spans = ((Spanned) cs).getSpans(0, cs.length(), ClickableSpan.class);
                if (spans.length > 0) {
                    spans[0].onClick(v);
                }
            });
            ScaleStateListAnimator.apply(collectionReleasedView, .05f, 1.25f);
            collectionReleasedView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            collectionReleasedView.setGravity(Gravity.CENTER);
            collectionReleasedView.setIncludeFontPadding(false);
            collectionReleasedView.setLinkTextColor(0xFFFFFFFF);
            collectionReleasedView.setPadding(dp(7), 0, dp(7), 0);

            resellPriceView = new TextView(context);
            resellPriceView.setPadding(dp(8), 0, dp(8), 0);
            resellPriceView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            resellPriceView.setTextColor(0xFFFFFFFF);
            resellPriceView.setTypeface(AndroidUtilities.bold());
            resellPriceView.setAlpha(0.f);
            resellPriceView.setScaleX(0.4f);
            resellPriceView.setScaleY(0.4f);
            resellPriceView.setVisibility(View.GONE);
            resellPriceView.setGravity(Gravity.CENTER);
            ScaleStateListAnimator.apply(resellPriceView);

            buttonsLayout = new LinearLayout(context) {
                @Override
                public boolean dispatchTouchEvent(MotionEvent ev) {
                    if (!currentPage.is(PAGE_INFO)) return false;
                    return super.dispatchTouchEvent(ev);
                }
            };
            buttonsLayout.setOrientation(LinearLayout.HORIZONTAL);
            buttons = new Button[3];
            for (int i = 0; i < buttons.length; ++i) {
                buttons[i] = new Button(context);
                switch (i) {
                    case 0:
                        buttons[i].set(R.drawable.filled_gift_send, getString(R.string.Gift2ActionTransfer), false);
                        buttons[i].setOnClickListener(onTransferClick);
                        break;
                    case 1:
                        buttons[i].set(R.drawable.filled_crown_on, getString(R.string.Gift2ActionWear), false);
                        buttons[i].setOnClickListener(onWearClick);
                        break;
                    case 2:
                        buttons[i].set(R.drawable.filled_share, getString(R.string.Gift2ActionShare), false);
                        buttons[i].setOnClickListener(onShareClick);
                        break;
                }
                buttons[i].setBackground(Theme.createRadSelectorDrawable(0, 0x10FFFFFF, 16, 16));
                ScaleStateListAnimator.apply(buttons[i], .075f, 1.5f);
                buttonsLayout.addView(buttons[i], LayoutHelper.createLinear(0, 56, 1, Gravity.FILL, 0, 0, i != buttons.length - 1 ? 11 : 0, 0));
            }
            colorButton = new Button(context);
            colorButton.set(R.drawable.filled_card_color, getString(R.string.WalletGiftApplyColor), false);
            colorButton.setBackground(Theme.createRadSelectorDrawable(0, 0x10FFFFFF, 16, 16));
            ScaleStateListAnimator.apply(colorButton, .075f, 1.5f);
            colorButton.setVisibility(View.GONE);
            buttonsLayout.addView(colorButton, 1, LayoutHelper.createLinear(0, 56, 1, Gravity.FILL, 0, 0, 11, 0));

            subtitleContainer = new FrameLayout(context);
            for (int i = 0; i < layout.length; ++i) {
                layout[i] = new LinearLayout(context);
                layout[i].setOrientation(LinearLayout.VERTICAL);

                if (i == PAGE_WEAR) {
                    userLayout = new FrameLayout(context);
                    layout[i].addView(userLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 144, Gravity.FILL));

                    avatarView = new BackupImageView(context);
                    avatarView.setRoundRadius(dp(41));
                    userLayout.addView(avatarView, LayoutHelper.createFrame(82, 82, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 2, 0, 0));

                    titleView[i] = new LinkSpanDrawable.LinksTextView(context);
                    titleView[i].setTextColor(0xFFFFFFFF);
                    titleView[i].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                    titleView[i].setTypeface(AndroidUtilities.bold());
                    titleView[i].setSingleLine();
                    titleView[i].setEllipsize(TextUtils.TruncateAt.END);
                    titleView[i].setGravity(Gravity.CENTER);
                    userLayout.addView(titleView[i], LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 16, 95.33f, 16, 0));

                    subtitleView[i] = new LinkSpanDrawable.LinksTextView(context);
                    subtitleView[i].setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
                    subtitleView[i].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                    ThemeBind.linkTextColor(subtitleView[i], Theme.key_chat_messageLinkIn, resourcesProvider);
                    subtitleView[i].setLineSpacing(dp(2), 1f);
                    subtitleView[i].setDisablePaddingsOffsetY(true);
                    subtitleView[i].setSingleLine();
                    subtitleView[i].setGravity(Gravity.CENTER);
                    subtitleView[i].setEllipsize(TextUtils.TruncateAt.END);
                    userLayout.addView(subtitleView[i], LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 16, 122, 16, 0));

                } else if (i == PAGE_CRAFTING) {
                    craftTopView = new CraftTopView(context, resourcesProvider);
                    layout[i].addView(craftTopView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                    addView(layout[i], layoutLayoutParams[i] = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL, 0, 0, 0, 0));
                    continue;
                } else {
                    titleView[i] = new LinkSpanDrawable.LinksTextView(context);
                    if (i == PAGE_CRAFT) {
                        titleView[i].setTextColor(0xFFFFFFFF);
                    } else {
                        titleView[i].setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
                    }
                    titleView[i].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                    titleView[i].setTypeface(AndroidUtilities.bold());
                    titleView[i].setGravity(Gravity.CENTER);
                    layout[i].addView(titleView[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, i == PAGE_CRAFT ? 10 : 0, 24, 0));

                    if (i == 0) {
                        layout[i].addView(releasedView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 4, 0, 4));
                        layout[i].addView(collectionReleasedView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 19.33f, Gravity.CENTER, 0, 6, 0, 2));
                    }

                    if (i == PAGE_INFO) {
                        subtitleView[i] = new LinkSpanDrawable.LinksTextView(context);
                        if (i == PAGE_CRAFT) {
                            subtitleView[i].setTextColor(Theme.multAlpha(0xFFFFFFFF, .75f));
                        } else {
                            subtitleView[i].setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
                        }
                        subtitleView[i].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                        subtitleView[i].setGravity(Gravity.CENTER);
                        ThemeBind.linkTextColor(subtitleView[i], Theme.key_chat_messageLinkIn, resourcesProvider);
                        subtitleView[i].setLineSpacing(dp(2), 1f);
                        subtitleView[i].setDisablePaddingsOffsetY(true);

                        subtitleContainer.addView(subtitleView[i], LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
                        // the designs keep the price pill 4dp further from the title than the subtitle it replaces
                        subtitleContainer.addView(resellPriceView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 20.33f, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 4, 0, 0));

                        layout[i].addView(subtitleContainer, subtitleViewLayoutParams[i] = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 0, 24, i == PAGE_CRAFT ? 6 : 0));
                    } else {
                        subtitleView[i] = new LinkSpanDrawable.LinksTextView(context);
                        if (i == PAGE_CRAFT) {
                            subtitleView[i].setTextColor(Theme.multAlpha(0xFFFFFFFF, .75f));
                        } else {
                            subtitleView[i].setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
                        }
                        subtitleView[i].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                        subtitleView[i].setGravity(Gravity.CENTER);
                        ThemeBind.linkTextColor(subtitleView[i], Theme.key_chat_messageLinkIn, resourcesProvider);
                        subtitleView[i].setLineSpacing(dp(2), 1f);
                        subtitleView[i].setDisablePaddingsOffsetY(true);
                        layout[i].addView(subtitleView[i], subtitleViewLayoutParams[i] = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 0, 24, i == PAGE_CRAFT ? 6 : 0));
                    }
                    subtitleViewLayoutParams[i].topMargin = dp(i == PAGE_CRAFT ? 6 : ((i == 1 ? 7.33f : (backdrop[0] == null ? 9 : 5.66f)) - 4));
                    messageTextView[i] = new GiftMessageView(context);
                    messageTextView[i].setVisibility(View.GONE);
                    messageTextView[i].setPadding(dp(30), dp(2), dp(30), dp(2));
                    if (i == 0) {
                        messageTextPaint = messageTextView[i].getTextPaint();
                    }
                    layout[i].addView(messageTextView[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 8, 24, 0));
                }

                if (i == PAGE_INFO) {
                    layout[i].addView(buttonsLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 0, 15, 0, 0));
                }

                addView(layout[i], layoutLayoutParams[i] = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL, 16, i == 2 ? 32 : 8 + 160 + 2, 16, 0));
            }
            addView(imageLayout, LayoutHelper.createFrame(160, 160, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 8, 0, 0));

            imagesRollView = new StickersRollView(context, resourcesProvider);
            addView(imagesRollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 160, Gravity.FILL_HORIZONTAL | Gravity.TOP, 0, 8, 0, 0));

            closeView = new ImageView(context);
            closeView.setBackground(Theme.createCircleDrawable(dp(28), 0x24FFFFFF));
            closeView.setImageResource(R.drawable.msg_close);
            ScaleStateListAnimator.apply(closeView);
            addView(closeView, LayoutHelper.createFrame(28, 28, Gravity.RIGHT | Gravity.TOP, 0, 12, 12, 0));
            closeView.setOnClickListener(v -> dismiss.run());
            closeView.setVisibility(View.GONE);
//            addView(resellPriceView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 24, Gravity.LEFT | Gravity.TOP, 12, 14, 0, 0));

            craftView = new ImageView(context);
            craftView.setImageResource(R.drawable.filled_forge);
            craftView.setScaleType(ImageView.ScaleType.CENTER);
            craftView.setBackground(Theme.createSelectorDrawable(0x20ffffff, Theme.RIPPLE_MASK_CIRCLE_20DP));
            ScaleStateListAnimator.apply(craftView);
            if (onCraftClick != null) {
                addView(craftView, LayoutHelper.createFrame(42, 42, Gravity.TOP | Gravity.RIGHT, 0, 5, 5 + 42, 0));
                craftView.setOnClickListener(onCraftClick);
            }
            craftView.setVisibility(View.GONE);

            optionsView = new ImageView(context);
            optionsView.setContentDescription(getString(R.string.AccDescrGoBack));
            optionsView.setImageResource(R.drawable.media_more);
            optionsView.setScaleType(ImageView.ScaleType.CENTER);
            optionsView.setBackground(Theme.createSelectorDrawable(0x20ffffff, Theme.RIPPLE_MASK_CIRCLE_20DP));
            ScaleStateListAnimator.apply(optionsView);
            addView(optionsView, LayoutHelper.createFrame(42, 42, Gravity.TOP | Gravity.RIGHT, 0, 5, 5, 0));
            optionsView.setOnClickListener(onMenuClick);
            optionsView.setVisibility(View.GONE);

            ribbon = new GiftSheet.Ribbon(context);
            ribbon.setText(getString(R.string.GiftCrafted), true);
            ribbon.drawable.setParticles(true);
            ribbon.drawable.setLeft(true);
            ribbon.setScaleX(1.2f);
            ribbon.setScaleY(1.2f);
            addView(ribbon, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 0, 0, 0, 0));
            ribbon.setVisibility(View.GONE);
        }

        public void setText(int page, CharSequence title, CharSequence subtitle, CharSequence releasedSubtitle, CharSequence released) {
            setText(page, title, subtitle, releasedSubtitle, released, null, null);
        }

        public void setText(int page, CharSequence title, CharSequence subtitle, CharSequence releasedSubtitle, CharSequence released, TLObject fromObject, CharSequence message) {
            titleView[page].setText(title);
            if (page == 0 && !TextUtils.isEmpty(releasedSubtitle)) {
                collectionReleasedView.setText(releasedSubtitle);
                collectionReleasedView.setVisibility(View.VISIBLE);
                releasedView.setVisibility(View.GONE);
                if (page == PAGE_INFO) {
                    subtitleContainer.setVisibility(View.GONE);
                } else {
                    subtitleView[page].setVisibility(View.GONE);
                }
            } else if (page == 0 && !TextUtils.isEmpty(released)) {
                releasedView.setText(released);
                releasedView.setVisibility(View.VISIBLE);
                collectionReleasedView.setVisibility(View.GONE);
                if (page == PAGE_INFO) {
                    subtitleContainer.setVisibility(View.GONE);
                } else {
                    subtitleView[page].setVisibility(View.GONE);
                }
            } else {
                subtitleView[page].setText(subtitle);
                if (page == PAGE_INFO) {
                    subtitleContainer.setVisibility(TextUtils.isEmpty(subtitle) ? View.GONE : View.VISIBLE);
                } else {
                    subtitleView[page].setVisibility(TextUtils.isEmpty(subtitle) ? View.GONE : View.VISIBLE);
                }
                releasedView.setVisibility(View.GONE);
                collectionReleasedView.setVisibility(View.GONE);
            }
            if (messageTextView[page] != null) {
                messageTextView[page].setVisibility(TextUtils.isEmpty(message) ? GONE : VISIBLE);
                messageTextView[page].setUser(fromObject);
                messageTextView[page].setMessage(message);
            }
        }

        private PageTransition currentPage = new PageTransition(PAGE_INFO, PAGE_INFO, 1.0f);

        void updateTitleColors() {
            if (titleView == null || subtitleView == null || backdrop == null) {
                return;
            }
            final int black = Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider);
            for (int i = 0; i < 2; ++i) {
                if (titleView[i] == null || subtitleView[i] == null) continue;
                titleView[i].setTextColor(backdrop[Math.min(1, i)] == null ? black : 0xFFFFFFFF);
                subtitleView[i].setTextColor(i == 0 || i == 2 ? (backdrop[i] == null ? black : backdrop[i].text_color | 0xFF000000) : ColorUtils.blendARGB(backdrop[1] == null ? black : backdrop[1].text_color | 0xFF000000, backdrop[2] == null ? black : backdrop[2].text_color | 0xFF000000, toggleBackdrop));
            }
            if (subtitleView.length > PAGE_WEAR && subtitleView[PAGE_WEAR] != null) {
                subtitleView[PAGE_WEAR].setTextColor(backdrop[0] == null ? black : backdrop[0].text_color | 0xFF000000);
            }
        }

        public void onSwitchPage(PageTransition p) {
            currentPage = p;
            for (int i = 0; i < layout.length; ++i) {
                final  float alpha = p.at(i);
                layout[i].setAlpha(alpha);
                layout[i].setVisibility(alpha > 0 ? VISIBLE : INVISIBLE);
            }
            closeView.setAlpha(Math.max(backdrop[0] != null ? p.at(PAGE_WEAR) : 0.0f, backdrop[1] != null ? p.at(PAGE_UPGRADE) : 0.0f));
            closeView.setVisibility(backdrop[0] != null && p.to == PAGE_WEAR || backdrop[1] != null && p.to == PAGE_UPGRADE ? View.VISIBLE : View.GONE);
            final boolean hasOptions = backdrop[0] != null || showOptions;
            optionsView.setAlpha(lerp(false, hasOptions, p.at(PAGE_INFO)));
            optionsView.setVisibility(hasOptions && p.to == PAGE_INFO ? View.VISIBLE : View.GONE);
            final boolean optionsLight = backdrop[0] != null;
            if (optionsViewLight == null || optionsViewLight != optionsLight) {
                optionsViewLight = optionsLight;
                if (optionsLight) {
                    optionsView.clearColorFilter();
                    optionsView.setBackground(Theme.createSelectorDrawable(0x20ffffff, Theme.RIPPLE_MASK_CIRCLE_20DP));
                } else {
                    ThemeBind.colorFilter(optionsView, Theme.key_dialogIcon, resourcesProvider, PorterDuff.Mode.SRC_IN);
                    ThemeBind.selectorBackground(optionsView, Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_CIRCLE_20DP), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
                }
            }
            if (!resellPriceViewInProgress) {
                resellPriceView.setAlpha(lerp(false, hasResellPrice, p.at(PAGE_INFO)));
                resellPriceView.setScaleX(lerp(0.4f, hasResellPrice ? 1.0f : 0.4f, p.at(PAGE_INFO)));
                resellPriceView.setScaleY(lerp(0.4f, hasResellPrice ? 1.0f : 0.4f, p.at(PAGE_INFO)));
                // gone without a price: its margin must not move the subtitle of a gift that is not for sale
                resellPriceView.setVisibility(!hasResellPrice ? View.GONE : p.to == PAGE_INFO ? View.VISIBLE : View.INVISIBLE);
            }
            final int black = Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider);
            for (int i = 0; i < 2; ++i) {
                titleView[i].setTextColor(backdrop[Math.min(1, i)] == null ? black : 0xFFFFFFFF);
                subtitleView[i].setTextColor(i == 0 || i == 2 ? (backdrop[i] == null ? black : backdrop[i].text_color | 0xFF000000) : ColorUtils.blendARGB(backdrop[1] == null ? black : backdrop[1].text_color | 0xFF000000, backdrop[2] == null ? black : backdrop[2].text_color | 0xFF000000, toggleBackdrop));

                boolean changed;
                if (backdrop[i] != null) {
                    changed = dp(24 + 160) != layoutLayoutParams[i].topMargin || layout[i].getPaddingBottom() != dp(18);
                    if (changed) {
                        layout[i].setPadding(0, 0, 0, dp(18));
                        layoutLayoutParams[i].topMargin = dp(24 + 160);
                    }
                } else {
                    changed = dp(8 + 160 + 2) != layoutLayoutParams[i].topMargin || layout[i].getPaddingBottom() != dp(3);
                    if (changed) {
                        layout[i].setPadding(0, 0, 0, dp(3));
                        layoutLayoutParams[i].topMargin = dp(8 + 160 + 2);
                    }
                }
                subtitleViewLayoutParams[i].topMargin = dp((i == 1 ? 7.33f : (backdrop[0] == null ? 9 : 5.66f)) - 4);
                if (changed) {
                    layout[i].setLayoutParams(layoutLayoutParams[i]);
                    if (i == PAGE_INFO) {
                        subtitleContainer.setLayoutParams(subtitleViewLayoutParams[i]);
                    } else {
                        subtitleView[i].setLayoutParams(subtitleViewLayoutParams[i]);
                    }
                }
            }
            collectionReleasedView.setBackground(Theme.createRoundRectDrawable(dp(24), backdrop[0] == null ? 0x20FFFFFF : ColorUtils.blendARGB(backdrop[0].edge_color | 0xFF000000, backdrop[0].pattern_color | 0xFF000000, .25f)));
            subtitleView[2].setTextColor(backdrop[0] == null ? black : backdrop[0].text_color | 0xFF000000);
            imageView[0].setAlpha(Math.max(currentPage.at(PAGE_INFO, PAGE_WEAR), currentPage.at(PAGE_CRAFT)));
            imageView[1].setAlpha(p.at(1) * (1.0f - toggleBackdrop));
            imageView[2].setAlpha(p.at(1) * toggleBackdrop);
            final float baseImageScale = marketHeader ? .9f : 1.0f;
            imageLayout.setScaleX(lerp(baseImageScale, wearImageScale, p.at(PAGE_WEAR)));
            imageLayout.setScaleY(lerp(baseImageScale, wearImageScale, p.at(PAGE_WEAR)));
            imageLayout.setTranslationX(wearImageTx * p.at(PAGE_WEAR));
            imageLayout.setTranslationY(dp(16) * p.at(PAGE_UPGRADE) + wearImageTy * p.at(PAGE_WEAR));
            layout[2].setTranslationY(p.from != PAGE_WEAR || p.to != PAGE_WEAR ? -(layout[p.from == PAGE_WEAR ? p.to : p.from].getMeasuredHeight() - layout[2].getMeasuredHeight()) * (1.0f - p.at(PAGE_WEAR)) : 0);
            ribbon.setVisibility(hasRibbon && currentPage.contains(PAGE_INFO) ? View.VISIBLE : View.GONE);
            ribbon.setAlpha(currentPage.at(PAGE_INFO));
            craftTopView.setVisibility(p.at(PAGE_CRAFTING) > 0 ? View.VISIBLE : View.GONE);
            craftTopView.setAlpha(p.at(PAGE_CRAFTING));
            invalidate();
        }

        public void hideCloseButton() {
            removeView(closeView);
        }

        public void prepareSwitchPage(final PageTransition t) {
            if (t.from != t.to) {
                final RLottieDrawable fromAnimation = imageView[t.from].getImageReceiver().getLottieAnimation();
                final RLottieDrawable toAnimation = imageView[t.to].getImageReceiver().getLottieAnimation();
                if (toAnimation != null && fromAnimation != null) {
                    toAnimation.setProgress(fromAnimation.getProgress(), false);
                }
            }
        }

        protected final TLGen_StarGiftAttribute_starGiftAttributeBackdrop[] backdrop = new TLGen_StarGiftAttribute_starGiftAttributeBackdrop[3];

        private ArrayList<TLGen_StarGiftAttribute> sampleAttributes;
        private BagRandomizer<TLGen_StarGiftAttribute_starGiftAttributeModel> models;
        private BagRandomizer<TLGen_StarGiftAttribute_starGiftAttributePattern> patterns;
        private BagRandomizer<TLGen_StarGiftAttribute_starGiftAttributeBackdrop> backdrops;

        private boolean hasRibbon;
        private boolean hasLink;
        private CharSequence statusPill;

        /** A wallet operation's status in the price pill ("Purchased", "Offer sent"), shown instead of any price. */
        public void setStatusPill(CharSequence status) {
            statusPill = status;
        }

        private boolean inWallet, transferOwner;
        /** The gift sits in the user's built-in wallet: it has no owner_id, but Transfer is not locked, the wallet sends it. */
        public void setInWallet(boolean inWallet) {
            if (this.inWallet == inWallet) return;
            this.inWallet = inWallet;
            updateTransferButton();
        }

        private void updateTransferButton() {
            if (transferOwner || inWallet) {
                buttons[0].setAlpha(1.0f);
                buttons[0].set(R.drawable.filled_gift_send, getString(R.string.Gift2ActionTransfer), false);
            } else {
                buttons[0].setAlpha(0.5f);
                SpannableStringBuilder sb = new SpannableStringBuilder("L ");
                sb.setSpan(new ColoredImageSpan(R.drawable.msg_mini_lock2), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(R.string.Gift2ActionTransfer));
                buttons[0].set(R.drawable.filled_gift_send, sb, false);
            }
        }

        public void setGift(TL_stars.StarGift gift, boolean isOwner, boolean isHost, boolean worn, boolean hasLink, boolean rolling) {
            hasResellPrice = false;
            final int page = 0;
            final boolean withButtons = isOwner || isHost;
            if (gift instanceof TL_stars.TL_starGiftUnique) {
                backdrop[page] = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
                setPattern(page, findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class), false);
                subtitleView[page].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                buttonsLayout.setVisibility(withButtons ? View.VISIBLE : View.GONE);
                buttons[2].setVisibility(View.VISIBLE);
                if (withButtons) {
                    buttons[1].set(worn ? R.drawable.filled_crown_off : R.drawable.filled_crown_on, getString(worn ? R.string.Gift2ActionWearOff : R.string.Gift2ActionWear), false);
                }
                if (statusPill != null) {
                    hasResellPrice = true;
                    resellPriceView.setText(statusPill);
                    resellPriceView.setBackground(Theme.createRoundRectDrawable(dp(12),
                        ColorUtils.blendARGB(backdrop[0].edge_color | 0xFF000000, backdrop[0].pattern_color | 0xFF000000, .25f)));
                    resellPriceView.setOnClickListener(null);
                    ScaleStateListAnimator.reset(resellPriceView);
                } else if (gift.resell_amount != null && !isHiddenOnchainLot(UserConfig.selectedAccount, gift)) {
                    hasResellPrice = true;

                    // a fixed price sale is priced in Grams only (it may carry no Stars amount), as the Buy button
                    final AmountUtils.Amount price = OnchainGiftSale.isOnchainLot(gift) && gift.fixed_sale ?
                        gift.getResellAmount(AmountUtils.Currency.TON) :
                        gift.getResellAmount(gift.resale_ton_only ? AmountUtils.Currency.TON : AmountUtils.Currency.STARS);
                    // Grams as the white outlined diamond of the designs ("On sale for ◇ 708"), as on the Buy button
                    resellPriceView.setText(StarsIntroActivity.whiteGram(price.currency == AmountUtils.Currency.TON,
                        LocaleController.formatSpannable(R.string.GiftOnSale, StarsIntroActivity.replaceStars(
                        price.currency == AmountUtils.Currency.TON,
                        "⭐️ " + StarsIntroActivity.formatStarsAmount(price.toTl(), 1, ','),
                        price.currency == AmountUtils.Currency.TON ? 1.3f : 1.13f
                    ))));

                    final int backgroundColor = ColorUtils.blendARGB(backdrop[0].edge_color | 0xFF000000, backdrop[0].pattern_color | 0xFF000000, .25f);
                    resellPriceView.setBackground(Theme.createRoundRectDrawable(dp(12), backgroundColor));
                    if (isMine(UserConfig.selectedAccount, DialogObject.getPeerDialogId(gift.owner_id))) {
                        resellPriceView.setOnClickListener(view -> {
                            if (resellPriceView.getVisibility() != View.VISIBLE) return;
                            if (onUpdatePriceClick != null) {
                                onUpdatePriceClick.onClick(view);
                            }
                        });
                        ScaleStateListAnimator.apply(resellPriceView);
                    } else {
                        resellPriceView.setOnClickListener(null);
                        ScaleStateListAnimator.reset(resellPriceView);
                    }
                }

                transferOwner = isOwner;
                updateTransferButton();
                buttons[1].setAlpha(isOwner || isHost ? 1.0f : 0.5f);
                if (isOwner) {
                    if (gift.resell_amount != null) {
                        buttons[2].set(R.drawable.filled_gift_sell_off, getString(R.string.Gift2ActionUnlist), false);
                        buttons[2].setOnClickListener(onResellClick);
                    } else {
                        buttons[2].set(R.drawable.filled_gift_sell_on, getString(R.string.Gift2ActionResell), false);
                        buttons[2].setOnClickListener(onResellClick);
                    }
                } else {
                    buttons[2].set(R.drawable.filled_share, getString(R.string.Gift2ActionShare), false);
                    buttons[2].setOnClickListener(onShareClick);
                }
                hasRibbon = gift.crafted;
                ribbon.drawable.setBackdrop(backdrop[page], false, true);
            } else {
                backdrop[page] = null;
                setPattern(page, null, false);
                subtitleView[page].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                hasRibbon = false;
                buttonsLayout.setVisibility(View.GONE);
            }
            this.hasLink = hasLink;
            setBackdropPaint(page, backdrop[page]);
//            if (rolling && gift instanceof TL_stars.TL_starGiftUnique) {
//                imageLayout.setVisibility(View.INVISIBLE);
//                imagesRollView.start(getUpgradeImageView(), findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class), () -> {
//                    imageLayout.setVisibility(View.VISIBLE);
//                    setGiftImage(imageView[page].getImageReceiver(), gift, 160);
//                });
//            } else {
                setGiftImage(imageView[page].getImageReceiver(), gift, 160);
                if (marketHeader) imageView[page].getImageReceiver().setAutoRepeat(2);
                imageViewAttributes[page] = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class);
//            }
            onSwitchPage(currentPage);
        }

        public void setWalletButtons(OnClickListener onTransferClick, OnClickListener onColorClick, OnClickListener onWearClick, boolean displayed) {
            buttonsLayout.setVisibility(View.VISIBLE);
            buttons[0].setAlpha(1.0f);
            buttons[0].set(R.drawable.filled_gift_send, getString(R.string.Gift2ActionTransfer), false);
            buttons[0].setOnClickListener(onTransferClick);
            colorButton.setVisibility(onColorClick != null ? View.VISIBLE : View.GONE);
            colorButton.setOnClickListener(onColorClick);
            buttons[1].set(R.drawable.filled_crown_on, getString(R.string.Gift2ActionWear), false);
            buttons[1].setOnClickListener(onWearClick);
            ((LinearLayout.LayoutParams) buttons[1].getLayoutParams()).rightMargin = 0;
            setWalletDisplayed(displayed);
            buttons[2].setVisibility(View.GONE);
            buttonsLayout.requestLayout();
        }

        public void setWalletColor(boolean allowed, boolean applied) {
            colorButton.set(R.drawable.filled_card_color, getString(applied ? R.string.WalletGiftRemoveColor : R.string.WalletGiftApplyColor), false);
            colorButton.setAlpha(allowed || applied ? 1.0f : 0.5f);
        }

        public void setWalletCard(boolean onCard) {
            buttons[1].set(onCard ? R.drawable.filled_card_remove : R.drawable.filled_card_add, getString(onCard ? R.string.WalletGiftRemoveFromCard : R.string.WalletGiftAddToCard), false);
        }

        public void setWalletDisplayed(boolean displayed) {
            buttons[1].setAlpha(displayed ? 1.0f : 0.5f);
        }

        public BackupImageView getUpgradeImageView() {
            return toggleBackdrop > 0.5f ? imageView[2] : imageView[1];
        }

        public TLGen_StarGiftAttribute_starGiftAttributeModel getUpgradeImageViewAttribute() {
            return toggleBackdrop > 0.5f ? imageViewAttributes[2] : imageViewAttributes[1];
        }

        public TLGen_StarGiftAttribute_starGiftAttributeBackdrop getUpgradeBackdropAttribute() {
            return toggleBackdrop > 0.5f ? backdrop[2] : backdrop[1];
        }

        public TLGen_StarGiftAttribute_starGiftAttributePattern getUpgradePatternAttribute() {
            return patternAttribute[1];
        }

        private boolean resellPriceViewInProgress;
        public void setResellPrice(AmountUtils.Amount price) {
            hasResellPrice = !price.isZero();
            if (hasResellPrice) {
                resellPriceView.setText(StarsIntroActivity.whiteGram(price.currency == AmountUtils.Currency.TON,
                    LocaleController.formatSpannable(R.string.GiftOnSale, StarsIntroActivity.replaceStars(
                    price.currency == AmountUtils.Currency.TON,
                    "⭐️ " + StarsIntroActivity.formatStarsAmount(price.toTl(), 1, ','),
                    price.currency == AmountUtils.Currency.TON ? 1.3f : 0.9f
                ))));

                final int backgroundColor = ColorUtils.blendARGB(backdrop[0].edge_color | 0xFF000000, backdrop[0].pattern_color | 0xFF000000, .25f);
                resellPriceView.setBackground(Theme.createRoundRectDrawable(dp(12), backgroundColor));
                resellPriceView.setVisibility(View.VISIBLE);
                resellPriceViewInProgress = true;
                resellPriceView.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .alpha(1.0f)
                    .setDuration(420)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            resellPriceViewInProgress = false;
                        }
                    })
                    .start();
                subtitleView[PAGE_INFO]
                    .animate()
                    .alpha(0.0f)
                    .setDuration(420)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                    .start();
            } else {
                resellPriceView.animate()
                    .scaleX(0.4f)
                    .scaleY(0.4f)
                    .alpha(0.0f)
                    .setDuration(420)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            resellPriceView.setVisibility(View.INVISIBLE);
                        }
                    })
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            resellPriceViewInProgress = false;
                        }
                    })
                    .start();
                subtitleView[PAGE_INFO]
                    .animate()
                    .alpha(1.0f)
                    .setDuration(420)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                    .start();
            }
            if (hasResellPrice) {
                buttons[2].set(R.drawable.filled_gift_sell_off, getString(R.string.Gift2ActionUnlist), true);
            } else {
                buttons[2].set(R.drawable.filled_gift_sell_on, getString(R.string.Gift2ActionResell), true);
            }
            buttons[2].setOnClickListener(onResellClick);
        }

        public void setPreviewingAttributes(/* int page = 1, */ArrayList<TLGen_StarGiftAttribute> sampleAttributes) {
            final int page = 1;

            this.sampleAttributes = sampleAttributes;
            models = new BagRandomizer(findAttributes(sampleAttributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class));
            patterns = new BagRandomizer(findAttributes(sampleAttributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class));
            backdrops = new BagRandomizer(findAttributes(sampleAttributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class));

//            imagesRollView.preload(sampleAttributes);

            subtitleView[page].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            buttonsLayout.setVisibility(View.GONE);

            toggleBackdrop = 0.0f;
            toggled = 0;
            setPattern(1, patterns.next(), true);

            imageViewAttributes[page] = models.next();
            setGiftImage(imageView[page].getImageReceiver(), imageViewAttributes[page].document, 160);
            setBackdropPaint(1, backdrop[1] = backdrops.next());

            imageViewAttributes[page + 1] = models.getNext();
            setGiftImage(imageView[page + 1].getImageReceiver(), imageViewAttributes[page + 1].document, 160);

            AndroidUtilities.cancelRunOnUIThread(checkToRotateRunnable);
            AndroidUtilities.runOnUIThread(checkToRotateRunnable, 2500);

            invalidate();
        }

        private TLObject wearPreviewObject;
        private float wearImageTx, wearImageTy, wearImageScale;
        public void setWearPreview(TLObject object) {
            wearPreviewObject = object;
            String title, subtitle;
            if (object instanceof TLGen_User) {
                final TLGen_User user = (TLGen_User) object;
                title = UserObject.getUserName(user);
                subtitle = getString(R.string.Online);
            } else if (object instanceof TLGen_Chat) {
                final TLGen_Chat chat = (TLGen_Chat) object;
                title = chat == null ? "" : chat.title;
                if (ChatObject.isChannelAndNotMegaGroup(chat)) {
                    if (chat.participants_count > 1) {
                        subtitle = LocaleController.formatPluralStringComma("Subscribers", chat.participants_count);
                    } else {
                        subtitle = LocaleController.getString(R.string.DiscussChannel);
                    }
                } else {
                    if (chat.participants_count > 1) {
                        subtitle = LocaleController.formatPluralStringComma("Members", chat.participants_count);
                    } else {
                        subtitle = LocaleController.getString(R.string.AccDescrGroup).toLowerCase();
                    }
                }
            } else {
                return;
            }

            final AvatarDrawable avatarDrawable = new AvatarDrawable();
            avatarDrawable.setInfo(object);
            avatarView.setForUserOrChat(object, avatarDrawable);
            titleView[PAGE_WEAR].setText(title);
            subtitleView[PAGE_WEAR].setText(subtitle);

            updateWearImageTranslation();
            onSwitchPage(currentPage);
        }

        private void updateWearImageTranslation() {
            wearImageScale = dpf2(33.33f) / dpf2(160.0f);
            wearImageTx = -imageLayout.getLeft() + titleView[PAGE_WEAR].getX() + (titleView[PAGE_WEAR].getWidth() + Math.min(titleView[PAGE_WEAR].getPaint().measureText(titleView[PAGE_WEAR].getText().toString()), titleView[PAGE_WEAR].getWidth())) / 2.0f + dp(24) - dp(160 - 33.33f) / 2.0f;
            wearImageTy = -imageLayout.getTop() + dp(124) - dp(160 - 33.33f) / 2.0f;
        }

        private ValueAnimator rotationAnimator;
        private final Runnable checkToRotateRunnable = () -> {
            BackupImageView imageView = this.imageView[1 + (1 - this.toggled)];
            if (imageView.getImageReceiver().hasImageLoaded()) {
                rotateAttributes();
            } else {
                AndroidUtilities.cancelRunOnUIThread(this.checkToRotateRunnable);
                AndroidUtilities.runOnUIThread(this.checkToRotateRunnable, 150);
            }
        };

        public void setPreviewAttributes(StarGiftPreviewSheet.Attributes attributes) {
            if (currentPage == null || currentPage.to != PAGE_UPGRADE || !isAttachedToWindow()) {
                return;
            }
            AndroidUtilities.cancelRunOnUIThread(checkToRotateRunnable);
            if (rotationAnimator != null) {
                rotationAnimator.cancel();
                rotationAnimator = null;
            }

            toggled = 1 - toggled;

            final RLottieDrawable fromAnimation = imageView[1 + (1 - toggled)].getImageReceiver().getLottieAnimation();
            final RLottieDrawable toAnimation = imageView[1 + toggled].getImageReceiver().getLottieAnimation();
            if (toAnimation != null && fromAnimation != null) {
                toAnimation.setProgress(fromAnimation.getProgress(), false);
            }

            setBackdropPaint(1 + toggled, backdrop[1 + toggled] = attributes.backdrop);
            setPattern(1, attributes.pattern, true);
            imageViewAttributes[1 + toggled] = attributes.model;
            setGiftImage(imageView[1 + toggled].getImageReceiver(), imageViewAttributes[1 + toggled].document, 160);

            animateSwitch();

            rotationAnimator = ValueAnimator.ofFloat(1.0f - toggled, toggled);
            rotationAnimator.addUpdateListener(anm -> {
                toggleBackdrop = (float) anm.getAnimatedValue();
                onSwitchPage(currentPage);
            });
            rotationAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    toggleBackdrop = toggled;
                    onSwitchPage(currentPage);
                }
            });
            rotationAnimator.setDuration(320);
            rotationAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            rotationAnimator.start();
        }

        private void rotateAttributes() {
            if (currentPage == null || currentPage.to != PAGE_UPGRADE || !isAttachedToWindow()) {
                return;
            }
            AndroidUtilities.cancelRunOnUIThread(checkToRotateRunnable);
            if (rotationAnimator != null) {
                rotationAnimator.cancel();
                rotationAnimator = null;
            }

            toggled = 1 - toggled;

            final RLottieDrawable fromAnimation = imageView[1 + (1 - toggled)].getImageReceiver().getLottieAnimation();
            final RLottieDrawable toAnimation = imageView[1 + toggled].getImageReceiver().getLottieAnimation();
            if (toAnimation != null && fromAnimation != null) {
                toAnimation.setProgress(fromAnimation.getProgress(), false);
            }

            models.next();
            setBackdropPaint(1 + toggled, backdrop[1 + toggled] = backdrops.next());
            setPattern(1, patterns.next(), true);
            animateSwitch();

            rotationAnimator = ValueAnimator.ofFloat(1.0f - toggled, toggled);
            rotationAnimator.addUpdateListener(anm -> {
                toggleBackdrop = (float) anm.getAnimatedValue();
                onSwitchPage(currentPage);
            });
            rotationAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    toggleBackdrop = toggled;
                    onSwitchPage(currentPage);
                    imageViewAttributes[1 + (1 - toggled)] = models.getNext();
                    setGiftImage(imageView[1 + (1 - toggled)].getImageReceiver(), imageViewAttributes[1 + (1 - toggled)].document, 160);
                    preloadPattern(patterns.getNext());

                    AndroidUtilities.cancelRunOnUIThread(checkToRotateRunnable);
                    AndroidUtilities.runOnUIThread(checkToRotateRunnable, 2500);
                }
            });
            rotationAnimator.setDuration(320);
            rotationAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            rotationAnimator.start();
        }

        private final Paint[] backgroundPaint = new Paint[3];
        private final RadialGradient[] backgroundGradient = new RadialGradient[3];
        private final Matrix[] backgroundMatrix = new Matrix[3];
        private RadialGradient profileBackgroundGradient;
        private final Matrix profileBackgroundMatrix = new Matrix();
        private Paint profileBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final TLGen_StarGiftAttribute_starGiftAttributePattern[] patternAttribute = new TLGen_StarGiftAttribute_starGiftAttributePattern[2];
        private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable[] pattern = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable[2];
        {
            for (int i = 0; i < backgroundPaint.length; ++i) {
                backgroundPaint[i] = new Paint(Paint.ANTI_ALIAS_FLAG);
            }
            for (int i = 0; i < pattern.length; ++i) {
                pattern[i] = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, dp(28));
            }
        }

        private int toggled;
        private float toggleBackdrop;

        private void setBackdropPaint(int p, TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop) {
            if (backdrop == null) return;
            backgroundGradient[p] = new RadialGradient(0, 0, dp(200), new int[] { backdrop.center_color | 0xFF000000, backdrop.edge_color | 0xFF000000 }, new float[] { 0, 1 }, Shader.TileMode.CLAMP);
            if (p == 0) {
                profileBackgroundGradient = new RadialGradient(
                    0, 0, dp(168),
                    new int[] { backdrop.center_color | 0xFF000000, backdrop.edge_color | 0xFF000000 },
                    new float[] { 0, 1 },
                    Shader.TileMode.CLAMP
                );
                profileBackgroundPaint.setShader(profileBackgroundGradient);
            }
            if (backgroundMatrix[p] == null) {
                backgroundMatrix[p] = new Matrix();
            }
            backgroundPaint[p].setShader(backgroundGradient[p]);
        }

        public void setPattern(int p, TLGen_StarGiftAttribute_starGiftAttributePattern pattern, boolean animated) {
            if (pattern == null || this.patternAttribute[p] == pattern) return;
            this.patternAttribute[p] = pattern;
            this.pattern[p].set(pattern.document, animated);
        }

        private void preloadPattern(TLGen_StarGiftAttribute_starGiftAttributePattern pattern) {
            if (pattern == null) return;
            AnimatedEmojiDrawable.make(UserConfig.selectedAccount, AnimatedEmojiDrawable.CACHE_TYPE_EMOJI_STATUS, pattern.document).preload();
        }

        private boolean attached;
        @Override
        protected void onAttachedToWindow() {
            attached = true;
            super.onAttachedToWindow();
            this.pattern[0].attach();
            this.pattern[1].attach();
        }

        @Override
        protected void onDetachedFromWindow() {
            attached = false;
            super.onDetachedFromWindow();
            this.pattern[0].detach();
            this.pattern[1].detach();
            AndroidUtilities.cancelRunOnUIThread(checkToRotateRunnable);
        }

        private float switchScale = 1;
        private ValueAnimator switchAnimator;
        private void animateSwitch() {
            if (switchAnimator != null) {
                switchAnimator.cancel();
                switchAnimator = null;
            }

            switchAnimator = ValueAnimator.ofFloat(0, 1);
            switchAnimator.addUpdateListener(anm -> {
                final float x = (float) anm.getAnimatedValue();
                switchScale = 1.0f + 0.6f * .125f * (float) Math.pow(2 * x - 2, 2) * x;
                imageLayout.setScaleX(switchScale);
                imageLayout.setScaleY(switchScale);
                invalidate();
            });
            switchAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    switchScale = 1;
                    imageLayout.setScaleX(switchScale);
                    imageLayout.setScaleY(switchScale);
                    invalidate();
                }
            });
            switchAnimator.setDuration(320);
            switchAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            switchAnimator.start();
        }

        private final RectF particlesBounds = new RectF();
        private StarsReactionsSheet.Particles particles;
        protected final int[] backgroundColors = new int[12];
        private final int[] textColors = new int[12];
        private final int[] patternColors = new int[12];

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            final float height = getRealHeight();

            canvas.save();
            canvas.clipRect(0, 0, getWidth(), height);

            final float cx = getWidth() / 2.0f;
            final float cy = lerp(dp(8), dp(24), currentPage.at(PAGE_UPGRADE)) + dp(160 / 2);

            final float infoBackdrop = currentPage.at(PAGE_INFO, PAGE_WEAR, PAGE_CRAFT);
            if (infoBackdrop > 0 && backdrop[0] != null) {
                if (profileBackgroundGradient == null || currentPage.at(PAGE_WEAR) < 1) {
                    backgroundPaint[0].setAlpha((int) (0xFF * infoBackdrop));
                    backgroundMatrix[0].reset();
                    backgroundMatrix[0].postTranslate(cx, cy);
                    backgroundGradient[0].setLocalMatrix(backgroundMatrix[0]);
                    canvas.drawRect(0, 0, getWidth(), height, backgroundPaint[0]);
                }

                if (profileBackgroundGradient != null && currentPage.at(PAGE_WEAR) > 0) {
                    profileBackgroundPaint.setAlpha((int) (0xFF * currentPage.at(PAGE_WEAR)));
                    profileBackgroundMatrix.reset();
                    profileBackgroundMatrix.postTranslate(getWidth() / 2.0f, height * 0.4f);
                    profileBackgroundGradient.setLocalMatrix(profileBackgroundMatrix);
                    canvas.drawRect(0, 0, getWidth(), height, profileBackgroundPaint);
                }
            }
            if (currentPage.at(PAGE_UPGRADE) > 0) {
                int color = drawBackground(canvas, cx, cy, getWidth(), height);
                updateButtonsBackgrounds(color);
            }

            if (backdrop[0] != null) {
                for (int i = 0; i < backgroundColors.length; ++i) {
                    textColors[i] = backdrop[0].text_color | 0xFF000000;
                    backgroundColors[i] = ColorUtils.blendARGB(backdrop[0].edge_color | 0xFF000000, backdrop[0].pattern_color | 0xFF000000, .25f);
                    patternColors[i] = backdrop[0].pattern_color | 0xFF000000;
                }
            }
            if (imagesRollView.hasBackgrounds()) {
                imagesRollView.drawBackgrounds(canvas, getWidth(), height, textColors, backgroundColors, patternColors);
                invalidate();
            }

            if (infoBackdrop > 0 && backdrop[0] != null) {
                final int centerPatternColor = patternColors[patternColors.length / 2];
                final float pattern0Alpha = currentPage.at(PAGE_INFO, PAGE_CRAFT);
                if (pattern0Alpha > 0) {
                    canvas.save();
                    canvas.translate(cx, cy);
                    pattern[0].setColor(centerPatternColor);
                    StarGiftPatterns.drawPattern(canvas, pattern[0], getWidth(), height, pattern0Alpha, 1.0f);
                    canvas.restore();
                }
                if (currentPage.at(PAGE_WEAR) > 0) {
                    canvas.save();
                    pattern[0].setColor(centerPatternColor);
                    AndroidUtilities.rectTmp.set(
                        layout[2].getX() + userLayout.getX() + avatarView.getX(), layout[2].getY() + userLayout.getY() + avatarView.getY(),
                        layout[2].getX() + userLayout.getX() + avatarView.getX() + avatarView.getWidth(), layout[2].getY() + userLayout.getY() + avatarView.getY() + avatarView.getHeight()
                    );
                    StarGiftPatterns.drawProfileAnimatedPattern(canvas, pattern[0], getWidth(), height * 0.7f, 1.0f, AndroidUtilities.rectTmp, currentPage.at(PAGE_WEAR));
                    canvas.restore();
                }

                for (int i = 0; i <= buttons.length; ++i) {
                    final Button btn = i < buttons.length ? buttons[i] : colorButton;
                    final float bcx = btn.getX() + btn.getWidth() / 2.0f;
                    final int color = backgroundColors[Utilities.clamp(Math.round(bcx / getWidth() * (backgroundColors.length - 1)), backgroundColors.length - 1, 0)];
                    if (Theme.setSelectorDrawableColor(btn.getBackground(), color, false)) {
                        btn.invalidate();
                    }
                }

                final int centerTextColor = textColors[textColors.length / 2];
                final int centerBackgroundColor = backgroundColors[backgroundColors.length / 2];
                if (collectionReleasedView != null && collectionReleasedViewColor != centerTextColor) {
                    collectionReleasedView.setTextColor(collectionReleasedViewColor = centerTextColor);
                    Theme.setSelectorDrawableColor(collectionReleasedView.getBackground(), centerBackgroundColor, false);
                }
                if (imagesRollView.hasBackgrounds()) {
                    subtitleView[0].setTextColor(centerTextColor);
                }

                if (currentPage.at(PAGE_WEAR) > 0) {
                    if (particles == null) {
                        particles = new StarsReactionsSheet.Particles(StarsReactionsSheet.Particles.TYPE_RADIAL, 12);
                    }
                    final float imageCx = imageLayout.getX() + imageLayout.getMeasuredWidth() / 2.0f, imageHw = imageLayout.getMeasuredWidth() * imageLayout.getScaleX() / 2.0f;
                    final float imageCy = imageLayout.getY() + imageLayout.getMeasuredHeight() / 2.0f, imageHh = imageLayout.getMeasuredHeight() * imageLayout.getScaleY() / 2.0f;
                    particlesBounds.set(imageCx - imageHw, imageCy - imageHh, imageCx + imageHw, imageCy + imageHh);
                    particles.setBounds(particlesBounds);
                    particles.process();
                    particles.draw(canvas, Theme.multAlpha(0xFFFFFFFF, currentPage.at(PAGE_WEAR)));
                    invalidate();
                }
            }
            if (currentPage.at(PAGE_UPGRADE) > 0) {
                drawPattern(canvas, cx, cy, getWidth(), getRealHeight());
            }

            super.dispatchDraw(canvas);
            canvas.restore();
        }

        public void drawPattern(Canvas canvas, float cx, float cy, float width, float height) {
            canvas.save();
            canvas.translate(cx, cy);
            final int patternColor = ColorUtils.blendARGB(backdrop[1] == null ? 0 : backdrop[1].pattern_color | 0xFF000000, backdrop[2] == null ? 0 : backdrop[2].pattern_color | 0xFF000000, toggleBackdrop);
            pattern[1].setColor(patternColor);
            StarGiftPatterns.drawPattern(canvas, pattern[1], width, height, currentPage.at(PAGE_UPGRADE), switchScale);
            canvas.restore();
        }

        public int drawBackground(Canvas canvas, float cx, float cy, float width, float height) {
            int buttonsColor = 0;
            if (toggled == 0) {
                if (toggleBackdrop > 0.0f && backdrop[2] != null) {
                    backgroundPaint[2].setAlpha((int) (0xFF * currentPage.at(PAGE_UPGRADE)));
                    backgroundMatrix[2].reset();
                    backgroundMatrix[2].postTranslate(cx, cy);
                    backgroundGradient[2].setLocalMatrix(backgroundMatrix[2]);
                    canvas.drawRect(0, 0, width, height, backgroundPaint[2]);

                    final int c = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(
                            backdrop[2].edge_color | 0xFF000000,
                            backdrop[2].pattern_color | 0xFF000000, .25f
                    ), backgroundPaint[2].getAlpha());
                    buttonsColor = ColorUtils.compositeColors(c, buttonsColor);
                }
                if (toggleBackdrop < 1.0f && backdrop[1] != null) {
                    backgroundPaint[1].setAlpha((int) (0xFF * currentPage.at(PAGE_UPGRADE) * (1.0f - toggleBackdrop)));
                    backgroundMatrix[1].reset();
                    backgroundMatrix[1].postTranslate(cx, cy);
                    backgroundGradient[1].setLocalMatrix(backgroundMatrix[1]);
                    canvas.drawRect(0, 0, width, height, backgroundPaint[1]);

                    final int c = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(
                            backdrop[1].edge_color | 0xFF000000,
                            backdrop[1].pattern_color | 0xFF000000, .25f
                    ), backgroundPaint[1].getAlpha());
                    buttonsColor = ColorUtils.compositeColors(c, buttonsColor);
                }
            } else {
                if (toggleBackdrop < 1.0f && backdrop[1] != null) {
                    backgroundPaint[1].setAlpha((int) (0xFF * currentPage.at(PAGE_UPGRADE)));
                    backgroundMatrix[1].reset();
                    backgroundMatrix[1].postTranslate(cx, cy);
                    backgroundGradient[1].setLocalMatrix(backgroundMatrix[1]);
                    canvas.drawRect(0, 0, width, height, backgroundPaint[1]);

                    final int c = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(
                            backdrop[1].edge_color | 0xFF000000,
                            backdrop[1].pattern_color | 0xFF000000, .25f
                    ), backgroundPaint[1].getAlpha());
                    buttonsColor = ColorUtils.compositeColors(c, buttonsColor);
                }
                if (toggleBackdrop > 0.0f && backdrop[2] != null) {
                    backgroundPaint[2].setAlpha((int) (0xFF * currentPage.at(PAGE_UPGRADE) * toggleBackdrop));
                    backgroundMatrix[2].reset();
                    backgroundMatrix[2].postTranslate(cx, cy);
                    backgroundGradient[2].setLocalMatrix(backgroundMatrix[2]);
                    canvas.drawRect(0, 0, width, height, backgroundPaint[2]);

                    final int c = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(
                            backdrop[2].edge_color | 0xFF000000,
                            backdrop[2].pattern_color | 0xFF000000, .25f
                    ), backgroundPaint[2].getAlpha());
                    buttonsColor = ColorUtils.compositeColors(c, buttonsColor);
                }
            }

            return buttonsColor;
        }

        public float getRealHeight() {
            float h = 0;
            h += (dp(backdrop[0] != null ? 24 : 10) + dp(160) + layout[0].getMeasuredHeight()) * currentPage.at(PAGE_INFO);
            h += (dp(backdrop[1] != null ? 24 : 10) + dp(160) + layout[1].getMeasuredHeight()) * currentPage.at(PAGE_UPGRADE);
            h += (dp(64) + layout[PAGE_WEAR].getMeasuredHeight()) * currentPage.at(PAGE_WEAR);
            h += (dp(backdrop[0] != null ? 24 : 10) + dp(160) + layout[PAGE_CRAFT].getMeasuredHeight()) * currentPage.at(PAGE_CRAFT);
            h += (craftTopView.getMeasuredHeight() > 0 ? craftTopView.getMeasuredHeight() : dp(550)) * currentPage.at(PAGE_CRAFTING);
            return h;
        }

        public int getFinalHeight() {
            if (currentPage.to(PAGE_INFO)) {
                return dp(backdrop[0] != null ? 24 : 10) + dp(160) + layout[0].getMeasuredHeight();
            }
            if (currentPage.to(PAGE_UPGRADE)) {
                return dp(backdrop[1] != null ? 24 : 10) + dp(160) + layout[1].getMeasuredHeight();
            }
            if (currentPage.to(PAGE_WEAR)) {
                return dp(64) + layout[2].getMeasuredHeight();
            }
            if (currentPage.to(PAGE_CRAFT)) {
                return dp(160) + layout[PAGE_CRAFT].getMeasuredHeight();
            }
            if (currentPage.to(PAGE_CRAFTING)) {
                return (craftTopView.getMeasuredHeight() > 0 ? craftTopView.getMeasuredHeight() : dp(550));
            }
            return 0;
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (currentPage.contains(PAGE_WEAR)) {
                updateWearImageTranslation();
                onSwitchPage(currentPage);
            }
        }

        protected void updateButtonsBackgrounds(int color) {

        }
    }

    public static final int PAGE_INFO = 0;
    public static final int PAGE_UPGRADE = 1;
    public static final int PAGE_WEAR = 2;
    public static final int PAGE_CRAFT = 3;
    public static final int PAGE_CRAFTING = 4;

    private Float lastTop;
    private PageTransition currentPage = new PageTransition(PAGE_INFO, PAGE_INFO, 1.0f);
    private ValueAnimator switchingPagesAnimator;
    public void switchPage(int page, boolean animated) {
        switchPage(page, animated, null);
    }
    public void switchPage(int page, boolean animated, Runnable done) {
        if (switchingPagesAnimator != null) {
            switchingPagesAnimator.cancel();
            switchingPagesAnimator = null;
        }

        if (page != PAGE_UPGRADE) {
            AndroidUtilities.cancelRunOnUIThread(topView.checkToRotateRunnable);
        }

        if (!firstSet) {
            lastTop = container.top();
        }
        currentPage = new PageTransition(currentPage == null ? PAGE_INFO : currentPage.to, page, 0.0f);
        adapter.setHeights(topView.getFinalHeight(), getBottomHeight() + (currentPage.to(PAGE_UPGRADE) && underButtonContainer.getVisibility() == View.VISIBLE ? underButtonContainer.getMeasuredHeight() : 0));
        if (currentPage.to == PAGE_INFO && roller != null) {
            roller.stopPreload();
        }
        if (animated) {
            infoLayout.setVisibility(currentPage.contains(PAGE_INFO) ? View.VISIBLE : View.GONE);
            upgradeLayout.setVisibility(currentPage.contains(PAGE_UPGRADE) ? View.VISIBLE : View.GONE);
            wearLayout.setVisibility(currentPage.contains(PAGE_WEAR) ? View.VISIBLE : View.GONE);
            craftLayout.setVisibility(currentPage.contains(PAGE_CRAFT) ? View.VISIBLE : View.GONE);
            switchingPagesAnimator = ValueAnimator.ofFloat(0.0f, 1.0f);
            switchingPagesAnimator.addUpdateListener(a -> {
                currentPage.setProgress((float) a.getAnimatedValue());
                onSwitchedPage();
            });
            switchingPagesAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    onSwitchedPage();
                    infoLayout.setVisibility(page == PAGE_INFO ? View.VISIBLE : View.GONE);
                    upgradeLayout.setVisibility(page == PAGE_UPGRADE ? View.VISIBLE : View.GONE);
                    wearLayout.setVisibility(page == PAGE_WEAR ? View.VISIBLE : View.GONE);
                    craftLayout.setVisibility(page == PAGE_CRAFT ? View.VISIBLE : View.GONE);
                    updateUnderButtonContainer();
                    switchingPagesAnimator = null;
                    if (done != null) {
                        done.run();
                    }
                }
            });
            switchingPagesAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            switchingPagesAnimator.setDuration(320);
            switchingPagesAnimator.start();
            topView.prepareSwitchPage(currentPage);
        } else {
            currentPage.setProgress(1.0f);
            onSwitchedPage();
            infoLayout.setVisibility(page == PAGE_INFO ? View.VISIBLE : View.GONE);
            upgradeLayout.setVisibility(page == PAGE_UPGRADE ? View.VISIBLE : View.GONE);
            wearLayout.setVisibility(page == PAGE_WEAR ? View.VISIBLE : View.GONE);
            craftLayout.setVisibility(page == PAGE_CRAFT ? View.VISIBLE : View.GONE);
            updateUnderButtonContainer();
            if (done != null) {
                done.run();
            }
        }

        if (currentHintView != null) {
            currentHintView.hide();
            currentHintView = null;
        }
    }

    private void updateUnderButtonContainer() {
        if (underButtonContainer.getVisibility() == View.VISIBLE) {
            buttonContainer.setTranslationY(-underButtonContainer.getMeasuredHeight() * currentPage.at(PAGE_UPGRADE));
            underButtonContainer.setTranslationY(underButtonContainer.getMeasuredHeight() * (1.0f - currentPage.at(PAGE_UPGRADE)));
            bottomBulletinContainer.setTranslationY(-underButtonContainer.getMeasuredHeight() * currentPage.at(PAGE_UPGRADE));
        } else {
            buttonContainer.setTranslationY(0);
            underButtonContainer.setTranslationY(0);
            bottomBulletinContainer.setTranslationY(0);
        }
    }

    private int getBottomHeight() {
        if (currentPage.to(PAGE_UPGRADE)) return upgradeLayout.getMeasuredHeight();
        if (currentPage.to(PAGE_WEAR)) return wearLayout.getMeasuredHeight();
        if (currentPage.to(PAGE_CRAFT)) return craftLayout.getMeasuredHeight();
        if (currentPage.to(PAGE_CRAFTING)) return 0;
        return infoLayout.getMeasuredHeight();
    }

    private void onSwitchedPage() {
        infoLayout.setAlpha(currentPage.at(PAGE_INFO));
        upgradeLayout.setAlpha(currentPage.at(PAGE_UPGRADE));
        wearLayout.setAlpha(currentPage.at(PAGE_WEAR));
        craftLayout.setAlpha(currentPage.at(PAGE_CRAFT));
        buttonContainer.setAlpha(1.0f - currentPage.at(PAGE_CRAFTING));
        topView.onSwitchPage(currentPage);
        topView.craftView.setVisibility(currentPage.is(PAGE_INFO) && showCraft() ? View.VISIBLE : View.GONE);
        final float actionAlpha = Utilities.clamp01(AndroidUtilities.ilerp(container.top() - actionView.getHeight(), 0, dp(32)));
        actionView.setAlpha(currentPage.at(PAGE_INFO) * actionAlpha);
        container.updateTranslations();
        container.invalidate();
        buttonContainer.setVisibility(currentPage.is(PAGE_CRAFTING) ? View.GONE : View.VISIBLE);
        updateUnderButtonContainer();
    }

    public int canTransferAt() {
        if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            return ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).can_transfer_at;
        } else if (savedStarGift != null) {
            return savedStarGift.can_transfer_at;
        }
        return 0;
    }

    public int canResellAt() {
        if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            return ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).can_resell_at;
        } else if (savedStarGift != null) {
            return savedStarGift.can_resell_at;
        }
        return 0;
    }

    public boolean canTransfer() {
        if (getInputStarGift() == null) return false;
        TL_stars.TL_starGiftUnique gift;
        if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            if ((action.flags & 16) == 0) {
                return false;
            }
            if (!(action.gift instanceof TL_stars.TL_starGiftUnique)) {
                return false;
            }
            gift = (TL_stars.TL_starGiftUnique) action.gift;
        } else if (savedStarGift != null && savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
            gift = (TL_stars.TL_starGiftUnique) savedStarGift.gift;
        } else if (slugStarGift != null) {
            gift = slugStarGift;
        } else {
            return false;
        }
        return isMineWithActions(currentAccount, DialogObject.getPeerDialogId(gift.owner_id));
    }

    public static void addAttributeRow(TableView tableView, TLGen_StarGiftAttribute attr) {
        String name;
        if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributeModel) {
            name = getString(R.string.Gift2AttributeModel);
        } else if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributePattern) {
            name = getString(R.string.Gift2AttributeSymbol);
        } else if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributeBackdrop) {
            name = getString(R.string.Gift2AttributeBackdrop);
        } else return;

        final Integer[] color = new Integer[1];
        final CharSequence rarity = getRarityName(attr.rarity, color);
        tableView.addRow(name, attr.name, rarity, null, color[0]);
    }

    public static CharSequence getRarityName(TLGen_StarGiftAttributeRarity rarity) {
        return getRarityName(rarity, null);
    }
    public static CharSequence getRarityName(TLGen_StarGiftAttributeRarity rarity, Integer[] color) {
        if (rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarityUncommon) {
            if (color != null) color[0] = 0xFF40A920;
            return getString(R.string.GiftRarityUncommon);
        } else if (rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarityRare) {
            if (color != null) color[0] = 0xFF11AABE;
            return getString(R.string.GiftRarityRare);
        } else if (rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarityEpic) {
            if (color != null) color[0] = 0xFF955CDB;
            return getString(R.string.GiftRarityEpic);
        } else if (rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarityLegendary) {
            if (color != null) color[0] = 0xFFBF7600;
            return getString(R.string.GiftRarityLegendary);
        } else if (rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarity) {
            final int permille = ((TLGen_StarGiftAttributeRarity_starGiftAttributeRarity) rarity).permille;
            if (permille <= 0)
                return "<0.1%";
            return percents(permille);
        }
        return "";
    }

    private void addAttributeRow(TLGen_StarGiftAttribute attr) {
        int index;
        Class clazz;
        String name;
        if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributeModel) {
            index = 2;
            clazz = TLGen_StarGiftAttribute_starGiftAttributeModel.class;
            name = getString(R.string.Gift2AttributeModel);
        } else if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributePattern) {
            index = 1;
            clazz = TLGen_StarGiftAttribute_starGiftAttributePattern.class;
            name = getString(R.string.Gift2AttributeSymbol);
        } else if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributeBackdrop) {
            index = 0;
            clazz = TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class;
            name = getString(R.string.Gift2AttributeBackdrop);
        } else return;
        if (rolling || roller != null && roller.isRolling()) {
            TextViewRoll textView = new TextViewRoll(getContext(), resourcesProvider, this::showHint);

            final TableRow row = new TableRow(getContext());
            TableRow.LayoutParams lp;
            lp = new TableRow.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
            row.addView(new TableView.TableRowTitle(tableView, name), lp);
            lp = new TableRow.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            row.addView(new TableView.TableRowContent(tableView, textView, true), lp);
            tableView.addView(row);

            if (roller != null) {
                if (index == 0) roller.backdropText = textView;
                if (index == 1) roller.patternText = textView;
                if (index == 2) roller.modelText = textView;
            }
        } else {
            final boolean[] loading = new boolean[1];
            final ButtonSpan.TextViewButtons[] textViewArr = new ButtonSpan.TextViewButtons[1];
            final TableRow row;
            final Integer[] color = new Integer[1];
            final CharSequence rarity = getRarityName(attr.rarity, color);
            final boolean market = marketAttributeFilter != null && getGift() instanceof TL_stars.TL_starGiftUnique;
            final Runnable onClick;
            if (market) {
                onClick = () -> {
                    final MarketAttributeFilter f = marketAttributeFilter;
                    if (f == null) return;
                    dismiss();
                    f.onFilter((TL_stars.TL_starGiftUnique) getGift(), attr);
                };
            } else if (attr.rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarity) {
                onClick = () -> {
                    if (loading[0]) {
                        return;
                    }
                    loading[0] = true;
                    final TL_stars.StarGift gift = getGift();
                    GiftAuctionController.getInstance(currentAccount).requestAuctionUpgrades(gift.gift_id, attrs -> {
                        if (attrs != null) {
                            new StarGiftPreviewSheet(getContext(), resourcesProvider, currentAccount, gift.title, attrs, false).show();
                        } else {
                            showHint(LocaleController.formatString(R.string.Gift2RarityHint, percents(TLStarGiftAttributeHelper.getRarityPermille(attr))), textViewArr[0], false);
                        }
                        loading[0] = false;
                    });
                };
            } else {
                onClick = null;
            }
            row = tableView.addRow(name, attr.name, rarity, onClick, color[0]);
            textViewArr[0] = (ButtonSpan.TextViewButtons) ((TableView.TableRowContent) row.getChildAt(1)).getChildAt(0);
            if (market) decorateMarketAttributeRow(row, onClick);
        }
    }

    private static class Roller {

        public final TopView topView;

        TextViewRoll modelText;
        TextViewRoll patternText;
        TextViewRoll backdropText;

        private Sticker from;
        private final ArrayList<Sticker> models = new ArrayList<>();
        private final ArrayList<Background> backgrounds = new ArrayList<>();
        private final ArrayList<Symbol> symbols = new ArrayList<>();

        private AttrRoller<Sticker> modelRoller;
        private AttrRoller<Symbol> symbolRoller;
        private AttrRoller<Background> backdropRoller;
        private AttrRoller<Background> backdropRoller2;

        private static class AttrRoller<T extends Attr> {

            private final Runnable invalidate;

            public T prev;
            public T current;
            public T next;

            public int currentT;
            public float time = 0;

            public final ArrayList<T> attributes;
            public final T start;
            public final T finish;

            private final float speedMult;
            private final int totalSlowing;
            private int slowing;

            private final AnimatedFloat fast;

            public AttrRoller(
                Runnable invalidate,
                ArrayList<T> attributes,
                T start, T finish,

                float speedMult, int totalSlowing
            ) {
                this.invalidate = invalidate;
                this.attributes = attributes;
                this.start = start;
                this.finish = finish;
                this.speedMult = speedMult;
                this.totalSlowing = totalSlowing;

                this.fast = new AnimatedFloat(invalidate, 300, CubicBezierInterpolator.EASE_OUT_QUINT);
                this.fast.force(true);
                time = -0.5f;

                currentT = 1;
                slowing = totalSlowing;

                prev = start;
                current = next(false);
                next = next(false);
            }

            public void skip() {
                prev = current;
                current = finish;
                next = null;
                currentT++;
                time = currentT + 0.5f;
            }

            public boolean isFinished() {
                return current == finish && time >= currentT + 0.5f;
            }

            public boolean isAlmostFinished() {
                return isAlmostFinished(.25f);
            }

            public boolean isAlmostFinished(float offset) {
                return current == finish && time + offset >= currentT + 0.5f;
            }

            public float step(float deltaTime, boolean allowFinish) {
                fast.setDuration(slowing >= totalSlowing ? 450 : (totalSlowing == 3 ? 4500 : 2500));
                final float isFast = fast.set(slowing >= totalSlowing);
                final float speed = lerp((totalSlowing == 3 ? 0.75f : 2.0f), 7.5f, isFast) * speedMult;

                time += deltaTime * speed;

                float t = time;

                if (t >= 0 && Math.floor(t) + 1 > currentT && current != finish) {
                    prev = current;
                    current = next;
                    next = current == finish ? null : next(allowFinish);
                    currentT = (int) Math.floor(t) + 1;
                }

                if (current == finish) {
                    final float finalT = currentT + 0.5f;
                    t = Math.min(t, finalT);
                }

                return t;
            }

            private int lastNextIndex = -1;
            public T next(boolean allowFinish) {
                if (allowFinish && finish.isLoaded()) {
                    if (slowing <= 0)
                        return finish;
                    else
                        slowing--;
                }

                final ArrayList<Integer> loadedIndices = new ArrayList<>();
                for (int i = 0; i < attributes.size(); ++i) {
                    if (i != lastNextIndex && attributes.get(i).isLoaded())
                        loadedIndices.add(i);
                }

                if (loadedIndices.isEmpty()) {
                    for (int i = 0; i < attributes.size(); ++i) {
                        if (attributes.get(i).isLoaded())
                            loadedIndices.add(i);
                    }
                    if (loadedIndices.isEmpty()) {
                        return start;
                    }
                }
                final int index = randomOf(loadedIndices);
                lastNextIndex = index;
                return attributes.get(index);
            }

            public void detach() {
                if (start != null) {
                    start.detach();
                }
                if (finish != null) {
                    finish.detach();
                }
            }
        }

        public Roller(TopView topView) {
            this.topView = topView;
            topView.imagesRollView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View view) {
                    for (Sticker sticker : models) {
                        sticker.attach();
                    }
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View view) {
                    for (Sticker sticker : models) {
                        sticker.detach();
                    }
                }
            });
        }

        public void preload(ArrayList<TLGen_StarGiftAttribute> sampleAttributes) {
            for (Sticker sticker : models) {
                sticker.detach();
            }
            models.clear();
            backgrounds.clear();
            symbols.clear();

            final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeModel> attrModels = findAttributes(sampleAttributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class);
            for (TLGen_StarGiftAttribute_starGiftAttributeModel attrModel : attrModels) {
                final Sticker sticker = new Sticker(topView.imagesRollView, attrModel);
                if (topView.isAttachedToWindow()) sticker.attach();
                models.add(sticker);
            }

            final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeBackdrop> attrBackdrops = findAttributes(sampleAttributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
            for (TLGen_StarGiftAttribute_starGiftAttributeBackdrop attrBackdrop : attrBackdrops) {
                backgrounds.add(new Background(attrBackdrop));
            }

            final ArrayList<TLGen_StarGiftAttribute_starGiftAttributePattern> attrPatterns = findAttributes(sampleAttributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
            for (TLGen_StarGiftAttribute_starGiftAttributePattern attrPattern : attrPatterns) {
                symbols.add(new Symbol(attrPattern));
            }
        }

        public void stopPreload() {
            if (rolling) return;

            for (Sticker sticker : models) {
                sticker.detach();
            }
            models.clear();
            backgrounds.clear();
            symbols.clear();
        }

        public void detach() {
            rolling = false;
            topView.imagesRollView.resetDrawing();
            if (modelRoller != null) {
                modelRoller.detach();
            }
            if (symbolRoller != null) {
                symbolRoller.detach();
            }
            if (backdropRoller != null) {
                backdropRoller.detach();
            }
            if (backdropRoller2 != null) {
                backdropRoller2.detach();
            }
            stopPreload();
        }

        private TL_stars.TL_starGiftUnique rollingGift;
        private long lastFrameTime;
        private float realTime = 0;
        private boolean rolling = false;
        private boolean sentDone = false, sentDone2 = false;
        private Runnable whenDone, whenDone2;
        private float durationT;

        public boolean set(
            TL_stars.TL_starGiftUnique toGift,
            boolean roll,
            Runnable whenDone,
            Runnable whenDone2
        ) {
            if (toGift == null) roll = false;
            if (rollingGift != null && rollingGift.id == toGift.id) {
                return rolling;
            }
            if (!roll)
                return false;

            final BackupImageView fromImageView = topView.getUpgradeImageView();

            final TLGen_StarGiftAttribute_starGiftAttributeModel fromModel = topView.getUpgradeImageViewAttribute();
            final TLGen_StarGiftAttribute_starGiftAttributePattern fromSymbol = topView.getUpgradePatternAttribute();
            final TLGen_StarGiftAttribute_starGiftAttributeBackdrop fromBackdrop = topView.getUpgradeBackdropAttribute();

            final TLGen_StarGiftAttribute_starGiftAttributeModel finishModel = findAttribute(toGift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class);
            final TLGen_StarGiftAttribute_starGiftAttributePattern finishSymbol = findAttribute(toGift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
            final TLGen_StarGiftAttribute_starGiftAttributeBackdrop finishBackdrop = findAttribute(toGift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);

            this.rolling = true;
            this.rollingGift = toGift;
            this.whenDone = whenDone;
            this.whenDone2 = whenDone2;

            this.durationT = (float) Math.random();

            lastFrameTime = System.currentTimeMillis();
            realTime = 0;

            sentDone = false;
            sentDone2 = false;
            rolling = true;

            if (modelRoller != null) {
                modelRoller.detach();
            }
            final Sticker finishSticker = new Sticker(topView.imagesRollView, finishModel);
            if (topView.imagesRollView.isAttachedToWindow()) finishSticker.attach();
            modelRoller = new AttrRoller<>(
                this::invalidate,
                models,
                new Sticker(fromImageView, fromModel),
                finishSticker,

                0.9f, durationT > 0.5f ? 3 : 2
            );

            if (symbolRoller != null) {
                symbolRoller.detach();
            }
            symbolRoller = new AttrRoller<>(
                this::invalidate,
                symbols,
                new Symbol(fromSymbol),
                new Symbol(finishSymbol),

                1.0f, durationT > 0.5f ? 2 : 1
            );

            if (backdropRoller != null) {
                backdropRoller.detach();
            }
            backdropRoller = new AttrRoller<>(
                this::invalidate,
                backgrounds,
                new Background(fromBackdrop),
                new Background(finishBackdrop),

                0.5f, durationT > 0.5f ? 2 : 1
            );

            if (backdropRoller2 != null) {
                backdropRoller2.detach();
            }
            backdropRoller2 = new AttrRoller<>(
                this::invalidate,
                backgrounds,
                new Background(fromBackdrop),
                new Background(finishBackdrop),

                1.25f, durationT > 0.5f ? 2 : 1
            );

            invalidate();
            return true;
        }

        public void skip() {
            modelRoller.skip();
            symbolRoller.skip();
            backdropRoller.skip();
            backdropRoller2.skip();
        }

        public boolean isRolling() {
            return rolling;
        }

        private boolean drawing;
        private boolean posted;
        public void invalidate() {
            if (!rolling) return;
            if (!posted) {
                posted = true;
                AndroidUtilities.runOnUIThread(this::update);
            }
        }

        public void update() {
            if (drawing) return;
            posted = false;
            if (!rolling) return;

            drawing = true;

            final long now = System.currentTimeMillis();
            final long deltaTimeMs = now - lastFrameTime;
            final float deltaTime = Math.min(deltaTimeMs / 1000.0f, .25f);

            realTime += deltaTime;

            final float bgT = backdropRoller.step(deltaTime, realTime > lerp(0.10f, 1.0f, durationT));
            final float bg2T = backdropRoller2.step(deltaTime, realTime > lerp(0.10f, 1.0f, durationT));
            final float symbolT = symbolRoller.step(deltaTime, backdropRoller.isAlmostFinished(.5f));
            final float modelT = modelRoller.step(deltaTime, backdropRoller.isAlmostFinished(.5f) && symbolRoller.isAlmostFinished(.5f));

            lastFrameTime = now;

            if (backdropRoller.isFinished() && symbolRoller.isFinished() && modelRoller.isFinished() && !sentDone) {
                sentDone = true;
                AndroidUtilities.runOnUIThread(() -> {
                    rolling = false;
                    topView.imagesRollView.resetDrawing();
                    if (whenDone != null) {
                        whenDone.run();
                    }
                });
            }
            if (backdropRoller.isFinished() && symbolRoller.isFinished() && modelRoller.isAlmostFinished() && !sentDone2) {
                sentDone2 = true;
                AndroidUtilities.runOnUIThread(() -> {
                    if (whenDone2 != null) {
                        whenDone2.run();
                    }
                });
            }

            if (modelText != null) {
                modelText.update(
                    modelRoller.prev, ((float) modelRoller.currentT - modelT) - 1, modelRoller.prev == modelRoller.finish,
                    modelRoller.current, ((float) modelRoller.currentT - modelT), modelRoller.current == modelRoller.finish,
                    modelRoller.next, ((float) modelRoller.currentT - modelT) + 1, modelRoller.next == modelRoller.finish
                );
            }

            if (patternText != null) {
                patternText.update(
                    symbolRoller.prev, ((float) symbolRoller.currentT - symbolT) - 1, symbolRoller.prev == symbolRoller.finish,
                    symbolRoller.current, ((float) symbolRoller.currentT - symbolT), symbolRoller.current == symbolRoller.finish,
                    symbolRoller.next, ((float) symbolRoller.currentT - symbolT) + 1, symbolRoller.next == symbolRoller.finish
                );
            }

            if (backdropText != null) {
                backdropText.update(
                    backdropRoller2.prev, ((float) backdropRoller2.currentT - bg2T) - 1, backdropRoller2.prev == backdropRoller2.finish,
                    backdropRoller2.current, ((float) backdropRoller2.currentT - bg2T), backdropRoller2.current == backdropRoller2.finish,
                    backdropRoller2.next, ((float) backdropRoller2.currentT - bg2T) + 1, backdropRoller2.next == backdropRoller2.finish
                );
            }

            topView.setPattern(0, symbolRoller.current.attr, true);

            topView.imagesRollView.setDrawing(
                modelRoller.prev, ((float) modelRoller.currentT - modelT) - 1, modelRoller.prev == modelRoller.finish,
                modelRoller.current, ((float) modelRoller.currentT - modelT), modelRoller.current == modelRoller.finish,
                modelRoller.next, ((float) modelRoller.currentT - modelT) + 1, modelRoller.next == modelRoller.finish,

                backdropRoller.prev, ((float) backdropRoller.currentT - bgT) - 1, backdropRoller.prev == backdropRoller.finish,
                backdropRoller.current, ((float) backdropRoller.currentT - bgT), backdropRoller.current == backdropRoller.finish,
                backdropRoller.next, ((float) backdropRoller.currentT - bgT) + 1, backdropRoller.next == backdropRoller.finish
            );

            drawing = false;
            invalidate();
        }

        public static class Attr {
            public String name;
            public int rarity_permille;
            public boolean isLoaded() { return true; }
            public void attach() {}
            public void detach() {}
        }

        public static class Sticker extends Attr {

            public final boolean mine;
            public final ImageReceiver imageReceiver;

            public Sticker(View parentView, TLGen_StarGiftAttribute_starGiftAttributeModel model) {
                name = model.name;
                rarity_permille = TLStarGiftAttributeHelper.getRarityPermille(model);

                mine = true;
                imageReceiver = new ImageReceiver(parentView);
                setGiftImage(imageReceiver, model.document, 160);
            }

            public Sticker(BackupImageView fromView, TLGen_StarGiftAttribute_starGiftAttributeModel model) {
                name = model.name;
                rarity_permille = TLStarGiftAttributeHelper.getRarityPermille(model);

                mine = false;
                imageReceiver = fromView.getImageReceiver();
            }

            @Override
            public void attach() {
                if (mine) imageReceiver.onAttachedToWindow();
            }
            @Override
            public void detach() {
                if (mine) imageReceiver.onDetachedFromWindow();
            }

            @Override
            public boolean isLoaded() {
                return imageReceiver.getLottieAnimation() != null;
            }
        }
        public static class Symbol extends Attr {

            public final TLGen_StarGiftAttribute_starGiftAttributePattern attr;

            public Symbol(TLGen_StarGiftAttribute_starGiftAttributePattern pattern) {
                name = pattern.name;
                rarity_permille = TLStarGiftAttributeHelper.getRarityPermille(pattern);

                attr = pattern;
            }
        }
        public static class Background extends Attr {

            public final Paint backgroundPaint;
            public final Matrix backgroundMatrix;
            public final RadialGradient backgroundGradient;

            public final int backgroundColor;
            public final int textColor;
            public final int patternColor;

            public Background(TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop) {
                this.name = backdrop.name;
                this.rarity_permille = TLStarGiftAttributeHelper.getRarityPermille(backdrop);

                if (backdrop != null) {
                    backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    backgroundMatrix = new Matrix();
                    backgroundGradient = new RadialGradient(0, 0, dp(200), new int[] { backdrop.center_color | 0xFF000000, backdrop.edge_color | 0xFF000000 }, new float[] { 0, 1 }, Shader.TileMode.CLAMP);
                    backgroundPaint.setShader(backgroundGradient);

                    textColor = backdrop.text_color | 0xFF000000;
                    patternColor = backdrop.pattern_color | 0xFF000000;
                    backgroundColor = ColorUtils.blendARGB(backdrop.edge_color | 0xFF000000, backdrop.pattern_color | 0xFF000000, .25f);
                } else {
                    backgroundPaint = null;
                    backgroundMatrix = null;
                    backgroundGradient = null;

                    backgroundColor = 0;
                    patternColor = 0;
                    textColor = 0;
                }
            }
        }
    }

    private static class TextViewRoll extends FrameLayout {

        private final Theme.ResourcesProvider resourcesProvider;
        private final Utilities.Callback3<CharSequence, View, Boolean> showHint;

        private final TextView prev, current, next;

        public TextViewRoll(Context context, Theme.ResourcesProvider resourcesProvider, Utilities.Callback3<CharSequence, View, Boolean> showHint) {
            super(context);

            this.showHint = showHint;
            this.resourcesProvider = resourcesProvider;

            prev = new TextView(context, resourcesProvider);
            current = new TextView(context, resourcesProvider);
            next = new TextView(context, resourcesProvider);

            addView(prev, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 12.66f, 5.33f, 12.66f, 5.33f));
            addView(current, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 12.66f, 5.33f, 12.66f, 5.33f));
            addView(next, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 12.66f, 5.33f, 12.66f, 5.33f));
        }

        private boolean rolling;
        public boolean isRolling() {
            return rolling;
        }
//
//        public void start(int offset, ArrayList<TLGen_StarGiftAttribute> samples, TLGen_StarGiftAttribute finish, Utilities.Callback3<CharSequence, View, Boolean> showHint) {
//            for (int i = 0; i < 35; ++i)
//                add(randomOf(samples), null);
//            lastView = add(finish, showHint);
//
//            rolling = true;
//            final float ty = -dp(27) * (layout.getChildCount() - 1);
//            final OvershootInterpolator i = new OvershootInterpolator(2);
//            final ValueAnimator va = ValueAnimator.ofFloat(0, 1.0f);
//            va.addUpdateListener(a -> {
//                float t = (float) a.getAnimatedValue();
//                layout.setTranslationY(t * ty - dp(12) * Math.max(0, i.getInterpolation(t) - 1f));
////                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
////                    final float radiusY = 0;//dp(12) * (1.0f - t);
////                    if (radiusY <= 1) {
////                        setRenderEffect(null);
////                    } else {
////                        setRenderEffect(RenderEffect.createBlurEffect(0, radiusY, Shader.TileMode.CLAMP));
////                    }
////                }
//                if (t > 0.9965f) bounce();
//            });
//            va.addListener(new AnimatorListenerAdapter() {
//                @Override
//                public void onAnimationEnd(Animator animation) {
//                    rolling = false;
//                    layout.setTranslationY(ty);
////                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
////                        setRenderEffect(null);
////                    }
//                    bounce();
//                }
//            });
//            va.setDuration(3500 + offset * 1000);
//            va.setInterpolator(CubicBezierInterpolator.EASE_OUT);
//            va.start();
//        }
//
        private boolean bounced;
        private void bounce(View view) {
            if (bounced) return;
            if (view == null) return;
            bounced = true;
            final ValueAnimator va = ValueAnimator.ofFloat(0, 1.0f);
            va.addUpdateListener(a -> {
                final float scale = 1 + .03f * (float) Math.sin(Math.PI * (float) a.getAnimatedValue());
                view.setScaleX(scale);
                view.setScaleY(scale);
            });
            va.setDuration(180);
            va.start();
        }

        private static class TextView extends ButtonSpan.TextViewButtons {

            private final Theme.ResourcesProvider resourcesProvider;

            public TextView(Context context, Theme.ResourcesProvider resourcesProvider) {
                super(context);
                this.resourcesProvider = resourcesProvider;
                ThemeBind.textColor(this, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                setPadding(0, dp(4), 0, dp(4));
            }

            private String lastName;
            private int lastRarity;

            public void set(String name, int rarity_permille, Utilities.Callback3<CharSequence, View, Boolean> showHint) {
                if (name == lastName && lastRarity == rarity_permille) return;

                final SpannableStringBuilder ssb = new SpannableStringBuilder(Emoji.replaceEmoji(name, getPaint().getFontMetricsInt(), false));
                ssb.append(" ").append(ButtonSpan.make(percents(rarity_permille), showHint != null ? () -> showHint.run(LocaleController.formatString(R.string.Gift2RarityHint, percents(rarity_permille)), this, false) : null, resourcesProvider));
                setText(ssb);

                this.lastName = name;
                this.lastRarity = rarity_permille;
            }
        }

        public void update(
            Roller.Attr prev,    float prevT,    boolean isPrevFinish,
            Roller.Attr current, float currentT, boolean isCurrentFinish,
            Roller.Attr next,    float nextT,    boolean isNextFinish
        ) {
            if (prev != null) {
                float t = prevT;
                if (isPrevFinish) {
                    t = Math.max(0.5f, t);
                }
                final float tt = (t - 0.5f) / 1.5f;
                this.prev.setVisibility(View.VISIBLE);
                this.prev.set(prev.name, prev.rarity_permille, this.showHint);
                this.prev.setTranslationY(dp(36) * tt);
            } else {
                this.prev.setVisibility(View.INVISIBLE);
            }

            if (current != null) {
                float t = currentT;
                if (isCurrentFinish) {
                    t = Math.max(0.5f, t);
                }
                final float tt = (t - 0.5f) / 1.5f;
                this.current.setVisibility(View.VISIBLE);
                this.current.set(current.name, current.rarity_permille, this.showHint);
                this.current.setTranslationY(dp(36) * tt);

                if (isCurrentFinish && tt <= 0) {
                    this.bounce(this.current);
                }
            } else {
                this.current.setVisibility(View.INVISIBLE);
            }

            if (next != null) {
                float t = nextT;
                if (isNextFinish) {
                    t = Math.max(0.5f, t);
                }
                final float tt = (t - 0.5f) / 1.5f;
                this.next.setVisibility(View.VISIBLE);
                this.next.set(next.name, next.rarity_permille, this.showHint);
                this.next.setTranslationY(dp(36) * tt);
            } else {
                this.next.setVisibility(View.INVISIBLE);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dp(37.66f), MeasureSpec.EXACTLY)
            );
        }

        private final GradientClip clip = new GradientClip();
        private final RectF rect = new RectF();
        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), 0xFF, Canvas.ALL_SAVE_FLAG);
            super.dispatchDraw(canvas);
            canvas.save();
            rect.set(0, 0, getWidth(), dp(8));
            clip.draw(canvas, rect, GradientClip.TOP, 1.0f);
            rect.set(0, getHeight() - dp(8), getWidth(), getHeight());
            clip.draw(canvas, rect, GradientClip.BOTTOM, 1.0f);
            canvas.restore();
            canvas.restore();
        }
    }

    private ColoredImageSpan upgradeIconSpan;
    private boolean firstSet = true;

    private TL_wallet.nftItem walletCollectible;
    public StarGiftSheet setWalletCollectible(TL_wallet.nftItem collectible) {
        this.walletCollectible = collectible;
        return this;
    }


    public interface WalletColorDelegate {
        boolean isAllowed();
        boolean isApplied();
        void toggle();
    }

    private WalletColorDelegate walletColorDelegate;
    public StarGiftSheet setWalletColorDelegate(WalletColorDelegate delegate) {
        this.walletColorDelegate = delegate;
        return this;
    }

    public interface WalletCardDelegate {
        boolean isOnCard();
        void toggle();
    }

    private WalletCardDelegate walletCardDelegate;
    public StarGiftSheet setWalletCardDelegate(WalletCardDelegate delegate) {
        this.walletCardDelegate = delegate;
        return this;
    }

    private void onWalletCardPressed() {
        if (walletCardDelegate == null) return;
        final WalletCardDelegate delegate = walletCardDelegate;
        dismiss();
        AndroidUtilities.runOnUIThread(delegate::toggle, 250);
    }

    private void onWalletColorPressed() {
        if (walletColorDelegate == null) return;
        if (!walletColorDelegate.isAllowed() && !walletColorDelegate.isApplied()) {
            showWalletColorHint();
            return;
        }
        final WalletColorDelegate delegate = walletColorDelegate;
        dismiss();
        AndroidUtilities.runOnUIThread(delegate::toggle, 250);
    }

    private void showWalletColorHint() {
        showWalletColorHint(getContext(), currentAccount, getBulletinFactory(), resourcesProvider, getUniqueGift());
    }

    public static void showWalletColorHint(Context context, int currentAccount, BulletinFactory bulletinFactory, Theme.ResourcesProvider resourcesProvider, TL_stars.TL_starGiftUnique current) {
        final ArrayList<String> collections = new ArrayList<>(AppGlobalConfig.getInstance(currentAccount).walletCardBgGifts.get());
        if (collections.isEmpty()) return;
        final ArrayList<CharSequence> names = new ArrayList<>();
        for (String collection : collections) {
            names.add(walletColorCollectionLink(context, currentAccount, resourcesProvider, current, collection));
        }
        final CharSequence text;
        if (names.size() == 1) {
            text = formatSpannable(R.string.WalletGiftColorOnlyOne, names.get(0));
        } else {
            final SpannableStringBuilder first = new SpannableStringBuilder();
            for (int i = 0; i < names.size() - 1; ++i) {
                if (i > 0) first.append(", ");
                first.append(names.get(i));
            }
            text = formatSpannable(R.string.WalletGiftColorOnly, first, names.get(names.size() - 1));
        }
        final Bulletin bulletin = bulletinFactory.createSimpleBulletin(context.getResources().getDrawable(R.drawable.filled_card_color_28).mutate(), text);
        if (bulletin.getLayout() instanceof Bulletin.LottieLayout) {
            final TextView textView = ((Bulletin.LottieLayout) bulletin.getLayout()).textView;
            textView.setMaxLines(Integer.MAX_VALUE);
            textView.setEllipsize(null);
        }
        bulletin.show();
    }

    private static CharSequence walletColorCollectionLink(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, TL_stars.TL_starGiftUnique current, String collection) {
        final String key = normalizeCollectionName(collection);
        String title = null;
        long giftId = 0;
        if (current != null && current.title != null && key.equals(normalizeCollectionName(current.title))) {
            title = current.title;
            giftId = current.gift_id;
        } else {
            final StarsController stars = StarsController.getInstance(currentAccount);
            stars.loadStarGifts();
            for (TL_stars.StarGift g : stars.gifts) {
                if (g != null && g.title != null && key.equals(normalizeCollectionName(g.title))) {
                    title = g.title;
                    giftId = g.id;
                    break;
                }
            }
        }
        if (title == null) {
            title = collection.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ");
        }
        final SpannableString link = new SpannableString(title);
        final long knownGiftId = giftId;
        final String knownTitle = title;
        final boolean[] loading = new boolean[1];
        link.setSpan(new ClickableSpan() {
            @Override
            public void onClick(@NonNull View widget) {
                if (loading[0]) return;
                loading[0] = true;
                final Utilities.Callback2<Long, String> open = (id, giftTitle) -> {
                    if (id == null || id == 0) {
                        loading[0] = false;
                        return;
                    }
                    GiftAuctionController.getInstance(currentAccount).requestAuctionUpgrades(id, attrs -> {
                        loading[0] = false;
                        if (attrs != null) {
                            new StarGiftPreviewSheet(context, resourcesProvider, currentAccount, giftTitle, attrs, false).show();
                        }
                    });
                };
                if (knownGiftId != 0) {
                    open.run(knownGiftId, knownTitle);
                    return;
                }
                final TLMethod_payments_getUniqueStarGift req = new TLMethod_payments_getUniqueStarGift();
                req.slug = collection + "-1";
                ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    if (res instanceof TLGen_payments_UniqueStarGift && ((TLGen_payments_UniqueStarGift) res).gift instanceof TL_stars.TL_starGiftUnique) {
                        final TL_stars.TL_starGiftUnique unique = (TL_stars.TL_starGiftUnique) ((TLGen_payments_UniqueStarGift) res).gift;
                        open.run(unique.gift_id, unique.title != null ? unique.title : knownTitle);
                    } else {
                        open.run(0L, knownTitle);
                    }
                }));
            }
            @Override
            public void updateDrawState(@NonNull TextPaint ds) {
                ds.setColor(ds.linkColor);
                ds.setUnderlineText(false);
            }
        }, 0, link.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return link;
    }

    private static String normalizeCollectionName(String name) {
        return name.replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase(Locale.ROOT);
    }

    private TL_wallet.walletTransaction walletTransaction;
    private LinearLayout walletAmountLayout;
    private TextView walletAmountView, walletUsdView;

    public StarGiftSheet setWalletTransaction(TL_wallet.walletTransaction transaction) {
        this.walletTransaction = transaction;
        final org.telegram.ui.Wallet.OnchainGiftTransaction onchain = org.telegram.ui.Wallet.OnchainGiftTransaction.of(transaction);
        // the operation in the pill under the gift's name ("Purchased", "Offer sent") instead of its price
        topView.setStatusPill(onchain != null ? onchain.sheetStatus() : null);
        return this;
    }

    public StarGiftSheet set(String slug, TL_stars.TL_starGiftUnique gift, StarsController.IGiftsList list) {
        this.slug = slug;
        this.slugStarGift = gift;
        this.giftsList = list;
        // the sheet of a wallet transaction tells what happened and closes with OK: it never offers to buy the gift,
        // even when someone has it on sale now
        this.resale = walletTransaction == null && gift.resell_amount != null && !isMine(currentAccount, DialogObject.getPeerDialogId(gift.owner_id)) && !isHiddenOnchainLot(currentAccount, gift) && !isMyOnchainLot(gift);

        if (!rolling && roller != null && roller.isRolling() && roller.rollingGift != null && roller.rollingGift.id != gift.id) {
            roller.detach();
            roller = null;
            topView.imageLayout.setAlpha(1.0f);
            topView.imagesRollView.setAlpha(0.0f);
        }
        actionView.set(currentAccount, savedStarGift);

        set(gift, false);

        final String owner_address = gift == null ? null : gift.owner_address;
        final String gift_address = gift == null ? null : gift.gift_address;
        final boolean hosting = gift != null && gift.host_id != null;
        if (walletTransaction == null && hosting && !TextUtils.isEmpty(owner_address) && !TextUtils.isEmpty(gift_address)) {
            beforeTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2InBlockchain), () -> {
                Browser.openUrlInSystemBrowser(getContext(), MessagesController.getInstance(currentAccount).config.tonBlockchainExplorerUrl.get() + gift_address);
            }), true, dp(8f / 3f), dp(.66f)));
            beforeTableTextView.setVisibility(View.VISIBLE);
            ThemeBind.textColor(beforeTableTextView, Theme.key_dialogTextGray2, resourcesProvider);
        } else {
            beforeTableTextView.setVisibility(View.GONE);
        }

        if (walletTransaction == null && !hosting && !TextUtils.isEmpty(owner_address) && !TextUtils.isEmpty(gift_address)) {
            afterTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2InBlockchain), () -> {
                Browser.openUrlInSystemBrowser(getContext(), MessagesController.getInstance(currentAccount).config.tonBlockchainExplorerUrl.get() + gift_address);
            }), true, dp(8f / 3f), dp(.66f)));
            afterTableTextView.setVisibility(View.VISIBLE);
        } else {
            afterTableTextView.setVisibility(View.GONE);
        }

        updateWalletFooter();

        if (resale) {
            setButtonTextResale(gift);
            button.setOnClickListener(v -> onBuyPressed());
        }
        updateSendAsGiftButton();

        if (firstSet) {
            switchPage(PAGE_INFO, false);
            layoutManager.scrollToPosition(1);
            firstSet = false;
        }
        updateViewPager();

        return this;
    }

    /**
     * A wallet owner / seller / recipient row: a wallet address in monospace blocks of 4 (the designs' address rows),
     * a domain (e.g. name.ton) as plain text, without separators.
     */
    private static final int ADDRESS_BLOCKS_PER_LINE = 4;

    /**
     * Designs' address rows ("OfferTransaction_* · cover", "OutgoingOffer_1 · Gift sheet"): the whole address in
     * monospace blocks of 4, four blocks a line. The text shrinks rather than break a line of blocks on a narrow table.
     */
    public static android.widget.TableRow addAddressRow(org.telegram.ui.Components.TableView tableView, CharSequence title, String address, Theme.ResourcesProvider resourcesProvider) {
        return addAddressRow(tableView, title, address, 14, 2, resourcesProvider);
    }

    public static android.widget.TableRow addAddressRow(org.telegram.ui.Components.TableView tableView, CharSequence title, String address, float textSizeDp, float lineSpacingDp, Theme.ResourcesProvider resourcesProvider) {
        if (!org.telegram.ui.Wallet.WalletEngine2.isValidAddress(address)) {
            return tableView.addRow(title, address);
        }
        final float maxTextSize = dp(textSizeDp);
        final TextView textView = new TextView(tableView.getContext()) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    final int available = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
                    final android.text.TextPaint paint = new android.text.TextPaint(getPaint());
                    paint.setTextSize(maxTextSize);
                    final float lineWidth = paint.measureText("0000 0000 0000 0000");
                    final float size = lineWidth > available && available > 0 ? (float) Math.floor(maxTextSize * available / lineWidth) : maxTextSize;
                    if (getTextSize() != size) {
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                    }
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        textView.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MONO));
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, maxTextSize);
        textView.setLineSpacing(AndroidUtilities.dpf2(lineSpacingDp), 1f);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        textView.setText(addressBlocks(address, resourcesProvider));
        return tableView.addRow(title, textView);
    }

    /** Wallet address in blocks of 4, every other block dimmed like a checkerboard across the lines (designs' address rows). */
    public static CharSequence addressBlocks(String address, Theme.ResourcesProvider resourcesProvider) {
        final SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0, block = 0; i < address.length(); i += 4, block++) {
            final int line = block / ADDRESS_BLOCKS_PER_LINE, column = block % ADDRESS_BLOCKS_PER_LINE;
            if (block > 0) sb.append(column == 0 ? "\n" : " ");
            final int start = sb.length();
            sb.append(address, i, Math.min(address.length(), i + 4));
            if (((line + column) & 1) == 1) {
                sb.setSpan(new org.telegram.ui.Components.ForegroundColorSpanThemable(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return sb;
    }

    private void fillWalletTransactionTable() {
        ownerTextView = null;
        tableView.clear();
        final org.telegram.ui.Wallet.OnchainGiftTransaction onchain = org.telegram.ui.Wallet.OnchainGiftTransaction.of(walletTransaction);
        walletAmountLayout.setVisibility(onchain != null ? View.VISIBLE : View.GONE);
        if (onchain != null) {
            fillOnchainWalletTransactionTable(onchain);
            return;
        }
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        tableView.addRowUser(getString(walletTransaction.incoming ? R.string.WalletSender : R.string.WalletRecipient), currentAccount, selfId, () -> openProfile(selfId));
        final long fee = Math.abs(walletTransaction.fee);
        if (fee > 0) {
            final TextView feeView = new TextView(getContext());
            feeView.setGravity(Gravity.CENTER_VERTICAL);
            feeView.setIncludeFontPadding(false);
            feeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            ThemeBind.textColor(feeView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            feeView.setText(WalletActivity.formatTransactionFee(currentAccount, fee, resourcesProvider));
            tableView.addRow(getString(R.string.WalletFee), feeView);
        }
        if (walletTransaction.date != 0) {
            tableView.addRow(getString(R.string.WalletDate), LocaleController.formatShortDateTime(walletTransaction.date));
        }
    }

    /** Designs "OfferTransaction_* · cover": the amount over a table of the operation's terms. */
    private void fillOnchainWalletTransactionTable(org.telegram.ui.Wallet.OnchainGiftTransaction o) {
        final long nano = Math.abs(o.grams);
        final SpannableStringBuilder formatted = GramWallet.formatGramsScaled(nano, 30f / 40f);
        if (nano != 0) {
            formatted.insert(0, o.grams > 0 ? "+" : "–");
        }
        formatted.setSpan(new ForegroundColorSpan(Theme.getColor(o.grams > 0 ? Theme.key_color_green : Theme.key_windowBackgroundWhiteBlackText, resourcesProvider)), 0, formatted.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        // "+693.84 GRAM" as in the designs; nothing above the table where no grams moved. A new price and a delist
        // move none either (walletTransaction.amount is only the action's cost after refunds): the designs show no
        // amount for them; the network fee has a row of its own
        final boolean noAmount = o.kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_PRICE_CHANGED
            || o.kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_DELISTED;
        walletAmountLayout.setVisibility(nano == 0 || noAmount ? View.GONE : View.VISIBLE);
        final SpannableStringBuilder amountText = new SpannableStringBuilder(GramWallet.formatGramCapital(formatted));
        final int start = TextUtils.indexOf(amountText, formatted), end = start + formatted.length();
        if (start > 0) amountText.setSpan(new RelativeSizeSpan(30f / 40f), 0, start, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (start >= 0 && end < amountText.length()) amountText.setSpan(new RelativeSizeSpan(30f / 40f), end, amountText.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        walletAmountView.setText(amountText);
        walletUsdView.setText(GramWallet.getInstance(currentAccount).formatCurrency(nano));

        final int kind = o.kind;
        final boolean trade = kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_BOUGHT
            || kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_SOLD
            || kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_OFFER_ACCEPTED;
        if (kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_BOUGHT && o.price > 0 && o.serviceFee > 0) {
            // price excludes the platform's fee (layer 234): the seller gets all of it, the buyer paid the fee on top
            tableView.addRow(getString(R.string.GiftOnchainRowSellerShare), OnchainGiftSale.gramPlain(o.price));
        } else if (trade && o.price > 0) {
            tableView.addRow(getString(R.string.GiftOnchainRowPrice), OnchainGiftSale.gramPlain(o.price));
        }
        if (trade && o.serviceFee > 0) {
            CharSequence fee = OnchainGiftSale.gramPlain(o.serviceFee);
            if (o.price > 0) {
                final double percent = o.serviceFee * 100.0 / o.price;
                final String percentText = (Math.abs(percent - Math.round(percent)) < 0.05 ? String.valueOf(Math.round(percent)) : String.format(java.util.Locale.US, "%.1f", percent)) + "%";
                // the share in grey brackets after the amount, as in the designs
                final SpannableString share = new SpannableString("(" + percentText + ")");
                share.setSpan(new org.telegram.ui.Components.ForegroundColorSpanThemable(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider), 0, share.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                fee = TextUtils.concat(fee, " ", share);
            }
            tableView.addRow(getString(R.string.GiftOnchainOfferRowPlatformFee), fee);
        }
        // the wallet's network fee, shown separately for every signed on-chain operation (listing, repricing, delist,
        // an offer's funding and withdrawal), not only for trades
        if (walletTransaction.fee != 0) {
            // "0.00233 ~$0.00256": the same gram as the rows above, the exact fee, its value in grey
            final long networkFee = Math.abs(walletTransaction.fee);
            final SpannableStringBuilder fee = new SpannableStringBuilder(StarsIntroActivity.replaceStarsWithPlain(true,
                "⭐️ " + new java.math.BigDecimal(networkFee).movePointLeft(9).stripTrailingZeros().toPlainString(), .8f));
            final CharSequence currency = GramWallet.getInstance(currentAccount).formatCurrency(networkFee, true);
            if (!TextUtils.isEmpty(currency)) {
                final int approximation = fee.length();
                fee.append(" ~").append(currency);
                fee.setSpan(new org.telegram.ui.Components.ForegroundColorSpanThemable(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider), approximation, fee.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            tableView.addRow(getString(R.string.GiftOnchainRowNetworkFee), fee);
        }
        // design "OfferTransaction_ItemRepriced": the new price, then the old one struck through
        final boolean repriced = kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_PRICE_CHANGED;
        if ((kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_LISTED || repriced) && o.price > 0) {
            tableView.addRow(getString(repriced ? R.string.GiftOnchainRowNewPrice : R.string.GiftOnchainRowPrice), OnchainGiftSale.gramPlain(o.price));
        }
        if (repriced && o.oldPrice > 0) {
            tableView.addRow(getString(R.string.GiftOnchainRowOldPrice), OnchainGiftSale.gramStruck(o.oldPrice));
        }
        if (kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_OFFER_SENT && o.expiresAt > 0) {
            tableView.addRow(getString(R.string.GiftOnchainRowExpiration), formatDateAtTime(o.expiresAt));
        }
        // a fine present as 0 is a known zero and shown; an absent one is unknown and isn't
        if (kind == org.telegram.ui.Wallet.OnchainGiftTransaction.KIND_OFFER_CANCELLED && o.fineKnown) {
            tableView.addRow(getString(R.string.GiftOnchainRowCancellationFee), OnchainGiftSale.gramPlain(o.fine));
        }
        if (o.counterparty != null && o.counterpartyLabel != 0) {
            final String counterparty = o.counterparty;
            final TableRow row = addAddressRow(tableView, getString(o.counterpartyLabel), counterparty, resourcesProvider);
            row.setOnClickListener(v -> {
                AndroidUtilities.addToClipboard(counterparty);
                getBulletinFactory().createSimpleBulletin(R.raw.copy, getString(R.string.WalletAddressCopied)).show(false);
            });
        }
        if (walletTransaction.date != 0) {
            tableView.addRow(getString(R.string.WalletDate), formatDateAtTime(walletTransaction.date));
        }
    }

    /** "Nov 5 at 13:15" as in the designs; the year only when it is not this one. */
    private static String formatDateAtTime(int date) {
        final java.util.Date d = new java.util.Date(date * 1000L);
        final java.util.Calendar then = java.util.Calendar.getInstance(), now = java.util.Calendar.getInstance();
        then.setTime(d);
        final LocaleController lc = LocaleController.getInstance();
        final String day = then.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) ?
            lc.getFormatterDayMonth().format(d) : lc.getFormatterGiveawayCard().format(d);
        return LocaleController.formatString(R.string.formatDateAtTime, day, lc.getFormatterDay().format(d));
    }

    private void updateWalletFooter() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (walletCollectible == null || gift == null) {
            walletDisplayLayout.setVisibility(View.GONE);
            return;
        }
        beforeTableTextView.setVisibility(View.GONE);
        afterTableTextView.setVisibility(View.GONE);
        walletDisplayLayout.setVisibility(View.VISIBLE);
        walletDisplayCheckbox.setChecked(gift.host_id != null, walletDisplayLayout.isAttachedToWindow());
    }

    private CharSequence releasedByText(TL_stars.StarGift gift) {
        if (gift == null || gift instanceof TL_stars.TL_starGiftUnique) return null;
        return releasedByText(gift.released_by);
    }

    private CharSequence releasedByText(TLGen_Peer reserved_by) {
        if (reserved_by == null)
            return null;
        final String username = DialogObject.getPublicUsername(MessagesController.getInstance(currentAccount).getUserOrChat(DialogObject.getPeerDialogId(reserved_by)));
        if (TextUtils.isEmpty(username))
            return null;
        return AndroidUtilities.replaceSingleTag(
            LocaleController.formatString(R.string.Gift2ReleasedBy2, "@" + username),
            () -> {
                dismiss();
                Browser.openUrl(getContext(), "https://" + MessagesController.getInstance(currentAccount).linkPrefix + "/" + username);
            }
        );
    }

    private CharSequence releasedByUniqueText(int num, TLGen_Peer reserved_by) {
        if (reserved_by == null)
            return null;
        final String username = DialogObject.getPublicUsername(MessagesController.getInstance(currentAccount).getUserOrChat(DialogObject.getPeerDialogId(reserved_by)));
        if (TextUtils.isEmpty(username))
            return null;
        return replaceSingleTagToLink(LocaleController.formatPluralStringComma("Gift2CollectionNumberBy", num, "@" + username), () -> {
            dismiss();
            Browser.openUrl(getContext(), "https://" + MessagesController.getInstance(currentAccount).linkPrefix + "/" + username);
        });
    }

    public static SpannableStringBuilder replaceSingleTagToLink(String str, Runnable click) {
        int startIndex = str.indexOf("**");
        int endIndex = str.indexOf("**", startIndex + 1);
        str = str.replace("**", "");
        int index = -1;
        int len = 0;
        if (startIndex >= 0 && endIndex >= 0 && endIndex - startIndex > 2) {
            len = endIndex - startIndex - 2;
            index = startIndex;
        }
        SpannableStringBuilder spannableStringBuilder = new SpannableStringBuilder(str);
        if (index >= 0) {
            spannableStringBuilder.setSpan(new ClickableSpan() {

                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    ds.setUnderlineText(false);
                    ds.setColor(0xFFFFFFFF);
                }

                @Override
                public void onClick(@NonNull View view) {
                    if (click != null) {
                        click.run();
                    }
                }
            }, index, index + len, 0);
        }
        return spannableStringBuilder;
    }

    private View ownerTextView;
    public void set(TL_stars.TL_starGiftUnique gift, boolean refunded) {
        set(gift, refunded, null, null);
    }

    private CharSequence valueWeekChange(TL_stars.TL_starGiftUnique gift) {
        if (!TLObject.hasFlag(gift.flags, TLObject.FLAG_22) || gift.value_week_ago_usd_amount <= 0) {
            return null;
        }
        final long percent = Math.round((gift.value_usd_amount - gift.value_week_ago_usd_amount) * 100.0 / gift.value_week_ago_usd_amount);
        if (percent == 0) {
            return null;
        }
        final SpannableString text = new SpannableString(formatString(R.string.GiftValueWeekChange, (percent > 0 ? "+" : "-") + LocaleController.formatNumber(Math.abs(percent), ' ') + "%"));
        text.setSpan(new ForegroundColorSpan(Theme.getColor(percent > 0 ? Theme.key_color_green : Theme.key_text_RedBold, resourcesProvider)), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    public void set(TL_stars.TL_starGiftUnique gift, boolean refunded, TLObject fromObject, TLRPC.TL_textWithEntities message) {
        final long owner_id = DialogObject.getPeerDialogId(gift.owner_id);
        final long host_id = DialogObject.getPeerDialogId(gift.host_id);

        title = gift.title + " #" + LocaleController.formatNumber(gift.num, ',');

        if (!rolling && roller != null && roller.isRolling() && roller.rollingGift != null && roller.rollingGift.id != gift.id) {
            roller.detach();
            roller = null;
            topView.imageLayout.setAlpha(1.0f);
            topView.imagesRollView.setAlpha(0.0f);
        } else if (rolling && roller == null) {
            roller = new Roller(topView);
        }
        final boolean withActions = walletTransaction == null;
        topView.setInWallet(withActions && walletCollectible == null && sitsInBuiltInWallet(gift));
        topView.setGift(gift, withActions && isMineWithActions(currentAccount, owner_id), withActions && isMineWithActions(currentAccount, host_id), isWorn(currentAccount, getUniqueGift()), getLink() != null, rolling);
        topView.setShowOptions(false);
        if (walletCollectible != null) {
            if (walletCardDelegate != null) {
                topView.setWalletButtons(v -> openWalletTransfer(), walletColorDelegate == null ? null : v -> onWalletColorPressed(), v -> onWalletCardPressed(), true);
                topView.setWalletCard(walletCardDelegate.isOnCard());
            } else {
                topView.setWalletButtons(v -> openWalletTransfer(), walletColorDelegate == null ? null : v -> onWalletColorPressed(), v -> {
                    if (getUniqueGift() != null && getUniqueGift().host_id != null) {
                        onWearPressed(v);
                    } else {
                        getBulletinFactory().createSimpleBulletin(R.raw.info, getString(R.string.Gift2WearWalletHidden)).show();
                    }
                }, gift.host_id != null);
            }
            if (walletColorDelegate != null) {
                topView.setWalletColor(walletColorDelegate.isAllowed(), walletColorDelegate.isApplied());
            }
        }

        final TLGen_StarGiftAttribute_starGiftAttributeModel modelAttribute = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class);

        final SpannableStringBuilder title = new SpannableStringBuilder();
        title.append(gift.title);
        title.append(" ");
        int fromIndex = title.length();
        title.append("#" + LocaleController.formatNumber(gift.num, ','));
        title.setSpan(new RelativeSizeSpan(0.85f), fromIndex, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final TLGen_StarGiftAttribute_starGiftAttributeBackdrop titleBackdrop = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
        if (topView.marketHeader && titleBackdrop != null) {
            title.setSpan(new ForegroundColorSpan(titleBackdrop.text_color | 0xFF000000), fromIndex, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else {
            title.setSpan(new EllipsizeSpanAnimator.TextAlphaSpan(0xBE), fromIndex, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        final CharSequence subtitle;
        if (walletTransaction != null && org.telegram.ui.Wallet.OnchainGiftTransaction.of(walletTransaction) != null) {
            // under the status pill: it keeps the subtitle's place shown
            subtitle = org.telegram.ui.Wallet.OnchainGiftTransaction.of(walletTransaction).sheetStatus();
        } else if (walletTransaction != null) {
            subtitle = getString(walletTransaction.incoming ? R.string.WalletMovedFromProfile : R.string.WalletMovedToProfile);
        } else if (fromObject != null) {
            subtitle = AndroidUtilities.replaceTags(formatString(R.string.UniqueGiftFrom, DialogObject.getShortName(fromObject)));
        } else if (gift.released_by == null && modelAttribute != null) {
            subtitle = modelAttribute.name;
        } else {
            subtitle = null;
        }

        final CharSequence textMessage;
        if (message != null && topView.messageTextPaint != null) {
            CharSequence text = new SpannableStringBuilder(message.text);
            MessageObject.addEntitiesToText(text, message.entities, false, false, false, false);
            text = Emoji.replaceEmoji(text, topView.messageTextPaint.getFontMetricsInt(), false);
            textMessage = MessageObject.replaceAnimatedEmoji(text, message.entities, topView.messageTextPaint.getFontMetricsInt());
        } else {
            textMessage = null;
        }

        topView.setText(0, title, subtitle, releasedByText(gift.released_by), null, fromObject, textMessage);

        ownerTextView = null;
        tableView.clear();
        if (!refunded) {
            if (gift.host_id != null) {
                if (!TextUtils.isEmpty(gift.owner_address)) {
                    final String hostAddress = gift.owner_address;
                    final TableRow row = addAddressRow(tableView, getString(R.string.Gift2HostAddress), hostAddress, resourcesProvider);
                    row.setOnClickListener(v -> {
                        AndroidUtilities.addToClipboard(hostAddress);
                        getBulletinFactory().createSimpleBulletin(R.raw.copy, getString(R.string.WalletAddressCopied)).show(false);
                    });
                }
                if (host_id != 0) {
                    TableRow row = tableView.addRowUserWithEmojiStatus(getString(R.string.Gift2Host), currentAccount, host_id, () -> openProfile(host_id));
                    ownerTextView = ((TableView.TableRowContent) row.getChildAt(1)).getChildAt(0);
                }
            } else {
                if (!TextUtils.isEmpty(gift.owner_address)) {
                    // Design "OutgoingOffer_1 · Gift sheet": the on-chain owner as a monospace address in blocks of 4.
                    final String ownerAddress = gift.owner_address;
                    final TableRow row = addAddressRow(tableView, getString(R.string.Gift2Owner), ownerAddress, resourcesProvider);
                    row.setOnClickListener(v -> {
                        AndroidUtilities.addToClipboard(ownerAddress);
                        getBulletinFactory().createSimpleBulletin(R.raw.copy, getString(R.string.WalletAddressCopied)).show(false);
                    });
                } else if (owner_id == 0 && gift.owner_name != null) {
                    tableView.addRow(getString(R.string.Gift2Owner), gift.owner_name);
                } else if (owner_id != 0) {
                    TableRow row = tableView.addRowUserWithEmojiStatus(getString(R.string.Gift2Owner), currentAccount, owner_id, () -> openProfile(owner_id));
                    ownerTextView = ((TableView.TableRowContent) row.getChildAt(1)).getChildAt(0);
                }
            }
        }
        addAttributeRow(findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class));
        addAttributeRow(findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class));
        addAttributeRow(findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class));
        if (!refunded) {
            if (messageObject != null) {
                if (!messageObjectRepolled) {
                    final TableRow row = tableView.addRow(getString(R.string.Gift2Quantity), "");
                    final TextView rowTextView = (TextView) ((TableView.TableRowContent) row.getChildAt(1)).getChildAt(0);
                    final SpannableStringBuilder sb = new SpannableStringBuilder("x ");
                    final LoadingSpan span = new LoadingSpan(rowTextView, dp(90), 0, resourcesProvider);
                    span.setColors(
                            Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider), .21f),
                            Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider), .08f)
                    );
                    sb.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    rowTextView.setText(sb, TextView.BufferType.SPANNABLE);

                    repollMessage();
                } else {
                    tableView.addRow(getString(R.string.Gift2Quantity), formatPluralStringComma("Gift2QuantityIssued1", gift.availability_issued) + formatPluralStringComma("Gift2QuantityIssued2", gift.availability_total));
                }
            } else {
                tableView.addRow(getString(R.string.Gift2Quantity), formatPluralStringComma("Gift2QuantityIssued1", gift.availability_issued) + formatPluralStringComma("Gift2QuantityIssued2", gift.availability_total));
            }
            if (!TextUtils.isEmpty(gift.slug) && (gift.flags & 256) != 0) {
                final String roundedValue = BillingController.getInstance().formatCurrency(gift.value_amount, gift.value_currency, BillingController.getInstance().getCurrencyExp(gift.value_currency), true);
                final String value = BillingController.getInstance().formatCurrency(gift.value_amount, gift.value_currency);
                final CharSequence weekChange = valueWeekChange(gift);
                tableView.addRow(getString(R.string.GiftValue2), weekChange != null ? weekChange : "~" + roundedValue, getString(R.string.GiftValue2LearnMore), () -> {
                    openValueStats(gift.gift_id, gift.title, getGiftName(), value, gift.getDocument(), gift.slug);
                });
            }
        }
        final TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails details = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails.class);
        if (details != null) {
            SpannableString from = null;
            if ((details.flags & 1) != 0) {
                final long sender_id = DialogObject.getPeerDialogId(details.sender_id);
                from = new SpannableString(DialogObject.getName(sender_id));
                from.setSpan(new ClickableSpan() {
                    @Override
                    public void onClick(@NonNull View widget) {
                        openProfile(sender_id);
                    }
                    @Override
                    public void updateDrawState(@NonNull TextPaint ds) {
                        ds.setColor(ds.linkColor);
                    }
                }, 0, from.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            final long recipient_id = DialogObject.getPeerDialogId(details.recipient_id);
            SpannableString to = new SpannableString(DialogObject.getName(recipient_id));
            to.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    openProfile(recipient_id);
                }
                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    ds.setColor(ds.linkColor);
                }
            }, 0, to.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            CharSequence comment = null;
            if (details.message != null) {
                TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                textPaint.setTextSize(dp(14));

                comment = new SpannableStringBuilder(details.message.text);
                MessageObject.addEntitiesToText(comment, details.message.entities, false, false, false, false);
                comment = Emoji.replaceEmoji(comment, textPaint.getFontMetricsInt(), false);
                comment = MessageObject.replaceAnimatedEmoji(comment, details.message.entities, textPaint.getFontMetricsInt());
            }
            CharSequence date = LocaleController.getInstance().getFormatterYear().format(details.date * 1000L).replaceAll("\\.", "/");
            TableView.TableRowFullContent tableRow;
            CharSequence detailsText;
            if (details.sender_id == details.recipient_id) {
                if (comment == null) {
                    detailsText = formatSpannable(R.string.Gift2AttributeOriginalDetailsSelf, from, date);
                } else {
                    detailsText = formatSpannable(R.string.Gift2AttributeOriginalDetailsSelfComment, from, date, comment);
                }
            } else if (from != null) {
                if (comment == null) {
                    detailsText = formatSpannable(R.string.Gift2AttributeOriginalDetails, from, to, date);
                } else {
                    detailsText = formatSpannable(R.string.Gift2AttributeOriginalDetailsComment, from, to, date, comment);
                }
            } else {
                if (comment == null) {
                    detailsText = formatSpannable(R.string.Gift2AttributeOriginalDetailsNoSender, to, date);
                } else {
                    detailsText = formatSpannable(R.string.Gift2AttributeOriginalDetailsNoSenderComment, to, date, comment);
                }
            }

            final boolean canDelete = (
                isMine(currentAccount, DialogObject.getPeerDialogId(gift.owner_id)) && (
                    savedStarGift != null && savedStarGift.drop_original_details_stars >= 0
                    ||
                    messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique &&
                    ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).drop_original_details_stars >= 0
                )
            );
            if (canDelete) {
                final LinearLayout layout = new LinearLayout(getContext());
                layout.setPadding(dp(12.66f), dp(9.33f), dp(12.66f), dp(9.33f));
                layout.setOrientation(LinearLayout.HORIZONTAL);

                final SpoilersTextView textView = new SpoilersTextView(getContext());
                ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
                ThemeBind.linkTextColor(textView, Theme.key_chat_messageLinkIn, resourcesProvider);
                textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                textView.setGravity(Gravity.LEFT);
                textView.setText(detailsText);
                layout.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 1, Gravity.CENTER_VERTICAL | Gravity.LEFT));

                final ImageView deleteView = new ImageView(getContext());
                deleteView.setScaleType(ImageView.ScaleType.CENTER);
                ThemeBind.selectorBackground(deleteView, Theme.createRadSelectorDrawable(Theme.multAlpha(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), .10f), 6, 6), null, ThemeBind.multAlpha(Theme.key_featuredStickers_addButton, .10f), resourcesProvider);
                deleteView.setImageResource(R.drawable.menu_delete_old);
                ThemeBind.colorFilter(deleteView, Theme.key_featuredStickers_addButton, resourcesProvider, PorterDuff.Mode.SRC_IN);
                ScaleStateListAnimator.apply(deleteView);
                deleteView.setOnClickListener(v -> {
                    showDeleteDescriptionAlert(detailsText);
                });
                layout.addView(deleteView, LayoutHelper.createLinear(32, 32, 0, Gravity.CENTER_VERTICAL | Gravity.RIGHT, 8, 0, 0, 0));

                final TableRow row = new TableRow(getContext());
                TableRow.LayoutParams lp;
                lp = new TableRow.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
                lp.span = 2;
                final TableView.TableRowFullContent cell = new TableView.TableRowFullContent(tableView, layout, true);
                row.addView(cell, lp);
                tableView.addView(row);
            } else {
                tableRow = tableView.addFullRow(detailsText);
                tableRow.setFilled(true);
                SpoilersTextView textView = (SpoilersTextView) tableRow.getChildAt(0);
                textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                textView.setGravity(Gravity.CENTER);
            }
        }

        if (walletTransaction != null) {
            fillWalletTransactionTable();
        }

        if (!(roller != null && roller.isRolling())) {
            if (walletTransaction != null) {
                button.setFilled(true);
                button.setText(getString(R.string.OK), !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> onBackPressed());
            } else if (isMyOnchainLot(gift) && canSellOnchain()) {
                button.setFilled(true);
                button.setText(getString(R.string.Gift2ActionUnlist), !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> openOnchainUnlist());
            } else if (!isMine(currentAccount, DialogObject.getPeerDialogId(gift.owner_id)) && gift.resell_amount != null && !isHiddenOnchainLot(currentAccount, gift)) {
                button.setFilled(true);
                setButtonTextResale(gift);
                button.setOnClickListener(v -> onBuyPressed());
            } else if (offerToBuyButton && (canOfferOnchain() || OnchainGiftOffers.canOfferOffchain(gift))) {
                button.setFilled(true);
                final SpannableStringBuilder sb = new SpannableStringBuilder("$ ");
                sb.setSpan(new ColoredImageSpan(R.drawable.settings_dollar_circle), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(R.string.GiftOfferToBuyMenu));
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> {
                    if (canOfferOnchain()) {
                        showOnchainOfferSheet();
                    } else {
                        showGiftOfferSheet();
                    }
                });
            } else if (upgradedOnce && viewPager != null && giftsList != null && getListPosition() >= 0 && giftsList.findGiftToUpgrade(getListPosition()) >= 0) {
                button.setFilled(false);
                final int index = giftsList.findGiftToUpgrade(getListPosition());
                SpannableStringBuilder sb = new SpannableStringBuilder();
                sb.append(getString(R.string.Gift2UpgradeNext));
                final Object nextGift = giftsList.get(index);
                if (nextGift instanceof TLGen_SavedStarGift && ((TLGen_SavedStarGift) nextGift).gift != null) {
                    final TLRPC.Document giftDocument = ((TLGen_SavedStarGift) nextGift).gift.getDocument();
                    if (giftDocument != null) {
                        sb.append(" e");
                        sb.setSpan(new AnimatedEmojiSpan(giftDocument, button.getTextPaint().getFontMetricsInt()), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> {
                    overrideNextIndex = index;
                    viewPager.scrollToPosition(viewPager.getCurrentPosition() + (index > getListPosition() ? +1 : -1));
                });
            } else {
                button.setFilled(true);
                button.setText(getString(R.string.OK), !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> onBackPressed());
            }
        }

        actionBar.setTitle(getTitle());

        if (roller != null) {
            if (roller.set(gift, rolling, () -> {
                final ImageReceiver fromImageView = roller.modelRoller != null && roller.modelRoller.current != null ? roller.modelRoller.current.imageReceiver : null;
                final BackupImageView toImageView = topView.imageView[0];
                if (fromImageView != null && toImageView != null && toImageView.getImageReceiver() != null) {
                    final RLottieDrawable fromAnimation = fromImageView.getLottieAnimation();
                    final RLottieDrawable toAnimation = toImageView.getImageReceiver().getLottieAnimation();
                    if (toAnimation != null && fromAnimation != null) {
                        toAnimation.setProgress(fromAnimation.getProgress(), false);
                    } else if (toAnimation == null && fromAnimation != null) {
                        fromImageView.clearImage();
                        toImageView.setImageDrawable(fromAnimation);
                    }
                }

                topView.imageLayout.setAlpha(1.0f);
                topView.imagesRollView.setAlpha(0.0f);

                if (upgradedOnce && viewPager != null && giftsList != null && getListPosition() >= 0 && giftsList.findGiftToUpgrade(getListPosition()) >= 0) {
                    button.setFilled(false);
                    final int index = giftsList.findGiftToUpgrade(getListPosition());
                    SpannableStringBuilder sb = new SpannableStringBuilder();
                    sb.append(getString(R.string.Gift2UpgradeNext));
                    final Object nextGift = giftsList.get(index);
                    if (nextGift instanceof TLGen_SavedStarGift && ((TLGen_SavedStarGift) nextGift).gift != null) {
                        final TLRPC.Document giftDocument = ((TLGen_SavedStarGift) nextGift).gift.getDocument();
                        if (giftDocument != null) {
                            sb.append(" e");
                            sb.setSpan(new AnimatedEmojiSpan(giftDocument, button.getTextPaint().getFontMetricsInt()), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        }
                    }
                    button.setText(sb, true);
                    button.setSubText(null, true);
                    button.setOnClickListener(v -> {
                        overrideNextIndex = index;
                        viewPager.scrollToPosition(viewPager.getCurrentPosition() + (index > getListPosition() ? +1 : -1));
                    });
                } else {
                    button.setFilled(true);
                    button.setText(getString(R.string.OK), true);
                    button.setSubText(null, true);
                    button.setOnClickListener(v -> onBackPressed());
                }
            }, () -> {
                String product = "";
                if (getGift() != null) {
                    product = getGift().title + " #" + LocaleController.formatNumber(getGift().num, ',');
                }
                getBulletinFactory()
                    .createSimpleBulletin(R.raw.gift_upgrade, getString(R.string.Gift2UpgradedTitle), AndroidUtilities.replaceTags(formatString(R.string.Gift2UpgradedText, product)))
                    .setDuration(Bulletin.DURATION_PROLONG)
                    .ignoreDetach()
                    .show();

                if (fireworksOverlay != null) {
                    fireworksOverlay.start(true);
                }
            })) {
                topView.imageLayout.setAlpha(0.0f);
                topView.imagesRollView.setAlpha(1.0f);

                button.setText(getString(R.string.GiftSkipAnimation), true);
                button.setFilled(true);
                button.setOnClickListener(v -> {
                    roller.skip();
                });

                recyclerListView.scrollToPosition(adapter.getItemCount() - 1);
                recyclerListView.post(() -> {
                    recyclerListView.scrollToPosition(adapter.getItemCount() - 1);
                });
            }
        }
    }

    private void showDeleteDescriptionAlert(CharSequence text) {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        final TLGen_InputSavedStarGift inputGift = getInputStarGift();
        if (inputGift == null || gift == null) return;

        final TLGen_InputInvoice_inputInvoiceStarGiftDropOriginalDetails invoice = new TLGen_InputInvoice_inputInvoiceStarGiftDropOriginalDetails();
        invoice.stargift = inputGift;

        final TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
        req.invoice = invoice;
        final JSONObject themeParams = BotWebViewSheet.makeThemeParams(resourcesProvider);
        if (themeParams != null) {
            req.theme_params = new TLGen_DataJSON();
            req.theme_params.data = themeParams.toString();
        }

        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (res instanceof TLGen_payments_PaymentForm) {
                final TLGen_payments_PaymentForm form = (TLGen_payments_PaymentForm) res;

                long _stars = 0;
                for (TLGen_LabeledPrice price : form.invoice.prices) {
                    _stars += price.amount;
                }
                final long stars = _stars;

                final LinearLayout layout = new LinearLayout(getContext());
                layout.setOrientation(LinearLayout.VERTICAL);
                layout.setPadding(dp(23), 0, dp(23), 0);

                final TextView textView = TextHelper.makeTextView(getContext(), 16, Theme.key_dialogTextBlack, false);
                textView.setText(getString(R.string.Gift2RemoveDescriptionText));
                layout.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 16));

                final TableView tableView = new TableView(getContext(), resourcesProvider);
                final TableView.TableRowFullContent tableRow = tableView.addFullRow(text);
                tableRow.setFilled(true);
                SpoilersTextView textView2 = (SpoilersTextView) tableRow.getChildAt(0);
                textView2.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
                textView2.setGravity(Gravity.CENTER);
                layout.addView(tableView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0));

                new AlertDialog.Builder(getContext(), resourcesProvider)
                    .setTitle(getString(R.string.Gift2RemoveDescriptionTitle))
                    .setView(layout)
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .setPositiveButton(replaceStars(formatString(R.string.Gift2RemoveDescriptionButton, (int) stars)), (di, w) -> {
                        if (gift == null) return;

                        final Browser.Progress progress = di.makeButtonLoading(AlertDialog.BUTTON_POSITIVE);
                        progress.init();

                        final TLMethod_payments_sendStarsForm req2 = new TLMethod_payments_sendStarsForm();
                        req2.form_id = form.form_id;
                        req2.invoice = invoice;
                        ConnectionsManager.getInstance(currentAccount).sendRequest(req2, (res2, err2) -> AndroidUtilities.runOnUIThread(() -> {
                            progress.end();
                            di.dismiss();

                            if (res2 instanceof TLGen_payments_PaymentResult_paymentResult) {
                                for (int i = 0; i < gift.attributes.size(); ++i) {
                                    if (gift.attributes.get(i) instanceof TLGen_StarGiftAttribute_starGiftAttributeOriginalDetails) {
                                        gift.attributes.remove(i);
                                        i--;
                                    }
                                }
                                set(gift, savedStarGift != null ? savedStarGift.refunded : false);

                                AndroidUtilities.runOnUIThread(() -> {
                                    getBulletinFactory()
                                        .createSimpleBulletin(R.raw.ic_delete, AndroidUtilities.replaceTags(formatString(R.string.GiftRemovedDescription, gift.title + " #" + gift.num)))
                                        .show();
                                });
                            } else if (err2 != null && "BALANCE_TOO_LOW".equalsIgnoreCase(err2.text)) {
                                new StarsIntroActivity.StarsNeededSheet(getContext(), resourcesProvider, stars, StarsIntroActivity.StarsNeededSheet.TYPE_REMOVE_GIFT_DESCRIPTION, null, () -> {
                                    showDeleteDescriptionAlert(text);
                                }, 0).show();
                            } else if (err2 != null) {
                                getBulletinFactory().showForError(err2);
                            }
                        }));
                    })
                    .show();

            } else if (err != null) {
                getBulletinFactory().showForError(err);
            }
        }));
    }

    private void setButtonTextResale(TL_stars.StarGift gift) {
        final AmountUtils.Amount stars = gift.getResellAmount(AmountUtils.Currency.STARS);
        if (gift.resale_ton_only) {
            final AmountUtils.Amount ton = gift.getResellAmount(AmountUtils.Currency.TON);
            button.setText(StarsIntroActivity.whiteGram(true, StarsIntroActivity.replaceStars(true, LocaleController.formatString(R.string.ResellGiftBuyTON, ton.asFormatString()))), !firstSet);
            // "Equal to N Stars" only for a lot Stars can pay for: an on-chain lot is paid in Grams from the wallet
            button.setSubText(OnchainGiftSale.isOnchainLot(gift) ? null : StarsIntroActivity.replaceStars(formatPluralStringComma("ResellGiftBuyEq", (int) stars.asDecimal())), !firstSet);
        } else {
            button.setText(StarsIntroActivity.replaceStars(formatPluralStringComma("ResellGiftBuy", (int) stars.asDecimal())), !firstSet);
            // "or N TON" only when the purchase alert offers paying this lot with Grams from the wallet
            final AmountUtils.Amount ton = gift.getResellAmount(AmountUtils.Currency.TON);
            final boolean grams = gift instanceof TL_stars.TL_starGiftUnique && ton != null && ton.asNano() > 0
                && OnchainGiftSale.canPayStarsLotFromWallet(currentAccount, (TL_stars.TL_starGiftUnique) gift, getResaleRecipient());
            button.setSubText(grams ? StarsIntroActivity.whiteGram(true, StarsIntroActivity.replaceStars(true, LocaleController.formatString(R.string.ResellGiftBuyOrTON, ton.asFormatString()))) : null, !firstSet);
        }
    }

    /** Who a resale purchase from this sheet is for: the chat it was opened from with a gift for someone, else oneself. */
    private long getResaleRecipient() {
        return slugStarGift != null && resale && dialogId != 0 ? dialogId : UserConfig.getInstance(currentAccount).getClientUserId();
    }

    public boolean isSaved() {
        if (messageObject != null && messageObject.messageOwner != null) {
            TLGen_MessageAction _action = messageObject.messageOwner.action;
            if (_action instanceof TLGen_MessageAction_messageActionStarGift) {
                return ((TLGen_MessageAction_messageActionStarGift) _action).saved;
            } else if (_action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                return ((TLGen_MessageAction_messageActionStarGiftUnique) _action).saved;
            }
        } else if (savedStarGift != null) {
            return !savedStarGift.unsaved;
        }
        return false;
    }

    private Runnable onGiftUpdatedListener;
    public StarGiftSheet setOnGiftUpdatedListener(Runnable listener) {
        onGiftUpdatedListener = listener;
        return this;
    }

    public StarGiftSheet set(TLGen_SavedStarGift savedStarGift, StarsController.IGiftsList list) {
        if (savedStarGift == null) {
            return this;
        }

        this.myProfile = isMine(currentAccount, dialogId);
        this.savedStarGift = savedStarGift;
        this.giftsList = list;
        this.messageObject = null;

        if (!rolling && roller != null && roller.isRolling() && roller.rollingGift != null) {
            roller.detach();
            roller = null;
            topView.imageLayout.setVisibility(View.VISIBLE);
            topView.imagesRollView.setVisibility(View.INVISIBLE);
        }

        actionView.set(currentAccount, savedStarGift);

        final String name = DialogObject.getShortName(dialogId);

        final long from_id = DialogObject.getPeerDialogId(savedStarGift.from_id);
        final boolean fromBot = UserObject.isBot(MessagesController.getInstance(currentAccount).getUser(from_id));
        final int within = (int) MessagesController.getInstance(currentAccount).config.stargiftsConvertPeriodMax.getSeconds() - (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - savedStarGift.date);
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        final long fromId = (savedStarGift.flags & 2) != 0 ? from_id : UserObject.ANONYMOUS;
        final boolean isForChannel = dialogId < 0;
        final String owner_address, gift_address;
        final TLRPC.TL_textWithEntities message = savedStarGift.message;
        final boolean hosted;

        boolean refunded = savedStarGift.refunded, self = false;

        if (savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
            owner_address = savedStarGift.gift.owner_address;
            gift_address = savedStarGift.gift.gift_address;
            hosted = savedStarGift.gift.host_id != null;
            TL_stars.TL_starGiftUnique starGiftUnique = (TL_stars.TL_starGiftUnique) savedStarGift.gift;
            set(starGiftUnique, refunded, !savedStarGift.name_hidden ?
                MessagesController.getInstance(currentAccount).getUserOrChat(DialogObject.getPeerDialogId(savedStarGift.from_id)) : null,
                savedStarGift.message);
        } else {
            self = myProfile && selfId == fromId && dialogId >= 0;
            owner_address = null;
            gift_address = null;
            hosted = false;

                    topView.setGift(savedStarGift.gift, false, false, isWorn(currentAccount, getUniqueGift()), getLink() != null, false);
            topView.setShowOptions(canDelete());
            tableView.clear();
            if (self) {
                title = savedStarGift.gift_num != 0 && savedStarGift.gift != null && savedStarGift.gift.title != null ?
                    savedStarGift.gift.title + " #" + formatNumber(savedStarGift.gift_num, ',') : getString(R.string.Gift2TitleSaved);

                topView.setText(0, title, refunded ? null :
                    savedStarGift.can_upgrade ? AndroidUtilities.replaceTags(getString(R.string.Gift2SelfInfoUpgrade)) :
                    savedStarGift.convert_stars > 0 ? AndroidUtilities.replaceTags(formatPluralStringComma("Gift2SelfInfoConvert", (int) savedStarGift.convert_stars)) :
                    AndroidUtilities.replaceTags(getString(R.string.Gift2SelfInfo)),
                    null, releasedByText(savedStarGift.gift)
                );
            } else if (isForChannel && !myProfile) {
                topView.setText(0, title = getString(R.string.Gift2TitleProfile), null, null, releasedByText(savedStarGift.gift.released_by));
            } else if ((!myProfile || savedStarGift.can_upgrade) && savedStarGift.upgrade_stars > 0) {
                topView.setText(0,
                        title = getString(myProfile ? R.string.Gift2TitleReceived : R.string.Gift2TitleProfile),
                    refunded ? null : myProfile ? getString(R.string.Gift2InfoInFreeUpgrade) : null,
                    null, releasedByText(savedStarGift.gift)
                );
            } else {
                title = savedStarGift.gift_num != 0 && savedStarGift.gift != null && savedStarGift.gift.title != null ?
                        savedStarGift.gift.title + " #" + formatNumber(savedStarGift.gift_num, ',') : getString(myProfile ? R.string.Gift2TitleReceived : R.string.Gift2TitleProfile);

                topView.setText(
                    0,
                    title,
                    refunded || !myProfile ? null :
                        TextUtils.concat(
                            AndroidUtilities.replaceTags(fromBot || !canConvert() ? (
                                myProfile ?
                                    savedStarGift.unsaved ? LocaleController.getString(isForChannel ? R.string.Gift2Info2ChannelKeep : R.string.Gift2Info2BotKeep) : LocaleController.getString(isForChannel ? R.string.Gift2Info2ChannelRemove : R.string.Gift2Info2BotRemove) :
                                    formatString(savedStarGift.can_upgrade && savedStarGift.upgrade_stars > 0 ? R.string.Gift2Info2OutUpgrade : R.string.Gift2Info2OutExpired, name)
                            ) : myProfile ?
                                formatPluralStringComma(within <= 0 ? (isForChannel ? "Gift2Info2ChannelExpired" : "Gift2Info2Expired") : (isForChannel ? "Gift2Info3Channel" : "Gift2Info3"), (int) savedStarGift.convert_stars) :
                                formatPluralStringComma("Gift2Info2Out", (int) savedStarGift.convert_stars, name)
                            ),
                            " ",
                            ((fromBot || !canConvert()) ? "" :
                                AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2More).replace(' ', ' '), () -> {
                                    new ExplainStarsSheet(getContext()).show();
                                }), true)
                            )
                        ),
                    null, releasedByText(savedStarGift.gift)
                );
            }

            if (selfId != fromId || isForChannel) {
                final TLGen_User fromUser = MessagesController.getInstance(currentAccount).getUser(fromId);
                tableView.addRowUser(getString(R.string.Gift2From), currentAccount, fromId, () -> openProfile(fromId), fromId != selfId && fromId != UserObject.ANONYMOUS && !fromBot && !UserObject.isDeleted(fromUser) && !isForChannel ? getString(R.string.Gift2ButtonSendGift) : null, () -> {
                    openGiftSheet(fromId);
                });
            }
            tableView.addRow(getString(R.string.StarsTransactionDate), LocaleController.formatString(R.string.formatDateAtTime, LocaleController.getInstance().getFormatterGiveawayCard().format(new Date(savedStarGift.date * 1000L)), LocaleController.getInstance().getFormatterDay().format(new Date(savedStarGift.date * 1000L))));
            tableView.addRow(getString(R.string.Gift2Value), replaceStarsWithPlain(TextUtils.concat("⭐️ " + LocaleController.formatNumber(savedStarGift.gift.stars + savedStarGift.upgrade_stars, ','), " ", canConvert() && !refunded ? ButtonSpan.make(formatPluralStringComma("Gift2ButtonSell", (int) savedStarGift.convert_stars), this::convert, resourcesProvider) : ""), .8f));
            if (savedStarGift.gift.limited && !refunded) {
                addAvailabilityRow(tableView, currentAccount, savedStarGift.gift, resourcesProvider);
            }
//            if (!refunded && savedStarGift.can_upgrade) {
//                tableView.addRow(getString(R.string.Gift2Status), getString(R.string.Gift2StatusNonUnique), getString(R.string.Gift2StatusUpgrade), this::openUpgrade);
//            }
            if (savedStarGift.message != null && !TextUtils.isEmpty(savedStarGift.message.text) && !refunded) {
                tableView.addFullRow(savedStarGift.message.text, savedStarGift.message.entities);
            }

            if (myProfile && savedStarGift.can_upgrade) {
                SpannableStringBuilder sb = new SpannableStringBuilder("^  ");
                if (upgradeIconSpan == null) {
                    upgradeIconSpan = new ColoredImageSpan(new UpgradeIcon(button, Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)));
                }
                sb.setSpan(upgradeIconSpan, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(
                    savedStarGift.upgrade_stars > 0 ?
                        getString(R.string.Gift2UpgradeButtonFree) :
                        getString(R.string.Gift2UpgradeButtonGift)
                );
                button.setFilled(true);
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> openUpgrade());
            } else if (upgradedOnce && myProfile && viewPager != null && giftsList != null && getListPosition() >= 0 && giftsList.findGiftToUpgrade(getListPosition()) >= 0) {
                button.setFilled(false);
                final int index = giftsList.findGiftToUpgrade(getListPosition());
                SpannableStringBuilder sb = new SpannableStringBuilder();
                sb.append(getString(R.string.Gift2UpgradeNext));
                final Object nextGift = giftsList.get(index);
                if (nextGift instanceof TLGen_SavedStarGift && ((TLGen_SavedStarGift) nextGift).gift != null) {
                    final TLRPC.Document giftDocument = ((TLGen_SavedStarGift) nextGift).gift.getDocument();
                    if (giftDocument != null) {
                        sb.append(" e");
                        sb.setSpan(new AnimatedEmojiSpan(giftDocument, button.getTextPaint().getFontMetricsInt()), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> {
                    overrideNextIndex = index;
                    viewPager.scrollToPosition(viewPager.getCurrentPosition() + (index > getListPosition() ? +1 : -1));
                });
            } else if (savedStarGift.gift instanceof TL_stars.TL_starGift && !TextUtils.isEmpty(savedStarGift.prepaid_upgrade_hash)) {
                SpannableStringBuilder sb = new SpannableStringBuilder("^  ");
                if (upgradeIconSpan == null) {
                    upgradeIconSpan = new ColoredImageSpan(new UpgradeIcon(button, Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)));
                }
                sb.setSpan(upgradeIconSpan, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(R.string.Gift2GiftAnUpgrade));
                button.setFilled(true);
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> {
                    openUpgrade();
                });
            } else {
                button.setFilled(true);
                button.setText(getString(R.string.OK), !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> onBackPressed());
            }
        }

        if (savedStarGift.refunded) {
            beforeTableTextView.setVisibility(View.VISIBLE);
            beforeTableTextView.setText(getString(R.string.Gift2Refunded));
            ThemeBind.textColor(beforeTableTextView, Theme.key_text_RedBold, resourcesProvider);
        } else if (hosted && !TextUtils.isEmpty(owner_address) && !TextUtils.isEmpty(gift_address)) {
            beforeTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2InBlockchain), () -> {
                Browser.openUrlInSystemBrowser(getContext(), MessagesController.getInstance(currentAccount).config.tonBlockchainExplorerUrl.get() + gift_address);
            }), true, dp(8f / 3f), dp(.66f)));
            beforeTableTextView.setVisibility(View.VISIBLE);
            ThemeBind.textColor(beforeTableTextView, Theme.key_dialogTextGray2, resourcesProvider);
        } else if (TextUtils.isEmpty(owner_address) && TextUtils.isEmpty(gift_address) && myProfile && savedStarGift.gift instanceof TL_stars.TL_starGift && savedStarGift.name_hidden) {
            beforeTableTextView.setVisibility(View.VISIBLE);
            beforeTableTextView.setText(getString(
                (message != null && !TextUtils.isEmpty(message.text)) ? R.string.Gift2InSenderMessageHidden2 : R.string.Gift2InSenderHidden2)
            );
            ThemeBind.textColor(beforeTableTextView, Theme.key_dialogTextGray2, resourcesProvider);
        } else {
            beforeTableTextView.setVisibility(View.GONE);
        }

        if (!hosted && !TextUtils.isEmpty(owner_address) && !TextUtils.isEmpty(gift_address)) {
            afterTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2InBlockchain), () -> {
                Browser.openUrlInSystemBrowser(getContext(), MessagesController.getInstance(currentAccount).config.tonBlockchainExplorerUrl.get() + gift_address);
            }), true, dp(8f / 3f), dp(.66f)));
            afterTableTextView.setVisibility(View.VISIBLE);
        } else if (myProfile && isMine(currentAccount, dialogId)) {
            if (dialogId >= 0) {
                final SpannableStringBuilder sb = new SpannableStringBuilder();
                if (savedStarGift.unsaved) {
                    sb.append(". ");
                    final ColoredImageSpan span = new ColoredImageSpan(R.drawable.mini_gift_hidden);
                    sb.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                sb.append(AndroidUtilities.replaceSingleTag(getString(!savedStarGift.unsaved ? R.string.Gift2ProfileVisible4 : R.string.Gift2ProfileInvisible4), this::toggleShow));
                afterTableTextView.setText(AndroidUtilities.replaceArrows(sb, true, dp(8f / 3f), dp(.66f)));
            } else {
                afterTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(!savedStarGift.unsaved ? R.string.Gift2ChannelProfileVisible3 : R.string.Gift2ChannelProfileInvisible3), this::toggleShow), true, dp(8f / 3f), dp(.66f)));
            }
            afterTableTextView.setVisibility(View.VISIBLE);
        } else {
            afterTableTextView.setVisibility(View.GONE);
        }

        if (firstSet) {
            switchPage(PAGE_INFO, false);
            layoutManager.scrollToPosition(1);
            firstSet = false;
        }

        actionBar.setTitle(getTitle());
        updateViewPager();

        return this;
    }

    public TL_stars.TL_starGiftUnique getUniqueGift() {
        final TL_stars.StarGift gift = getGift();
        if (gift instanceof TL_stars.TL_starGiftUnique) {
            return (TL_stars.TL_starGiftUnique) gift;
        }
        return null;
    }

    public String getGiftName() {
        final TL_stars.StarGift gift = getGift();
        if (gift instanceof TL_stars.TL_starGiftUnique) {
            final TL_stars.TL_starGiftUnique uniqueGift = (TL_stars.TL_starGiftUnique) gift;
            return uniqueGift.title + " #" + LocaleController.formatNumber(uniqueGift.num, ',');
        }
        return "";
    }

    public static String getGiftName(TL_stars.StarGift gift) {
        if (gift instanceof TL_stars.TL_starGiftUnique) {
            final TL_stars.TL_starGiftUnique uniqueGift = (TL_stars.TL_starGiftUnique) gift;
            return uniqueGift.title + " #" + LocaleController.formatNumber(uniqueGift.num, ',');
        } else if (gift instanceof TL_stars.TL_starGift) {
            if (!TextUtils.isEmpty(gift.title)) {
                return gift.title;
            }
        }
        return getString(R.string.Gift2Gift);
    }

    public TL_stars.StarGift getGift() {
        if (messageObject != null) {
            if (messageObject.messageOwner == null) return null;
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                return ((TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action).gift;
            } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                return ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).gift;
            }
        } else if (savedStarGift != null) {
            return savedStarGift.gift;
        } else if (slugStarGift != null) {
            return slugStarGift;
        }
        return null;
    }

    public boolean showCraft() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null || gift.crafted) return false;
        if (craftsFromWallet()) return true;
        if (!isMineWithActions(currentAccount, DialogObject.getPeerDialogId(gift.owner_id))) return false;
        if (messageObject != null) {
            if (messageObject.messageOwner == null) return false;
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                return ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).can_craft_at > 0;
            } else {
                return false;
            }
        } else if (savedStarGift != null && savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
            return savedStarGift.can_craft_at > 0;
        } else {
            return false;
        }
    }

    /**
     * A gift of the own built-in wallet crafts as a profile one does: it is moved to the profile under the hood once
     * the craft is started, the result stays there.
     */
    private boolean craftsFromWallet() {
        return MessagesController.getInstance(currentAccount).config.walletAvailable.get() && GramWallet.isCraftable(walletNft());
    }

    public boolean canCraft() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null || gift.crafted) return false;
        // on sale on chain the NFT is in the sale contract: it is unlisted first
        if (OnchainGiftSale.isOnchainLot(gift)) return false;
        if (craftsFromWallet()) return true;
        if (!isMineWithActions(currentAccount, DialogObject.getPeerDialogId(gift.owner_id))) return false;
        int can_craft_at;
        if (messageObject != null) {
            if (messageObject.messageOwner == null) return false;
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                can_craft_at = ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).can_craft_at;
            } else {
                return false;
            }
        } else if (savedStarGift != null && savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
            can_craft_at = savedStarGift.can_craft_at;
        } else {
            return false;
        }
        final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
        return can_craft_at > 0 && now >= can_craft_at;
    }

    private boolean nextButtonCrafting;

    public StarGiftSheet set(MessageObject messageObject) {
        return set(messageObject, null);
    }

    public StarGiftSheet set(MessageObject messageObject, StarsController.IGiftsList list) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return this;
        }

        this.myProfile = false;
        this.savedStarGift = null;
        this.messageObject = messageObject;
        this.giftsList = list;
        boolean converted, saved, out, refunded, name_hidden;

        actionView.set(messageObject);

        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        final boolean self = messageObject.getDialogId() == selfId;
        TL_stars.StarGift stargift;
        TLRPC.TL_textWithEntities message;
        TLGen_Peer auctionPeer = null;
        if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift || messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique && ((TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action).gift instanceof TL_stars.TL_starGift) {
            if (!rolling && roller != null && roller.isRolling() && roller.rollingGift != null) {
                roller.detach();
                roller = null;
                topView.imageLayout.setVisibility(View.VISIBLE);
                topView.imagesRollView.setVisibility(View.INVISIBLE);
            }

            out = messageObject.isOutOwner();
            if (self) {
                out = false;
            }
            final int date = messageObject.messageOwner.date;
            boolean can_upgrade, upgraded, prepaid_upgrade;
            long convert_stars, upgrade_stars;
            TLGen_Peer from_id, peer;
            String prepaid_upgrade_hash;
            int giftNum = 0;
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                converted = action.converted;
                saved = action.saved;
                refunded = action.refunded;
                name_hidden = action.name_hidden;
                stargift = action.gift;
                can_upgrade = action.can_upgrade;
                convert_stars = action.convert_stars;
                upgrade_stars = action.upgrade_stars;
                message = action.message;
                upgraded = action.upgraded;
                from_id = action.from_id;
                peer = action.peer;
                prepaid_upgrade = action.prepaid_upgrade;
                prepaid_upgrade_hash = action.prepaid_upgrade_hash;
                auctionPeer = action.auction_acquired ? action.to_id : null;
                giftNum = action.gift_num;
            } else {
                final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
                converted = false;
                saved = action.saved;
                refunded = action.refunded;
                name_hidden = false;
                stargift = action.gift;
                can_upgrade = false;
                convert_stars = 0;
                upgrade_stars = 0;
                message = null;
                upgraded = true;
                from_id = action.from_id;
                peer = action.peer;
                prepaid_upgrade = false;
                prepaid_upgrade_hash = null;
            }

            final String name = DialogObject.getShortName(dialogId);
            final boolean fromBot = UserObject.isBot(MessagesController.getInstance(currentAccount).getUser(dialogId));
            final boolean isForChannel = peer != null && DialogObject.getPeerDialogId(peer) < 0;

            topView.setGift(stargift, false, false, isWorn(currentAccount, getUniqueGift()), getLink() != null, false);
            topView.setShowOptions(canDelete());
            if (self) {
                title = giftNum != 0 && stargift != null && stargift.title != null ?
                    stargift.title + " #" + formatNumber(giftNum, ',') : getString(R.string.Gift2TitleSaved);

                topView.setText(0, title, refunded ? null :
                    can_upgrade ? AndroidUtilities.replaceTags(getString(R.string.Gift2SelfInfoUpgrade)) :
                    convert_stars > 0 ? AndroidUtilities.replaceTags(formatPluralStringComma(converted ? "Gift2SelfInfoConverted" : "Gift2SelfInfoConvert", (int) convert_stars)) :
                    AndroidUtilities.replaceTags(getString(R.string.Gift2SelfInfo)),
                    null, releasedByText(stargift)
                );
            } else if (isForChannel && !myProfile) {
                topView.setText(0, getString(R.string.Gift2TitleProfile), null, null, releasedByText(stargift));
            } else if ((out || can_upgrade) && upgrade_stars > 0) {
                topView.setText(0,
                    title = getString(out ? R.string.Gift2TitleSent : R.string.Gift2TitleReceived),
                    refunded ? null : !out ? getString(R.string.Gift2InfoInFreeUpgrade) : formatString(R.string.Gift2InfoFreeUpgrade, name),
                    null, releasedByText(stargift)
                );
            } else {
                title = giftNum != 0 && stargift != null && stargift.title != null ?
                        stargift.title + " #" + formatNumber(giftNum, ',') : getString(out ? R.string.Gift2TitleSent : R.string.Gift2TitleReceived);

                topView.setText(
                    0,
                    title,
                    refunded ? null : TextUtils.concat(
                        AndroidUtilities.replaceTags(fromBot || !canSomeoneConvert() ? (
                            out ?
                                formatString(can_upgrade && upgrade_stars > 0 ? R.string.Gift2Info2OutUpgrade : R.string.Gift2Info2OutExpired, name) :
                                getString(!saved ? (isForChannel ? R.string.Gift2Info2ChannelKeep : R.string.Gift2Info2BotKeep) : (isForChannel ? R.string.Gift2Info2ChannelRemove : R.string.Gift2Info2BotRemove))
                        ) : out ?
                            can_upgrade && upgrade_stars > 0 ? formatString(R.string.Gift2Info2OutUpgrade, name) : saved && !converted ? formatString(R.string.Gift2InfoOutPinned, name) : formatPluralStringComma(converted ? "Gift2InfoOutConverted" : "Gift2InfoOut", (int) convert_stars, name) :
                            formatPluralStringComma(converted ? (isForChannel ? "Gift2InfoChannelConverted" : "Gift2InfoConverted") : (isForChannel ? "Gift2Info3Channel" : "Gift2Info3"), (int) convert_stars)
                        ),
                        " ",
                        ((fromBot || !canConvert()) ? "" :
                            AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2More).replace(' ', ' '), () -> {
                                new ExplainStarsSheet(getContext()).show();
                            }), true)
                        )
                    ),
                    null, releasedByText(stargift)
                );
            }
            tableView.clear();
            final long fromId = from_id != null ? DialogObject.getPeerDialogId(from_id) : out ? selfId : dialogId;
            final long toId = peer != null ? DialogObject.getPeerDialogId(peer) : out ? dialogId : selfId;
            final TLGen_User fromUser = MessagesController.getInstance(currentAccount).getUser(fromId);
            if (auctionPeer != null) {
                long auctionToDid = DialogObject.getPeerDialogId(auctionPeer);
                tableView.addRowUser(getString(R.string.Gift2To), currentAccount, auctionToDid, () -> openProfile(auctionToDid), null, isForChannel ? null : () -> {
                    openGiftSheet(auctionToDid);
                });
            } else {
                if (fromId != selfId || prepaid_upgrade || isForChannel) {
                    tableView.addRowUser(getString(R.string.Gift2From), currentAccount, fromId, () -> openProfile(fromId), fromId != selfId && fromId != UserObject.ANONYMOUS && !UserObject.isDeleted(fromUser) && !fromBot && !isForChannel ? getString(R.string.Gift2ButtonSendGift) : null, isForChannel ? null : () -> {
                        openGiftSheet(fromId);
                    });
                }
                if (toId != selfId || isForChannel) {
                    tableView.addRowUser(getString(R.string.Gift2To), currentAccount, toId, () -> openProfile(toId), null, isForChannel ? null : () -> {
                        openGiftSheet(toId);
                    });
                }
            }
            tableView.addRowDateTime(getString(R.string.StarsTransactionDate), date);
            if (stargift.stars > 0) {
                tableView.addRow(getString(R.string.Gift2Value), replaceStarsWithPlain(TextUtils.concat("⭐️ " + LocaleController.formatNumber(stargift.stars + upgrade_stars, ','), " ", canConvert() && !refunded ? ButtonSpan.make(formatPluralStringComma("Gift2ButtonSell", (int) convert_stars), this::convert, resourcesProvider) : ""), .8f));
            }
            if (stargift != null && stargift.limited && !refunded) {
                addAvailabilityRow(tableView, currentAccount, stargift, resourcesProvider);
            }
            if (message != null && !TextUtils.isEmpty(message.text) && !refunded) {
                tableView.addFullRow(message.text, message.entities);
            }

            if (!out && can_upgrade && !refunded) {
                SpannableStringBuilder sb = new SpannableStringBuilder("^  ");
                if (upgradeIconSpan == null) {
                    upgradeIconSpan = new ColoredImageSpan(new UpgradeIcon(button, Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)));
                }
                sb.setSpan(upgradeIconSpan, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(
                    upgrade_stars > 0 ?
                        getString(R.string.Gift2UpgradeButtonFree) :
                        getString(R.string.Gift2UpgradeButtonGift)
                );
                button.setFilled(true);
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> openUpgrade());
            } else if (upgradedOnce && viewPager != null && giftsList != null && getListPosition() >= 0 && giftsList.findGiftToUpgrade(getListPosition()) >= 0) {
                button.setFilled(false);
                final int index = giftsList.findGiftToUpgrade(getListPosition());
                SpannableStringBuilder sb = new SpannableStringBuilder();
                sb.append(getString(R.string.Gift2UpgradeNext));
                final Object nextGift = giftsList.get(index);
                if (nextGift instanceof TLGen_SavedStarGift && ((TLGen_SavedStarGift) nextGift).gift != null) {
                    final TLRPC.Document giftDocument = ((TLGen_SavedStarGift) nextGift).gift.getDocument();
                    if (giftDocument != null) {
                        sb.append(" e");
                        sb.setSpan(new AnimatedEmojiSpan(giftDocument, button.getTextPaint().getFontMetricsInt()), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> {
                    overrideNextIndex = index;
                    viewPager.scrollToPosition(viewPager.getCurrentPosition() + (index > getListPosition() ? +1 : -1));
                });
            } else if (stargift instanceof TL_stars.TL_starGift && !TextUtils.isEmpty(prepaid_upgrade_hash)) {
                SpannableStringBuilder sb = new SpannableStringBuilder("^  ");
                if (upgradeIconSpan == null) {
                    upgradeIconSpan = new ColoredImageSpan(new UpgradeIcon(button, Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)));
                }
                sb.setSpan(upgradeIconSpan, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.append(getString(R.string.Gift2GiftAnUpgrade));
                button.setFilled(true);
                button.setText(sb, !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> {
                    openUpgrade();
                });
            } else {
                button.setFilled(true);
                button.setText(getString(R.string.OK), !firstSet);
                button.setSubText(null, !firstSet);
                button.setOnClickListener(v -> onBackPressed());
            }
        } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            if (!(action.gift instanceof TL_stars.TL_starGiftUnique)) {
                return this;
            }
            message = null;

            final TLObject giftFrom = action.name_hidden ? null :
                MessagesController.getInstance(currentAccount).getUserOrChat(action.from_id != null ?
                    DialogObject.getPeerDialogId(action.from_id) :
                    messageObject.getFromChatId());
            set((TL_stars.TL_starGiftUnique) action.gift, refunded = action.refunded, giftFrom, action.message);
            converted = false;
            saved = action.saved;
            stargift = action.gift;
            out = (!action.upgrade == messageObject.isOutOwner());
            if (messageObject.getDialogId() == selfId) {
                out = false;
            }
            name_hidden = false;
            repollSavedStarGift();

            if (!rolling && roller != null && roller.isRolling() && roller.rollingGift != null && (stargift == null || roller.rollingGift.id != stargift.id)) {
                roller.detach();
                roller = null;
                topView.imageLayout.setAlpha(1.0f);
                topView.imagesRollView.setAlpha(0.0f);
            }
        } else {
            return this;
        }

        if (nextButtonCrafting) {
            button.setFilled(true);
            button.setText(getString(R.string.GiftCraftButtonNext), false);
            button.setOnClickListener(v -> {
                openCrafting(true);
            });
        }

        final String owner_address = stargift == null ? null : stargift.owner_address;
        final String gift_address = stargift == null ? null : stargift.gift_address;
        final boolean hosted = stargift != null && stargift.host_id != null;

        if (refunded) {
            beforeTableTextView.setVisibility(View.VISIBLE);
            beforeTableTextView.setText(getString(R.string.Gift2Refunded));
            ThemeBind.textColor(beforeTableTextView, Theme.key_text_RedBold, resourcesProvider);
        } else if (hosted && !TextUtils.isEmpty(owner_address) && !TextUtils.isEmpty(gift_address)) {
            beforeTableTextView.setVisibility(View.VISIBLE);
            beforeTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2InBlockchain), () -> {
                Browser.openUrlInSystemBrowser(getContext(), MessagesController.getInstance(currentAccount).config.tonBlockchainExplorerUrl.get() + gift_address);
            }), true, dp(8f / 3f), dp(.66f)));
            ThemeBind.textColor(beforeTableTextView, Theme.key_dialogTextGray2, resourcesProvider);
        } else if (TextUtils.isEmpty(owner_address) && TextUtils.isEmpty(gift_address) && name_hidden && !self) {
            beforeTableTextView.setVisibility(View.VISIBLE);
            beforeTableTextView.setText(
                out ?
                    formatString((message != null && !TextUtils.isEmpty(message.text)) ? R.string.Gift2OutSenderMessageHidden2 : R.string.Gift2OutSenderHidden2, DialogObject.getShortName(messageObject.getDialogId())) :
                    getString((message != null && !TextUtils.isEmpty(message.text)) ? R.string.Gift2InSenderMessageHidden2 : R.string.Gift2InSenderHidden2)
            );
            ThemeBind.textColor(beforeTableTextView, Theme.key_dialogTextGray2, resourcesProvider);
        } else {
            beforeTableTextView.setVisibility(View.GONE);
        }

        if (!hosted && !TextUtils.isEmpty(owner_address) && !TextUtils.isEmpty(gift_address)) {
            afterTableTextView.setVisibility(View.VISIBLE);
            afterTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(R.string.Gift2InBlockchain), () -> {
                Browser.openUrlInSystemBrowser(getContext(), MessagesController.getInstance(currentAccount).config.tonBlockchainExplorerUrl.get() + gift_address);
            }), true, dp(8f / 3f), dp(.66f)));
        } else if (!converted && !refunded && stargift != null && isMine(currentAccount, getDialogId()) && auctionPeer == null) {
            afterTableTextView.setVisibility(View.VISIBLE);
            if (getDialogId() >= 0) {
                final SpannableStringBuilder sb = new SpannableStringBuilder();
                if (!saved) {
                    sb.append(". ");
                    final ColoredImageSpan span = new ColoredImageSpan(R.drawable.mini_gift_hidden);
                    sb.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                sb.append(AndroidUtilities.replaceSingleTag(getString(saved ? R.string.Gift2ProfileVisible4 : R.string.Gift2ProfileInvisible4), this::toggleShow));
                afterTableTextView.setText(AndroidUtilities.replaceArrows(sb, true, dp(8f / 3f), dp(.66f)));
            } else {
                afterTableTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag(getString(saved ? R.string.Gift2ChannelProfileVisible3 : R.string.Gift2ChannelProfileInvisible3), this::toggleShow), true, dp(8f / 3f), dp(.66f)));
            }
        } else {
            afterTableTextView.setVisibility(View.GONE);
        }

        if (firstSet) {
            switchPage(PAGE_INFO, false);
            layoutManager.scrollToPosition(1);
            firstSet = false;
        }

        actionBar.setTitle(getTitle());
        updateViewPager();

        return this;
    }

    private void repollMessage() {
        if (messageObjectRepolling || messageObjectRepolled || messageObject == null) {
            return;
        }
        messageObjectRepolling = true;
        final int id = messageObject.getId();
        final TLMethod_messages_getMessages req = new TLMethod_messages_getMessages();
        req.id.add(MessagesController.getInputMessage(id));
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
            MessageObject newMessageObject = null;
            if (res instanceof TLGen_messages_Messages) {
                final TLGen_messages_Messages messages = (TLGen_messages_Messages) res;
                for (int i = 0; i < messages.messages.size(); ++i) {
                    final TLRPC.Message msg = messages.messages.get(i);
                    if (msg != null && msg.id == id && (msg.action instanceof TLGen_MessageAction_messageActionStarGift || msg.action instanceof TLGen_MessageAction_messageActionStarGiftUnique)) {
                        newMessageObject = new MessageObject(currentAccount, msg, false, false);
                        newMessageObject.setType();
                        break;
                    }
                }
            }
            if (newMessageObject != null) {
                final MessageObject msg = newMessageObject;
                AndroidUtilities.runOnUIThread(() -> {
                    final TLGen_messages_Messages messages = (TLGen_messages_Messages) res;
                    MessagesController.getInstance(currentAccount).putUsers(messages.users, false);
                    MessagesController.getInstance(currentAccount).putChats(messages.chats, false);
                    messageObjectRepolled = true;
                    messageObjectRepolling = false;
                    if (unsavedFromSavedStarGift != null && msg != null && msg.messageOwner != null) {
                        if (msg.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                            ((TLGen_MessageAction_messageActionStarGift) msg.messageOwner.action).saved = !unsavedFromSavedStarGift;
                        } else if (msg.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                            ((TLGen_MessageAction_messageActionStarGiftUnique) msg.messageOwner.action).saved = !unsavedFromSavedStarGift;
                        }
                    }
                    set(msg);
                });
            }
        });
    }

    private Boolean unsavedFromSavedStarGift;
    private void repollSavedStarGift() {
        if (userStarGiftRepolling || userStarGiftRepolled || messageObject == null) return;
        final TLGen_InputSavedStarGift inputSavedStarGift = getInputStarGift();
        if (inputSavedStarGift == null) return;
        userStarGiftRepolling = true;
        StarsController.getInstance(currentAccount).getUserStarGift(inputSavedStarGift, upgradedGift -> {
            userStarGiftRepolling = false;
            userStarGiftRepolled = true;
            if (upgradedGift != null) {
                unsavedFromSavedStarGift = upgradedGift.unsaved;
                if (messageObject != null && messageObject.messageOwner != null) {
                    if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                        TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
                        if (action.saved == !upgradedGift.unsaved) return;
                        action.saved = !upgradedGift.unsaved;
                    } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                        TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                        if (action.saved == !upgradedGift.unsaved) return;
                        action.saved = !upgradedGift.unsaved;
                    }
                    set(messageObject);
                }
            }
        });
    }

    private boolean isLearnMore;
    public void openAsLearnMore(long gift_id, String username) {
        isLearnMore = true;
        StarsController.getInstance(currentAccount).getStarGiftPreview(gift_id, preview -> {
            if (preview == null) return;

            topView.setPreviewingAttributes(preview.sample_attributes);
            switchPage(PAGE_UPGRADE, false);

            topView.setText(1, getString(R.string.Gift2LearnMoreTitle), formatString(R.string.Gift2LearnMoreText, username), null, null);

            upgradeFeatureCells[0].setText(getString(R.string.Gift2UpgradeFeature1TextLearn));
            upgradeFeatureCells[1].setText(getString(R.string.Gift2UpgradeFeature2TextLearn));
            upgradeFeatureCells[2].setText(getString(R.string.Gift2UpgradeFeature3TextLearn));
            checkboxLayout.setVisibility(View.GONE);
            checkboxSeparator.setVisibility(View.GONE);

            button.setFilled(true);
            button.setText(getString(R.string.OK), false);
            button.setSubText(null, false);
            button.setOnClickListener(v -> dismiss());

            show();
        });
    }

    private long getDialogId() {
        if (messageObject != null) {
            if (messageObject.messageOwner == null) return 0;
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                if (action.peer != null) {
                    return DialogObject.getPeerDialogId(action.peer);
                }
                return messageObject.isOutOwner() ? messageObject.getDialogId() : UserConfig.getInstance(currentAccount).getClientUserId();
            } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
                if (action.gift instanceof TL_stars.TL_starGiftUnique && action.gift.owner_id != null) {
                    return DialogObject.getPeerDialogId(action.gift.owner_id);
                }
                if (action.peer != null) {
                    return DialogObject.getPeerDialogId(action.peer);
                }
            }
        } else if (savedStarGift != null) {
            if (savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
                final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) savedStarGift.gift;
                return DialogObject.getPeerDialogId(gift.owner_id);
            }
            return dialogId;
        } else if (slugStarGift != null) {
            if (slugStarGift instanceof TL_stars.TL_starGiftUnique) {
                final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) slugStarGift;
                return DialogObject.getPeerDialogId(gift.owner_id);
            }
        }
        return 0;
    }

    private String getLink() {
        final TL_stars.StarGift starGift = getGift();
        if (starGift instanceof TL_stars.TL_starGiftUnique && starGift.slug != null) {
            return MessagesController.getInstance(currentAccount).linkPrefix + "/nft/" + starGift.slug;
        }
        return null;
    }

    private void openInProfile() {
        final long dialogId = getDialogId();
        if (dialogId == 0) return;
        openProfile(dialogId);
    }

    private void openProfile(long did) {
        if (currentHintView != null) {
            currentHintView.hide();
            currentHintView = null;
        }
        dismiss();
        final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
        if (lastFragment != null) {
            if (UserObject.isService(did)) return;
            Bundle args = new Bundle();
            if (did > 0) {
                args.putLong("user_id", did);
                if (did == UserConfig.getInstance(currentAccount).getClientUserId()) {
                    args.putBoolean("my_profile", true);
                }
            } else {
                args.putLong("chat_id", -did);
            }
            args.putBoolean("open_gifts", true);
            lastFragment.presentFragment(new ProfileActivity(args));
        }
    }

    private boolean canSomeoneConvert() {
        if (getInputStarGift() == null) return false;
        if (messageObject != null) {
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                final boolean isForChannel = action.peer != null;
                final boolean out = messageObject.isOutOwner();
                final boolean self = messageObject.getDialogId() == UserConfig.getInstance(currentAccount).getClientUserId();
                final int date = messageObject.messageOwner.date;
                final int within = (int) MessagesController.getInstance(currentAccount).config.stargiftsConvertPeriodMax.getSeconds() - (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date);
                return (!isForChannel || action.peer != null && isMineWithActions(currentAccount, DialogObject.getPeerDialogId(action.peer))) && !action.converted && action.convert_stars > 0 && within > 0;
            }
        } else if (savedStarGift != null) {
            final int date = savedStarGift.date;
            final int within = (int) MessagesController.getInstance(currentAccount).config.stargiftsConvertPeriodMax.getSeconds() - (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date);
            return isMineWithActions(currentAccount, dialogId) && (savedStarGift.flags & (dialogId < 0 ? 2048 : 8)) != 0 && (savedStarGift.flags & 16) != 0 && (savedStarGift.flags & 2) != 0 && within > 0;
        }
        return false;
    }

    private boolean canConvert() {
        if (getInputStarGift() == null) return false;
        if (messageObject != null) {
            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                final boolean isForChannel = action.peer != null;
                final boolean out = messageObject.isOutOwner();
                final boolean self = messageObject.getDialogId() == UserConfig.getInstance(currentAccount).getClientUserId();
                final int date = messageObject.messageOwner.date;
                final int within = (int) MessagesController.getInstance(currentAccount).config.stargiftsConvertPeriodMax.getSeconds() - (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date);
                return (!isForChannel && (!out || self) || action.peer != null && isMineWithActions(currentAccount, DialogObject.getPeerDialogId(action.peer))) && !action.converted && action.convert_stars > 0 && within > 0;
            }
        } else if (savedStarGift != null) {
            final int date = savedStarGift.date;
            final int within = (int) MessagesController.getInstance(currentAccount).config.stargiftsConvertPeriodMax.getSeconds() - (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date);
            return isMineWithActions(currentAccount, dialogId) && (savedStarGift.flags & (dialogId < 0 ? 2048 : 8)) != 0 && (savedStarGift.flags & 16) != 0 && (savedStarGift.flags & 2) != 0 && within > 0;
        }
        return false;
    }

    private void convert() {
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        final long fromId;
        final long dialogId;
        final long convert_stars;
        final int date;
        final TLGen_InputSavedStarGift inputStarGift = getInputStarGift();
        if (inputStarGift == null) {
            return;
        }
        if (messageObject != null) {
            date = messageObject.messageOwner.date;
            final boolean out = messageObject.isOutOwner();
            if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                if (action.peer != null) {
                    dialogId = DialogObject.getPeerDialogId(action.peer);
                } else {
                    dialogId = out ? messageObject.getDialogId() : selfId;
                }
                if (action.from_id != null) {
                    fromId = DialogObject.getPeerDialogId(action.from_id);
                } else {
                    fromId = out ? selfId : messageObject.getDialogId();
                }
                convert_stars = action.convert_stars;
            } else {
                return;
            }
        } else if (savedStarGift != null) {
            date = savedStarGift.date;
            fromId = (savedStarGift.flags & 2) != 0 && !savedStarGift.name_hidden ? DialogObject.getPeerDialogId(savedStarGift.from_id) : UserObject.ANONYMOUS;
            convert_stars = savedStarGift.convert_stars;
            dialogId = this.dialogId;
        } else {
            return;
        }
        final int within = (int) MessagesController.getInstance(currentAccount).config.stargiftsConvertPeriodMax.getSeconds() - (ConnectionsManager.getInstance(currentAccount).getCurrentTime() - date);
        final int withinDays = Math.max(1, within / (60 * 60 * 24));
        new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(getString(R.string.Gift2ConvertTitle))
            .setMessage(AndroidUtilities.replaceTags(formatPluralString("Gift2ConvertText2", withinDays, UserObject.isService(fromId) || fromId == UserObject.ANONYMOUS ? getString(R.string.StarsTransactionHidden) : DialogObject.getShortName(fromId), formatPluralStringComma("Gift2ConvertStars", (int) convert_stars))))
            .setPositiveButton(getString(R.string.Gift2ConvertButton), (di, w) -> {
                final AlertDialog progressDialog = new AlertDialog(ApplicationLoader.applicationContext, AlertDialog.ALERT_TYPE_SPINNER);
                progressDialog.showDelayed(500);
                final TLMethod_payments_convertStarGift req = new TLMethod_payments_convertStarGift();
                req.stargift = inputStarGift;
                ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    progressDialog.dismissUnless(400);
                    BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                    if (lastFragment == null) return;
                    if (TLGen_Bool.boolTrue.is(res)) {
                        dismiss();
                        StarsController.getInstance(currentAccount).invalidateProfileGifts(dialogId);
                        if (dialogId >= 0) {
                            final TLGen_UserFull userFull = MessagesController.getInstance(currentAccount).getUserFull(selfId);
                            if (userFull != null) {
                                userFull.stargifts_count = Math.max(0, userFull.stargifts_count - 1);
                                if (userFull.stargifts_count <= 0) {
                                    userFull.flags2 &= ~256;
                                }
                            }
                            StarsController.getInstance(currentAccount).invalidateBalance();
                            StarsController.getInstance(currentAccount).invalidateTransactions(true);
                            if (!(lastFragment instanceof StarsIntroActivity)) {
                                final StarsIntroActivity fragment = new StarsIntroActivity();
                                fragment.whenFullyVisible(() -> {
                                    BulletinFactory.of(fragment)
                                        .createSimpleBulletin(
                                            R.raw.stars_topup,
                                            LocaleController.getString(R.string.Gift2ConvertedTitle),
                                            LocaleController.formatPluralStringComma("Gift2Converted", (int) convert_stars)
                                        )
                                        .show(true);
                                });
                                lastFragment.presentFragment(fragment);
                            } else {
                                BulletinFactory.of(lastFragment)
                                    .createSimpleBulletin(
                                        R.raw.stars_topup,
                                        LocaleController.getString(R.string.Gift2ConvertedTitle),
                                        LocaleController.formatPluralStringComma("Gift2Converted", (int) convert_stars)
                                    )
                                    .show(true);
                            }
                        } else {
                            Bundle args = new Bundle();
                            args.putLong("chat_id", -dialogId);
                            args.putBoolean("start_from_monetization", true);
                            final StatisticActivity fragment = new StatisticActivity(args);
                            BotStarsController.getInstance(currentAccount).invalidateStarsBalance(dialogId);
                            BotStarsController.getInstance(currentAccount).invalidateTransactions(dialogId, true);
                            fragment.whenFullyVisible(() -> {
                                BulletinFactory.of(fragment)
                                    .createSimpleBulletin(
                                        R.raw.stars_topup,
                                        LocaleController.getString(R.string.Gift2ConvertedTitle),
                                        LocaleController.formatPluralStringComma("Gift2ConvertedChannel", (int) convert_stars)
                                    )
                                    .show(true);
                            });
                            lastFragment.presentFragment(fragment);
                        }
                    } else if (err != null) {
                        getBulletinFactory().createErrorBulletin(BulletinFactory.errorText(err.text)).show(false);
                    } else {
                        getBulletinFactory().createErrorBulletin(getString(R.string.UnknownError)).show(false);
                    }
                }));
            })
            .setNegativeButton(getString(R.string.Cancel), null)
            .show();
    }

    private static boolean isDeletableGift(TL_stars.StarGift gift) {
        return gift instanceof TL_stars.TL_starGift && !gift.limited && gift.availability_total <= 0 && !gift.auction;
    }

    private boolean canDelete() {
        if (walletCollectible != null || getInputStarGift() == null) return false;
        if (messageObject != null) {
            if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                if (!isDeletableGift(action.gift) || action.converted || action.upgraded || action.refunded || action.convert_stars <= 0) {
                    return false;
                }
                final boolean out = messageObject.isOutOwner();
                final boolean self = messageObject.getDialogId() == UserConfig.getInstance(currentAccount).getClientUserId();
                return action.peer == null ? (!out || self) : isMineWithActions(currentAccount, DialogObject.getPeerDialogId(action.peer));
            }
        } else if (savedStarGift != null) {
            return isDeletableGift(savedStarGift.gift) && !savedStarGift.refunded && isMineWithActions(currentAccount, dialogId);
        }
        return false;
    }

    private void deleteGift() {
        final TLGen_InputSavedStarGift inputStarGift = getInputStarGift();
        if (inputStarGift == null) return;
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        final long giftDialogId;
        if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
            final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
            giftDialogId = action.peer != null ? DialogObject.getPeerDialogId(action.peer) : selfId;
        } else if (savedStarGift != null) {
            giftDialogId = dialogId;
        } else {
            return;
        }
        new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(getString(R.string.Gift2DeleteOption))
            .setMessage(getString(R.string.Gift2DeleteText))
            .setPositiveButton(getString(R.string.Delete), (d, w) -> {
                final Browser.Progress progress = d.makeButtonLoading(AlertDialog.BUTTON_POSITIVE);
                progress.init();
                final TLMethod_payments_deleteStarGift req = new TLMethod_payments_deleteStarGift();
                req.stargift = inputStarGift;
                ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    progress.end();
                    if (TLGen_Bool.boolTrue.is(res)) {
                        // counters first: the list update below makes the profile re-check them (gifts tab hides at 0)
                        if (giftDialogId >= 0) {
                            final TLGen_UserFull userFull = MessagesController.getInstance(currentAccount).getUserFull(giftDialogId);
                            if (userFull != null) {
                                userFull.stargifts_count = Math.max(0, userFull.stargifts_count - 1);
                                if (userFull.stargifts_count <= 0) {
                                    userFull.flags2 &= ~256;
                                }
                            }
                        } else {
                            final TLGen_ChatFull chatFull = MessagesController.getInstance(currentAccount).getChatFull(-giftDialogId);
                            if (chatFull != null) {
                                chatFull.stargifts_count = Math.max(0, chatFull.stargifts_count - 1);
                                if (chatFull.stargifts_count <= 0) {
                                    chatFull.flags2 &= ~262144;
                                }
                            }
                        }
                        if (savedStarGift != null) {
                            // opened from the profile gifts: remove it in place, reloading would scroll the list back to the top
                            StarsController.getInstance(currentAccount).removeProfileGiftLocally(giftDialogId, savedStarGift);
                        } else {
                            // opened from a chat message: the profile list isn't on screen, reload it (collections included)
                            StarsController.getInstance(currentAccount).invalidateProfileGifts(giftDialogId);
                        }
                        dismiss();
                        // attached to the fragment itself (not this sheet being dismissed), after the sheet closes
                        AndroidUtilities.runOnUIThread(() -> {
                            BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                            // profile inside main tabs: use its own bulletin delegate, which lifts above the gifts button
                            if (fragment instanceof ViewPagerActivity) {
                                final BaseFragment visibleFragment = ((ViewPagerActivity) fragment).getCurrentVisibleFragment();
                                if (visibleFragment != null) {
                                    fragment = visibleFragment;
                                }
                            }
                            (fragment != null ? BulletinFactory.of(fragment) : BulletinFactory.global())
                                .createSimpleBulletin(R.raw.ic_delete, getString(R.string.Gift2Deleted))
                                .ignoreDetach()
                                .show();
                        });
                    } else if (err != null) {
                        getBulletinFactory().showForError(err);
                    } else {
                        getBulletinFactory().createErrorBulletin(getString(R.string.UnknownError)).show(false);
                    }
                }));
            })
            .setNegativeButton(getString(R.string.Cancel), null)
            .makeRed(AlertDialog.BUTTON_POSITIVE)
            .show();
    }

    private void toggleShow() {
        if (button.isLoading()) return;

        final boolean saved;
        final TLRPC.Document sticker;
        final TLGen_InputSavedStarGift inputStarGift = getInputStarGift();
        if (messageObject != null && messageObject.messageOwner != null) {
            final TLGen_MessageAction _action = messageObject.messageOwner.action;
            if (_action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                saved = action.saved;
                sticker = action.gift.getDocument();
            } else if (_action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
                saved = action.saved;
                sticker = action.gift.getDocument();
            } else {
                return;
            }
        } else if (savedStarGift != null) {
            saved = !savedStarGift.unsaved;
            sticker = savedStarGift.gift.getDocument();
        } else {
            return;
        }

        button.setLoading(true);

        final TLMethod_payments_saveStarGift req = new TLMethod_payments_saveStarGift();
        final boolean unsave = req.unsave = saved;
        req.stargift = inputStarGift;
        boolean updatedInList = false;
        if (savedStarGift != null) {
            final StarsController.GiftsCollections collections = StarsController.getInstance(currentAccount).getProfileGiftCollectionsList(dialogId, false);
            if (collections != null) {
                collections.updateGiftsUnsaved(savedStarGift, req.unsave);
                updatedInList = true;
            }
        }
        final boolean finalUpdatedInList = updatedInList;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
            if (lastFragment == null) return;
            if (TLGen_Bool.boolTrue.is(res)) {
                dismiss();
                final long did = getDialogId();
                if (!finalUpdatedInList) {
                    StarsController.getInstance(currentAccount).invalidateProfileGifts(did);
                }
                if (did >= 0) {
                    BulletinFactory.of(lastFragment)
                        .createEmojiBulletin(
                            sticker,
                            LocaleController.getString(unsave ? R.string.Gift2MadePrivateTitle : R.string.Gift2MadePublicTitle),
                            AndroidUtilities.replaceSingleTag(LocaleController.getString(unsave ? R.string.Gift2MadePrivate : R.string.Gift2MadePublic), lastFragment instanceof ProfileActivity ? null : () -> {
                                final Bundle args = new Bundle();
                                if (did >= 0) {
                                    args.putLong("user_id", did);
                                } else {
                                    args.putLong("chat_id", -did);
                                }
                                args.putBoolean("my_profile", true);
                                args.putBoolean("open_gifts", true);
                                final ProfileActivity profileActivity = new ProfileActivity(args);
                                lastFragment.presentFragment(profileActivity);
                            })
                        )
                        .show(true);
                } else {
                    BulletinFactory.of(lastFragment)
                        .createEmojiBulletin(
                            sticker,
                            LocaleController.getString(unsave ? R.string.Gift2ChannelMadePrivateTitle : R.string.Gift2ChannelMadePublicTitle),
                            LocaleController.getString(unsave ? R.string.Gift2ChannelMadePrivate : R.string.Gift2ChannelMadePublic)
                        )
                        .show();
                }
            } else if (err != null) {
                if (finalUpdatedInList && savedStarGift != null) {
                    final StarsController.GiftsCollections collections = StarsController.getInstance(currentAccount).getProfileGiftCollectionsList(dialogId, false);
                    if (collections != null) {
                        collections.updateGiftsUnsaved(savedStarGift, !req.unsave);
                    }
                }
                getBulletinFactory().createErrorBulletin(BulletinFactory.errorText(err.text)).show(false);
            }
        }));
    }

    private void openGiftSheet(long dialogId) {
        if (dialogId > 0 && UserObject.areGiftsDisabled(MessagesController.getInstance(currentAccount).getUserFull(dialogId))) {
            getBulletinFactory().createSimpleBulletin(R.raw.error, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.UserDisallowedGifts, DialogObject.getShortName(dialogId)))).show(false);
            return;
        }
        new GiftSheet(getContext(), currentAccount, dialogId, this::dismiss).show();
    }

    /**
     * Toasts just above the sheet's visible top, in the sheet's window over everything: the sheet's own children are
     * clipped to it, and its view is full height here (the visible top moves with the page).
     */
    private BulletinFactory aboveSheetBulletins() {
        final FrameLayout window = getContainer();
        Bulletin.addDelegate(window, new Bulletin.Delegate() {
            private final int[] location = new int[2];
            @Override
            public int getBottomOffset(int tag) {
                window.getLocationInWindow(location);
                final int bottom = location[1] + window.getHeight() - window.getPaddingBottom();
                container.getLocationInWindow(location);
                return bottom - (int) (location[1] + container.top()) + dp(4);
            }
        });
        return BulletinFactory.of(window, resourcesProvider);
    }

    @Override
    public void dismiss() {
        if (currentPage.is(PAGE_CRAFTING) && topView.craftTopView.crafting) {
            return;
        }
        if (giftsToCraft != null) {
            giftsToCraft.detach();
            giftsToCraft = null;
        }
        Bulletin.removeDelegate(getContainer());
        if (roller != null) {
            roller.detach();
        }
        super.dismiss();
    }

    @Override
    public void show() {
        if (MessagesController.getInstance(currentAccount).isFrozen()) {
            AccountFrozenAlert.show(currentAccount);
            return;
        }
        if (walletCollectible != null && slug != null && slugStarGift != null) {
            refreshWalletCollectibleGift();
        }
        if (slug != null && slugStarGift == null) {
            final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
            progressDialog.showDelayed(500);

            final TLMethod_payments_getUniqueStarGift req = new TLMethod_payments_getUniqueStarGift();
            req.slug = slug;
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                if (res instanceof TLGen_payments_UniqueStarGift) {
                    final TLGen_payments_UniqueStarGift r = (TLGen_payments_UniqueStarGift) res;
                    MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                    MessagesController.getInstance(currentAccount).putChats(r.chats, false);
                    if (r.gift instanceof TL_stars.TL_starGiftUnique) {
                        AndroidUtilities.runOnUIThread(() -> {
                            slugStarGift = (TL_stars.TL_starGiftUnique) r.gift;
                            set(slugStarGift, false);
                            super.show();
                        });
                        return;
                    }
                }
                AndroidUtilities.runOnUIThread(() -> {
                    progressDialog.dismiss();
                    BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                    if (lastFragment != null) {
                        if (err != null && "STARGIFT_ALREADY_BURNED".equalsIgnoreCase(err.text)) {
                            BulletinFactory.of(lastFragment)
                                .createSimpleBulletin(R.raw.fire_on, getString(R.string.UniqueGiftNotFoundBurned))
                                .show();
                        } else {
                            BulletinFactory.of(lastFragment)
                                .createSimpleBulletin(R.raw.error, getString(R.string.UniqueGiftNotFound))
                                .show();
                        }
                    }
                });
            });
        } else if (savedStarGift == null && messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
            final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
            if (action.upgraded) {
                if (action.upgrade_msg_id != 0) {
                    final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
                    progressDialog.showDelayed(500);

                    final TLMethod_messages_getMessages req = new TLMethod_messages_getMessages();
                    req.id.add(MessagesController.getInputMessage(action.upgrade_msg_id));
                    ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                        MessageObject newMessageObject = null;
                        if (res instanceof TLGen_messages_Messages) {
                            final TLGen_messages_Messages messages = (TLGen_messages_Messages) res;
                            MessagesController.getInstance(currentAccount).putUsers(messages.users, false);
                            MessagesController.getInstance(currentAccount).putChats(messages.chats, false);
                            for (int i = 0; i < messages.messages.size(); ++i) {
                                final TLRPC.Message msg = messages.messages.get(i);
                                if (msg != null && !(msg instanceof TLRPC.TL_messageEmpty) && msg.id == action.upgrade_msg_id) {
                                    newMessageObject = new MessageObject(currentAccount, msg, false, false);
                                    newMessageObject.setType();
                                    break;
                                }
                            }
                        }
                        if (newMessageObject != null) {
                            final MessageObject msg = newMessageObject;
                            AndroidUtilities.runOnUIThread(() -> {
                                progressDialog.dismiss();
                                messageObjectRepolled = true;
                                set(msg);
                                super.show();
                            });
                        } else {
                            AndroidUtilities.runOnUIThread(() -> {
                                progressDialog.dismiss();
                                final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                                if (lastFragment != null) {
                                    BulletinFactory.of(lastFragment)
                                        .createSimpleBulletin(R.raw.error, getString(R.string.MessageNotFound))
                                        .ignoreDetach()
                                        .show();
                                }
                            });
                        }
                    });
                    return;
                } else if (getInputStarGift() != null) {
                    final AlertDialog progressDialog = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER);
                    progressDialog.showDelayed(500);

                    StarsController.getInstance(currentAccount).getUserStarGift(getInputStarGift(), savedGift -> {
                        if (savedGift != null) {
                            progressDialog.dismiss();
                            userStarGiftRepolled = true;
                            set(savedGift, null);
                            super.show();
                        } else {
                            progressDialog.dismiss();
                            final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                            if (lastFragment != null) {
                                BulletinFactory.of(lastFragment)
                                    .createSimpleBulletin(R.raw.error, getString(R.string.MessageNotFound))
                                    .ignoreDetach()
                                    .show();
                            }
                        }
                    });
                    return;
                }
            }
        }

        super.show();
    }

    private ArrayList<TLGen_StarGiftAttribute> sample_attributes;
    private ArrayList<TLGen_StarGiftUpgradePrice> prices;
    private ArrayList<TLGen_StarGiftUpgradePrice> next_prices;

    private boolean requesting_upgrade_form;
    private TLGen_payments_PaymentForm upgrade_form;
    private void openUpgrade() {
        if (currentHintView != null) {
            currentHintView.hide();
            currentHintView = null;
        }
        if (switchingPagesAnimator != null) {
            return;
        }

        long paid_stars;
        long gift_id;
        boolean name_hidden;
        boolean hasMessage;
        String prepaid_upgrade_hash;
        final TLGen_InputSavedStarGift inputStarGift = getInputStarGift();
        if (inputStarGift == null) return;
        final boolean isForChannel, was_prepaid_by_not_gift_sender;
        if (messageObject != null) {
            TLGen_MessageAction _action = messageObject.messageOwner.action;
            if (_action instanceof TLGen_MessageAction_messageActionStarGift) {
                TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) _action;
                gift_id = action.gift.id;
                paid_stars = action.upgrade_stars;
                name_hidden = action.name_hidden;
                hasMessage = action.message != null && !TextUtils.isEmpty(action.message.text);
                isForChannel = action.peer instanceof TLGen_Peer_peerChannel;
                prepaid_upgrade_hash = action.prepaid_upgrade_hash;
                was_prepaid_by_not_gift_sender =
                    action.prepaid_upgrade ?
                        DialogObject.getPeerDialogId(action.from_id) != messageObject.getFromChatId() :
                        action.upgrade_separate;
            } else {
                return;
            }
        } else if (savedStarGift != null) {
            gift_id = savedStarGift.gift.id;
            paid_stars = savedStarGift.upgrade_stars;
            name_hidden = savedStarGift.gift instanceof TL_stars.TL_starGift && savedStarGift.name_hidden;
            hasMessage = savedStarGift.message != null && !TextUtils.isEmpty(savedStarGift.message.text);
            isForChannel = dialogId < 0;
            prepaid_upgrade_hash = savedStarGift.prepaid_upgrade_hash;
            was_prepaid_by_not_gift_sender = savedStarGift.upgrade_separate;
        } else {
            return;
        }

        if (name_hidden) {
            checkboxTextView.setText(getString(isForChannel ? R.string.Gift2AddMyNameNameChannel : R.string.Gift2AddMyNameName));
        } else {
            if (hasMessage) {
                checkboxTextView.setText(getString(R.string.Gift2AddSenderNameComment));
            } else {
                checkboxTextView.setText(getString(R.string.Gift2AddSenderName));
            }
        }
        checkbox.setChecked(!name_hidden && paid_stars > 0 && !was_prepaid_by_not_gift_sender, false);

        if (sample_attributes == null || paid_stars <= 0 && upgrade_form == null) {
            if (sample_attributes == null) {
                StarsController.getInstance(currentAccount).getStarGiftPreview(gift_id, preview -> {
                    if (preview == null) return;
                    sample_attributes = preview.sample_attributes;
                    prices = preview.prices;
                    next_prices = preview.next_prices;
                    openUpgradeAfter();
                });
            }

            if (paid_stars <= 0 && upgrade_form == null) {
                requesting_upgrade_form = true;

                final TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
                if (!TextUtils.isEmpty(prepaid_upgrade_hash)) {
                    final TLGen_InputInvoice_inputInvoiceStarGiftPrepaidUpgrade invoice = new TLGen_InputInvoice_inputInvoiceStarGiftPrepaidUpgrade();
                    invoice.hash = prepaid_upgrade_hash;
                    invoice.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
                    req.invoice = invoice;
                } else {
                    final TLGen_InputInvoice_inputInvoiceStarGiftUpgrade invoice = new TLGen_InputInvoice_inputInvoiceStarGiftUpgrade();
                    invoice.keep_original_details = checkbox.isChecked();
                    invoice.stargift = inputStarGift;
                    req.invoice = invoice;
                }
                final JSONObject themeParams = BotWebViewSheet.makeThemeParams(resourcesProvider);
                if (themeParams != null) {
                    req.theme_params = new TLGen_DataJSON();
                    req.theme_params.data = themeParams.toString();
                }

                ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    requesting_upgrade_form = false;
                    if (res instanceof TLGen_payments_PaymentForm) {
                        TLGen_payments_PaymentForm form = (TLGen_payments_PaymentForm) res;
                        MessagesController.getInstance(currentAccount).putUsers(form.users, false);
                        upgrade_form = form;
                        openUpgradeAfter();
                    } else {
                        getBulletinFactory().makeForError(err).ignoreDetach().show();
                    }
                }));
            }
        } else {
            openUpgradeAfter();
        }
    }

    private void openUpgradeAfter() {
        long stars;
        boolean prepaying;
        TL_stars.StarGift stargift;
        if (messageObject != null) {
            TLGen_MessageAction action = messageObject.messageOwner.action;
            if (action instanceof TLGen_MessageAction_messageActionStarGift) {
                stars = ((TLGen_MessageAction_messageActionStarGift) action).upgrade_stars;
                stargift = ((TLGen_MessageAction_messageActionStarGift) action).gift;
                prepaying = stars <= 0 && !TextUtils.isEmpty(((TLGen_MessageAction_messageActionStarGift) action).prepaid_upgrade_hash);
            } else {
                return;
            }
        } else if (savedStarGift != null) {
            stars = savedStarGift.upgrade_stars;
            stargift = savedStarGift.gift;
            prepaying = stars <= 0 && !TextUtils.isEmpty(savedStarGift.prepaid_upgrade_hash);
        } else {
            return;
        }

        if (sample_attributes == null || stars <= 0 && upgrade_form == null) {
            return;
        }

        long price = 0;
        if (upgrade_form != null) {
            for (int i = 0; i < upgrade_form.invoice.prices.size(); ++i) {
                price += upgrade_form.invoice.prices.get(i).amount;
            }
        }

        if (roller == null) {
            roller = new Roller(topView);
        }
        roller.preload(sample_attributes);
        topView.setPreviewingAttributes(sample_attributes);
        if (prepaying) {
            topView.setText(1, getString(R.string.Gift2PrepayUpgradeTitle), formatString(R.string.Gift2PrepayUpgradeText, DialogObject.getShortName(currentAccount, dialogId)), null, null);
        } else {
            topView.setText(1, getString(R.string.Gift2UpgradeTitle), getString(R.string.Gift2UpgradeText), null, null);
        }

        button.setFilled(true);
        button.setSubText(null, true);
        final long _price = price;
        if (price > 0) {
            final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
            TLGen_StarGiftUpgradePrice next = null;
            int nextIndex = -1;
            if (next_prices != null) {
                for (int i = 0; i < next_prices.size(); ++i) {
                    TLGen_StarGiftUpgradePrice __price = next_prices.get(i);
                    if (__price.date >= now) {
                        nextIndex = i;
                        next = __price;
                        break;
                    }
                }
            }
            if (prices != null && next != null && !prices.isEmpty()) {
                underButtonContainer.setVisibility(View.VISIBLE);
                underButtonLinkTextView.setText(AndroidUtilities.replaceArrows(AndroidUtilities.replaceSingleTag("**" + LocaleController.getString(R.string.Gift2UpgradeCostsInfo) + "**", this::openUpgradePrices), false, dp(2 / 3f), dp(.66f)));
            } else {
                underButtonContainer.setVisibility(View.GONE);
            }
            updateUnderButtonContainer();
            if (prepaying) {
                button.setText(StarsIntroActivity.replaceStars(LocaleController.formatString(R.string.Gift2PrepayUpgradeButton, price), 1.13f, starCached), true);
            } else {
                button.setText(StarsIntroActivity.replaceStars(LocaleController.formatString(R.string.Gift2UpgradeButton, price), 1.13f, starCached), true);
            }
        } else {
            button.setText(getString(R.string.Confirm), true);
        }
        button.setOnClickListener(v -> doUpgrade());
        if (prepaying) {
            checkboxLayout.setVisibility(View.GONE);
            checkboxSeparator.setVisibility(View.GONE);
        } else {
            checkboxLayout.setVisibility(View.VISIBLE);
            checkboxSeparator.setVisibility(View.VISIBLE);
        }

        if (prepaying) {
            upgradeFeatureCells[0].set(R.drawable.menu_feature_unique,   getString(R.string.Gift2UpgradeFeature1Title), prepaying ? formatString(R.string.Gift2PrepayUpgradeFeature1Text, DialogObject.getShortName(currentAccount, dialogId)) : getString(R.string.Gift2UpgradeFeature1Text));
            upgradeFeatureCells[1].set(R.drawable.menu_feature_transfer, getString(R.string.Gift2UpgradeFeature2Title), prepaying ? formatString(R.string.Gift2PrepayUpgradeFeature2Text, DialogObject.getShortName(currentAccount, dialogId)) : getString(R.string.Gift2UpgradeFeature2Text));
            upgradeFeatureCells[2].set(R.drawable.menu_feature_tradable, getString(R.string.Gift2UpgradeFeature3Title), prepaying ? formatString(R.string.Gift2PrepayUpgradeFeature3Text, DialogObject.getShortName(currentAccount, dialogId)) : getString(R.string.Gift2UpgradeFeature3Text));
        } else {
            upgradeFeatureCells[0].set(R.drawable.menu_feature_unique, getString(R.string.Gift2UpgradeFeature1Title), getString(R.string.GiftsFeature1Text));
            upgradeFeatureCells[1].set(R.drawable.menu_feature_tradable, getString(R.string.Gift2UpgradeFeature3Title), getString(R.string.GiftsFeature2Text));
            upgradeFeatureCells[2].set(R.drawable.menu_wear, getString(R.string.GiftsFeature3Title), getString(R.string.GiftsFeature3Text));
        }

        AndroidUtilities.runOnUIThread(() -> {
            switchPage(PAGE_UPGRADE, true);
            if (_price > 0) {
                AndroidUtilities.cancelRunOnUIThread(tickUpgradePriceRunnable);
                AndroidUtilities.runOnUIThread(tickUpgradePriceRunnable);
            }
        });
    }

    private void openUpgradePrices() {
        if (upgrade_form == null) return;

        long form_price = 0;
        for (int i = 0; i < upgrade_form.invoice.prices.size(); ++i) {
            form_price += upgrade_form.invoice.prices.get(i).amount;
        }

        upgradeSheet = new UpgradePricesSheet(getContext(), form_price, prices, resourcesProvider);
        upgradeSheet.show();
    }

    private final ColoredImageSpan[] starCached = new ColoredImageSpan[1];
    private final Runnable tickUpgradePriceRunnable = this::tickUpgradePrice;
    private void tickUpgradePrice() {
        if (currentPage.to != PAGE_UPGRADE) return;
        if (isDismissed()) return;

        final boolean prepaying;
        final String prepaid_upgrade_hash;
        final TLGen_InputSavedStarGift inputStarGift = getInputStarGift();
        if (messageObject != null) {
            final TLGen_MessageAction action = messageObject.messageOwner.action;
            if (action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action2 = (TLGen_MessageAction_messageActionStarGift) action;
                final long stars = action2.upgrade_stars;
                prepaid_upgrade_hash = action2.prepaid_upgrade_hash;
                prepaying = stars <= 0 && !TextUtils.isEmpty(prepaid_upgrade_hash);
            } else return;
        } else if (savedStarGift != null) {
            final long stars = savedStarGift.upgrade_stars;
            prepaid_upgrade_hash = savedStarGift.prepaid_upgrade_hash;
            prepaying = stars <= 0 && !TextUtils.isEmpty(prepaid_upgrade_hash);
        } else return;

        final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
        TLGen_StarGiftUpgradePrice next = null;
        int nextIndex = -1;
        if (next_prices != null) {
            for (int i = 0; i < next_prices.size(); ++i) {
                TLGen_StarGiftUpgradePrice price = next_prices.get(i);
                if (price.date >= now) {
                    nextIndex = i;
                    next = price;
                    break;
                }
            }
        }

        long form_price = 0;
        if (upgrade_form != null) {
            for (int i = 0; i < upgrade_form.invoice.prices.size(); ++i) {
                form_price += upgrade_form.invoice.prices.get(i).amount;
            }
        }
        if (nextIndex > 0 && !requesting_upgrade_form) {
            requesting_upgrade_form = true;
            if (next_prices != null) {
                for (int i = 0; i < nextIndex; ++i) {
                    next_prices.remove((int) 0);
                }
            }

            final TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
            if (!TextUtils.isEmpty(prepaid_upgrade_hash)) {
                final TLGen_InputInvoice_inputInvoiceStarGiftPrepaidUpgrade invoice = new TLGen_InputInvoice_inputInvoiceStarGiftPrepaidUpgrade();
                invoice.hash = prepaid_upgrade_hash;
                invoice.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
                req.invoice = invoice;
            } else {
                final TLGen_InputInvoice_inputInvoiceStarGiftUpgrade invoice = new TLGen_InputInvoice_inputInvoiceStarGiftUpgrade();
                invoice.keep_original_details = checkbox.isChecked();
                invoice.stargift = inputStarGift;
                req.invoice = invoice;
            }
            final JSONObject themeParams = BotWebViewSheet.makeThemeParams(resourcesProvider);
            if (themeParams != null) {
                req.theme_params = new TLGen_DataJSON();
                req.theme_params.data = themeParams.toString();
            }

            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                requesting_upgrade_form = false;
                if (res instanceof TLGen_payments_PaymentForm) {
                    TLGen_payments_PaymentForm form = (TLGen_payments_PaymentForm) res;
                    MessagesController.getInstance(currentAccount).putUsers(form.users, false);
                    upgrade_form = form;
                    AndroidUtilities.cancelRunOnUIThread(tickUpgradePriceRunnable);
                    AndroidUtilities.runOnUIThread(tickUpgradePriceRunnable);
                } else {
                    getBulletinFactory().makeForError(err).ignoreDetach().show();
                }
            }));
        }

        if (prepaying) {
            button.setText(StarsIntroActivity.replaceStars(LocaleController.formatString(R.string.Gift2PrepayUpgradeButton, form_price), 1.13f, starCached), true);
        } else {
            button.setText(StarsIntroActivity.replaceStars(LocaleController.formatString(R.string.Gift2UpgradeButton, form_price), 1.13f, starCached), true);
        }
        if (upgradeSheet != null) {
            upgradeSheet.setCurrentPrice(form_price);
        }

        if (next != null) {
            final int remaining = next.date - now;
            final String remainingStr;
            if (remaining < 24 * 60 * 60) {
                remainingStr = AndroidUtilities.formatDuration(remaining, false, true);
            } else {
                remainingStr = LocaleController.formatPluralString("Days", Math.round(remaining / (24 * 60 * 60.0f)));
            }
            button.setSubTextHacks(false, true, true, false);
            button.setSubText(LocaleController.formatString(R.string.Gift2UpgradeButtonDecreasesIn, remainingStr), true);

            AndroidUtilities.runOnUIThread(tickUpgradePriceRunnable, 1000);
        } else {
            button.setSubText(null, true);
        }
    }

    private int applyNewGiftFromUpdates(TLGen_InputSavedStarGift fromGift, TLGen_Updates updates, Runnable done) {
        if (updates == null) {
            StarsController.getInstance(currentAccount).invalidateProfileGifts(getDialogId());
            dismiss();
            return 0;
        }
        TLRPC.Message message = null;
        if (updates.update instanceof TLGen_Update_updateNewMessage) {
            message = ((TLGen_Update_updateNewMessage) updates.update).message;
//        } else if (updates.update instanceof TLRPC.TL_updateEditMessage) {
//            message = ((TLRPC.TL_updateEditMessage) updates.update).message;
        } else if (updates.updates != null) {
            for (int i = 0; i < updates.updates.size(); ++i) {
                final TLGen_Update update = updates.updates.get(i);
                if (update instanceof TLGen_Update_updateNewMessage) {
                    message = ((TLGen_Update_updateNewMessage) update).message;
                    break;
                }// else if (update instanceof TLRPC.TL_updateEditMessage) {
//                    message = ((TLRPC.TL_updateEditMessage) update).message;
//                    break;
//                }
            }
        }

        if (message != null) {
            if (savedStarGift != null && fromGift != null && eq(savedStarGift, fromGift) && message != null && message.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                rolling = true;
                final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) message.action;
                savedStarGift.gift = action.gift;
                savedStarGift.flags |= 8;
                savedStarGift.msg_id = message.id;
                savedStarGift.flags &=~ 2048;
                savedStarGift.saved_id = 0;
                savedStarGift.unsaved = !action.saved;
                savedStarGift.refunded = action.refunded;
                savedStarGift.can_upgrade = false;
                savedStarGift.can_resell_at = action.can_resell_at;
                savedStarGift.can_transfer_at = action.can_transfer_at;
                savedStarGift.can_export_at = action.can_export_at;
                set(savedStarGift, giftsList);
                sample_attributes = null;
                rolling = false;
                if (giftsList != null) {
                    giftsList.notifyUpdate();
                } else {
                    StarsController.getInstance(currentAccount).invalidateProfileGifts(dialogId);
                }
                AndroidUtilities.runOnUIThread(done);
                return 1;
//            } else if (MessageObject.getDialogId(message) >= 0 && message != null && message.action instanceof TLGen_MessageAction_messageActionStarGift && ((TLGen_MessageAction_messageActionStarGift) message.action).upgrade_msg_id != 0) {
//                final long dialogId = MessageObject.getDialogId(message);
//                final TLGen_InputSavedStarGift_inputSavedStarGiftUser input = new TLGen_InputSavedStarGift_inputSavedStarGiftUser();
//                input.msg_id = message.id;
//                final int index = getListPosition();
//                StarsController.getInstance(currentAccount).getUserStarGift(input, savedGift -> {
//                    if (savedGift == null) {
//                        StarsController.getInstance(currentAccount).invalidateProfileGifts(getDialogId());
//                        dismiss();
//                        return;
//                    }
//                    if (giftsList != null && index >= 0) {
//                        giftsList.set(index, savedGift);
//                    }
//                    set(savedGift, giftsList);
//                    button.setLoading(false);
//                    AndroidUtilities.runOnUIThread(done);
//                });
//                return 2;
            } else {
                if (giftsList == null) {
                    StarsController.getInstance(currentAccount).invalidateProfileGifts(getDialogId());
                }
                rolling = true;
                savedStarGift = null;
                myProfile = false;
                final MessageObject messageObject = new MessageObject(currentAccount, message, false, false);
                messageObject.setType();
                set(messageObject, giftsList);
                sample_attributes = null;
                rolling = false;
                AndroidUtilities.runOnUIThread(done);
                return 1;
            }
        }
        StarsController.getInstance(currentAccount).invalidateProfileGifts(getDialogId());
        dismiss();
        return 0;
    }

    private void doUpgrade() {
        if (button.isLoading()) return;

        long stars;
        String prepaid_upgrade_hash;
        final TLGen_InputSavedStarGift inputStarGift = getInputStarGift();
        if (inputStarGift == null) {
            return;
        }
        if (messageObject != null) {
            TLGen_MessageAction action = messageObject.messageOwner.action;
            if (action instanceof TLGen_MessageAction_messageActionStarGift) {
                stars = ((TLGen_MessageAction_messageActionStarGift) action).upgrade_stars;
                prepaid_upgrade_hash = stars <= 0 ? ((TLGen_MessageAction_messageActionStarGift) action).prepaid_upgrade_hash : null;
            } else {
                return;
            }
        } else if (savedStarGift != null) {
            stars = savedStarGift.upgrade_stars;
            prepaid_upgrade_hash = stars <= 0 ? savedStarGift.prepaid_upgrade_hash : null;
        } else {
            return;
        }

        if (stars <= 0 && upgrade_form == null) {
            return;
        }

        button.setLoading(true);
        if (stars > 0) {
            final TLMethod_payments_upgradeStarGift req = new TLMethod_payments_upgradeStarGift();
            req.keep_original_details = checkbox.isChecked();
            req.stargift = inputStarGift;
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                if (res instanceof TLGen_Updates) {
                    MessagesController.getInstance(currentAccount).putUsers(((TLGen_Updates) res).users, false);
                    MessagesController.getInstance(currentAccount).putChats(((TLGen_Updates) res).chats, false);
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (err != null || !(res instanceof TLGen_Updates)) {
                        getBulletinFactory()
                            .showForError(err);
                        return;
                    }

                    upgradedOnce = true;
                    upgrade_form = null;
                    applyNewGiftFromUpdates(inputStarGift, (TLGen_Updates) res, () -> {
                        button.setLoading(false);
                        switchPage(PAGE_INFO, true);
                    });

                    Utilities.stageQueue.postRunnable(() -> {
                        MessagesController.getInstance(currentAccount).processUpdates((TLGen_Updates) res, false);
                    });
                });
            });
        } else {

            StarsController s = StarsController.getInstance(currentAccount);
            if (!s.balanceAvailable()) {
                s.getBalance(() -> {
                    if (!s.balanceAvailable()) {
                        getBulletinFactory()
                            .createSimpleBulletin(R.raw.error, formatString(R.string.UnknownErrorCode, "NO_BALANCE"))
                            .ignoreDetach()
                            .show();
                        return;
                    }
                    button.setLoading(false);
                    doUpgrade();
                });
                return;
            }

            final TLMethod_payments_sendStarsForm req2 = new TLMethod_payments_sendStarsForm();
            req2.form_id = upgrade_form.form_id;
            if (!TextUtils.isEmpty(prepaid_upgrade_hash)) {
                final TLGen_InputInvoice_inputInvoiceStarGiftPrepaidUpgrade invoice = new TLGen_InputInvoice_inputInvoiceStarGiftPrepaidUpgrade();
                invoice.hash = prepaid_upgrade_hash;
                invoice.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
                req2.invoice = invoice;
            } else {
                final TLGen_InputInvoice_inputInvoiceStarGiftUpgrade invoice = new TLGen_InputInvoice_inputInvoiceStarGiftUpgrade();
                invoice.keep_original_details = checkbox.isChecked();
                invoice.stargift = inputStarGift;
                req2.invoice = invoice;
            }

            long _formStars = 0;
            for (TLGen_LabeledPrice price : upgrade_form.invoice.prices) {
                _formStars += price.amount;
            }
            final long formStars = _formStars;

            ConnectionsManager.getInstance(currentAccount).sendRequest(req2, (res2, err2) -> AndroidUtilities.runOnUIThread(() -> {
                if (res2 instanceof TLGen_payments_PaymentResult_paymentResult) {
                    TLGen_payments_PaymentResult_paymentResult r = (TLGen_payments_PaymentResult_paymentResult) res2;
                    MessagesController.getInstance(currentAccount).putUsers(r.updates.users, false);
                    MessagesController.getInstance(currentAccount).putChats(r.updates.chats, false);

                    StarsController.getInstance(currentAccount).invalidateTransactions(false);
                    StarsController.getInstance(currentAccount).invalidateBalance();

                    if (!TextUtils.isEmpty(prepaid_upgrade_hash) && savedStarGift != null) {
                        savedStarGift.flags &=~ 65536;
                        savedStarGift.prepaid_upgrade_hash = null;
                    }

                    upgradedOnce = true;
                    upgrade_form = null;
                    applyNewGiftFromUpdates(inputStarGift, r.updates, () -> {
                        button.setLoading(false);
                        if (!TextUtils.isEmpty(prepaid_upgrade_hash)) {
                            dismiss();

                            final BaseFragment fragment = LaunchActivity.getLastFragment();
                            if (fragment == null) return;

                            ChatActivity chatActivity;
                            if (!(fragment instanceof ChatActivity && ((ChatActivity) fragment).getDialogId() == dialogId)) {
                                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.closeProfileActivity, dialogId, false);
                                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.closeChatActivity, dialogId, false);
                                chatActivity = ChatActivity.of(dialogId);
                                chatActivity.whenFullyVisible(() -> {
                                    BulletinFactory.of(chatActivity)
                                        .createSimpleBulletin(
                                                R.raw.gift,
                                                getString(R.string.StarsGiftUpgradeCompleted),
                                                AndroidUtilities.replaceTags(formatString(R.string.StarsGiftUpgradeCompletedText, DialogObject.getShortName(dialogId))),
                                                getString(R.string.StarsGiftUpgradeCompletedMoreButton), () -> {
                                                    final Bundle args = new Bundle();
                                                    if (dialogId >= 0) {
                                                        args.putLong("user_id", dialogId);
                                                    } else {
                                                        args.putLong("chat_id", -dialogId);
                                                    }
                                                    if (dialogId == UserConfig.getInstance(currentAccount).getClientUserId()) {
                                                        args.putBoolean("my_profile", true);
                                                    }
                                                    args.putBoolean("open_gifts", true);
                                                    args.putBoolean("open_gifts_upgradable", true);
                                                    presentFragment(new ProfileActivity(args));
                                                }
                                        )
                                        .show(true);
                                });
                                fragment.presentFragment(chatActivity);
                            } else {
                                chatActivity = (ChatActivity) fragment;
                                BulletinFactory.of(chatActivity)
                                    .createSimpleBulletin(R.raw.gift, getString(R.string.StarsGiftUpgradeCompleted), AndroidUtilities.replaceTags(formatString(R.string.StarsGiftUpgradeCompletedText, DialogObject.getShortName(dialogId))))
                                    .show(true);
                            }

                        } else {
                            switchPage(PAGE_INFO, true);
                        }
                    });

                    Utilities.stageQueue.postRunnable(() -> {
                        MessagesController.getInstance(currentAccount).processUpdates(r.updates, false);
                    });
                } else if (err2 != null && "BALANCE_TOO_LOW".equals(err2.text)) {
                    if (!MessagesController.getInstance(currentAccount).starsPurchaseAvailable()) {
                        button.setLoading(false);
                        showNoSupportDialog(getContext(), resourcesProvider);
                        return;
                    }
                    StarsController.getInstance(currentAccount).invalidateBalance(() -> {
                        final boolean[] purchased = new boolean[] { false };
                        StarsIntroActivity.StarsNeededSheet sheet = new StarsIntroActivity.StarsNeededSheet(getContext(), resourcesProvider, formStars, StarsIntroActivity.StarsNeededSheet.TYPE_STAR_GIFT_UPGRADE, null, () -> {
                            purchased[0] = true;
                            button.setLoading(false);
                            doUpgrade();
                        }, 0);
                        sheet.setOnDismissListener(d -> {
                            button.setLoading(false);
                        });
                        sheet.show();
                    });
                } else {
                    getBulletinFactory()
                        .showForError(err2);
                }
            }));

        }
    }

    private void cantWithBlockchainGiftAlert(int action) {
        final AlertDialog.Builder a = new AlertDialog.Builder(getContext(), resourcesProvider);
        a.setTitle(getString(R.string.Gift2CantDoTitle));
        a.setMessage(getString(R.string.Gift2CantDoText));
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift != null && !TextUtils.isEmpty(gift.slug)) {
            a.setPositiveButton(getString(R.string.OpenFragment), (di, w) -> {
                Browser.openUrlInSystemBrowser(getContext(), "https://fragment.com/gift/" + gift.slug);
            });
        }
        a.setNegativeButton(getString(R.string.Cancel), null);
        a.show();
    }

    /**
     * A gift on sale on chain is held by its sale contract: it can't be sent anywhere from there, neither to someone
     * nor to the own profile, until it is unlisted. Says so instead of the transfer; false for a gift not on sale.
     */
    private boolean showUnlistFirstAlert() {
        if (!OnchainGiftSale.isOnchainLot(getUniqueGift())) return false;
        final AlertDialog.Builder builder = new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(getString(R.string.Gift2TransferOption))
            .setMessage(getString(R.string.GiftOnchainTransferUnlistFirst));
        if (canSellOnchain()) {
            builder.setPositiveButton(getString(R.string.Gift2ActionUnlist), (d, w) -> openOnchainUnlist())
                .setNegativeButton(getString(R.string.Cancel), null);
        } else {
            builder.setPositiveButton(getString(R.string.OK), null);
        }
        builder.show();
        return true;
    }

    public void onTransferClick(View view) {
        if (showUnlistFirstAlert()) return;
        if (view.getAlpha() < 0.99f) {
            cantWithBlockchainGiftAlert(0);
            return;
        }
        if (walletCollectible == null && sitsInBuiltInWallet(getUniqueGift())) {
            // opened from the profile or a chat, but the NFT is in the built-in wallet: the wallet sends it
            openWalletTransfer();
            return;
        }
        openTransfer();
    }

    /**
     * The gift's NFT is in the user's built-in wallet: its owner_address is the wallet's, or the wallet's loaded
     * collectibles have the NFT. A gift just moved to the wallet goes through an intermediary wallet, and for minutes
     * the gift still carries that one as owner_address while the wallet's own list already has the NFT. host_id
     * doesn't tell it: a gift kept in an outside wallet is hosted on the profile too, and that one the built-in
     * wallet can't send.
     */
    private boolean sitsInBuiltInWallet(TL_stars.StarGift gift) {
        if (!(gift instanceof TL_stars.TL_starGiftUnique)) return false;
        final TL_stars.TL_starGiftUnique unique = (TL_stars.TL_starGiftUnique) gift;
        if (TextUtils.isEmpty(unique.gift_address) || TextUtils.isEmpty(unique.owner_address)) return false;
        // on sale the NFT is in the sale contract, though the wallet lists its own lots among the collectibles
        if (OnchainGiftSale.isOnchainLot(unique)) return false;
        final GramWallet wallet = GramWallet.getInstance(currentAccount);
        return GramWallet.addressEquals(unique.owner_address, wallet.getAddress()) || wallet.getCollectibles().has(unique.gift_address);
    }

    /**
     * The wallet's record of the gift for a transfer from the wallet: the one the sheet was opened with (the wallet's
     * collectibles) or, for a gift opened elsewhere that sits in the built-in wallet, the wallet's own.
     */
    private TL_wallet.nftItem walletNft() {
        if (walletCollectible != null) return walletCollectible;
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        return sitsInBuiltInWallet(gift) ? GramWallet.getInstance(currentAccount).collectibleOf(gift) : null;
    }

    public void openTransfer() {
        if (currentHintView != null) {
            currentHintView.hide();
            currentHintView = null;
        }
        if (showUnlistFirstAlert()) return;
        if (canTransferAt() > ConnectionsManager.getInstance(currentAccount).getCurrentTime()) {
            showTimeoutAlertAt(getContext(), false, canTransferAt());
            return;
        }

        final TL_stars.TL_starGiftUnique gift;
        final int can_export_at;
        final long transfer_stars;
        if (savedStarGift != null && savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
            gift = (TL_stars.TL_starGiftUnique) savedStarGift.gift;
            can_export_at = savedStarGift.can_export_at;
            transfer_stars = savedStarGift.transfer_stars;
        } else if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            if (!(action.gift instanceof TL_stars.TL_starGiftUnique)) {
                return;
            }
            gift = (TL_stars.TL_starGiftUnique) action.gift;
            can_export_at = action.can_export_at;
            transfer_stars = action.transfer_stars;
        } else {
            return;
        }
        final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();

        final int days = now > can_export_at ? 0 : (int) Math.max(1, Math.round((float) Math.max(0, can_export_at - now) / (60 * 60 * 24f)));
        final GiftRecipientSheet[] sheet = new GiftRecipientSheet[1];
        final GiftRecipientSheet.Transfer transfer = new GiftRecipientSheet.Transfer();
        transfer.title = getString(R.string.Gift2TransferShort);
        transfer.tonOption = true;
        transfer.tonDays = days;
        transfer.onSelected = dialogId -> {
            if (dialogId == GiftRecipientSheet.OPTION_FRAGMENT || dialogId == GiftRecipientSheet.OPTION_MY_WALLET) {
                if (now < can_export_at) {
                    new AlertDialog.Builder(getContext(), resourcesProvider)
                        .setTitle(getString(R.string.Gift2ExportTONUnlocksAlertTitle))
                        .setMessage(formatPluralString("Gift2ExportTONUnlocksAlertText", Math.max(1, days)))
                        .setPositiveButton(getString(R.string.OK), null)
                        .show();
                } else if (dialogId == GiftRecipientSheet.OPTION_MY_WALLET) {
                    new AlertDialog.Builder(getContext(), resourcesProvider)
                        .setTitle(getString(R.string.Gift2MoveToMyWallet))
                        .setMessage(getString(R.string.Gift2MoveToMyWalletText))
                        .setView(createMoveToWalletView(GramWallet.getInstance(currentAccount).getAddress()))
                        .setCustomViewOffset(20)
                        .setPositiveButton(getString(R.string.Gift2Move), (di, w) -> {
                            startTONTransfer(true, di, di.makeButtonLoading(w), sheet[0]::dismiss);
                        })
                        .setNegativeButton(getString(R.string.Cancel), null)
                        .show();
                } else {
                    final LinearLayout topView = new LinearLayout(getContext());
                    topView.setOrientation(LinearLayout.VERTICAL);
                    topView.addView(new GiftTransferTopView(getContext(), gift), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 0, -4, 0, 0));
                    final TextView titleView = new TextView(getContext());
                    ThemeBind.textColor(titleView, Theme.key_dialogTextBlack, resourcesProvider);
                    titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                    titleView.setTypeface(AndroidUtilities.bold());
                    titleView.setText(getString(R.string.Gift2ExportTONFragmentTitle));
                    topView.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 4, 24, 14));
                    final TextView textView = new TextView(getContext());
                    ThemeBind.textColor(textView, Theme.key_dialogTextBlack, resourcesProvider);
                    textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                    textView.setText(AndroidUtilities.replaceTags(formatString(R.string.Gift2ExportTONFragmentText, getGiftName())));
                    topView.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 0, 24, 4));
                    new AlertDialog.Builder(getContext(), resourcesProvider)
                        .setView(topView)
                        .setPositiveButton(getString(R.string.Gift2ExportTONFragmentOpen), (di, w) -> {
                            startTONTransfer(false, di, di.makeButtonLoading(w), sheet[0]::dismiss);
                        })
                        .setNegativeButton(getString(R.string.Cancel), null)
                        .show();
                }
                return;
            }
            final Runnable showAlert = () -> {
                openTransferAlert(dialogId, progress -> {
                    progress.init();
                    doTransfer(dialogId, err -> {
                        progress.end();
                        sheet[0].dismiss();
                        if (err != null) {
                            AndroidUtilities.runOnUIThread(() -> getBulletinFactory().showForError(err));
                            return;
                        }
                        dismiss();
                    });
                });
            };

            if (dialogId < 0) {
                final TLGen_ChatFull chatFull = MessagesController.getInstance(currentAccount).getChatFull(-dialogId);
                if (chatFull == null) {
                    final TLMethod_channels_getFullChannel req = new TLMethod_channels_getFullChannel();
                    req.channel = MessagesController.getInstance(currentAccount).getInputChannel(-dialogId);
                    ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                        if (res instanceof TLGen_messages_ChatFull) {
                            final TLGen_messages_ChatFull r = (TLGen_messages_ChatFull) res;
                            MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                            MessagesController.getInstance(currentAccount).putChats(r.chats, false);
                            MessagesController.getInstance(currentAccount).putChatFull(r.full_chat);

                            if (!r.full_chat.stargifts_available) {
                                new AlertDialog.Builder(getContext(), resourcesProvider)
                                    .setTitle(getString(R.string.Gift2ChannelDoesntSupportGiftsTitle))
                                    .setMessage(getString(R.string.Gift2ChannelDoesntSupportGiftsText))
                                    .setPositiveButton(getString(R.string.OK), null)
                                    .show();
                                return;
                            }

                            showAlert.run();
                        } else {
                            getBulletinFactory().makeForError(err).ignoreDetach().show();
                        }
                    }));
                    return;
                }

                if (!chatFull.stargifts_available) {
                    new AlertDialog.Builder(getContext(), resourcesProvider)
                        .setTitle(getString(R.string.Gift2ChannelDoesntSupportGiftsTitle))
                        .setMessage(getString(R.string.Gift2ChannelDoesntSupportGiftsText))
                        .setPositiveButton(getString(R.string.OK), null)
                        .show();
                    return;
                }
            } else if (dialogId >= 0) {
                final TLGen_User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
                final TLGen_UserFull userFull = MessagesController.getInstance(currentAccount).getUserFull(dialogId);
                if (userFull != null && userFull.disallowed_stargifts != null && userFull.disallowed_stargifts.disallow_unique_stargifts) {
                    BulletinFactory.of(sheet[0].container, resourcesProvider).createSimpleBulletin(R.raw.error, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.UserDisallowedGifts, DialogObject.getShortName(dialogId)))).show();
                    return;
                }

                if (userFull == null && user != null) {
                    final TLMethod_users_getFullUser req = new TLMethod_users_getFullUser();
                    req.id = MessagesController.getInstance(currentAccount).getInputUser(user);
                    ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                        if (res instanceof TLGen_users_UserFull) {
                            final TLGen_users_UserFull r = (TLGen_users_UserFull) res;
                            MessagesController.getInstance(currentAccount).putUsers(r.users, false);
                            MessagesController.getInstance(currentAccount).putChats(r.chats, false);
                            if (r.full_user != null && r.full_user.disallowed_stargifts != null && r.full_user.disallowed_stargifts.disallow_unique_stargifts) {
                                BulletinFactory.of(sheet[0].container, resourcesProvider).createSimpleBulletin(R.raw.error, AndroidUtilities.replaceTags(LocaleController.formatString(R.string.UserDisallowedGifts, DialogObject.getShortName(dialogId)))).show();
                                return;
                            }
                            showAlert.run();
                        } else {
                            getBulletinFactory().makeForError(err).ignoreDetach().show();
                        }
                    }));
                    return;
                }
            }
            showAlert.run();
        };
        sheet[0] = GiftRecipientSheet.createTransfer(getContext(), currentAccount, BirthdayController.getInstance(currentAccount).getState(), transfer, resourcesProvider);
        sheet[0].show();
    }

    private int walletDisplayRequestId;
    private Boolean walletDisplayConfirmed;
    private void toggleWalletDisplay() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null || TextUtils.isEmpty(gift.slug)) return;
        final boolean display = gift.host_id == null;
        if (walletDisplayConfirmed == null) {
            walletDisplayConfirmed = !display;
        }
        setWalletDisplayed(gift, display);
        final int requestId = ++walletDisplayRequestId;
        final TLMethod_payments_displayStarGift req = new TLMethod_payments_displayStarGift();
        req.peer = display ? MessagesController.getInstance(currentAccount).getInputPeer(UserConfig.getInstance(currentAccount).getClientUserId()) : null;
        req.slug = gift.slug;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            if (TLGen_Bool.boolTrue.is(res)) {
                walletDisplayConfirmed = display;
                return;
            }
            if (requestId != walletDisplayRequestId) return;
            setWalletDisplayed(gift, walletDisplayConfirmed);
            getBulletinFactory().showForError(err != null ? err.text : "NULL_ERROR");
        });
    }

    private void setWalletDisplayed(TL_stars.TL_starGiftUnique gift, boolean display) {
        if (display) {
            final TLGen_Peer_peerUser peer = new TLGen_Peer_peerUser();
            peer.user_id = UserConfig.getInstance(currentAccount).getClientUserId();
            gift.host_id = peer;
            gift.flags |= 4096;
        } else {
            gift.host_id = null;
            gift.flags &= ~4096;
        }
        topView.setWalletDisplayed(display);
        updateWalletFooter();
    }

    /**
     * A legacy Fragment lot while Fragment resale is off for the user (appConfig stargifts_fragment_resale_enabled =
     * false): it is shown as a gift that is not for sale, the user never learns about Fragment lots. A fixed price
     * sale is never hidden: an existing one stays buyable while new listings are off (stargifts_fixed_sale_enabled
     * only gates listing). A lot of the user's own wallet still shows (see {@link #canSellOnchain()}).
     * <p>
     * Without the built-in wallet (appConfig wallet_available off) on-chain lots still show, their Buy opens the Grams
     * intro.
     */
    public static boolean isHiddenOnchainLot(int currentAccount, TL_stars.StarGift gift) {
        if (!OnchainGiftSale.isOnchainLot(gift)) return false;
        final AppGlobalConfig config = MessagesController.getInstance(currentAccount).config;
        if (((TL_stars.TL_starGiftUnique) gift).fixed_sale) return false;
        return !config.stargiftsFragmentResaleEnabled.get();
    }

    /**
     * The NFT is in the own built-in wallet: owner_address is the wallet's, or the wallet lists the NFT (a gift on its
     * way there carries an intermediary wallet as its owner for minutes). host_id alone doesn't tell it: a gift hosted
     * on the profile may sit in an outside wallet, or, after it was moved back to the profile, in Telegram's own wallet
     * until the server takes it for the user's again; the built-in wallet can't sell or send either. Only while the
     * wallet's address isn't loaded yet (a link opened at start) is host_id all there is to go by.
     */
    private boolean isInMyWallet(TL_stars.TL_starGiftUnique gift) {
        if (gift == null || TextUtils.isEmpty(gift.owner_address)) return false;
        final GramWallet wallet = GramWallet.getInstance(currentAccount);
        final String myAddress = wallet.getAddress();
        if (TextUtils.isEmpty(myAddress)) return isHostedByMe(gift);
        return GramWallet.addressEquals(gift.owner_address, myAddress) || wallet.getCollectibles().has(gift.gift_address);
    }

    private boolean isHostedByMe(TL_stars.TL_starGiftUnique gift) {
        return gift != null && gift.host_id != null && DialogObject.getPeerDialogId(gift.host_id) == UserConfig.getInstance(currentAccount).getClientUserId();
    }

    private boolean canSellOnchain() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null || TextUtils.isEmpty(gift.slug)) return false;
        // the wallet's own NFT, an own on-chain lot, a profile gift that sits in the own wallet (opened from the
        // profile it has no owner_id, only owner_address and host_id), or a profile gift of the on-chain market
        final boolean mine = walletCollectible != null || isMyOnchainLot(gift) || isInMyWallet(gift)
            || OnchainGiftSale.usesOnchainMarket(gift) && isMine(currentAccount, DialogObject.getPeerDialogId(gift.owner_id));
        if (!mine) return false;
        final AppGlobalConfig config = MessagesController.getInstance(currentAccount).config;
        // every on-chain listing, price change and cancel is signed by the built-in wallet
        if (!config.walletAvailable.get()) return false;
        // an existing sale of one's own is still repriced and cancelled while new listings are off
        return config.stargiftsFragmentResaleEnabled.get() || config.stargiftsFixedSaleEnabled.get() || isMyOnchainLot(gift);
    }

    /**
     * The wallet hands over the gift it cached with its collectibles, which knows nothing about a Fragment listing
     * made since (onchain_sale, price). Shown at once, then replaced by the server's state.
     */
    private void refreshWalletCollectibleGift() {
        final TL_wallet.nftItem collectible = walletCollectible;
        final String requestSlug = slug;
        final TLMethod_payments_getUniqueStarGift req = new TLMethod_payments_getUniqueStarGift();
        req.slug = requestSlug;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(res instanceof TLGen_payments_UniqueStarGift) || !(((TLGen_payments_UniqueStarGift) res).gift instanceof TL_stars.TL_starGiftUnique)) return;
            if (isDismissed() || walletCollectible != collectible || !TextUtils.equals(slug, requestSlug)) return;
            final TLGen_payments_UniqueStarGift r = (TLGen_payments_UniqueStarGift) res;
            MessagesController.getInstance(currentAccount).putUsers(r.users, false);
            MessagesController.getInstance(currentAccount).putChats(r.chats, false);
            final TL_stars.TL_starGiftUnique gift = (TL_stars.TL_starGiftUnique) r.gift;
            GramWallet.keepCraftChance(collectible.gift, gift);
            collectible.gift = gift;
            set(requestSlug, gift, giftsList);
        }));
    }

    /**
     * A Fragment lot put up from the user's own wallet: the NFT sits in the sale contract, the server reports the
     * seller's wallet as owner_address. Opened from the catalog it is not a lot to buy but one to unlist.
     */
    private boolean isMyOnchainLot(TL_stars.StarGift gift) {
        if (!(gift instanceof TL_stars.TL_starGiftUnique)) return false;
        final TL_stars.TL_starGiftUnique unique = (TL_stars.TL_starGiftUnique) gift;
        if (!OnchainGiftSale.isOnchainLot(unique)) return false;
        // the server says the user runs this sale (can reprice and cancel it), wherever the gift was opened from
        if (unique.my_sale) return true;
        // what follows is for a gift that came without my_sale. Opened from the own wallet's collectibles: the NFT
        // is the user's by the wallet's list. The gift itself may tell nothing: owner_address is the sale contract
        // while it is on sale, and host_id comes only with a gift shown on the profile
        if (walletCollectible != null) return true;
        // host_id comes with the gift itself: the wallet's address may not be loaded yet (a link opened at start)
        if (unique.host_id != null && DialogObject.getPeerDialogId(unique.host_id) == UserConfig.getInstance(currentAccount).getClientUserId()) {
            return true;
        }
        return !TextUtils.isEmpty(unique.owner_address)
            && GramWallet.addressEquals(unique.owner_address, GramWallet.getInstance(currentAccount).getAddress());
    }

    /**
     * Lists the gift for sale, from the menu's "Sell" and the profile's Resell button. The server picks the contract
     * (a standalone fixed price sale or a legacy Fragment listing), the confirmation is worded for what it prepared.
     */
    private void openOnchainSell() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (!canSellOnchain()) return;
        // in the style of the offers' "Offer to Buy": gray sheet, white card, the wallet's balance above
        final org.telegram.ui.Gifts.OnchainSellPriceSheet[] sheet = new org.telegram.ui.Gifts.OnchainSellPriceSheet[1];
        sheet[0] = new org.telegram.ui.Gifts.OnchainSellPriceSheet(getContext(), currentAccount, resourcesProvider, price -> {
            sheet[0].dismiss();
            OnchainGiftSale.list(getContext(), currentAccount, gift, price, resourcesProvider, button::setLoading, getBulletinFactory(), () -> {
                if (onGiftUpdatedListener != null) {
                    onGiftUpdatedListener.run();
                }
                dismiss();
            });
        });
        final AppGlobalConfig sellConfig = MessagesController.getInstance(currentAccount).config;
        // The server prepares the listing and picks its kind, the confirmation names it. Until then: a gift of the
        // on-chain market says it itself (fixed_sale: its price can be changed on chain, so a fixed price sale; the
        // wallet's gifts come with both flags before they are listed), another one by what is switched on.
        sheet[0].setFixedSale(gift != null && gift.onchain_sale ? gift.fixed_sale : sellConfig.stargiftsFixedSaleEnabled.get());
        sheet[0].show();
    }

    private void openOnchainChangePrice() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift != null && gift.fixed_sale) {
            // a fixed price sale is repriced in place, with one message to its sale contract
            if (!canSellOnchain()) return;
            final org.telegram.ui.Gifts.OnchainSellPriceSheet[] sheet = new org.telegram.ui.Gifts.OnchainSellPriceSheet[1];
            sheet[0] = new org.telegram.ui.Gifts.OnchainSellPriceSheet(getContext(), currentAccount, resourcesProvider, price -> {
                sheet[0].dismiss();
                OnchainGiftSale.changePrice(getContext(), currentAccount, gift, price, resourcesProvider, button::setLoading, getBulletinFactory(), () -> {
                    if (onGiftUpdatedListener != null) {
                        onGiftUpdatedListener.run();
                    }
                    dismiss();
                });
            });
            sheet[0].setChangePrice(gift.getResellAmount(AmountUtils.Currency.TON).asNano());
            sheet[0].show();
            return;
        }
        // An active legacy on-chain lot can't be repriced in place: it is unlisted and listed again
        new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(getString(R.string.Gift2ChangePrice))
            .setMessage(getString(R.string.GiftOnchainChangePriceText))
            .setPositiveButton(getString(R.string.Gift2ActionUnlist), (d, w) -> openOnchainUnlist())
            .setNegativeButton(getString(R.string.Cancel), null)
            .show();
    }

    private void openOnchainUnlist() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (!canSellOnchain()) return;
        OnchainGiftSale.cancel(getContext(), currentAccount, gift, resourcesProvider, button::setLoading, getBulletinFactory(), () -> {
            if (onGiftUpdatedListener != null) {
                onGiftUpdatedListener.run();
            }
            dismiss();
        });
    }

    private void openWalletTransfer() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        // the wallet lists its own lots among the collectibles, but the NFT is in the sale contract: the server
        // refuses to prepare its transfer (STARGIFT_NFT_NOT_OWNED) until the gift is unlisted
        if (showUnlistFirstAlert()) return;
        if (walletNft() == null || gift == null || TextUtils.isEmpty(gift.slug)) return;

        final GiftRecipientSheet[] sheet = new GiftRecipientSheet[1];
        final GiftRecipientSheet.Transfer transfer = new GiftRecipientSheet.Transfer();
        transfer.title = getString(R.string.Gift2TransferShort);
        transfer.myGiftsOption = true;
        transfer.onSelected = selectedId -> {
            if (selectedId == GiftRecipientSheet.OPTION_MY_GIFTS) {
                openMoveToMyGiftsAlert(sheet[0]);
                return;
            }
            if (selectedId == GiftRecipientSheet.OPTION_FRAGMENT || selectedId == GiftRecipientSheet.OPTION_MY_WALLET) {
                return;
            }
            openWalletTransferAlert(selectedId, sheet[0]);
        };
        sheet[0] = GiftRecipientSheet.createTransfer(getContext(), currentAccount, BirthdayController.getInstance(currentAccount).getState(), transfer, resourcesProvider);
        sheet[0].show();
    }

    /**
     * The confirmation of a transfer from the wallet to someone. The transfer is prepared by the server and its network
     * fee estimated before the question is asked, so that it names what the wallet pays (as "Move to My Gifts" does).
     */
    private void openWalletTransferAlert(long selectedId, GiftRecipientSheet sheet) {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (walletNft() == null || gift == null || TextUtils.isEmpty(gift.slug)) return;
        final AlertDialog progress = new AlertDialog(getContext(), AlertDialog.ALERT_TYPE_SPINNER, resourcesProvider);
        progress.showDelayed(300);
        final TLMethod_payments_depositStarGift req = new TLMethod_payments_depositStarGift();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(selectedId);
        req.slug = gift.slug;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (deposit, error) -> {
            if (deposit == null) {
                progress.dismiss();
                BulletinFactory.of(sheet.container, resourcesProvider).showForError(error);
                return;
            }
            final boolean[] estimated = new boolean[1];
            final Runnable[] cancelEmulation = new Runnable[1];
            final Utilities.Callback<Long> show = fee -> {
                if (estimated[0]) return;
                estimated[0] = true;
                progress.dismiss();
                if (!isShowing() || !sheet.isShowing()) return;
                final String name = selectedId >= 0 ?
                    UserObject.getForcedFirstName(MessagesController.getInstance(currentAccount).getUser(selectedId)) :
                    DialogObject.getShortName(currentAccount, selectedId);
                final SpannableStringBuilder text = new SpannableStringBuilder(AndroidUtilities.replaceTags(formatString(R.string.Gift2TransferText, getGiftName(), name)));
                if (fee > 0) {
                    text.append("\n\n").append(LocaleController.formatSpannable(R.string.WalletNetworkFeeAmount, GramWallet.formatGramsWithUnit(fee)));
                }
                openTransferAlert(selectedId, 0, text, false, p -> depositWalletGift(selectedId, deposit, fee, p, sheet));
            };
            // no estimate in time: the question without the fee, as when the emulation fails
            final Runnable timeout = () -> {
                if (cancelEmulation[0] != null) cancelEmulation[0].run();
                show.run(0L);
            };
            AndroidUtilities.runOnUIThread(timeout, 5000);
            cancelEmulation[0] = GramWallet.getInstance(currentAccount).emulateDepositNFT(deposit, (transaction, emulationError) -> {
                AndroidUtilities.cancelRunOnUIThread(timeout);
                show.run(transaction != null && transaction.fee > 0 ? transaction.fee : 0L);
            });
        });
    }

    private void openMoveToMyGiftsAlert(GiftRecipientSheet sheet) {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (walletNft() == null || gift == null || TextUtils.isEmpty(gift.slug)) return;
        final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();

        final TextView feeView = new TextView(getContext());
        feeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        ThemeBind.textColor(feeView, Theme.key_dialogTextGray3, resourcesProvider);
        feeView.setGravity(Gravity.CENTER);
        final SpannableStringBuilder loadingFee = new SpannableStringBuilder(" ");
        loadingFee.setSpan(new LoadingSpan(feeView, dp(160)), 0, loadingFee.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        feeView.setText(loadingFee);

        final TLGen_payments_StarGiftDepositPayload[] deposit = new TLGen_payments_StarGiftDepositPayload[1];
        final long[] networkFee = new long[1];
        final Runnable[] cancelEmulation = new Runnable[1];
        final boolean[] dismissed = new boolean[1];
        final TLMethod_payments_depositStarGift req = new TLMethod_payments_depositStarGift();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(selfId);
        req.slug = gift.slug;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            if (dismissed[0]) return;
            if (res == null) {
                feeView.setVisibility(View.GONE);
                return;
            }
            deposit[0] = res;
            if (GramWallet.getInstance(currentAccount).getBalance() < res.amount) {
                feeView.setVisibility(View.GONE);
                return;
            }
            cancelEmulation[0] = GramWallet.getInstance(currentAccount).emulateDepositNFT(res, (transaction, error) -> {
                if (transaction == null || transaction.fee <= 0) {
                    feeView.setVisibility(View.GONE);
                    return;
                }
                networkFee[0] = transaction.fee;
                feeView.setText(LocaleController.formatSpannable(R.string.WalletNetworkFeeAmount, GramWallet.formatGramsWithUnit(transaction.fee)));
            });
        });

        final AlertDialog dialog = new AlertDialog.Builder(getContext(), resourcesProvider)
            .setTitle(getString(R.string.Gift2MoveToMyGifts))
            .setMessage(getString(R.string.Gift2MoveToMyGiftsText))
            .setView(createMoveToMyGiftsView(feeView))
            .setCustomViewOffset(20)
            .setPositiveButton(getString(R.string.Gift2Move), (di, w) -> depositWalletGift(selfId, deposit[0], networkFee[0], di.makeButtonLoading(w), sheet))
            .setNegativeButton(getString(R.string.Cancel), null)
            .create();
        dialog.setOnDismissListener(d -> {
            dismissed[0] = true;
            if (cancelEmulation[0] != null) {
                cancelEmulation[0].run();
            }
        });
        dialog.show();
    }

    /** @param networkFee the estimated network fee of the prepared deposit (nanograms), 0 when unknown */
    private void depositWalletGift(long dialogId, TLGen_payments_StarGiftDepositPayload preparedDeposit, long networkFee, Browser.Progress progress, GiftRecipientSheet sheet) {
        final TL_wallet.nftItem collectible = walletNft();
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (collectible == null || gift == null || TextUtils.isEmpty(gift.slug)) return;
        // opened outside the wallet there is no list of transactions to show the transfer: its outcome is told
        final boolean fromWallet = walletCollectible != null;
        final String giftName = getGiftName();
        progress.init();
        final Utilities.Callback<TLGen_payments_StarGiftDepositPayload> send = deposit -> {
            // the wallet pays the message's amount and, separately, its network fee
            final long needed = deposit.amount + Math.max(0, networkFee);
            if (GramWallet.getInstance(currentAccount).getBalance() < needed) {
                progress.end();
                new AlertDialog.Builder(getContext(), resourcesProvider)
                    .setTitle(getString(R.string.WalletNotEnoughGram))
                    .setMessage(LocaleController.formatSpannable(R.string.WalletNotEnoughGramToTransferGift, GramWallet.formatGramCapital(needed)))
                    .setNegativeButton(getString(R.string.WalletNotNow), null)
                    .setPositiveButton(getString(R.string.WalletTopUp), (di2, w2) -> WalletActivity.openWalletQRAlert(getContext(), currentAccount, resourcesProvider))
                    .show();
                return;
            }
            final TLGen_User user = dialogId > 0 ? MessagesController.getInstance(currentAccount).getUser(dialogId) : null;
            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
            final TLRPC.Document document = gift.getDocument();
            final int account = currentAccount;
            GramWallet.getInstance(currentAccount).depositNFT(user, collectible, deposit, sendError -> {
                progress.end();
                if (GramWallet.isCancelled(sendError)) {
                    // the user closed the wallet's password or passcode request themselves: back to the question, nothing to tell
                    return;
                }
                if (sendError != null) {
                    (sheet != null ? BulletinFactory.of(sheet.container, resourcesProvider) : getBulletinFactory()).showForError(sendError);
                    return;
                }
                if (sheet != null) {
                    sheet.dismiss();
                }
                dismiss();
                final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                if (fragment instanceof WalletActivity) {
                    ((WalletActivity) fragment).showTransactions();
                }
            }, dialogId != selfId ? (fromWallet ? null : success -> {
                if (success) {
                    StarsController.getInstance(account).invalidateProfileGifts(selfId);
                }
                showGiftMovedBulletin(document, success ?
                    AndroidUtilities.replaceTags(formatString(R.string.Gift2TransferredText, giftName, DialogObject.getShortName(dialogId))) :
                    formatString(R.string.GiftOnchainFailed, giftName), null);
            }) : success -> {
                if (!success) {
                    // from the wallet its history shows the failed transfer; opened elsewhere nothing would tell
                    if (!fromWallet) showGiftMovedBulletin(document, formatString(R.string.GiftOnchainFailed, giftName), null);
                    return;
                }
                StarsController.getInstance(account).invalidateProfileGifts(selfId);
                // the server credits the profile once it indexed the transfer: the list is reloaded again then
                OnchainGiftSale.syncGiftOwner(account, gift.slug, false);
                showGiftMovedBulletin(document, getString(R.string.Gift2MovedToProfile), () -> {
                    final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                    if (lastFragment == null) return;
                    final Bundle args = new Bundle();
                    args.putLong("user_id", selfId);
                    args.putBoolean("my_profile", true);
                    args.putBoolean("open_gifts", true);
                    lastFragment.presentFragment(new ProfileActivity(args));
                });
            });
        };
        if (preparedDeposit != null) {
            send.run(preparedDeposit);
            return;
        }
        final TLMethod_payments_depositStarGift req = new TLMethod_payments_depositStarGift();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
        req.slug = gift.slug;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (deposit, error) -> {
            if (deposit == null) {
                progress.end();
                (sheet != null ? BulletinFactory.of(sheet.container, resourcesProvider) : getBulletinFactory()).showForError(error);
                return;
            }
            send.run(deposit);
        });
    }

    // Attached to the fragment itself (not a sheet that is being dismissed), after the sheets close
    private static void showGiftMovedBulletin(TLRPC.Document document, CharSequence text, Runnable onView) {
        AndroidUtilities.runOnUIThread(() -> {
            final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
            final BulletinFactory factory = fragment != null ? BulletinFactory.of(fragment) : BulletinFactory.global();
            final Bulletin bulletin;
            if (onView == null) {
                bulletin = document != null ?
                    factory.createEmojiBulletin(document, text) :
                    factory.createSimpleBulletin(R.raw.contact_check, text);
            } else {
                bulletin = document != null ?
                    factory.createEmojiBulletin(document, text, getString(R.string.Gift2UniqueView), onView) :
                    factory.createSimpleBulletin(R.raw.contact_check, text, getString(R.string.Gift2UniqueView), onView);
            }
            bulletin.ignoreDetach().show();
        });
    }

    private boolean keepOnProfile = true;
    private View createMoveToWalletView(String address) {
        final LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);

        if (!TextUtils.isEmpty(address)) {
            final TextView addressView = new TextView(getContext());
            addressView.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MONO));
            addressView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.5f);
            addressView.setLetterSpacing(0.3f / 16.5f);
            addressView.setLineSpacing(dp(23) - addressView.getPaint().getFontMetricsInt(null), 1f);
            addressView.setIncludeFontPadding(false);
            addressView.setGravity(Gravity.CENTER);
            addressView.setPadding(0, dp(14), 0, dp(14));
            final int textColor = Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider);
            ThemeBind.fillBackground(addressView, Theme.createRoundRectDrawable(dp(20), Theme.multAlpha(textColor, 0.045f)), ThemeBind.multAlpha(Theme.key_dialogTextBlack, 0.045f), resourcesProvider);
            addressView.setText(formatAddressGrid(address, textColor, Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider)));
            layout.addView(addressView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20, 0, 20, 14));
        }

        final TextView appearView = new TextView(getContext());
        appearView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        ThemeBind.textColor(appearView, Theme.key_dialogTextBlack, resourcesProvider);
        appearView.setGravity(Gravity.CENTER);
        appearView.setText(getString(R.string.Gift2MoveAppearIn));
        layout.addView(appearView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 0));

        final LinearLayout pathView = new LinearLayout(getContext());
        pathView.setOrientation(LinearLayout.HORIZONTAL);
        pathView.setGravity(Gravity.CENTER_VERTICAL);
        addPathCrumb(pathView, R.drawable.msg_settings, 14, Theme.key_dialogTextGray3, getString(R.string.Settings), true);
        addPathCrumb(pathView, R.drawable.mini_gram_14, 15, Theme.key_featuredStickers_addButton, getString(R.string.WalletAttachMoney), true);
        addPathCrumb(pathView, R.drawable.menu_gift, 14, Theme.key_dialogTextGray3, getString(R.string.WalletCollectibles), false);
        layout.addView(pathView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 7, 0, 3));

        keepOnProfile = true;
        final CheckBoxCell keepCell = new CheckBoxCell(getContext(), CheckBoxCell.TYPE_CHECK_BOX_DEFAULT, resourcesProvider);
        ThemeBind.selectorBackground(keepCell, Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_ROUNDRECT_6DP, dp(12)), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);
        keepCell.setMultiline(true);
        final FrameLayout.LayoutParams checkLayoutParams = (FrameLayout.LayoutParams) keepCell.getCheckBoxView().getLayoutParams();
        checkLayoutParams.topMargin = 0;
        checkLayoutParams.gravity = (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL;
        keepCell.getCheckBoxView().setLayoutParams(checkLayoutParams);
        keepCell.setText(getString(R.string.Gift2KeepOnProfile), "", true, false);
        keepCell.setPadding(LocaleController.isRTL ? dp(4) : 0, dp(12), LocaleController.isRTL ? 0 : dp(4), dp(12));
        keepCell.setOnClickListener(v -> {
            keepOnProfile = !keepOnProfile;
            keepCell.setChecked(keepOnProfile, true);
        });
        layout.addView(keepCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 4, 8, 0));

        return layout;
    }

    private void addPathCrumb(LinearLayout pathView, int iconResId, int iconSize, int iconColorKey, CharSequence text, boolean separator) {
        final ImageView iconView = new ImageView(getContext());
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setImageResource(iconResId);
        ThemeBind.colorFilter(iconView, iconColorKey, resourcesProvider, PorterDuff.Mode.SRC_IN);
        pathView.addView(iconView, LayoutHelper.createLinear(iconSize, iconSize, Gravity.CENTER_VERTICAL, iconSize < 15 ? 1 : 0, 0, iconSize < 15 ? 1 : 0, 0));

        final TextView textView = new TextView(getContext());
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        ThemeBind.textColor(textView, Theme.key_dialogTextGray3, resourcesProvider);
        textView.setText(text);
        pathView.addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 0, 0));

        if (separator) {
            final ImageView arrowView = new ImageView(getContext());
            arrowView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            arrowView.setImageResource(R.drawable.msg_mini_topicarrow);
            ThemeBind.colorFilter(arrowView, Theme.key_dialogTextGray3, resourcesProvider, PorterDuff.Mode.SRC_IN);
            pathView.addView(arrowView, LayoutHelper.createLinear(11, 11, Gravity.CENTER_VERTICAL, 5, 0, 2, 0));
        }
    }

    // 3 lines of 4 chunks, chunks colored in a checkerboard pattern
    private static CharSequence formatAddressGrid(String address, int accentColor, int grayColor) {
        final SpannableStringBuilder sb = new SpannableStringBuilder();
        final int chunks = (address.length() + 3) / 4;
        for (int i = 0; i < chunks; ++i) {
            if (i > 0) {
                sb.append(i % 4 == 0 ? "\n" : " ");
            }
            final int start = sb.length();
            sb.append(address, i * 4, Math.min(address.length(), i * 4 + 4));
            final boolean accent = (i % 4 + i / 4) % 2 == 0;
            sb.setSpan(new ForegroundColorSpan(accent ? accentColor : grayColor), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private View createMoveToMyGiftsView(View feeView) {
        final TLGen_User self = UserConfig.getInstance(currentAccount).getCurrentUser();
        final LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);

        final FrameLayout userView = new FrameLayout(getContext());
        ThemeBind.fillBackground(userView, Theme.createRoundRectDrawable(dp(20), Theme.multAlpha(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider), 0.045f)), ThemeBind.multAlpha(Theme.key_dialogTextBlack, 0.045f), resourcesProvider);
        final BackupImageView avatarView = new BackupImageView(getContext());
        avatarView.setRoundRadius(dp(21));
        final AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(self);
        avatarView.setForUserOrChat(self, avatarDrawable);
        userView.addView(avatarView, LayoutHelper.createFrame(42, 42, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));

        final TextView nameView = new TextView(getContext());
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        nameView.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(nameView, Theme.key_dialogTextBlack, resourcesProvider);
        nameView.setSingleLine();
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nameView.setText(Emoji.replaceEmoji(UserObject.getUserName(self), nameView.getPaint().getFontMetricsInt(), false));
        userView.addView(nameView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 66, 11, 12, 0));

        final TextView phoneView = new TextView(getContext());
        phoneView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        ThemeBind.textColor(phoneView, Theme.key_dialogTextGray3, resourcesProvider);
        phoneView.setSingleLine();
        phoneView.setEllipsize(TextUtils.TruncateAt.END);
        if (self != null && !TextUtils.isEmpty(self.phone)) {
            phoneView.setText(PhoneFormat.getInstance().format("+" + self.phone));
        } else if (self != null && UserObject.getPublicUsername(self) != null) {
            phoneView.setText("@" + UserObject.getPublicUsername(self));
        }
        userView.addView(phoneView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 66, 33, 12, 0));
        layout.addView(userView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 62, 20, 0, 20, 16));

        final TextView appearView = new TextView(getContext());
        appearView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        ThemeBind.textColor(appearView, Theme.key_dialogTextBlack, resourcesProvider);
        appearView.setGravity(Gravity.CENTER);
        appearView.setText(getString(R.string.Gift2MoveAppearIn));
        layout.addView(appearView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 0));

        final LinearLayout pathView = new LinearLayout(getContext());
        pathView.setOrientation(LinearLayout.HORIZONTAL);
        pathView.setGravity(Gravity.CENTER_VERTICAL);
        addPathCrumb(pathView, R.drawable.msg_openprofile, 14, Theme.key_dialogTextGray3, getString(R.string.MyProfile), true);
        addPathCrumb(pathView, R.drawable.menu_gift, 14, Theme.key_dialogTextGray3, getString(R.string.ProfileGifts), false);
        layout.addView(pathView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 7, 0, 3));

        layout.addView(feeView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 4, 24, 4));

        return layout;
    }

    public void openTransferAlert(long dialogId, Utilities.Callback<Browser.Progress> confirmed) {
        final long transfer_stars;
        if (savedStarGift != null && savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
            transfer_stars = savedStarGift.transfer_stars;
        } else if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            if (!(action.gift instanceof TL_stars.TL_starGiftUnique)) {
                return;
            }
            transfer_stars = action.transfer_stars;
        } else {
            return;
        }
        openTransferAlert(dialogId, transfer_stars, confirmed);
    }

    private void openTransferAlert(long dialogId, long stars, Utilities.Callback<Browser.Progress> confirmed) {
        openTransferAlert(dialogId, stars, null, true, confirmed);
    }

    private void openTransferAlert(long dialogId, long stars, CharSequence text, boolean showBalance, Utilities.Callback<Browser.Progress> confirmed) {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (gift == null) return;

        final String name;
        final TLObject obj;
        if (dialogId >= 0) {
            final TLGen_User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
            name = UserObject.getForcedFirstName(user);
            obj = user;
        } else {
            final TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
            name = chat == null ? "" : chat.title;
            obj = chat;
        }
        final LinearLayout topView = new LinearLayout(getContext());
        topView.setOrientation(LinearLayout.VERTICAL);
        topView.addView(new GiftTransferTopView(getContext(), gift, obj), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 0, -4, 0, 0));
        final TextView textView = new TextView(getContext());
        ThemeBind.textColor(textView, Theme.key_dialogTextBlack, resourcesProvider);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        textView.setText(text != null ? text : AndroidUtilities.replaceTags(stars > 0 ?
            formatPluralStringComma("Gift2TransferPriceText", (int) stars, getGiftName(), DialogObject.getShortName(dialogId)) :
            formatString(R.string.Gift2TransferText, getGiftName(), name)
        ));
        topView.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 4, 24, 4));
        final TableView tableView = new TableView(getContext(), resourcesProvider);
        addAttributeRow(tableView, findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class));
        addAttributeRow(tableView, findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class));
        addAttributeRow(tableView, findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class));
        if (!TextUtils.isEmpty(gift.slug) && (gift.flags & 256) != 0) {
            final String roundedValue = BillingController.getInstance().formatCurrency(gift.value_amount, gift.value_currency, BillingController.getInstance().getCurrencyExp(gift.value_currency), true);
            tableView.addRow(getString(R.string.GiftValue2), "~" + roundedValue);
        }
        topView.addView(tableView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 23, 16, 23, 4));
        new AlertDialog.Builder(getContext(), resourcesProvider)
            .setView(topView)
            .setPositiveButton(stars > 0 ? replaceStars(formatString(R.string.Gift2TransferDoPrice, (int) stars)) : getString(R.string.Gift2TransferDo), (di, w) -> {
                confirmed.run(di.makeButtonLoading(w));
            })
            .setNegativeButton(getString(R.string.Cancel), null)
            .create()
            .setShowStarsBalance(showBalance)
            .show();
    }

    private TLGen_account_TmpPassword getValidTmpPassword() {
        final UserConfig userConfig = UserConfig.getInstance(currentAccount);
        if (userConfig.tmpPassword != null && userConfig.tmpPassword.valid_until < ConnectionsManager.getInstance(currentAccount).getCurrentTime() + 60) {
            userConfig.tmpPassword = null;
            userConfig.saveConfig(false);
        }
        return userConfig.tmpPassword;
    }

    private void startTONTransfer(boolean toWallet, DialogInterface dialog, Browser.Progress progress, Runnable dismiss) {
        progress.init();
        final TLGen_account_TmpPassword tmpPassword = getValidTmpPassword();
        if (tmpPassword == null) {
            openTONTransferPassword(toWallet, progress, dismiss);
            return;
        }
        initTONTransfer(tmpPassword.tmp_password, null, toWallet, tmpInvalid -> {
            if (tmpInvalid) {
                final UserConfig userConfig = UserConfig.getInstance(currentAccount);
                userConfig.tmpPassword = null;
                userConfig.saveConfig(false);
                openTONTransferPassword(toWallet, progress, dismiss);
            } else {
                progress.end();
                dialog.dismiss();
                dismiss.run();
            }
        });
    }

    private void openTONTransferPassword(boolean toWallet, Browser.Progress progress, Runnable dismiss) {
        final TwoStepVerificationActivity passwordFragment = new TwoStepVerificationActivity();
        passwordFragment.setDelegate(toWallet ? 3 : 2, password -> requestTmpPasswordAndTransfer(password, passwordFragment, toWallet));
        passwordFragment.setDelegateString(getGiftName());
        passwordFragment.preload(() -> {
            dismiss.run();
            progress.end();
            presentFragment(passwordFragment);
        });
    }

    private void requestTmpPasswordAndTransfer(TLGen_InputCheckPasswordSRP password, TwoStepVerificationActivity passwordFragment, boolean toWallet) {
        final TLMethod_account_getTmpPassword req = new TLMethod_account_getTmpPassword();
        req.password = password;
        req.period = 60 * 10;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLGen_account_TmpPassword) {
                final TLGen_account_TmpPassword tmpPassword = (TLGen_account_TmpPassword) response;
                UserConfig.getInstance(currentAccount).tmpPassword = tmpPassword;
                UserConfig.getInstance(currentAccount).saveConfig(false);
                initTONTransfer(tmpPassword.tmp_password, passwordFragment, toWallet, null);
            } else {
                onTONTransferError(error, passwordFragment, toWallet);
            }
        }));
    }

    // onTmpPasswordResult is used when there is no passwordFragment: true — tmp password is no longer valid, false — done
    private void initTONTransfer(byte[] tmpPassword, TwoStepVerificationActivity passwordFragment, boolean toWallet, Utilities.Callback<Boolean> onTmpPasswordResult) {
        final TLGen_InputSavedStarGift stargift = getInputStarGift();
        if (stargift == null) {
            if (onTmpPasswordResult != null) {
                onTmpPasswordResult.run(false);
            }
            return;
        }
        final TLMethod<?> req;
        if (toWallet) {
            final TLMethod_payments_withdrawStarGift r = new TLMethod_payments_withdrawStarGift();
            r.keep_on_profile = keepOnProfile;
            r.stargift = stargift;
            r.tmp_password = tmpPassword;
            req = r;
        } else {
            final TLMethod_payments_getStarGiftWithdrawalUrl r = new TLMethod_payments_getStarGiftWithdrawalUrl();
            r.stargift = stargift;
            r.tmp_password = tmpPassword;
            req = r;
        }
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (getContext() == null) return;
            if (error != null && onTmpPasswordResult != null && error.text.startsWith("TMP_PASSWORD")) {
                onTmpPasswordResult.run(true);
                return;
            }
            if (onTmpPasswordResult != null) {
                onTmpPasswordResult.run(false);
            }
            if (error != null) {
                onTONTransferError(error, passwordFragment, toWallet);
            } else {
                if (passwordFragment != null) {
                    passwordFragment.needHideProgress();
                    passwordFragment.finishFragment();
                }
                if (response instanceof TLGen_payments_StarGiftWithdrawalUrl) {
                    Browser.openUrlInSystemBrowser(getContext(), ((TLGen_payments_StarGiftWithdrawalUrl) response).url);
                } else if (TLGen_Bool.boolTrue.is(response)) {
                    final TL_stars.TL_starGiftUnique gift = getUniqueGift();
                    // a gift that wasn't on chain before has no gift_address yet: the wallet knows it by its slug
                    GramWallet.getInstance(currentAccount).onCollectibleReceived(gift != null ? gift.gift_address : null, gift != null ? gift.slug : null);
                    // the gift is no longer the off-chain one the profile's list holds; kept on the profile, the
                    // number of gifts stays the same and nothing else would reload the list
                    final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
                    StarsController.getInstance(currentAccount).invalidateProfileGifts(selfId);
                    if (dialogId != 0 && dialogId != selfId) {
                        StarsController.getInstance(currentAccount).invalidateProfileGifts(dialogId);
                    }
                    if (gift != null && !TextUtils.isEmpty(gift.slug)) {
                        // that reload may still get the old copy: the list is reloaded again once the server has the
                        // wallet as the gift's owner
                        OnchainGiftSale.syncGiftOwner(currentAccount, gift.slug, true);
                        final TLRPC.Document document = gift.getDocument();
                        showGiftMovedBulletin(document, getString(R.string.Gift2MovedToWallet), () -> {
                            // "View": the wallet, on its collectibles
                            final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                            if (lastFragment == null) return;
                            final org.telegram.ui.Wallet.WalletActivity wallet = new org.telegram.ui.Wallet.WalletActivity();
                            wallet.showCollectibles();
                            lastFragment.presentFragment(wallet);
                        });
                    }
                    dismiss();
                } else if (TLGen_Bool.boolFalse.is(response)) {
                    BulletinFactory.showError("NULL_ERROR");
                }
            }
        }));
    }

    private void onTONTransferError(TLRPC.TL_error error, TwoStepVerificationActivity passwordFragment, boolean toWallet) {
        if (getContext() == null) return;
        if (error == null) {
            if (passwordFragment != null) {
                passwordFragment.needHideProgress();
            }
            BulletinFactory.showError("NULL_ERROR");
            return;
        }
        if ("PASSWORD_MISSING".equals(error.text) || error.text.startsWith("PASSWORD_TOO_FRESH_") || error.text.startsWith("SESSION_TOO_FRESH_")) {
            if (passwordFragment != null) {
                passwordFragment.needHideProgress();
            }
            AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
            builder.setTitle(LocaleController.getString(R.string.Gift2TransferToTONAlertTitle));

            LinearLayout linearLayout = new LinearLayout(getContext());
            linearLayout.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(2), AndroidUtilities.dp(24), 0);
            linearLayout.setOrientation(LinearLayout.VERTICAL);
            builder.setView(linearLayout);

            TextView messageTextView = new TextView(getContext());
            ThemeBind.textColor(messageTextView, Theme.key_dialogTextBlack);
            messageTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            messageTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
            messageTextView.setText(AndroidUtilities.replaceTags(LocaleController.getString(R.string.Gift2TransferToTONAlertText)));
            linearLayout.addView(messageTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            LinearLayout linearLayout2 = new LinearLayout(getContext());
            linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
            linearLayout.addView(linearLayout2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 11, 0, 0));

            ImageView dotImageView = new ImageView(getContext());
            dotImageView.setImageResource(R.drawable.list_circle);
            dotImageView.setPadding(LocaleController.isRTL ? AndroidUtilities.dp(11) : 0, AndroidUtilities.dp(9), LocaleController.isRTL ? 0 : AndroidUtilities.dp(11), 0);
            ThemeBind.colorFilter(dotImageView, Theme.key_dialogTextBlack, PorterDuff.Mode.MULTIPLY);

            messageTextView = new TextView(getContext());
            ThemeBind.textColor(messageTextView, Theme.key_dialogTextBlack);
            messageTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            messageTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
            messageTextView.setText(AndroidUtilities.replaceTags(LocaleController.getString(R.string.Gift2TransferToTONAlertText1)));
            if (LocaleController.isRTL) {
                linearLayout2.addView(messageTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                linearLayout2.addView(dotImageView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT));
            } else {
                linearLayout2.addView(dotImageView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                linearLayout2.addView(messageTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }

            linearLayout2 = new LinearLayout(getContext());
            linearLayout2.setOrientation(LinearLayout.HORIZONTAL);
            linearLayout.addView(linearLayout2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 11, 0, 0));

            dotImageView = new ImageView(getContext());
            dotImageView.setImageResource(R.drawable.list_circle);
            dotImageView.setPadding(LocaleController.isRTL ? AndroidUtilities.dp(11) : 0, AndroidUtilities.dp(9), LocaleController.isRTL ? 0 : AndroidUtilities.dp(11), 0);
            ThemeBind.colorFilter(dotImageView, Theme.key_dialogTextBlack, PorterDuff.Mode.MULTIPLY);

            messageTextView = new TextView(getContext());
            ThemeBind.textColor(messageTextView, Theme.key_dialogTextBlack);
            messageTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            messageTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
            messageTextView.setText(AndroidUtilities.replaceTags(LocaleController.getString(R.string.Gift2TransferToTONAlertText2)));
            if (LocaleController.isRTL) {
                linearLayout2.addView(messageTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                linearLayout2.addView(dotImageView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT));
            } else {
                linearLayout2.addView(dotImageView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
                linearLayout2.addView(messageTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }

            if ("PASSWORD_MISSING".equals(error.text)) {
                builder.setPositiveButton(LocaleController.getString(R.string.Gift2TransferToTONSetPassword), (dialogInterface, i) -> presentFragment(new TwoStepVerificationSetupActivity(TwoStepVerificationSetupActivity.TYPE_INTRO, null)));
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            } else {
                messageTextView = new TextView(getContext());
                ThemeBind.textColor(messageTextView, Theme.key_dialogTextBlack);
                messageTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                messageTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
                messageTextView.setText(LocaleController.getString(R.string.Gift2TransferToTONAlertText3));
                linearLayout.addView(messageTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 11, 0, 0));

                builder.setNegativeButton(LocaleController.getString(R.string.OK), null);
            }
            if (passwordFragment != null) {
                passwordFragment.showDialog(builder.create());
            } else {
                builder.show();
            }
        } else if ("SRP_ID_INVALID".equals(error.text)) {
            TLMethod_account_getPassword getPasswordReq = new TLMethod_account_getPassword();
            ConnectionsManager.getInstance(currentAccount).sendRequest(getPasswordReq, (response2, error2) -> AndroidUtilities.runOnUIThread(() -> {
                if (error2 == null && passwordFragment != null) {
                    TLGen_account_Password currentPassword = (TLGen_account_Password) response2;
                    passwordFragment.setCurrentPasswordInfo(null, currentPassword);
                    TwoStepVerificationActivity.initPasswordNewAlgo(currentPassword);
                    requestTmpPasswordAndTransfer(passwordFragment.getNewSrpPassword(), passwordFragment, toWallet);
                } else {
                    // or the password screen keeps its progress forever
                    if (passwordFragment != null) {
                        passwordFragment.needHideProgress();
                    }
                    BulletinFactory.showError(error2 != null ? error2.text : "NULL_ERROR");
                }
            }), ConnectionsManager.RequestFlagWithoutLogin);
        } else {
            if (passwordFragment != null) {
                passwordFragment.needHideProgress();
                passwordFragment.finishFragment();
            }
            if (toWallet && ("WALLET_CREATING".equals(error.text) || "WALLET_UNAVAILABLE".equals(error.text))) {
                // the wallet isn't there (yet): its own texts, with the way to it, instead of the raw code
                OnchainGiftSale.showError(getContext(), currentAccount, resourcesProvider, null, error.text);
            } else if (error.text != null && error.text.startsWith("FLOOD_WAIT")) {
                BulletinFactory.global().createErrorBulletin(getString(R.string.FloodWait)).show();
            } else {
                BulletinFactory.showError(error);
            }
        }
    }

    private void presentFragment(BaseFragment fragment) {
        final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
        if (lastFragment == null) return;

        final BaseFragment.BottomSheetParams params = new BaseFragment.BottomSheetParams();
        params.transitionFromLeft = true;
        params.allowNestedScroll = false;
        lastFragment.showAsSheet(fragment, params);
    }

    public static TLGen_InputSavedStarGift getInputStarGift(long dialogId, TLGen_SavedStarGift g) {
        if (!TextUtils.isEmpty(g.gift.slug)) {
            final TLGen_InputSavedStarGift_inputSavedStarGiftSlug inputSavedStarGiftSlug = new TLGen_InputSavedStarGift_inputSavedStarGiftSlug();
            inputSavedStarGiftSlug.slug = g.gift.slug;
            return inputSavedStarGiftSlug;
        }
        final TLGen_InputSavedStarGift_inputSavedStarGiftChat stargift = new TLGen_InputSavedStarGift_inputSavedStarGiftChat();
        stargift.peer = MessagesController.getInstance(UserConfig.selectedAccount).getInputPeer(dialogId);
        stargift.saved_id = g.saved_id;
        return stargift;
    }

    private TLGen_InputSavedStarGift getInputStarGift() {
        if (dialogId < 0) {
            final TLGen_InputSavedStarGift_inputSavedStarGiftChat stargift = new TLGen_InputSavedStarGift_inputSavedStarGiftChat();
            stargift.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
            if (messageObject != null && messageObject.messageOwner != null) {
                if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                    final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
                    if ((action.flags & 4096) == 0) {
                        return null;
                    }
                    stargift.saved_id = action.saved_id;
                } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                    final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
                    if ((action.flags & 128) == 0) {
                        return null;
                    }
                    stargift.saved_id = action.saved_id;
                } else return null;
            } else if (savedStarGift != null) {
                if ((savedStarGift.flags & 2048) == 0) {
                    return null;
                }
                stargift.saved_id = savedStarGift.saved_id;
            } else if (slugStarGift != null && !TextUtils.isEmpty(slug)) {
                final TLGen_InputSavedStarGift_inputSavedStarGiftSlug inputSavedStarGiftSlug = new TLGen_InputSavedStarGift_inputSavedStarGiftSlug();
                inputSavedStarGiftSlug.slug = slug;
                return inputSavedStarGiftSlug;
            }
            return stargift;
        } else if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift && (messageObject.messageOwner.action.flags & 4096) != 0) {
            final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;
            final TLGen_InputSavedStarGift_inputSavedStarGiftChat stargift = new TLGen_InputSavedStarGift_inputSavedStarGiftChat();
            stargift.peer = MessagesController.getInstance(currentAccount).getInputPeer(action.peer != null ? DialogObject.getPeerDialogId(action.peer) : messageObject.getDialogId());
            stargift.saved_id = action.saved_id;
            return stargift;
        } else if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique && (messageObject.messageOwner.action.flags & 128) != 0) {
            final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            final TLGen_InputSavedStarGift_inputSavedStarGiftChat stargift = new TLGen_InputSavedStarGift_inputSavedStarGiftChat();
            stargift.peer = MessagesController.getInstance(currentAccount).getInputPeer(action.peer != null ? DialogObject.getPeerDialogId(action.peer) : messageObject.getDialogId());
            stargift.saved_id = action.saved_id;
            return stargift;
        } else {
            final TLGen_InputSavedStarGift_inputSavedStarGiftUser stargift = new TLGen_InputSavedStarGift_inputSavedStarGiftUser();
            if (messageObject != null) {
                if (messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift && (messageObject.messageOwner.action.flags & 32768) != 0) {
                    stargift.msg_id = ((TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action).gift_msg_id;
                } else {
                    stargift.msg_id = messageObject.getId();
                }
            } else if (savedStarGift != null) {
                stargift.msg_id = savedStarGift.msg_id;
            } else if (slugStarGift != null && !TextUtils.isEmpty(slug)) {
                final TLGen_InputSavedStarGift_inputSavedStarGiftSlug inputSavedStarGiftSlug = new TLGen_InputSavedStarGift_inputSavedStarGiftSlug();
                inputSavedStarGiftSlug.slug = slug;
                return inputSavedStarGiftSlug;
            }
            return stargift;
        }
    }

    public void doTransfer(long dialogId, Utilities.Callback<TLRPC.TL_error> done) {
        final long transfer_stars;
        final TLGen_InputSavedStarGift inputStarGift = getInputStarGift();
        final long fromDialogId;
        if (inputStarGift == null) return;
        if (savedStarGift != null && savedStarGift.gift instanceof TL_stars.TL_starGiftUnique) {
            fromDialogId = this.dialogId;
            transfer_stars = savedStarGift.transfer_stars;
        } else if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
            TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;
            fromDialogId = DialogObject.getPeerDialogId(action.gift.owner_id);
            transfer_stars = action.transfer_stars;
        } else {
            return;
        }

        if (transfer_stars <= 0) {
            final TLMethod_payments_transferStarGift req = new TLMethod_payments_transferStarGift();
            req.stargift = inputStarGift;
            req.to_id = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);

            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
                if (res instanceof TLGen_Updates) {
                    MessagesController.getInstance(currentAccount).processUpdates((TLGen_Updates) res, false);
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (done != null) {
                        done.run(err);
                    }
                    BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                    if (lastFragment != null) {
                        if (res instanceof TLGen_Updates) {
                            if (dialogId >= 0 && fromDialogId >= 0) {
                                ChatActivity chat = ChatActivity.of(dialogId);
                                chat.whenFullyVisible(() -> {
                                    BulletinFactory.of(chat)
                                        .createSimpleBulletin(R.raw.forward, getString(R.string.Gift2TransferredTitle), AndroidUtilities.replaceTags(formatString(R.string.Gift2TransferredText, getGiftName(), DialogObject.getShortName(dialogId))))
                                        .ignoreDetach()
                                        .show();
                                });
                                lastFragment.presentFragment(chat);
                            } else {
                                BulletinFactory.of(lastFragment)
                                    .createSimpleBulletin(R.raw.forward, getString(R.string.Gift2TransferredTitle), AndroidUtilities.replaceTags(formatString(R.string.Gift2TransferredText, getGiftName(), DialogObject.getShortName(dialogId))))
                                    .ignoreDetach()
                                    .show();
                            }
                        } else {
                            BulletinFactory.of(lastFragment).showForError(err);
                        }
                    }
                    StarsController.getInstance(currentAccount).invalidateProfileGifts(dialogId);
                    StarsController.getInstance(currentAccount).invalidateProfileGifts(fromDialogId);
                });
            });
        } else {

            StarsController s = StarsController.getInstance(currentAccount);
            if (!s.balanceAvailable()) {
                s.getBalance(() -> {
                    if (!s.balanceAvailable()) {
                        getBulletinFactory()
                            .createSimpleBulletin(R.raw.error, formatString(R.string.UnknownErrorCode, "NO_BALANCE"))
                            .ignoreDetach()
                            .show();
                        return;
                    }
                    doTransfer(dialogId, done);
                });
                return;
            }

            final TLGen_InputInvoice_inputInvoiceStarGiftTransfer invoice = new TLGen_InputInvoice_inputInvoiceStarGiftTransfer();
            invoice.stargift = inputStarGift;
            invoice.to_id = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);

            TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
            req.invoice = invoice;
            final JSONObject themeParams = BotWebViewSheet.makeThemeParams(resourcesProvider);
            if (themeParams != null) {
                req.theme_params = new TLGen_DataJSON();
                req.theme_params.data = themeParams.toString();
            }

            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (res instanceof TLGen_payments_PaymentForm) {
                    TLGen_payments_PaymentForm form = (TLGen_payments_PaymentForm) res;
                    MessagesController.getInstance(currentAccount).putUsers(form.users, false);

                    TLMethod_payments_sendStarsForm req2 = new TLMethod_payments_sendStarsForm();
                    req2.form_id = form.form_id;
                    req2.invoice = invoice;

                    long _stars = 0;
                    for (TLGen_LabeledPrice price : form.invoice.prices) {
                        _stars += price.amount;
                    }
                    final long stars = _stars;

                    ConnectionsManager.getInstance(currentAccount).sendRequest(req2, (res2, err2) -> AndroidUtilities.runOnUIThread(() -> {
                        if (res2 instanceof TLGen_payments_PaymentResult_paymentResult) {
                            TLGen_payments_PaymentResult_paymentResult r = (TLGen_payments_PaymentResult_paymentResult) res2;
                            MessagesController.getInstance(currentAccount).putUsers(r.updates.users, false);
                            MessagesController.getInstance(currentAccount).putChats(r.updates.chats, false);

                            StarsController.getInstance(currentAccount).invalidateTransactions(false);
                            StarsController.getInstance(currentAccount).invalidateProfileGifts(dialogId);
                            StarsController.getInstance(currentAccount).invalidateProfileGifts(fromDialogId);
                            StarsController.getInstance(currentAccount).invalidateBalance();
                            if (done != null) {
                                done.run(null);
                            }

                            BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                            if (lastFragment != null) {
                                if (dialogId >= 0 && fromDialogId >= 0) {
                                    ChatActivity chat = ChatActivity.of(dialogId);
                                    chat.whenFullyVisible(() -> {
                                        BulletinFactory.of(chat)
                                            .createSimpleBulletin(R.raw.forward, getString(R.string.Gift2TransferredTitle), AndroidUtilities.replaceTags(formatString(R.string.Gift2TransferredText, getGiftName(), DialogObject.getShortName(dialogId))))
                                            .ignoreDetach()
                                            .show();
                                    });
                                    lastFragment.presentFragment(chat);
                                } else {
                                    BulletinFactory.of(lastFragment)
                                        .createSimpleBulletin(R.raw.forward, getString(R.string.Gift2TransferredTitle), AndroidUtilities.replaceTags(formatString(R.string.Gift2TransferredText, getGiftName(), DialogObject.getShortName(dialogId))))
                                        .ignoreDetach()
                                        .show();
                                }
                            }

                            Utilities.stageQueue.postRunnable(() -> {
                                MessagesController.getInstance(currentAccount).processUpdates(r.updates, false);
                            });

                        } else if (err2 != null && "BALANCE_TOO_LOW".equals(err2.text)) {
                            if (!MessagesController.getInstance(currentAccount).starsPurchaseAvailable()) {
                                button.setLoading(false);
                                showNoSupportDialog(getContext(), resourcesProvider);
                                return;
                            }
                            StarsController.getInstance(currentAccount).invalidateBalance(() -> {
                                final boolean[] purchased = new boolean[]{false};
                                StarsIntroActivity.StarsNeededSheet sheet = new StarsIntroActivity.StarsNeededSheet(getContext(), resourcesProvider, stars, StarsIntroActivity.StarsNeededSheet.TYPE_STAR_GIFT_TRANSFER, null, () -> {
                                    purchased[0] = true;
                                    button.setLoading(false);
                                    doTransfer(dialogId, done);
                                }, 0);
                                sheet.setOnDismissListener(d -> {
                                    button.setLoading(false);
                                });
                                sheet.show();
                            });
                        } else {
                            if (done != null) {
                                done.run(err2);
                            }
                            getBulletinFactory().showForError(err2);
                        }
                    }));
                } else {
                    if (done != null) {
                        done.run(err);
                    }
                    getBulletinFactory().makeForError(err).ignoreDetach().show();
                }
            }));
        }
    }

    public BulletinFactory getBulletinFactory() {
        return BulletinFactory.of(bottomBulletinContainer, resourcesProvider);
    }

    /**
     * The market opened on its own (from the settings): Buy is for oneself, "Send as a Gift" picks someone else first.
     */
    public StarGiftSheet setSendAsGift(boolean value) {
        sendAsGift = value;
        return this;
    }

    private boolean canSendAsGift() {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        return sendAsGift && resale && slugStarGift != null && gift != null && gift.resell_amount != null
            && getResaleRecipient() == UserConfig.getInstance(currentAccount).getClientUserId()
            && !isHiddenOnchainLot(currentAccount, gift) && !isMyOnchainLot(gift);
    }

    private void updateSendAsGiftButton() {
        final boolean show = canSendAsGift();
        if ((sendAsGiftButton.getVisibility() == View.VISIBLE) == show) return;
        sendAsGiftButton.setVisibility(show ? View.VISIBLE : View.GONE);
        // the button container wraps the buttons; the table as close to two buttons as to one
        infoLayout.setPadding(infoLayout.getPaddingLeft(), infoLayout.getPaddingTop(), infoLayout.getPaddingRight(), show ? dp(12 + 48 + 8 + 48 + 8) : dp(12 + 48 + 8));
    }

    private void openSendAsGift() {
        if (button.isLoading() || !canSendAsGift() || recipientPicker != null && recipientPicker.isShowing()) return;
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (OnchainGiftSale.isOnchainLot(gift) && !MessagesController.getInstance(currentAccount).config.walletAvailable.get()) {
            // paid for only from the built-in wallet: Buy says so before anyone is picked
            onBuyPressed();
            return;
        }
        final GiftRecipientSheet[] picker = new GiftRecipientSheet[1];
        final GiftRecipientSheet.Transfer pick = new GiftRecipientSheet.Transfer();
        pick.title = getString(R.string.GiftMarketChooseRecipient);
        pick.onSelected = recipient -> {
            if (picker[0] != null) picker[0].dismiss();
            onBuyPressed(recipient);
        };
        picker[0] = GiftRecipientSheet.createTransfer(getContext(), currentAccount, BirthdayController.getInstance(currentAccount).getState(), pick, resourcesProvider);
        recipientPicker = picker[0];
        picker[0].show();
    }

    public void onBuyPressed() {
        onBuyPressed(getResaleRecipient());
    }

    /** Buys the lot for {@code recipient}: a gift for someone asks for the caption first. */
    private void onBuyPressed(long recipient) {
        final TL_stars.TL_starGiftUnique gift = getUniqueGift();
        if (button.isLoading() || gift == null) return;

        if (isHiddenOnchainLot(currentAccount, gift) || isMyOnchainLot(gift)) {
            return;
        }
        if (OnchainGiftSale.isOnchainLot(gift) && !MessagesController.getInstance(currentAccount).config.walletAvailable.get()) {
            // paid for only from the built-in wallet, which the user doesn't have
            final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
            dismiss();
            if (lastFragment != null) lastFragment.presentFragment(new TONIntroActivity());
            return;
        }
        if (OnchainGiftSale.isOnchainLot(gift)) {
            // on-chain lot: bought from the wallet; for someone else, the NFT goes to them
            if (slugStarGift != null && resale && recipient != UserConfig.getInstance(currentAccount).getClientUserId()) {
                // a gift for someone: the caption and "Make message public" first, as the market's purchase asks them
                final GiftMessageBottomSheet giftMessageBottomSheet = new GiftMessageBottomSheet(getContext(), resourcesProvider, gift, recipient);
                giftMessageBottomSheet.setCallback((message, hideMyName) -> {
                    if (giftMessageBottomSheet.isLoading()) return;
                    buyOnchain(gift, recipient, message, hideMyName, giftMessageBottomSheet);
                });
                giftMessageBottomSheet.show();
                return;
            }
            buyOnchain(gift, recipient, null, true, null);
            return;
        }

        final long to = recipient;
        final AmountUtils.Currency currency = gift.resale_ton_only ?
            AmountUtils.Currency.TON : AmountUtils.Currency.STARS;

        // the caption is for a gift to someone: a gift bought for oneself goes without it
        if (slugStarGift != null && resale && to != UserConfig.getInstance(currentAccount).getClientUserId()) {
            GiftMessageBottomSheet giftMessageBottomSheet = new GiftMessageBottomSheet(getContext(), resourcesProvider, gift, to);
            giftMessageBottomSheet.setCallback((message, hideMyName) -> {
                if (giftMessageBottomSheet.isLoading()) {
                    return;
                }
                performBuyPressed(gift, to, currency, message, hideMyName, giftMessageBottomSheet);
            });
            giftMessageBottomSheet.show();
            return;
        }
        performBuyPressed(gift, to, currency, null, true, null);
    }

    /**
     * Buys an on-chain lot for {@code recipient} from the wallet, with the caption and the name's visibility from the
     * message sheet when it was shown (it stays up, loading, until the purchase is sent).
     */
    private void buyOnchain(TL_stars.TL_starGiftUnique gift, long recipient, TLRPC.TL_textWithEntities message, boolean hideMyName,
                            GiftMessageBottomSheet giftMessageBottomSheet) {
        // onBoughtGift is for a purchase that is done (the invoice flow): it removes the lot, shows "Gift acquired",
        // opens the recipient's chat. Here the transaction is only sent when the sheet closes, not through yet, so
        // the sheet just closes; the lot leaves the catalog once it went through, OnchainGiftSale tells the outcome.
        final StarsController.IGiftsList boughtFrom = giftsList;
        final BulletinFactory bulletins;
        if (giftMessageBottomSheet != null) {
            // the sheet's error bulletins show at its bottom, under the keyboard while the caption is typed
            AndroidUtilities.hideKeyboard(giftMessageBottomSheet.getContainer().findFocus());
            bulletins = BulletinFactory.of(giftMessageBottomSheet.getContainer(), resourcesProvider);
        } else {
            bulletins = getBulletinFactory();
        }
        OnchainGiftSale.buy(getContext(), currentAccount, gift, recipient, message, !hideMyName, resourcesProvider, loading -> {
            button.setLoading(loading);
            if (giftMessageBottomSheet != null) giftMessageBottomSheet.setLoading(loading);
        }, bulletins, () -> {
            if (giftMessageBottomSheet != null) {
                giftMessageBottomSheet.dismiss();
                skipDismissAnimation();
            }
            dismiss();
        }, () -> {
            if (boughtFrom instanceof ResaleGiftsFragment.ResaleGiftsList) {
                ((ResaleGiftsFragment.ResaleGiftsList) boughtFrom).removeGift(gift);
            }
        });
    }

    private void performBuyPressed(TL_stars.TL_starGiftUnique gift, long to,
                                   AmountUtils.Currency currency,
                                   TLRPC.TL_textWithEntities message, boolean hideMyName,
                                   GiftMessageBottomSheet giftMessageBottomSheet
    ) {

        button.setLoading(true);
        if (giftMessageBottomSheet != null) {
            giftMessageBottomSheet.setLoading(true);
        }

        StarsController.getInstance(currentAccount, currency).getResellingGiftForm(gift, to, message, hideMyName, form -> {
            button.setLoading(false);
            if (giftMessageBottomSheet != null) {
                giftMessageBottomSheet.setLoading(false);
            }
            if (form == null) return;
            final PaymentFormState initial = new PaymentFormState(currency, form);

            final ResaleBuyTransferAlert alert = new ResaleBuyTransferAlert(getContext(), resourcesProvider, gift, initial, currentAccount, to, getGiftName(), false, (state, progress) -> {
                progress.init();
                StarsController.getInstance(currentAccount, state.currency).buyResellingGift(state.form, gift, to, message, hideMyName, (status, err) -> {
                    progress.end();
                    if (status) {
                        if (boughtGift != null) {
                            boughtGift.onBoughtGift(gift, to, giftMessageBottomSheet != null);
                        }
                        if (giftMessageBottomSheet != null) {
                            AndroidUtilities.runOnUIThread(giftMessageBottomSheet::dismiss);
                            skipDismissAnimation();
                        }
                        dismiss();
                    }
                });
            }).setGiftMessage(message, hideMyName);
            if (OnchainGiftSale.canPayStarsLotFromWallet(currentAccount, gift, to)) {
                alert.setPayFromWallet(() -> buyStarsLotFromWallet(gift, to, message, hideMyName, giftMessageBottomSheet));
            }
            alert.show();
        });
    }

    /**
     * A listing for Stars paid with Grams from the wallet: the payment is credited as the price in Stars, which buy the
     * gift. The outcome comes later with the updates; the lot leaves the catalog once the payment went through.
     */
    private void buyStarsLotFromWallet(TL_stars.TL_starGiftUnique gift, long recipient, TLRPC.TL_textWithEntities message, boolean hideMyName,
                                       GiftMessageBottomSheet giftMessageBottomSheet) {
        final StarsController.IGiftsList boughtFrom = giftsList;
        final BulletinFactory bulletins = giftMessageBottomSheet != null ? BulletinFactory.of(giftMessageBottomSheet.getContainer(), resourcesProvider) : getBulletinFactory();
        OnchainGiftSale.buyStarsLot(getContext(), currentAccount, gift, recipient, message, !hideMyName, resourcesProvider, loading -> {
            button.setLoading(loading);
            if (giftMessageBottomSheet != null) giftMessageBottomSheet.setLoading(loading);
        }, bulletins, () -> {
            if (giftMessageBottomSheet != null) {
                giftMessageBottomSheet.dismiss();
                skipDismissAnimation();
            }
            dismiss();
        }, () -> {
            if (boughtFrom instanceof ResaleGiftsFragment.ResaleGiftsList) {
                ((ResaleGiftsFragment.ResaleGiftsList) boughtFrom).removeGift(gift);
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (currentPage.is(PAGE_CRAFTING) && topView != null && topView.craftTopView != null) {
            if (topView.craftTopView.crafting) {
                return;
            }
            if (topView.craftTopView.crafted) {
                super.onBackPressed();
                return;
            }
        }
        if (!onlyWearInfo && currentPage.to > 0 && !button.isLoading() && !isLearnMore) {
            if (messageObject != null) {
                set(messageObject);
            } else if (savedStarGift != null) {
                set(savedStarGift, giftsList);
            } else if (slugStarGift != null) {
                set(slug, slugStarGift, giftsList);
            }
            switchPage(PAGE_INFO, true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        if (currentPage.is(PAGE_CRAFTING) && topView.craftTopView.crafting) {
            return false;
        }
        return super.canDismissWithSwipe();
    }

    @Override
    protected boolean canDismissWithTouchOutside() {
        if (currentPage.is(PAGE_CRAFTING) && topView.craftTopView.crafting) {
            return false;
        }
        return super.canDismissWithTouchOutside();
    }

    @Override
    protected boolean canSwipeToBack(MotionEvent event) {
        if (currentPage.is(PAGE_CRAFTING) && topView.craftTopView.crafting) {
            return false;
        }
        return super.canSwipeToBack(event);
    }

    @Override
    protected void onSwipeStarts() {
        if (currentHintView != null) {
            currentHintView.hide();
            currentHintView = null;
        }
    }

    private HintView2 currentHintView;
    private View currentHintViewTextView;
    public void showHint(CharSequence hintText, View textView, boolean onRightDrawable) {
        if (currentHintView != null && currentHintView.shown() && currentHintViewTextView == textView) {
            return;
        }
        if (textView == null) return;

        final float cx;
        if (onRightDrawable) {
            if (textView instanceof SimpleTextView) {
                cx = ((SimpleTextView) textView).getRightDrawableX() + ((SimpleTextView) textView).getRightDrawableWidth() / 2.0f;
            } else {
                return;
            }
        } else {
            final Layout layout;
            if (textView instanceof TextView) {
                layout = ((TextView) textView).getLayout();
            } else if (textView instanceof SimpleTextView) {
                layout = ((SimpleTextView) textView).getLayout();
            } else {
                return;
            }
            if (layout == null) return;
            final CharSequence text = layout.getText();
            if (!(text instanceof Spanned)) return;
            final Spanned spanned = (Spanned) text;

            final ButtonSpan[] buttons = spanned.getSpans(0, spanned.length(), ButtonSpan.class);
            if (buttons == null || buttons.length <= 0) return;

            final ButtonSpan span = buttons[buttons.length - 1];
            final int start = spanned.getSpanStart(span);
            cx = textView.getPaddingLeft() + layout.getPrimaryHorizontal(start) + span.getSize() / 2.0f;
        }

        final int[] loc = new int[2];
        final int[] loc2 = new int[2];
        textView.getLocationOnScreen(loc);
        container.getLocationOnScreen(loc2);
        loc[0] -= loc2[0];
        loc[1] -= loc2[1];

        if (currentHintView != null) {
            currentHintView.hide();
            currentHintView = null;
        }
        final HintView2 hintView = new HintView2(getContext(), HintView2.DIRECTION_BOTTOM);
        hintView.setMultilineText(!onRightDrawable);
        hintView.setText(hintText);
        hintView.setJointPx(0, loc[0] + cx - (dp(16) + backgroundPaddingLeft));
        hintView.setTranslationY(loc[1] - dp(100) - textView.getHeight() / 2.0f + dp(4.33f + (onRightDrawable ? 18 : 0)));
        hintView.setDuration(3000);
        hintView.setPadding(dp(16) + backgroundPaddingLeft, 0, dp(16) + backgroundPaddingLeft, 0);
        hintView.setOnHiddenListener(() -> AndroidUtilities.removeFromParent(hintView));
        hintView.show();
        container.addView(hintView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 100));
        currentHintView = hintView;
        currentHintViewTextView = textView;
    }

    public static class GiftTransferTopView extends View implements Theme.Colorable {

        private final StarGiftDrawableIcon giftDrawable;
        private final ImageReceiver userImageReceiver;

        private final Path arrowPath = new Path();
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public GiftTransferTopView(Context context, TL_stars.StarGift gift, TLObject obj) {
            super(context);

            giftDrawable = new StarGiftDrawableIcon(this, gift, 60, .27f);
            giftDrawable.setPatternsType(StarGiftPatterns.TYPE_LINK_PREVIEW);
            AvatarDrawable avatarDrawable = new AvatarDrawable();
            avatarDrawable.setInfo(obj);
            userImageReceiver = new ImageReceiver(this);
            userImageReceiver.setRoundRadius(dp(30));
            userImageReceiver.setForUserOrChat(obj, avatarDrawable);

            arrowPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText7));
            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);
            arrowPaint.setStrokeWidth(dp(2));

            arrowPath.rewind();
            arrowPath.moveTo(0, -dp(8));
            arrowPath.lineTo(dp(6.166f), 0);
            arrowPath.lineTo(0, dp(8));
        }

        public GiftTransferTopView(Context context, TL_stars.StarGift gift) {
            super(context);

            giftDrawable = new StarGiftDrawableIcon(this, gift, 60, .27f);
            giftDrawable.setPatternsType(StarGiftPatterns.TYPE_LINK_PREVIEW);
            userImageReceiver = new ImageReceiver(this);
            userImageReceiver.setRoundRadius(dp(30));
            userImageReceiver.setImageBitmap(SessionCell.createDrawable(60, "fragment"));

            arrowPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText7));
            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);
            arrowPaint.setStrokeWidth(dp(2.33f));

            arrowPath.rewind();
            arrowPath.moveTo(0, -dp(8));
            arrowPath.lineTo(dp(6.166f), 0);
            arrowPath.lineTo(0, dp(8));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dp(100), MeasureSpec.EXACTLY)
            );
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int width = dp(60 + 36 + 60);
            int left = getWidth() / 2 - width / 2, top = getHeight() / 2 - dp(30);
            giftDrawable.setBounds(left, top, left + dp(60), top + dp(60));
            giftDrawable.draw(canvas);

            canvas.save();
            canvas.translate(getWidth() / 2.0f - dp(6.166f) / 2.0f, getHeight() / 2.0f);
            canvas.drawPath(arrowPath, arrowPaint);
            canvas.restore();

            userImageReceiver.setImageCoords(left + dp(60 + 36), top, dp(60), dp(60));
            userImageReceiver.draw(canvas);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            userImageReceiver.onAttachedToWindow();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            userImageReceiver.onDetachedFromWindow();
        }
    
        private int colorsGeneration = ThemeBind.generation();

        @Override
        public void updateColors() {
            try {
                arrowPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText7));
                arrowPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText7));
                invalidate();
        
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
}

    public static class UserToUserTransferTopView extends View implements Theme.Colorable {

        private final ImageReceiver fromUserImageReceiver;
        private final ImageReceiver toUserImageReceiver;

        private final Path arrowPath = new Path();
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public UserToUserTransferTopView(Context context, TLObject fromObj, TLObject toObj) {
            super(context);

            AvatarDrawable avatarDrawable = new AvatarDrawable();
            avatarDrawable.setInfo(fromObj);
            fromUserImageReceiver = new ImageReceiver(this);
            fromUserImageReceiver.setRoundRadius(dp(30));
            fromUserImageReceiver.setForUserOrChat(fromObj, avatarDrawable);

            AvatarDrawable avatarDrawable2 = new AvatarDrawable();
            avatarDrawable2.setInfo(toObj);
            toUserImageReceiver = new ImageReceiver(this);
            toUserImageReceiver.setRoundRadius(dp(30));
            toUserImageReceiver.setForUserOrChat(toObj, avatarDrawable2);

            arrowPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText7));
            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);
            arrowPaint.setStrokeWidth(dp(2));

            arrowPath.rewind();
            arrowPath.moveTo(0, -dp(8));
            arrowPath.lineTo(dp(6.166f), 0);
            arrowPath.lineTo(0, dp(8));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(100), MeasureSpec.EXACTLY)
            );
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int width = dp(60 + 36 + 60);
            int left = getWidth() / 2 - width / 2, top = getHeight() / 2 - dp(30);
            fromUserImageReceiver.setImageCoords(left, top, dp(60), dp(60));
            fromUserImageReceiver.draw(canvas);

            canvas.save();
            canvas.translate(getWidth() / 2.0f - dp(6.166f) / 2.0f, getHeight() / 2.0f);
            canvas.drawPath(arrowPath, arrowPaint);
            canvas.restore();

            toUserImageReceiver.setImageCoords(left + dp(60 + 36), top, dp(60), dp(60));
            toUserImageReceiver.draw(canvas);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            fromUserImageReceiver.onAttachedToWindow();
            toUserImageReceiver.onAttachedToWindow();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            fromUserImageReceiver.onDetachedFromWindow();
            toUserImageReceiver.onDetachedFromWindow();
        }
    
        private int colorsGeneration = ThemeBind.generation();

        @Override
        public void updateColors() {
            try {
                arrowPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText7));
                invalidate();
        
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
}

    public static class GiftThemeReuseTopView extends View {

        private final StarGiftDrawableIcon giftDrawable;
        private final ImageReceiver userImageReceiver;
        private final Drawable drawable;

        public GiftThemeReuseTopView(Context context, TL_stars.StarGift gift, TLObject obj) {
            super(context);

            giftDrawable = new StarGiftDrawableIcon(this, gift, 60, .27f);
            giftDrawable.setPatternsType(StarGiftPatterns.TYPE_LINK_PREVIEW);
            AvatarDrawable avatarDrawable = new AvatarDrawable();
            avatarDrawable.setInfo(obj);
            userImageReceiver = new ImageReceiver(this);
            userImageReceiver.setRoundRadius(dp(30));
            userImageReceiver.setForUserOrChat(obj, avatarDrawable);

            drawable = context.getDrawable(R.drawable.chats_undo).mutate();
            ThemeBind.drawableColorFilter(this, drawable, Theme.key_windowBackgroundWhiteGrayText2, PorterDuff.Mode.MULTIPLY);
            drawable.setBounds(dp(-12), dp(-12), dp(12), dp(12));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(100), MeasureSpec.EXACTLY)
            );
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final int width = dp(60 + 36 + 60);
            int left = getWidth() / 2 - width / 2, top = getHeight() / 2 - dp(30);
            giftDrawable.setBounds(left, top, left + dp(60), top + dp(60));
            giftDrawable.draw(canvas);

            canvas.save();
            canvas.translate(getWidth() / 2.0f, getHeight() / 2.0f);
            drawable.draw(canvas);
            canvas.restore();

            userImageReceiver.setImageCoords(left + dp(60 + 36), top, dp(60), dp(60));
            userImageReceiver.draw(canvas);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            userImageReceiver.onAttachedToWindow();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            userImageReceiver.onDetachedFromWindow();
        }
    }

    public static class StarGiftDrawableIcon extends CompatDrawable {

        private final Path path = new Path();
        private final RectF rect = new RectF();
        private StarsReactionsSheet.Particles particles;
        private final int sizeDp;
        private final TL_stars.StarGift starGift;
        private final View view;

        private final ImageReceiver imageReceiver;
        private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable pattern;
        private RadialGradient gradient;
        private final Matrix matrix = new Matrix();
        private Text giftName;
        private Text giftStatus;
        private AnimatedTextView.AnimatedTextDrawable countdownText;

        private float patternsScale;

        public StarGiftDrawableIcon(View view, TL_stars.StarGift gift, int sizeDp, float patternsScale) {
            super(view);

            this.starGift = gift;
            this.view = view;
            this.patternsScale = patternsScale;
            imageReceiver = new ImageReceiver(view);
            pattern = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(view, false, dp(sizeDp > 180 ? 24 : 18));
            this.sizeDp = sizeDp;

            if (gift instanceof TL_stars.TL_starGift) {
                setGiftImage(imageReceiver, gift.sticker, (int) (sizeDp * .75f));

                giftName = new Text(gift.title != null ? gift.title : "Gift", 16, AndroidUtilities.bold());
                giftName.setColor(Color.WHITE);
                giftName.setMaxWidth(dp(sizeDp - 30));
                giftName.align(Layout.Alignment.ALIGN_CENTER);
                giftName.multiline(1);

                giftStatus = new Text(gift.sold_out ? getString(R.string.Gift2SoldOutTitle) :
                    formatPluralString("Gift2SoldAuctionPreviewGifts", gift.availability_total), 13);
                giftStatus.setMaxWidth(dp(sizeDp - 30));
                giftStatus.align(Layout.Alignment.ALIGN_CENTER);
                giftStatus.multiline(1);

                particles = new StarsReactionsSheet.Particles(StarsReactionsSheet.Particles.TYPE_RADIAL, 40);
                particles.setBounds(-dp(sizeDp * 0.45f), -dp(sizeDp * 0.45f), dp(sizeDp * 0.45f), dp(sizeDp * 0.25f));
                particles.generateGrid();
            } else if (gift != null) {
                final TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
                final TLGen_StarGiftAttribute_starGiftAttributePattern pattern = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
                final TLGen_StarGiftAttribute_starGiftAttributeModel model = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class);

                if (pattern != null) {
                    this.pattern.set(pattern.document, false);
                }
                if (backdrop != null) {
                    gradient = new RadialGradient(0, 0, dpf2(sizeDp) / 2, new int[]{ backdrop.center_color | 0xFF000000, backdrop.edge_color | 0xFF000000 }, new float[] { 0, 1 }, Shader.TileMode.CLAMP);
                    this.pattern.setColor(backdrop.pattern_color | 0xFF000000);
                }
                if (model != null) {
                    setGiftImage(imageReceiver, model.document, (int) (sizeDp * .75f));
                }
            }
            paint.setShader(gradient);

            if (view.isAttachedToWindow()) {
                onAttachedToWindow();
            }
        }

        public void setGradient(int centerColor, int edgeColor) {
            gradient = new RadialGradient(0, 0, dpf2(sizeDp) / 2, new int[]{ centerColor | 0xFF000000, edgeColor | 0xFF000000 }, new float[] { 0, 1 }, Shader.TileMode.CLAMP);
            paint.setShader(gradient);
        }

        public void setAuctionStateTextColor(int textColor) {
            if (giftStatus != null) {
                giftStatus.setColor(textColor | 0xFF000000);
            }
        }

        private CountdownTimer countdownTimer;
        private int endTime;
        private int startTime;

        public void setCountdownRemainingTime(int startTime, int endTime) {
            this.startTime = startTime;
            this.endTime = endTime;

            if (countdownTimer == null) {
                countdownTimer = new CountdownTimer((r) -> {
                    updateCountdownText(r, true);
                });
            }

            final int current = ConnectionsManager.getInstance(UserConfig.selectedAccount).getCurrentTime();
            final int remaining;
            if (current < startTime) {
                remaining = startTime - current;
            } else {
                remaining = endTime - current;
            }

            countdownTimer.start(remaining);
            if (countdownText == null) {
                countdownText = new AnimatedTextView.AnimatedTextDrawable();
                countdownText.setTextColor(Color.WHITE);
                countdownText.setTextSize(dp(12));
                countdownText.setCallback(new Callback() {
                    @Override
                    public void invalidateDrawable(@NonNull Drawable who) {
                        view.invalidate();
                    }

                    @Override
                    public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) {

                    }

                    @Override
                    public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) {

                    }
                });
            }
            updateCountdownText(remaining, false);
        }

        private void updateCountdownText(long ignoredRemaining, boolean animated) {
            final int current = ConnectionsManager.getInstance(UserConfig.selectedAccount).getCurrentTime();
            final int remaining;
            if (current > endTime) {
                countdownText.setText(getString(R.string.Gift2AuctionCountdownFinished));
            } else if (current < startTime) {
                remaining = startTime - current;
                countdownText.setText(formatString(R.string.Gift2AuctionCountdownStartsIn, formatDuration(remaining, true)));
            } else {
                remaining = endTime - current;
                countdownText.setText(formatDuration(remaining, true));
            }
            if (current > endTime && giftStatus != null) {
                giftStatus.setText(getString(R.string.Gift2SoldOutTitle));
            }
        }

        private final Paint countdownPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private int rounding = dp(16);
        public StarGiftDrawableIcon setRounding(int r) {
            this.rounding = r;
            return this;
        }

        // a thumbnail: no name, status and particles over the gift, they don't fit
        public StarGiftDrawableIcon setImageOnly() {
            giftName = null;
            giftStatus = null;
            particles = null;
            return this;
        }

        private int patternsType = StarGiftPatterns.TYPE_DEFAULT;
        public StarGiftDrawableIcon setPatternsType(int type) {
            this.patternsType = type;
            return this;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            rect.set(getBounds());

            canvas.save();
            path.rewind();
            path.addRoundRect(rect, rounding, rounding, Path.Direction.CW);
            canvas.clipPath(path);

            if (gradient != null) {
                matrix.reset();
                matrix.postTranslate(rect.centerX(), rect.centerY());
                gradient.setLocalMatrix(matrix);
                paint.setShader(gradient);
            }
            canvas.drawPaint(paint);

            canvas.save();
            canvas.translate(rect.centerX(), rect.centerY());
            StarGiftPatterns.drawPattern(canvas, patternsType, pattern, rect.width(), rect.height(), 1.0f, patternsScale);
            if (particles != null) {
                particles.draw(canvas, Color.WHITE, 1f);
            }
            canvas.restore();

            if (giftName != null && giftStatus != null) {
                if (countdownText != null) {
                    countdownPaint.setColor(0x50000000);
                    canvas.drawRoundRect(
                        rect.left + dp(6),
                        rect.top + dp(6),
                        rect.left + dp(6 + 14) + Math.max(countdownText.getCurrentWidth(), dp(3)),
                        rect.top + dp(6 + 17),
                        dp(17 / 2f),
                        dp(17 / 2f),
                        countdownPaint
                    );
                    canvas.save();
                    canvas.translate(rect.left + dp(13), rect.top + dp(14f));
                    countdownText.draw(canvas);
                    canvas.restore();
                }


                final float imageSize = Math.min(rect.width(), rect.height()) * 0.6f;

                imageReceiver.setImageCoords(rect.centerX() - imageSize / 2, rect.top + rect.height() * 0.12f, imageSize, imageSize);
                imageReceiver.draw(canvas);

                giftName.draw(canvas, rect.centerX() - giftName.getWidth() / 2f, rect.bottom - dp(50));
                giftStatus.draw(canvas, rect.centerX() - giftStatus.getWidth() / 2f, rect.bottom - dp(30));
            } else {
                final float imageSize = Math.min(rect.width(), rect.height()) * (0.75f);
                imageReceiver.setImageCoords(rect.centerX() - imageSize / 2, rect.centerY() - imageSize / 2, imageSize, imageSize);
                imageReceiver.draw(canvas);
            }

            canvas.restore();
        }

        @Override
        public void onAttachedToWindow() {
            pattern.attach();
            imageReceiver.onAttachedToWindow();
            if (countdownTimer != null) {
                final int current = ConnectionsManager.getInstance(UserConfig.selectedAccount).getCurrentTime();
                final int remaining;
                if (current < startTime) {
                    remaining = startTime - current;
                } else {
                    remaining = endTime - current;
                }
                countdownTimer.start(remaining);
            }
        }

        @Override
        public void onDetachedToWindow() {
            pattern.detach();
            imageReceiver.onDetachedFromWindow();
            if (countdownTimer != null) {
                countdownTimer.stop();
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(sizeDp);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(sizeDp);
        }
    }

    public static class UpgradeIcon extends CompatDrawable {

        private final View view;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();
        private final long start = System.currentTimeMillis();

        public void setStrokeColor(int color) {
            strokePaint.setColor(color);
        }

        public UpgradeIcon(View view, int color) {
            super(view);
            this.view = view;

            paint.setColor(0xFFFFFFFF);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setColor(color);

            arrow.rewind();
            arrow.moveTo(-dpf2(2.91f), dpf2(1.08f));
            arrow.lineTo(0, -dpf2(1.08f));
            arrow.lineTo(dpf2(2.91f), dpf2(1.08f));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            paint.setAlpha((int) (0xFF * alpha));
            canvas.drawCircle(getBounds().centerX(), getBounds().centerY(), getBounds().width() / 2.0f, paint);

            final float t = (System.currentTimeMillis() - start) % 400 / 400.0f;

            final int wasAlpha = strokePaint.getAlpha();
            strokePaint.setAlpha((int) (wasAlpha * alpha));
            strokePaint.setStrokeWidth(dpf2(1.33f));
            canvas.save();
            final float arrowsHeight = dpf2(2.16f) * 3 + dpf2(1.166f) * 2;
            canvas.translate(getBounds().centerX(), getBounds().centerY() - (arrowsHeight) / 2.0f);
            for (int i = 0; i < 4; ++i) {
                float alpha = 1.0f;
                if (i == 0) {
                    alpha = 1.0f - t;
                } else if (i == 3) {
                    alpha = t;
                }
                strokePaint.setAlpha((int) (0xFF * alpha * this.alpha));
                canvas.save();
                final float s = lerp(0.5f, 1.0f, alpha);
                canvas.scale(s, s);
                canvas.drawPath(arrow, strokePaint);
                canvas.restore();
                canvas.translate(0, dpf2(2.16f + 1.166f) * alpha);
            }
            canvas.restore();
            strokePaint.setAlpha(wasAlpha);

            if (view != null) {
                view.invalidate();
            }
        }

        private float alpha = 1.0f;
        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha / 255.0f;
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(18);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(18);
        }
    }

    public static class PageTransition {
        public int from, to;
        public float progress;

        public PageTransition(int from, int to, float t) {
            this.from = from;
            this.to = to;
        }

        public void setProgress(float t) {
            this.progress = t;
        }

        public float at(int page) {
            if (to == page && from == page) {
                return 1.0f;
            }
            if (to == page) {
                return progress;
            }
            if (from == page) {
                return 1.0f - progress;
            }
            return 0.0f;
        }

        public boolean to(int page) {
            return to == page;
        }

        public float at(int page1, int page2) {
            if (contains(page1) && contains(page2)) {
                return 1.0f;
            }
            return Math.max(at(page1), at(page2));
        }
        public float at(int page1, int page2, int page3) {
            if (
                contains(page1) && contains(page2) ||
                contains(page2) && contains(page3) ||
                contains(page3) && contains(page1)
            ) {
                return 1.0f;
            }
            return Math.max(at(page1), Math.max(at(page2), at(page3)));
        }

        public boolean contains(int page) {
            return from == page || to == page;
        }

        public boolean is(int page) {
            return to == page;
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starUserGiftsLoaded) {
            StarsController.GiftsList notifiedList = (StarsController.GiftsList) args[1];
            if (giftsList == notifiedList && !(topView.craftTopView != null && topView.craftTopView.crafting)) {
                updateViewPager();
            }
        } else if (id == NotificationCenter.walletUpdate) {
            // the wallet's address may come after the sheet opened (the wallet wasn't used in this session yet)
            topView.setInWallet(walletTransaction == null && walletCollectible == null && sitsInBuiltInWallet(getUniqueGift()));
        }
    }

    public static class PaymentFormState {
        public final AmountUtils.Currency currency;
        public final TLGen_payments_PaymentForm_paymentFormStarGift form;
        public final AmountUtils.Amount amount;

        public PaymentFormState(
                AmountUtils.Currency currency,
                TLGen_payments_PaymentForm_paymentFormStarGift paymentForm
        ) {
            this.currency = currency;
            this.form = paymentForm;

            final long amountForm = StarsController.getFormStarsPrice(paymentForm);
            if (currency == AmountUtils.Currency.STARS) {
                this.amount = AmountUtils.Amount.fromDecimal(amountForm, AmountUtils.Currency.STARS);
            } else if (currency == AmountUtils.Currency.TON) {
                this.amount = AmountUtils.Amount.fromNano(amountForm, AmountUtils.Currency.TON);
            } else {
                this.amount = AmountUtils.Amount.fromNano(0, AmountUtils.Currency.STARS);
            }
        }
    }

    public static class ResaleBuyTransferAlert {
        public final TL_stars.TL_starGiftUnique gift;
        public final Context context;
        public final int currentAccount;
        public final long dialogId;
        private final String giftName;
        private final boolean canSwitchToTON;
        private final Theme.ResourcesProvider resourcesProvider;

        public final AlertDialog alertDialog;
        private final @Nullable HorizontalRoundTabsLayout currencyTabsView;
        private final TextView textInfoView;
        private Runnable payFromWallet;
        private BalanceCloud balanceCloud;
        private TextView positiveButton;
        private FrameLayout rootView;

        private Browser.Progress lastPositiveButtonProgress;
        /** The gift's message and name choice: the form of the other currency is asked with them, like the first one. */
        private TLRPC.TL_textWithEntities giftMessage;
        private boolean hideMyName = true;
        private final HashMap<AmountUtils.Currency, PaymentFormState> forms = new HashMap<>();
        private final HashSet<AmountUtils.Currency> loadingForms = new HashSet<>();
        private AmountUtils.Currency selectedCurrency;
        private @Nullable  HintView2 tonHint;

        /**
         * "Pay in Grams" buys the listing for Stars on-chain from the wallet (the alert closes first). Without it there is
         * no Grams tab: Gram earnings no longer pay for gifts.
         */
        public ResaleBuyTransferAlert setPayFromWallet(Runnable payFromWallet) {
            this.payFromWallet = payFromWallet;
            return this;
        }

        private boolean isGramsOnchain() {
            return payFromWallet != null && selectedCurrency == AmountUtils.Currency.TON;
        }

        public ResaleBuyTransferAlert setGiftMessage(TLRPC.TL_textWithEntities message, boolean hideMyName) {
            this.giftMessage = message;
            this.hideMyName = hideMyName;
            return this;
        }

        public ResaleBuyTransferAlert(
            Context context,
            Theme.ResourcesProvider resourcesProvider,
            TL_stars.TL_starGiftUnique gift,
            PaymentFormState initialState,
            int currentAccount,
            long dialogId,
            String giftName,
            boolean withTable,
            Utilities.Callback2<PaymentFormState, Browser.Progress> confirmed
        ) {
            this.context = context;
            this.gift = gift;
            this.dialogId = dialogId;
            this.currentAccount = currentAccount;
            this.selectedCurrency = initialState.currency;
            this.forms.put(initialState.currency, initialState);
            this.resourcesProvider = resourcesProvider;
            this.giftName = giftName;

            final boolean isTonOnly = gift.resale_ton_only;
            this.canSwitchToTON = !isTonOnly;

            final TLObject obj = dialogId >= 0 ?
                MessagesController.getInstance(currentAccount).getUser(dialogId):
                MessagesController.getInstance(currentAccount).getChat(-dialogId);

            LinearLayout topView = new LinearLayout(context);
            topView.setOrientation(LinearLayout.VERTICAL);

            FrameLayout frameView = new FrameLayout(context) {
                @Override
                protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                    super.onLayout(changed, left, top, right, bottom);
                    if (currencyTabsView != null && currencyTabsView.linearLayout.getChildCount() >= 2 && tonHint != null && rootView != null) {
                        // by the layout offsets: the card may be scaled by its enter animation right now
                        final View child = currencyTabsView.linearLayout.getChildAt(1);
                        float cx = 0, cy = 0;
                        View v = child;
                        while (v != null && v != rootView) {
                            cx += v.getLeft() - v.getScrollX();
                            cy += v.getTop() - v.getScrollY();
                            v = v.getParent() instanceof View ? (View) v.getParent() : null;
                        }
                        if (v == null) return;
                        // where the hint is laid out, it may not be yet
                        final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) tonHint.getLayoutParams();
                        tonHint.setTranslationY(cy - rootView.getPaddingTop() - lp.topMargin - tonHint.getMeasuredHeight());
                        tonHint.setJointPx(0f, cx - rootView.getPaddingLeft() - lp.leftMargin + child.getMeasuredWidth() / 2f - dp(12));
                    }
                }
            };
            frameView.addView(topView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            if (!isTonOnly) {
                currencyTabsView = new HorizontalRoundTabsLayout(context, resourcesProvider);
                ArrayList<CharSequence> tabs = new ArrayList<>();
                tabs.add(getString(R.string.Gift2BuyInStars));
                tabs.add(getString(R.string.Gift2BuyInTON));
                currencyTabsView.setTabs(tabs, x -> {
                    selectedCurrency = x == 0 ?
                            AmountUtils.Currency.STARS :
                            AmountUtils.Currency.TON;

                    onUpdateCurrency(true);
                });
                topView.addView(currencyTabsView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 18, 0, 18, 12));
            } else {
                currencyTabsView = null;

                TextView textTonOnlyView = new TextView(context);
                ThemeBind.textColor(textTonOnlyView, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
                textTonOnlyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                textTonOnlyView.setText(getString(R.string.Gift2BuyPriceOnlyTON));
                textTonOnlyView.setGravity(Gravity.CENTER);
                topView.addView(textTonOnlyView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 4, 24, 4));
            }
            topView.addView(new GiftTransferTopView(context, gift, obj), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 0, -4, 0, 0));

            textInfoView = new TextView(context);
            ThemeBind.textColor(textInfoView, Theme.key_dialogTextBlack, resourcesProvider);
            textInfoView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            topView.addView(textInfoView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 4, 24, 4));

            if (withTable) {
                final TableView tableView = new TableView(context, resourcesProvider);
                addAttributeRow(tableView, findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class));
                addAttributeRow(tableView, findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class));
                addAttributeRow(tableView, findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class));
                if (!TextUtils.isEmpty(gift.slug) && (gift.flags & 256) != 0) {
                    final String roundedValue = BillingController.getInstance().formatCurrency(gift.value_amount, gift.value_currency, BillingController.getInstance().getCurrencyExp(gift.value_currency), true);
                    tableView.addRow(getString(R.string.GiftValue2), "~" + roundedValue);
                }
                topView.addView(tableView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 23, 16, 23, 4));
            }

            alertDialog = new AlertDialog.Builder(context, resourcesProvider)
                .setView(frameView)
                .setPositiveButton("_", (di, w) -> {
                    if (isGramsOnchain()) {
                        // the wallet's own sheets quote the amount and check its balance
                        di.dismiss();
                        payFromWallet.run();
                        return;
                    }
                    PaymentFormState state = forms.get(selectedCurrency);
                    if (state == null) {
                        return;
                    }

                    final StarsController starsController = StarsController.getInstance(currentAccount, selectedCurrency);
                    final AmountUtils.Amount balance = starsController.balanceAvailable() ?
                            AmountUtils.Amount.of(starsController.getBalance()) : null;

                    if (balance != null && state.amount.asNano() > balance.asNano()) {
                        if (selectedCurrency == AmountUtils.Currency.STARS) {
                            new StarsIntroActivity.StarsNeededSheet(context, resourcesProvider, state.amount.asDecimal(), StarsIntroActivity.StarsNeededSheet.TYPE_STAR_GIFT_BUY_RESALE, null, null, 0).show();
                        } else if (selectedCurrency == AmountUtils.Currency.TON){
                            new TONIntroActivity.StarsNeededSheet(context, resourcesProvider, state.amount, null).show();
                        }
                        return;
                    }


                    if (lastPositiveButtonProgress != null) {
                        lastPositiveButtonProgress.cancel();
                        lastPositiveButtonProgress = null;
                    }

                    confirmed.run(state, di.makeButtonLoading(w));
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        }

        public void show() {
            alertDialog.setShowStarsBalance(true).show();
            positiveButton = (TextView) alertDialog.getButton(Dialog.BUTTON_POSITIVE);
            balanceCloud = alertDialog.getStarsBalanceCloud();
            rootView = alertDialog.getFullscreenContainerView();

            if (currencyTabsView != null && payFromWallet == null) {
                currencyTabsView.setVisibility(View.GONE);
                selectedCurrency = AmountUtils.Currency.STARS;
            }
            if (rootView != null && canSwitchToTON && payFromWallet != null) {
                tonHint = new HintView2(context, HintView2.DIRECTION_BOTTOM)
                        .setMultilineText(true)
                        .setTextAlign(Layout.Alignment.ALIGN_NORMAL)
                        .setDuration(5000)
                        .setText(getString(R.string.Gift2BuyPricePayHintTON)).show();
                tonHint.setPadding(dp(7.33f), 0, dp(7.33f), 0);
                rootView.addView(tonHint, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 100, Gravity.TOP, 0, 26, 0, 0));
            }

            onUpdateCurrency(false);
        }

        private void onUpdateCurrency(boolean animated) {
            final AmountUtils.Currency currency = selectedCurrency;
            final boolean onchain = isGramsOnchain();
            final PaymentFormState state = onchain ? null : forms.get(currency);

            textInfoView.animate().alpha(state != null || onchain ? 1f : 0.25f).start();
            textInfoView.setEnabled(state != null || onchain);
            positiveButton.setEnabled(state != null || onchain);
            balanceCloud.setWalletTon(payFromWallet != null, false);
            balanceCloud.setCurrency(currency, animated);
            if (currencyTabsView != null) {
                currencyTabsView.setSelectedIndex(currency == AmountUtils.Currency.TON ? 1 : 0, animated);
            }
            if (currency == AmountUtils.Currency.TON && tonHint != null && tonHint.shown()) {
                tonHint.hide();
            }

            if (balanceCloud != null) {
                if (currency == AmountUtils.Currency.STARS) {
                    balanceCloud.setOnClickListener(v -> {
                        new StarsIntroActivity.StarsOptionsSheet(context, resourcesProvider).show();
                    });
                } else {
                    balanceCloud.setOnClickListener(v -> {});
                }
            }

            if (lastPositiveButtonProgress != null) {
                lastPositiveButtonProgress.cancel();
                lastPositiveButtonProgress = null;
            }

            if (onchain) {
                // the listing's price in Grams; the wallet's sheet quotes the exact amount by the current rate
                final String amount = gift.getResellAmount(AmountUtils.Currency.TON).asFormatString();
                final boolean isSelf = dialogId == UserConfig.getInstance(currentAccount).getClientUserId();
                positiveButton.setText(replaceStars(true, LocaleController.formatString(R.string.Gift2BuyDoPrice2TON, amount)));
                textInfoView.setText(AndroidUtilities.replaceTags(isSelf ?
                    LocaleController.formatString(R.string.Gift2BuyPriceSelfTextTON, amount, giftName) :
                    LocaleController.formatString(R.string.Gift2BuyPriceTextTON, amount, giftName, DialogObject.getShortName(dialogId))
                ));
            } else if (state != null) {
                final boolean isSelf = dialogId == UserConfig.getInstance(currentAccount).getClientUserId();

                if (state.currency == AmountUtils.Currency.STARS) {
                    positiveButton.setText(replaceStars(formatPluralStringComma("Gift2BuyDoPrice2", (int) state.amount.asDecimal())));
                    textInfoView.setText(AndroidUtilities.replaceTags(isSelf ?
                        formatPluralStringComma("Gift2BuyPriceSelfText", (int) state.amount.asDecimal(), giftName) :
                        formatPluralStringComma("Gift2BuyPriceText", (int) state.amount.asDecimal(), giftName, DialogObject.getShortName(dialogId))
                    ));
                }
                if (state.currency == AmountUtils.Currency.TON) {
                    positiveButton.setText(replaceStars(true, LocaleController.formatString(R.string.Gift2BuyDoPrice2TON, state.amount.asFormatString())));
                    textInfoView.setText(AndroidUtilities.replaceTags(isSelf ?
                        LocaleController.formatString(R.string.Gift2BuyPriceSelfTextTON, state.amount.asFormatString(), giftName):
                        LocaleController.formatString(R.string.Gift2BuyPriceTextTON, state.amount.asFormatString(), giftName, DialogObject.getShortName(dialogId))
                    ));
                }
            } else {
                lastPositiveButtonProgress = alertDialog.makeButtonLoading(Dialog.BUTTON_POSITIVE, false, false);
                lastPositiveButtonProgress.init();

                if (loadingForms.add(currency)) {
                    StarsController.getInstance(currentAccount, currency).getResellingGiftForm(gift, dialogId, giftMessage, hideMyName, form -> {
                        if (lastPositiveButtonProgress != null && currency == selectedCurrency) {
                            lastPositiveButtonProgress.end();
                        }
                        loadingForms.remove(currency);
                        if (form != null) {
                            forms.put(currency, new PaymentFormState(currency, form));
                            onUpdateCurrency(true);
                        }
                    });
                }
            }
        }
    }

    private void openValueStats(
        long giftId,
        String collectionTitle,
        String giftName,
        String valuePrice,
        TLRPC.Document sticker,
        String slug
    ) {
        final AlertDialog progressDialog = new AlertDialog(ApplicationLoader.applicationContext, AlertDialog.ALERT_TYPE_SPINNER);
        progressDialog.showDelayed(500);

        final TLMethod_payments_getUniqueStarGiftValueInfo req = new TLMethod_payments_getUniqueStarGiftValueInfo();
        req.slug = slug;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            progressDialog.dismiss();
            if (res instanceof TLGen_payments_UniqueStarGiftValueInfo) {
                final TLGen_payments_UniqueStarGiftValueInfo info = (TLGen_payments_UniqueStarGiftValueInfo) res;

                final BottomSheet.Builder b = new BottomSheet.Builder(getContext(), false, resourcesProvider);

                final LinearLayout linearLayout = new LinearLayout(getContext());
                linearLayout.setOrientation(LinearLayout.VERTICAL);
                linearLayout.setPadding(dp(16), dp(20), dp(16), dp(8));
                linearLayout.setClipChildren(false);
                linearLayout.setClipToPadding(false);

                final BackupImageView imageView = new BackupImageView(getContext());
                StarsIntroActivity.setGiftImage(imageView.getImageReceiver(), sticker, 160);
                linearLayout.addView(imageView, LayoutHelper.createLinear(160, 160, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 0));

                final TextView priceTextView = new TextView(getContext());
                priceTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
                ThemeBind.textColor(priceTextView, Theme.key_featuredStickers_buttonText, resourcesProvider);
                priceTextView.setTypeface(AndroidUtilities.bold());
                priceTextView.setPadding(dp(20), 0, dp(20), 0);
                ThemeBind.fillBackground(priceTextView, Theme.createRoundRectDrawable(dp(21), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)), ThemeBind.of(Theme.key_featuredStickers_addButton), resourcesProvider);
                priceTextView.setGravity(Gravity.CENTER);
                linearLayout.addView(priceTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 42, Gravity.CENTER_HORIZONTAL, 0, 12, 0, 15));
                priceTextView.setText(valuePrice);

                final TextView textView = new TextView(getContext());
                textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
                ThemeBind.textColor(textView, Theme.key_dialogTextBlack, resourcesProvider);
                textView.setGravity(Gravity.CENTER);
                linearLayout.addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 16, 0, 16, 19));
                if (info.value_is_average) {
                    textView.setText(AndroidUtilities.replaceTags(formatString(R.string.GiftValueAverage, collectionTitle)));
                } else if (info.last_sale_on_fragment) {
                    textView.setText(AndroidUtilities.replaceTags(formatString(R.string.GiftValueLastFragment, giftName)));
                } else {
                    textView.setText(AndroidUtilities.replaceTags(formatString(R.string.GiftValueLastTelegram, giftName)));
                }

                final FrameLayout tableLayout = new FrameLayout(getContext());
                tableLayout.setClipChildren(false);
                tableLayout.setClipToPadding(false);
                final HintView2[] hintView = new HintView2[1];
                final Utilities.Callback2<View, CharSequence> showHint = (view, text) -> {
                    if (hintView[0] != null) {
                        hintView[0].hide();
                    }
                    text = AndroidUtilities.replaceTags(text);
                    float x = view.getX() + ((View) view.getParent()).getX() + ((View) ((View) view.getParent()).getParent()).getX();
                    float y = view.getY() + ((View) view.getParent()).getY() + ((View) ((View) view.getParent()).getParent()).getY();
                    if (view instanceof ButtonSpan.TextViewButtons) {
                        final ButtonSpan.TextViewButtons textView2 = (ButtonSpan.TextViewButtons) view;
                        final Layout layout = textView2.getLayout();
                        final CharSequence viewText = layout.getText();
                        if (viewText instanceof Spanned) {
                            ButtonSpan[] spans = ((Spanned) viewText).getSpans(0, viewText.length(), ButtonSpan.class);
                            if (spans.length > 0 && spans[0] != null) {
                                final int offset = ((Spanned) viewText).getSpanStart(spans[0]);
                                x += layout.getPrimaryHorizontal(offset) + spans[0].getSize() / 2;
                                y += layout.getLineTop(layout.getLineForOffset(offset));
                            }
                        }
                    }

                    final HintView2 thisHintView = hintView[0] = new HintView2(getContext(), HintView2.DIRECTION_BOTTOM);
                    thisHintView.setMultilineText(true);
                    thisHintView.setInnerPadding(11, 8, 11, 7);
                    thisHintView.setRounding(10);
                    thisHintView.setText(text);
                    thisHintView.setOnHiddenListener(() -> AndroidUtilities.removeFromParent(thisHintView));
                    thisHintView.setTranslationY(-dp(100) + y);
                    thisHintView.setMaxWidthPx(dp(300));
                    thisHintView.setPadding(dp(4), dp(4), dp(4), dp(4));
                    thisHintView.setJointPx(0, x - dp(4));
                    tableLayout.addView(thisHintView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 100, Gravity.TOP | Gravity.FILL_HORIZONTAL));
                    thisHintView.show();
                };

                final TableView tableView = new TableView(getContext(), resourcesProvider);
                tableLayout.addView(tableView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
                tableView.addRow(getString(R.string.GiftValueInitialSale), LocaleController.formatYearMonthDay(info.initial_sale_date, true));
                tableView.addRow(getString(R.string.GiftValueInitialPrice), StarsIntroActivity.replaceStarsWithPlain("⭐️" + info.initial_sale_stars + " (~" + BillingController.getInstance().formatCurrency(info.initial_sale_price, info.currency) + ")", .8f));
                if (info.hasFlag(info.flags, TLObject.FLAG_0)) {
                    tableView.addRow(getString(R.string.GiftValueLastSale), LocaleController.formatYearMonthDay(info.last_sale_date, true));
                    int morePercent = (int) (Math.round(((double) info.last_sale_price / info.initial_sale_price) * 1000) / 10) - 100;
                    if (morePercent > 0) {
                        tableView.addRow(getString(R.string.GiftValueLastPrice), BillingController.getInstance().formatCurrency(info.last_sale_price, info.currency), "+" + LocaleController.formatNumber(morePercent, ' ') + "%", null);
                    } else {
                        tableView.addRow(getString(R.string.GiftValueLastPrice), BillingController.getInstance().formatCurrency(info.last_sale_price, info.currency));
                    }
                }
                if (info.hasFlag(info.flags, TLObject.FLAG_2)) {
                    final ButtonSpan.TextViewButtons[] view = new ButtonSpan.TextViewButtons[1];
                    final Runnable hint = () -> showHint.run(view[0], LocaleController.formatString(R.string.GiftValueMinPriceInfo, BillingController.getInstance().formatCurrency(info.floor_price, info.currency), collectionTitle));
                    TableRow row = tableView.addRow(getString(R.string.GiftValueMinPrice), BillingController.getInstance().formatCurrency(info.floor_price, info.currency), "?", hint);
                    view[0] = (ButtonSpan.TextViewButtons) ((TableView.TableRowContent) row.getChildAt(1)).getChildAt(0);
                    row.setOnClickListener(v -> hint.run());
                }
                if (info.hasFlag(info.flags, TLObject.FLAG_3)) {
                    final ButtonSpan.TextViewButtons[] view = new ButtonSpan.TextViewButtons[1];
                    final Runnable hint = () -> showHint.run(view[0], LocaleController.formatString(R.string.GiftValueAveragePriceInfo, BillingController.getInstance().formatCurrency(info.average_price, info.currency), collectionTitle));
                    TableRow row = tableView.addRow(getString(R.string.GiftValueAveragePrice), BillingController.getInstance().formatCurrency(info.average_price, info.currency), "?", hint);
                    view[0] = (ButtonSpan.TextViewButtons) ((TableView.TableRowContent) row.getChildAt(1)).getChildAt(0);
                    row.setOnClickListener(v -> hint.run());
                }
                linearLayout.addView(tableLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, 0, 0, 0, 12));

                if (info.listed_count > 0) {
                    final ButtonWithCounterView button1 = new ButtonWithCounterView(getContext(), false, resourcesProvider);
                    SpannableStringBuilder sb = new SpannableStringBuilder();
                    sb.append(LocaleController.formatNumber(info.listed_count, ' '));
                    sb.append(" ");
                    sb.append("e");
                    sb.setSpan(new AnimatedEmojiSpan(sticker, 1.5f, button1.getTextPaint().getFontMetricsInt()), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.append(" ");
                    sb.append(getString(R.string.GiftValueOnSaleTelegram));
                    button1.setText(AndroidUtilities.replaceArrows(sb, false, dp(2), dp(1)), false);
                    button1.setOnClickListener(v -> {
                        final BaseFragment lastFragment = LaunchActivity.getLastFragment();
                        if (lastFragment == null) return;
                        final BaseFragment.BottomSheetParams bottomSheetParams = new BaseFragment.BottomSheetParams();
                        bottomSheetParams.transitionFromLeft = true;
                        bottomSheetParams.allowNestedScroll = false;
                        final ResaleGiftsFragment fragment = new ResaleGiftsFragment(dialogId, collectionTitle, giftId, resourcesProvider);
                        fragment.setCloseParentSheet((fragmentsImmediately) -> {
                            if (closeParentSheet != null) {
                                closeParentSheet.run(fragmentsImmediately);
                            }
                            if (fragmentsImmediately) {
                                skipDismissAnimation();
                            }
                            dismiss();
                        });
                        lastFragment.showAsSheet(fragment, bottomSheetParams);
                    });
                    linearLayout.addView(button1, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, Gravity.FILL_HORIZONTAL, 0, 0, 0, 2));
                }

                if (info.fragment_listed_count > 0) {
                    final ButtonWithCounterView button2 = new ButtonWithCounterView(getContext(), false, resourcesProvider);
                    SpannableStringBuilder sb = new SpannableStringBuilder();
                    sb.append(LocaleController.formatNumber(info.fragment_listed_count, ' '));
                    sb.append("e");
                    sb.setSpan(new AnimatedEmojiSpan(sticker, 1.5f, button2.getTextPaint().getFontMetricsInt()), sb.length() - 1, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.append(" ");
                    sb.append(getString(R.string.GiftValueOnSaleFragment));
                    button2.setText(AndroidUtilities.replaceArrows(sb, false, dp(2), dp(1)), false);
                    button2.setOnClickListener(v -> {
                        Browser.openUrlInSystemBrowser(getContext(), info.fragment_listed_url);
                    });
                    linearLayout.addView(button2, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42, Gravity.FILL_HORIZONTAL, 0, 0, 0, 0));
                }

                b.setCustomView(linearLayout);

                b.show();
            } else if (err != null) {
                getBulletinFactory().showForError(err);
            }
        }));
    }

    private final static class UpgradePricesSheet extends BottomSheetLayouted {

        private ArrayList<TLGen_StarGiftUpgradePrice> prices;
        private LimitPreviewView limitPreviewView;

        public UpgradePricesSheet(
            Context context,
            long currentPrice,
            ArrayList<TLGen_StarGiftUpgradePrice> prices,
            Theme.ResourcesProvider resourcesProvider
        ) {
            super(context, resourcesProvider);
            this.prices = prices;
            final float pad = (float) backgroundPaddingLeft / AndroidUtilities.density;

            final LimitPreviewView limitPreviewView = this.limitPreviewView = new LimitPreviewView(getContext(), R.drawable.star, 0, 0, resourcesProvider);
            limitPreviewView.setTranslationY(-dp(14));
            limitPreviewView.setIconScale(1.8f);
            layout.addView(limitPreviewView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, pad, 20, pad, 10));
            setCurrentPrice(currentPrice);

            final TextView header = TextHelper.makeTextView(context, 20, Theme.key_windowBackgroundWhiteBlackText, true);
            header.setGravity(Gravity.CENTER);
            header.setText(getString(R.string.Gift2UpgradeCostsTitle));
            setTitle(getString(R.string.Gift2UpgradeCostsTitle));
            layout.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 32, 0, 32, 0));

            final TextView subtitle = TextHelper.makeTextView(context, 14, Theme.key_windowBackgroundWhiteBlackText, false);
            subtitle.setGravity(Gravity.CENTER);
            subtitle.setText(getString(R.string.Gift2UpgradeCostsText));
            layout.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 32, 10, 32, 10));

            final int now = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
            final TableView tableView = new TableView(context, resourcesProvider);
            boolean hadRecentPrices = false;
            for (int i = 0; i < prices.size(); ++i) {
                final TLGen_StarGiftUpgradePrice price = prices.get(i);
                if (now > price.date && (i + 1 >= prices.size() || now > prices.get(i + 1).date)) continue;
                hadRecentPrices = true;
                final Date date = new Date(price.date * 1000L);
                tableView.addRow(
                    LocaleController.getInstance().getFormatterDay().format(date) + ", " + LocaleController.getInstance().getFormatterDayMonth().format(date),
                    replaceStarsWithPlain("⭐️ " + LocaleController.formatNumber((int) price.upgrade_stars, ','), .8f)
                );
            }
            if (!hadRecentPrices) {
                for (final TLGen_StarGiftUpgradePrice price : prices) {
                    final Date date = new Date(price.date * 1000L);
                    tableView.addRow(
                            LocaleController.getInstance().getFormatterDay().format(date) + ", " + LocaleController.getInstance().getFormatterDayMonth().format(date),
                            replaceStarsWithPlain("⭐️ " + LocaleController.formatNumber((int) price.upgrade_stars, ','), .8f)
                    );
                }
            }
            layout.addView(tableView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL, pad + 14, 16, pad + 14, 15));

            final TextView footer = TextHelper.makeTextView(context, 12, Theme.key_windowBackgroundWhiteGrayText, false);
            footer.setGravity(Gravity.CENTER);
            footer.setText(getString(R.string.Gift2UpgradeCostsFooter));
            layout.addView(footer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 32, 0, 32, 15));

            createButton();
            button.setText(replaceUnderstood(getString(R.string.Understood)), false);
            button.setOnClickListener(v -> dismiss());
        }

        public void setCurrentPrice(long price) {
            if (prices == null || prices.isEmpty()) return;
            final TLGen_StarGiftUpgradePrice fromPrice = prices.get(0);
            final TLGen_StarGiftUpgradePrice toPrice = prices.get(prices.size() - 1);
            limitPreviewView.setStarsUpgradePrice(fromPrice, price, toPrice);
        }
    }

    public static CharSequence replaceUnderstood(CharSequence cs) {
        return replaceUnderstood(cs, null);
    }
    public static CharSequence replaceUnderstood(CharSequence cs, ColoredImageSpan[] cache) {
        if (cs == null) return null;
        SpannableStringBuilder ssb;
        if (!(cs instanceof SpannableStringBuilder)) {
            ssb = new SpannableStringBuilder(cs);
        } else {
            ssb = (SpannableStringBuilder) cs;
        }

        final SpannableString ok = new SpannableString("👌");
        ok.setSpan(new ColoredImageSpan(R.drawable.filled_understood), 0, ok.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        final SpannableString thumbs = new SpannableString("👍");
        thumbs.setSpan(new ColoredImageSpan(R.drawable.filled_reactions), 0, thumbs.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        AndroidUtilities.replaceMultipleCharSequence("👌", ssb, ok);
        AndroidUtilities.replaceMultipleCharSequence("👍", ssb, thumbs);

        return ssb;
    }

    public static class ActionView extends View {

        private final TextPaint paint;
        private final LinkPath path;
        private final Paint bgPaint;
        private final Paint bgDarkerPaint;
        private StaticLayout layout;
        private boolean fullRect;
        private int px = dp(6), py = dp(2);

        public ActionView(Context context) {
            super(context);

            paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.WHITE);
            paint.setTextSize(dp(13));

            bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bgPaint.setPathEffect(new CornerPathEffect(dp(9.66f)));

            bgDarkerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bgDarkerPaint.setPathEffect(new CornerPathEffect(dp(9.66f)));

            path = new LinkPath(true);
        }

        public void setFullRect(boolean b) {
            this.fullRect = b;
        }

        public void setPadding(int x, int y) {
            this.px = x;
            this.py = y;
        }

        public void setRoundRadius(float r) {
            bgPaint.setPathEffect(new CornerPathEffect(r));
            bgDarkerPaint.setPathEffect(new CornerPathEffect(r));
        }

        private BitmapShader blurBitmapShader;
        private Matrix blurMatrix;
        private Matrix blurInvertMatrix;

        public void prepareBlur(View parentDecorView) {
            final ArrayList<View> list = new ArrayList<View>();
            if (parentDecorView != null) {
                list.add(parentDecorView);
            }
            AndroidUtilities.makeGlobalBlurBitmap(bitmap -> {
                blurMatrix = new Matrix();
                blurInvertMatrix = new Matrix();
                blurBitmapShader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                bgPaint.setShader(blurBitmapShader);
                final ColorMatrix colorMatrix = new ColorMatrix();
                AndroidUtilities.adjustSaturationColorMatrix(colorMatrix, 0.25f);
                bgPaint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
            }, 12, 12, null, list);
        }

        private CharSequence textToSet;

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            if (textToSet != null) {
                set(textToSet, width);
            }
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(layout == null ? 0 : layout.getHeight() + dp(32), MeasureSpec.EXACTLY)
            );

            setPivotX(getMeasuredWidth() / 2.0f);
            setPivotY(getMeasuredHeight());
        }

        public void set(MessageObject messageObject) {
            if (messageObject == null || messageObject.messageOwner == null || messageObject.messageOwner.action == null) {
                setVisibility(View.GONE);
                return;
            }

            final int currentAccount = messageObject.currentAccount;
            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();

            if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGift) {
                final TLGen_MessageAction_messageActionStarGift action = (TLGen_MessageAction_messageActionStarGift) messageObject.messageOwner.action;

//                if (action.prepaid_upgrade) {
//                     TODO

                    setVisibility(View.GONE);
//                    return;
//                }
//
//                final long fromId = messageObject.isOutOwner() ? selfId : messageObject.getDialogId();
//
//                if (selfId == fromId) {
//                    set(AndroidUtilities.replaceTags(formatString(
//                        R.string.GiftSelfTopAction,
//                        LocaleController.formatDate(messageObject.messageOwner.date)
//                    )));
//                } else {
//                    set(AndroidUtilities.replaceTags(formatString(
//                        R.string.GiftTopAction,
//                        DialogObject.getShortName(currentAccount, fromId),
//                        LocaleController.formatDate(messageObject.messageOwner.date)
//                    )));
//                }
//                setVisibility(View.VISIBLE);

            } else if (messageObject.messageOwner.action instanceof TLGen_MessageAction_messageActionStarGiftUnique) {
                final TLGen_MessageAction_messageActionStarGiftUnique action = (TLGen_MessageAction_messageActionStarGiftUnique) messageObject.messageOwner.action;

                if (action.from_id == null) {
                    setVisibility(View.GONE);
                    return;
                }

                final long fromId = DialogObject.getPeerDialogId(action.from_id);
                final long toId = DialogObject.getPeerDialogId(action.peer);

                if (selfId == fromId) {
                    set(AndroidUtilities.replaceTags(formatString(
                        action.craft || action.gift.crafted ? R.string.GiftSelfTopActionCrafted : R.string.GiftSelfTopAction,
                        LocaleController.formatDate(messageObject.messageOwner.date)
                    )));
                } else if (selfId == toId) {
                    set(AndroidUtilities.replaceTags(formatString(
                        R.string.GiftTopAction,
                        DialogObject.getShortName(currentAccount, fromId),
                        LocaleController.formatDate(messageObject.messageOwner.date)
                    )));
                } else {
                    set(AndroidUtilities.replaceTags(formatString(
                        R.string.GiftTopActionFromTo,
                        DialogObject.getShortName(currentAccount, fromId),
                        DialogObject.getShortName(currentAccount, toId),
                        LocaleController.formatDate(messageObject.messageOwner.date)
                    )));
                }
                setVisibility(View.VISIBLE);

            } else {
                setVisibility(View.GONE);
            }
        }

        public void set(int currentAccount, TLGen_SavedStarGift gift) {
            if (gift == null || gift.from_id == null || !(gift.gift instanceof TL_stars.TL_starGiftUnique)) {
                setVisibility(View.GONE);
                return;
            }
            setVisibility(View.VISIBLE);

            final long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
            final long fromId = DialogObject.getPeerDialogId(gift.from_id);
            final long toId = DialogObject.getPeerDialogId(gift.gift.owner_id);

            if (selfId == fromId) {
                set(AndroidUtilities.replaceTags(formatString(
                    gift.gift.crafted ? R.string.GiftSelfTopActionCrafted : R.string.GiftSelfTopAction,
                    LocaleController.formatDate(gift.date)
                )));
            } else if (selfId == toId) {
                set(AndroidUtilities.replaceTags(formatString(
                    R.string.GiftTopAction,
                    DialogObject.getShortName(currentAccount, fromId),
                    LocaleController.formatDate(gift.date)
                )));
            } else {
                set(AndroidUtilities.replaceTags(formatString(
                    R.string.GiftTopActionFromTo,
                    DialogObject.getShortName(currentAccount, fromId),
                    DialogObject.getShortName(currentAccount, toId),
                    LocaleController.formatDate(gift.date)
                )));
            }
        }

        public void set(CharSequence text) {
            set(text, getMeasuredWidth());
        }

        private void set(CharSequence text, int fullWidth) {
            if (fullWidth <= 0) {
                textToSet = text;
                return;
            }

            final int width = fullWidth - dp(18);
            layout = new StaticLayout(text, paint, width, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
            path.rewind();
            path.setPadding(px, py);
            if (fullRect) {
                path.setCurrentLayout(null, 0, 0, 0);
                float top = Float.MIN_VALUE, bottom = Float.MAX_VALUE;
                float left = layout.getWidth(), right = 0;
                for (int i = 0; i < layout.getLineCount(); ++i) {
                    left = Math.min(left, layout.getLineLeft(i));
                    top = Math.min(top, layout.getLineTop(i));
                    right = Math.max(right, layout.getLineRight(i));
                    bottom = Math.max(bottom, layout.getLineBottom(i));
                }
                path.addRect(
                    left,
                    top,
                    right,
                    layout.getHeight(),
                    Path.Direction.CW
                );
            } else {
                path.setCurrentLayout(layout, 0, 0, 0);
                layout.getSelectionPath(0, layout.getText().length(), path);
                path.closeRects();
            }
            invalidate();
        }

        @Override
        public void setTranslationY(float translationY) {
            super.setTranslationY(translationY);
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);

            if (layout != null) {
                canvas.save();
                canvas.translate((getWidth() - layout.getWidth()) / 2.0f, dp(16));
                if (blurMatrix != null) {
                    blurMatrix.reset();
                    blurInvertMatrix.reset();
                    View view = this;
                    while (view != null) {
                        blurInvertMatrix.postConcat(view.getMatrix());
                        view = view.getParent() instanceof View ? ((View) view.getParent()) : null;
                    }
                    blurInvertMatrix.invert(blurMatrix);
                    blurMatrix.preTranslate(-px / 2, -dp(16));
                    blurMatrix.preScale(12, 12);
                    blurBitmapShader.setLocalMatrix(blurMatrix);
                }
                canvas.drawPath(path, bgPaint);
                bgDarkerPaint.setColor(Theme.multAlpha(Color.BLACK, 0.35f));
                canvas.drawPath(path, bgDarkerPaint);
                layout.draw(canvas);
                canvas.restore();
            }
        }
    }

    public static class CraftTopView extends FrameLayout {

        private final Theme.ResourcesProvider resourcesProvider;

        private final SwitchGradientDrawable bg;
        private final ImageView helpButton;
        private final ImageView closeButton;
        private final TextView titleView;

        private final Face[] faces;
        private final Face frontFace;
        private final RaysView rays;
        private final Cube3D cube;
        private final SelectGiftView[] gifts;

        private final SpoilersTextView textView;

        private boolean attributesTwoLines;
        private final LinearLayout attributesLayoutLine1;
        private final LinearLayout attributesLayoutLine2;
        private final AttributeView[] backdropAttributes;
        private final AttributeView[] patternAttributes;

        private final AnimatedEmojiSpan.TextViewEmojis variantsButton;

        private final ButtonBackground buttonBackground;
        private final LinearLayout button;
        private final AnimatedTextView buttonTitle;
        private final AnimatedTextView buttonSubtitle;

        private final RLottieImageView craftingIconView;
        private final TextView craftingTitleView;
        private final TextView craftingSubtitleView;
        private final TextView craftingChanceView;
        private final TextView craftingFooterView;

        private final TextView failedTitle;
        private final TextView failedSubtitle;
        private final LinearLayout failedGiftsLayout;
        private GiftSheet.GiftCell[] failedGifts;

        private final FrameLayout buttonsLayout;
        private final FrameLayout precraftingLayout;
        private final FrameLayout craftingLayout;
        private final FrameLayout failedLayout;

        private HintView2 currentHint;

        private final int[] BACKGROUND_COLORS = new int[] {
            0xFF1D3C4F, 0xFF0F192C,
            0xFF53270A, 0xFF1F0B0B,
            0xFF22535F, 0xFF0D1123
        };
        private final int[] COLORS = new int[] {
            Theme.multAlpha(0xFFFFFFFF, 0.08f), Theme.multAlpha(0xFFFFFFFF, 0.08f),
            0xFFFB8226, 0xFFC4432D,
            0xFF31B74A, 0xFF3F8999
        };

        public CraftTopView(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.resourcesProvider = resourcesProvider;

            bg = new SwitchGradientDrawable(SwitchGradientDrawable.TYPE_RADIAL);
            final Drawable bgIcon = context.getResources().getDrawable(R.drawable.filled_forge).mutate();
            bgIcon.setColorFilter(new PorterDuffColorFilter(0xFF000000, PorterDuff.Mode.SRC_IN));
            bg.setIcon(bgIcon);
            setBackground(bg);

            buttonsLayout = new FrameLayout(context);
            addView(buttonsLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 60, Gravity.TOP | Gravity.FILL_HORIZONTAL));

            helpButton = new ImageView(context);
            helpButton.setImageResource(R.drawable.outline_question_mark);
            helpButton.setBackground(new RoundRectStrokeDrawable(dp(24), Theme.multAlpha(0xFFFFFFFF, 0.08f)));
            buttonsLayout.addView(helpButton, LayoutHelper.createFrame(32, 32, Gravity.TOP | Gravity.LEFT, 14, 14, 14, 14));
            helpButton.setOnClickListener(v -> {
                if (buttonsLayout.getAlpha() < 1) return;
                onClose.run();
            });
            ScaleStateListAnimator.apply(helpButton);

            closeButton = new ImageView(context);
            closeButton.setImageResource(R.drawable.msg_close);
            closeButton.setBackground(new RoundRectStrokeDrawable(dp(24), Theme.multAlpha(0xFFFFFFFF, 0.08f)));
            buttonsLayout.addView(closeButton, LayoutHelper.createFrame(32, 32, Gravity.TOP | Gravity.RIGHT, 14, 14, 14, 14));
            closeButton.setOnClickListener(v -> {
                if (buttonsLayout.getAlpha() < 1) return;
                onClose.run();
            });
            ScaleStateListAnimator.apply(closeButton);

            titleView = new TextView(context);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setGravity(Gravity.CENTER);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            titleView.setTextColor(0xFFFFFFFF);
            titleView.setText(getString(R.string.GiftCraftTitle));
            addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 20, 0, 0));

            precraftingLayout = new FrameLayout(context);
            addView(precraftingLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

            craftingLayout = new FrameLayout(context);
            craftingLayout.setAlpha(0.0f);
            addView(craftingLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

            failedLayout = new FrameLayout(context);
            failedLayout.setAlpha(0.0f);
            addView(failedLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));

            textView = new SpoilersTextView(context);
            textView.setGravity(Gravity.CENTER);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            textView.setTextColor(0xFFFFFFFF);
            precraftingLayout.addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 32, 244, 32, 18 + 48 + 18));

            attributesLayoutLine1 = new LinearLayout(context);
            final LayoutTransition lt1 = new LayoutTransition();
            lt1.setDuration(LayoutTransition.APPEARING, 320);
            lt1.setDuration(LayoutTransition.DISAPPEARING, 320);
            lt1.setDuration(LayoutTransition.CHANGE_APPEARING, 320);
            lt1.setDuration(LayoutTransition.CHANGE_DISAPPEARING, 320);
            lt1.setDuration(LayoutTransition.CHANGING, 320);
            lt1.setInterpolator(LayoutTransition.APPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt1.setInterpolator(LayoutTransition.DISAPPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt1.setInterpolator(LayoutTransition.CHANGE_APPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt1.setInterpolator(LayoutTransition.CHANGE_DISAPPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt1.setInterpolator(LayoutTransition.CHANGING, CubicBezierInterpolator.EASE_OUT_QUINT);
            attributesLayoutLine1.setLayoutTransition(lt1);
            attributesLayoutLine1.setOrientation(LinearLayout.HORIZONTAL);
            attributesLayoutLine1.setGravity(Gravity.CENTER);

            attributesLayoutLine2 = new LinearLayout(context);
            final LayoutTransition lt2 = new LayoutTransition();
            lt2.setDuration(LayoutTransition.APPEARING, 320);
            lt2.setDuration(LayoutTransition.DISAPPEARING, 320);
            lt2.setDuration(LayoutTransition.CHANGE_APPEARING, 320);
            lt2.setDuration(LayoutTransition.CHANGE_DISAPPEARING, 320);
            lt2.setDuration(LayoutTransition.CHANGING, 320);
            lt2.setInterpolator(LayoutTransition.APPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt2.setInterpolator(LayoutTransition.DISAPPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt2.setInterpolator(LayoutTransition.CHANGE_APPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt2.setInterpolator(LayoutTransition.CHANGE_DISAPPEARING, CubicBezierInterpolator.EASE_OUT_QUINT);
            lt2.setInterpolator(LayoutTransition.CHANGING, CubicBezierInterpolator.EASE_OUT_QUINT);
            attributesLayoutLine2.setLayoutTransition(lt2);
            attributesLayoutLine2.setOrientation(LinearLayout.HORIZONTAL);
            attributesLayoutLine2.setAlpha(0.0f);
            attributesLayoutLine2.setGravity(Gravity.CENTER);

            backdropAttributes = new AttributeView[4];
            patternAttributes = new AttributeView[4];
            for (int i = 0; i < 4; ++i) {
                attributesLayoutLine1.addView(backdropAttributes[i] = new AttributeView(context), LayoutHelper.createLinear(48, 54, 0, 0, 0, 0));
                backdropAttributes[i].setOnClickListener(v -> showHint((AttributeView) v));
            }
            for (int i = 0; i < 4; ++i) {
                attributesLayoutLine1.addView(patternAttributes[i] = new AttributeView(context), LayoutHelper.createLinear(48, 54, 0, 0, 0, 0));
                patternAttributes[i].setOnClickListener(v -> showHint((AttributeView) v));
            }

            gifts = new SelectGiftView[4];

            faces = new Face[6];
            for (int i = 0; i < 6; ++i) {
                faces[i] = new Face(context, i == Cube3D.FACE_FRONT);
            }
            frontFace = faces[Cube3D.FACE_FRONT];

            rays = new RaysView(context);
            rays.setVisibility(View.GONE);
            rays.setAlpha(0f);
            addView(rays, LayoutHelper.createFrame(300, 300, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 0, 0, 0));

            cube = new Cube3D(context, faces);
            addView(cube, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 300, Gravity.FILL_HORIZONTAL | Gravity.TOP, 0, 0, 0, 0));

            variantsButton = new AnimatedEmojiSpan.TextViewEmojis(context);
            variantsButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            variantsButton.setTypeface(AndroidUtilities.bold());
            variantsButton.setText(replaceArrows(getString(R.string.GiftCraftViewAllVariants), false, dp(1), dp(1)));
            variantsButton.setPadding(dp(9), 0, dp(9), 0);
            variantsButton.setGravity(Gravity.CENTER);
            variantsButton.setTextColor(0xFFFFFFFF);
            variantsButton.setAlpha(previewAttributes != null ? 1.0f : 0.25f);
            variantsButton.setBackground(new RoundRectStrokeDrawable(dp(14), Theme.multAlpha(0xFFFFFFFF, 0.08f)));
            ScaleStateListAnimator.apply(variantsButton, .02f, 1.2f);
            precraftingLayout.addView(variantsButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 27, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 32, 424 - 12, 32, 18 + 48 + 18));
            variantsButton.setOnClickListener(v -> {
                if (variantsButton.getAlpha() < 1 || crafting || failed) return;
                if (previewAttributes != null) {
                    new StarGiftPreviewSheet(getContext(), resourcesProvider, currentAccount, collectionTitle, previewAttributes, true).show();
                }
            });
            precraftingLayout.addView(attributesLayoutLine1, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 54, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 32, 352 - 12, 32, 18 + 48 + 18));
            precraftingLayout.addView(attributesLayoutLine2, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 54, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 32, 352 - 12 + 54, 32, 18 + 48 + 18));

            button = new LinearLayout(context);
            button.setOrientation(LinearLayout.VERTICAL);
            button.setBackground(buttonBackground = new ButtonBackground());
            buttonBackground.setColor(Theme.multAlpha(0xFFFFFFFF, 0.08f), Theme.multAlpha(0xFFFFFFFF, 0.08f));
            ScaleStateListAnimator.apply(button, .02f, 1.2f);
            addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL | Gravity.BOTTOM, 20, 0, 20, 18));
            button.setOnClickListener(v -> {
                if (getAlpha() < 1f) return;
                if (crafting) return;
                if (failed) {
                    setup();
                    return;
                }
                final ArrayList<TL_stars.StarGift> gifts = new ArrayList<>();
                for (int i = 0; i < this.gifts.length; ++i) {
                    if (this.gifts[i] != null && this.gifts[i].getGift() != null) {
                        gifts.add(this.gifts[i].getGift());
                    }
                }
                if (gifts.isEmpty() || onCraft == null) {
                    AndroidUtilities.shakeViewSpring(button);
                    return;
                }
                if (hasPendingGift()) {
                    final Bulletin bulletin = BulletinFactory.of(this, resourcesProvider)
                        .createSimpleBulletin(R.raw.timer_toast, getString(R.string.GiftCraftPurchaseConfirming), getString(R.string.GiftCraftPurchaseConfirmingText));
                    if (bulletin.getLayout() instanceof Bulletin.TwoLineLottieLayout) {
                        final Bulletin.TwoLineLottieLayout layout = (Bulletin.TwoLineLottieLayout) bulletin.getLayout();
                        layout.titleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                        layout.subtitleTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                        layout.titleTextView.setPadding(dp(4), 0, dp(16), 0);
                        layout.subtitleTextView.setPadding(dp(4), 0, dp(16), 0);
                    }
                    pill(bulletin).show();
                    return;
                }
                playAnimation();
            });

            buttonTitle = new AnimatedTextView(context);
            buttonTitle.setTypeface(AndroidUtilities.bold());
            buttonTitle.setGravity(Gravity.CENTER);
            buttonTitle.setTextColor(Theme.multAlpha(0xFFFFFFFF, 0.75f));
            buttonTitle.setText(getString(R.string.GiftCraftButton));
            buttonTitle.setTextSize(dp(14));
            button.addView(buttonTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 18, Gravity.TOP | Gravity.FILL_HORIZONTAL, 16, 7.33f, 16, 0));

            buttonSubtitle = new AnimatedTextView(context);
            buttonSubtitle.getDrawable().setHacks(true, true, false);
            buttonSubtitle.setGravity(Gravity.CENTER);
            buttonSubtitle.setTextColor(Theme.multAlpha(0xFFFFFFFF, 0.75f));
            buttonSubtitle.setText(AndroidUtilities.replaceTags(formatString(R.string.GiftCraftSuccessChance, "0%")));
            buttonSubtitle.setTextSize(dp(12));
            button.addView(buttonSubtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 14, Gravity.TOP | Gravity.FILL_HORIZONTAL, 16, 2.66f, 16, 7.66f));

            LinearLayout titleLayout = new LinearLayout(context);
            titleLayout.setOrientation(LinearLayout.HORIZONTAL);
            titleLayout.setGravity(Gravity.CENTER);

            craftingIconView = new RLottieImageView(context);
            craftingIconView.setAutoRepeat(true);
            craftingIconView.setAnimation(R.raw.gift_crafting, 30, 30);
            titleLayout.addView(craftingIconView, LayoutHelper.createLinear(30, 30, Gravity.CENTER, 0, 0, 4, 0));

            craftingTitleView = new TextView(context);
            craftingTitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            craftingTitleView.setTextColor(0xFFFFFFFF);
            craftingTitleView.setTypeface(AndroidUtilities.bold());
            craftingTitleView.setGravity(Gravity.CENTER);
            craftingTitleView.setText(getString(R.string.GiftCraftProgressTitle));
            titleLayout.addView(craftingTitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 0, 0, 0));
            craftingLayout.addView(titleLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 350, 0, 0));

            craftingSubtitleView = new TextView(context);
            craftingSubtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            craftingSubtitleView.setTextColor(Theme.multAlpha(0xFFFFFFFF, 0.50f));
            craftingSubtitleView.setTypeface(AndroidUtilities.bold());
            craftingSubtitleView.setGravity(Gravity.CENTER);
            craftingLayout.addView(craftingSubtitleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 383, 0, 0));

            craftingChanceView = new TextView(context);
            craftingChanceView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            craftingChanceView.setTextColor(0xFFFFFFFF);
            craftingChanceView.setTypeface(AndroidUtilities.bold());
            craftingChanceView.setGravity(Gravity.CENTER);
            craftingChanceView.setPadding(dp(9), 0, dp(9), 0);
            craftingChanceView.setBackground(new RoundRectStrokeDrawable(dp(14), Theme.multAlpha(0xFFFFFFFF, 0.08f)));
            craftingLayout.addView(craftingChanceView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 27, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 0, 0, 0, 50 + 24));

            craftingFooterView = new TextView(context);
            craftingFooterView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            craftingFooterView.setTextColor(Theme.multAlpha(0xFFFFFFFF, 0.50f));
            craftingFooterView.setGravity(Gravity.CENTER);
            craftingFooterView.setText(getString(R.string.GiftCraftProgressText));
            craftingLayout.addView(craftingFooterView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM, 42, 0, 42, 24));

            failedTitle = new TextView(context);
            failedTitle.setText(getString(R.string.GiftCraftFailedTitle));
            failedTitle.setTextColor(0xFFF84A4A);
            failedTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            failedTitle.setTypeface(AndroidUtilities.bold());
            failedTitle.setGravity(Gravity.CENTER);
            failedLayout.addView(failedTitle, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL, 32, 352, 32, 0));

            failedSubtitle = new TextView(context);
            failedSubtitle.setTextColor(0xFFFFBC9B);
            failedSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            failedSubtitle.setGravity(Gravity.CENTER);
            failedLayout.addView(failedSubtitle, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.FILL_HORIZONTAL, 32, 383, 32, 0));

            failedGiftsLayout = new LinearLayout(context);
            failedGiftsLayout.setOrientation(LinearLayout.HORIZONTAL);
            failedLayout.addView(failedGiftsLayout, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 250, 0, 0));

            failedGifts = null;

            updateCounts();
        }

        public void showHint(AttributeView view) {
            if (view.backdrop != null) {
                showHint(view, AndroidUtilities.replaceTags(formatPluralString("GiftCraftBackdropChance", (int) Math.round(100 * view.progress), view.backdrop.name)));
            } else if (view.pattern != null) {
                showHint(view, AndroidUtilities.replaceTags(formatPluralString("GiftCraftSymbolChance", (int) Math.round(100 * view.progress), view.pattern.name)));
            }
        }

        public void showHint(View view, CharSequence text) {
            if (currentHint != null) {
                currentHint.hide();
                currentHint = null;
            }

            if (crafting || failed) return;

            View parent = null;
            if (view.getParent() instanceof View) {
                parent = (View) view.getParent();
            }

            final float x = (parent != null ? parent.getX() : 0) + view.getX();
            final float y = (parent != null ? parent.getY() : 0) + view.getY();

            currentHint = new HintView2(getContext(), HintView2.DIRECTION_BOTTOM);
            currentHint.setMultilineText(true);
            currentHint.setText(text);
            currentHint.setMaxWidthPx(HintView2.cutInFancyHalf(currentHint.getText(), currentHint.getTextPaint()));
            currentHint.setTextAlign(Layout.Alignment.ALIGN_CENTER);
            currentHint.setPadding(dp(2), 0, dp(2), 0);
            addView(currentHint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 100, Gravity.TOP | Gravity.FILL_HORIZONTAL, 0, 0, 0, 0));
            currentHint.setTranslationY(y - dp(100));
            currentHint.setJointPx(0, x + view.getWidth() / 2.0f - dp(2));
            currentHint.show();
        }

        private int currentAccount;
        private long giftId;
        private TLRPC.Document document;
        private String collectionTitle;
        private ArrayList<TLGen_StarGiftAttribute> previewAttributes;
        public void setup() {
            setup(currentAccount, giftId, document, collectionTitle);
        }
        public void setup(int currentAccount, long gift_id, TLRPC.Document document, String collection) {
            this.currentAccount = currentAccount;
            this.giftId = gift_id;
            this.document = document;
            this.collectionTitle = collection;
            this.crafting = false;
            this.failed = false;

            for (int i = 0; i < gifts.length; ++i) {
                if (gifts[i] != null) {
                    AndroidUtilities.removeFromParent(gifts[i]);
                }
            }
            cube.reset();
            setupGiftButtons();
            updateCounts(false);

            crafting = false;
            precraftingLayout.animate().cancel();
            precraftingLayout.setAlpha(1.0f);
            button.animate().cancel();
            button.setAlpha(1.0f);
            craftingLayout.animate().cancel();
            craftingLayout.setAlpha(0.0f);
            failedLayout.animate().cancel();
            failedLayout.setAlpha(0.0f);
            buttonsLayout.animate().cancel();
            buttonsLayout.setAlpha(1.0f);
            variantsButton.setAlpha(attributesTwoLines ? 0.0f : previewAttributes != null ? 1.0f : 0.25f);
            rays.setVisibility(View.GONE);
            rays.setAlpha(0f);
            buttonTitle.setText(getString(R.string.GiftCraftButton));
            buttonTitle.setTranslationY(0);
            buttonSubtitle.setAlpha(1.0f);

            final long giftId = gift_id;
            GiftAuctionController.getInstance(currentAccount).requestAuctionUpgrades(gift_id, attrs -> {
                if (giftId != gift_id) return;
                previewAttributes = attrs;
                variantsButton.animate()
                    .alpha(attributesTwoLines ? 0.0f : previewAttributes != null ? 1.0f : 0.25f)
                    .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                    .setDuration(420)
                    .start();

                final ArrayList<TLGen_StarGiftAttribute_starGiftAttributeModel> models = new ArrayList<>();
                for (int i = 0; i < attrs.size(); ++i) {
                    if (attrs.get(i) instanceof TLGen_StarGiftAttribute_starGiftAttributeModel && !(attrs.get(i).rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarity)) {
                        models.add((TLGen_StarGiftAttribute_starGiftAttributeModel) attrs.get(i));
                        if (models.size() >= 3) break;
                    }
                }
                final SpannableStringBuilder ssb = new SpannableStringBuilder();
                for (TLGen_StarGiftAttribute_starGiftAttributeModel model : models) {
                    ssb.append("x");
                    ssb.setSpan(new AnimatedEmojiSpan(model.document, variantsButton.getPaint().getFontMetricsInt()), ssb.length() - 1, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.append(" ");
                }
                if (ssb.length() > 0) {
                    ssb.append(" ");
                }
                ssb.append(replaceArrows(getString(R.string.GiftCraftViewAllVariants), false, dp(1), dp(1)));
                variantsButton.setText(ssb);
            });
        }

        private void setupGiftButtons() {
            addView(gifts[0] = new SelectGiftView(getContext()), LayoutHelper.createFrame(76, 76, Gravity.CENTER_HORIZONTAL | Gravity.TOP, -117, 74, 0, 0));
            addView(gifts[1] = new SelectGiftView(getContext()), LayoutHelper.createFrame(76, 76, Gravity.CENTER_HORIZONTAL | Gravity.TOP, -117, 149, 0, 0));
            addView(gifts[2] = new SelectGiftView(getContext()), LayoutHelper.createFrame(76, 76, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 117, 74, 0, 0));
            addView(gifts[3] = new SelectGiftView(getContext()), LayoutHelper.createFrame(76, 76, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 117, 149, 0, 0));
            for (int i = 0; i < gifts.length; ++i) {
                ScaleStateListAnimator.apply(gifts[i]);
                gifts[i].setClickable(true);
                gifts[i].setOnClickListener(v -> {
                    final SelectGiftView giftView = (SelectGiftView) v;
                    if (giftView.pending) {
                        if (onPendingTap != null) onPendingTap.run();
                        return;
                    }
                    if (giftView.getGift() != null && !giftView.isReplaceIcon) {
                        giftView.setGift((TL_stars.StarGift) null, true);
                        updateCounts();
                    } else {
                        boolean isFirst = true;
                        for (int j = 0; j < gifts.length; ++j) {
                            if (gifts[j] == v) break;
                            if (gifts[j] != null && gifts[j].getGift() != null) {
                                isFirst = false;
                                break;
                            }
                        }
                        onAddGift.run(gift -> {
                            giftView.setGift(gift, true);
                            updateCounts();
                        }, isFirst);
                    }
                });
            }
        }

        private void updateGiftButtonIcons() {
            if (gifts == null) return;

            boolean first = true;
            for (int i = 0; i < gifts.length; ++i) {
                if (gifts[i] != null && gifts[i].getGift() != null) {
                    if (first) {
                        TL_stars.StarGift nextGift = null;
                        for (int j = i + 1; j < gifts.length; ++j) {
                            if (gifts[j] != null && gifts[j].getGift() != null) {
                                nextGift = gifts[j].getGift();
                                break;
                            }
                        }
                        gifts[i].setReplaceIcon(nextGift != null && !TextUtils.isEmpty(nextGift.gift_address));
                    } else {
                        gifts[i].setReplaceIcon(false);
                    }
                    first = false;
                }
            }
        }

        private Utilities.Callback3<ArrayList<TL_stars.StarGift>, Utilities.Callback2<TL_stars.StarGift, Runnable>, Runnable> onCraft;
        private Utilities.Callback2<Utilities.Callback<TL_stars.StarGift>, Boolean> onAddGift;
        private Runnable onClose;

        public void setOnAddGift(Utilities.Callback2<Utilities.Callback<TL_stars.StarGift>, Boolean> onAddGift) {
            this.onAddGift = onAddGift;
        }

        public void setOnCraft(Utilities.Callback3<ArrayList<TL_stars.StarGift>, Utilities.Callback2<TL_stars.StarGift, Runnable>, Runnable> onCraft) {
            this.onCraft = onCraft;
        }

        public void setOnClose(Runnable onClose) {
            this.onClose = onClose;
        }

        private Runnable onPendingTap;
        public void setOnPendingTap(Runnable onPendingTap) {
            this.onPendingTap = onPendingTap;
        }

        /** The craft screen's toasts: a centred pill hugging its content. */
        public static Bulletin pill(Bulletin bulletin) {
            final GradientDrawable background = new GradientDrawable();
            background.setColor(0xFF4B5160);
            // clamped to half the height: round ends
            background.setCornerRadius(dp(100));
            bulletin.getLayout().setCustomBackground(background);
            return bulletin.setPillStyle(true);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            // the toasts here stand above the Craft button
            Bulletin.addDelegate(this, new Bulletin.Delegate() {
                @Override
                public int getBottomOffset(int tag) {
                    // the toast is laid out inside the padding, as the button is
                    return getHeight() - getPaddingBottom() - button.getTop() + dp(10);
                }
            });
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            Bulletin.removeDelegate(this);
        }

        /**
         * A lot bought on chain for crafting: its slot waits, not craftable and not removable, until the purchase goes
         * through (the returned callback with true); if it fails the slot empties.
         */
        public Utilities.Callback<Boolean> setPending(TL_stars.StarGift gift) {
            for (SelectGiftView giftView : gifts) {
                if (giftView != null && giftView.getGift() == gift) giftView.setPending(true);
            }
            return bought -> {
                for (SelectGiftView giftView : gifts) {
                    if (giftView == null || giftView.getGift() != gift || !giftView.pending) continue;
                    if (bought) {
                        giftView.setPending(false);
                    } else {
                        giftView.setGift((TL_stars.StarGift) null, true);
                        updateCounts();
                    }
                }
            };
        }

        private boolean hasPendingGift() {
            for (SelectGiftView giftView : gifts) {
                if (giftView != null && giftView.pending) return true;
            }
            return false;
        }

        public boolean crafting;
        public boolean crafted;
        public boolean failed;
        private TL_stars.StarGift craftedGift;
        private Runnable openCraftedGift;
        public void playAnimation() {
            crafting = true;
            failed = false;
            openCraftedGift = null;
            if (currentHint != null) {
                currentHint.hide();
                currentHint = null;
            }

            craftingSubtitleView.setText("");
            craftingChanceView.setText(formatString(R.string.GiftCraftProgressSuccessChance, percents(getGiftsSuccessChance())));
            for (int i = 0; i < this.gifts.length; ++i) {
                if (this.gifts[i] != null) {
                    this.gifts[i].setClickable(false);
                    if (this.gifts[i].getGift() == null) {
                        this.gifts[i].animate().alpha(0.0f).start();
                    }
                }
            }
            for (int i = 0; i < this.gifts.length; ++i) {
                if (this.gifts[i] != null && this.gifts[i].getGift() != null) {
                    final TL_stars.StarGift gift = this.gifts[i].getGift();
                    craftingSubtitleView.setText(gift.title + " #" + LocaleController.formatNumber(gift.num, ','));
                    break;
                }
            }

            precraftingLayout.animate().alpha(0.0f).start();
            button.animate().alpha(0.0f).start();
            craftingLayout.animate().alpha(1.0f).start();
            buttonsLayout.animate().alpha(0.25f).start();
            craftingIconView.playAnimation();

            final ArrayList<TL_stars.StarGift> gifts = new ArrayList<>();
            for (int i = 0; i < this.gifts.length; ++i) {
                if (this.gifts[i].getGift() != null) {
                    gifts.add(this.gifts[i].getGift());
                }
            }
            onCraft.run(gifts, (craftedGift, openCraftedGift) -> {
                if (currentHint != null) {
                    currentHint.hide();
                    currentHint = null;
                }
                crafted = true;
                failed = craftedGift == null;
                this.craftedGift = craftedGift;
                this.openCraftedGift = openCraftedGift;
                int faceIndex = 0;
                final Cube3D.AnimSequence animation = new Cube3D.AnimSequence(cube);
                ArrayList<Integer> indices = new ArrayList<>();
                for (int i = 0; i < this.gifts.length; ++i) {
                    if (this.gifts[i] != null && this.gifts[i].getGift() != null)
                        indices.add(i);
                }
                int endFace, endFaceRotation = 0;
                int steerDuration = 80;
                if (indices.size() == 1) {
                    animation
                        .put(this.gifts[indices.get(0)], Cube3D.FACE_FRONT, 32)
                        .friction(false)
                        .fling(26, -26)
                        .delay(90)
                        .friction(true)
                        .delay(20);
                    endFace = Cube3D.FACE_BACK;
                    endFaceRotation = -90;
                    steerDuration = 40;
                } else {
                    final int[] facesOrder = new int[] {
                        Cube3D.FACE_FRONT,
                        Cube3D.FACE_LEFT,
                        Cube3D.FACE_DOWN,
                        Cube3D.FACE_UP,
                        Cube3D.FACE_BACK
                    };
                    if (this.gifts[0] != null && this.gifts[0].getGift() != null) {
                        animation
                            .put(this.gifts[0], facesOrder[faceIndex++], 32)
                            .fling(25, -22);
                    }
                    if (this.gifts[1] != null && this.gifts[1].getGift() != null) {
                        if (faceIndex > 0) animation.delay(42);
                        animation
                            .put(this.gifts[1], facesOrder[faceIndex++], 32)
                            .fling(25, 31);
                    }
                    if (this.gifts[2] != null && this.gifts[2].getGift() != null) {
                        if (faceIndex > 0) animation.delay(42);
                        animation
                            .put(this.gifts[2], facesOrder[faceIndex++], 32, 180)
                            .fling(-36, -36);
                    }
                    if (this.gifts[3] != null && this.gifts[3].getGift() != null) {
                        if (faceIndex > 0) animation.delay(42);
                        animation
                            .put(this.gifts[3], facesOrder[faceIndex++], 32)
                            .fling(-31, 31);
                    }
                    animation.friction(false);
                    animation.delay(40);
                    animation.friction(true);
                    animation.delay(40);

                    endFace = facesOrder[faceIndex++];
                    endFaceRotation = -90;
                }
                animation
                    .run(() -> setupFinishFace(endFace, craftedGift))
                    .steerTo(endFace, steerDuration, endFaceRotation)
                    .start(() -> {
                        crafting = false;
                        if (craftedGift == null) {
                            if (brokenGiftImage != null) {
                                brokenGiftImage.playAnimation();
                                AndroidUtilities.runOnUIThread(() -> {
                                    BotWebViewVibrationEffect.APP_ERROR.vibrate();
                                }, 750);
                            }
                            precraftingLayout.animate().alpha(0.0f).start();
                            failedLayout.animate().alpha(1.0f).start();
                            button.animate().alpha(1.0f).start();
                            craftingLayout.animate().alpha(0.0f).start();
                            buttonsLayout.animate().alpha(1.0f).start();

                            failedSubtitle.setText(AndroidUtilities.replaceTags(formatPluralString("GiftCraftFailedText", gifts.size())));

                            buttonTitle.setText(getString(R.string.GiftCraftButtonFailed));
                            buttonTitle.setTranslationY(dp(6));
                            buttonSubtitle.setAlpha(0.0f);

                            if (failedGifts != null) {
                                for (int i = 0; i < failedGifts.length; ++i) {
                                    AndroidUtilities.removeFromParent(failedGifts[i]);
                                }
                                failedGifts = null;
                            }

                            failedGifts = new GiftSheet.GiftCell[gifts.size()];
                            for (int i = 0; i < gifts.size(); ++i) {
                                final TL_stars.StarGift gift = gifts.get(i);
                                final GiftSheet.GiftCell cell = new GiftSheet.GiftCell(getContext(), currentAccount, resourcesProvider);

                                cell.setStarsGift(gift, false, false, false, false, true);
                                cell.chanceTextView.setVisibility(View.GONE);
                                cell.setRibbonColor(0xFFD13A3A);
                                cell.imageView.setLayoutParams(cell.imageViewLayoutParams = LayoutHelper.createFrame(42, 42, Gravity.CENTER));

                                final boolean last = i + 1 >= gifts.size();
                                failedGiftsLayout.addView(failedGifts[i] = cell, LayoutHelper.createLinear(74, 74, 0, Gravity.TOP | Gravity.LEFT, 0, 0, last ? 0 : 6, 0));
                            }
                        } else {
                            AndroidUtilities.runOnUIThread(openCraftedGift);
                        }
                    });
            }, () -> {
                crafting = false;
                openCraftedGift = null;
                failed = false;

                setup();
            });
        }

        private RLottieImageView brokenGiftImage;
        private void setupFinishFace(int face, TL_stars.StarGift gift) {
            if (gift != null) {
                final SelectGiftView giftView = new SelectGiftView(getContext());
                giftView.setGift(gift, false);
                giftView.setRotation(180);
                cube.putView(face, giftView);

                giftView.setScaleX(0.5f);
                giftView.setScaleY(0.5f);
                giftView.setAlpha(0.0f);
                final ViewPropertyAnimator anim = giftView.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).setDuration(520).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                anim.setUpdateListener(a -> {
                    cube.invalidate();
                });
                anim.start();

                cube.faces[face].setVisibility(View.GONE);

                rays.setVisibility(View.VISIBLE);
                rays.setAlpha(0f);
                rays.animate().alpha(0.5f).setDuration(820).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
            } else {
                final FrameLayout view = new FrameLayout(getContext());

                final RLottieImageView imageView = new RLottieImageView(getContext());
                imageView.setAnimation(R.raw.gift_broken, 32, 32);
                view.addView(imageView, LayoutHelper.createFrame(32, 32, Gravity.CENTER));
                imageView.setScaleX(0.5f);
                imageView.setScaleY(0.5f);
                imageView.setAlpha(0.0f);
                imageView.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).start();
                brokenGiftImage = imageView;

                view.setBackground(new RoundRectStrokeDrawable(dp(12), Theme.multAlpha(0xFFFFFFFF, 0.075f)));
                cube.faces[face].setVisibility(View.GONE);
                view.setRotation(180);
                cube.putView(face, view);

                {
                    final int i = 1;
                    buttonBackground.setColor(COLORS[2 * i + 0], COLORS[2 * i + 1]);
                    bg.setColors(BACKGROUND_COLORS[2 * i + 0], BACKGROUND_COLORS[2 * i + 1]);
                    rays.setColor(COLORS[2 * i + 1], COLORS[2 * i + 0]);
                }
            }
        }

        private boolean hasMoreGiftsToFling() {
            for (int i = 0; i < this.gifts.length; ++i) {
                if (this.gifts[i] != null && this.gifts[i].getSavedGift() != null && this.gifts[i].getParent() == this) {
                    return true;
                }
            }
            return false;
        }

        public void selectGift(TL_stars.StarGift gift) {
            if (gift == null) return;
            for (int i = 0; i < gifts.length; ++i) {
                if (gifts[i].getGift() == null) {
                    gifts[i].setGift(gift, true);
                    break;
                }
            }
            updateCounts();
        }

        public void updateCounts() {
            updateCounts(true);
        }
        private CharSequence plus;
        public void updateCounts(boolean animated) {
            final int count = getGiftsSelectedCount();
            frontFace.setChance(getGiftsSuccessChance() / 10.0f, animated);
            if (count <= 0) {
                if (plus == null) {
                    plus = new SpannableStringBuilder("+");
                    final ColoredImageSpan span = new ColoredImageSpan(R.drawable.filled_add_album);
                    span.setScale(0.65f, 0.65f);
                    ((SpannableStringBuilder) plus).setSpan(span, 0, plus.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                final SpannableStringBuilder ssb = new SpannableStringBuilder(getString(R.string.GiftCraftButtonEmpty));
                AndroidUtilities.replaceMultipleCharSequence("+", ssb, plus);
                buttonSubtitle.setText(ssb);
            } else {
                buttonSubtitle.setText(AndroidUtilities.replaceTags(formatString(R.string.GiftCraftSuccessChance, percents(getGiftsSuccessChance()))));
            }

            int i = count == 0 ? 0 : count < 4 ? 1 : 2;
            buttonBackground.setColor(COLORS[2 * i + 0], COLORS[2 * i + 1]);
            bg.setColors(BACKGROUND_COLORS[2 * i + 0], BACKGROUND_COLORS[2 * i + 1]);
            rays.setColor(COLORS[2 * i + 1], COLORS[2 * i + 0]);

            if (document != null) {
                final TL_stars.StarGift firstGift = getFirstGift();
                if (firstGift != null) {
                    final SpannableString gift = new SpannableString("x");
                    gift.setSpan(new AnimatedEmojiSpan(document, textView.getPaint().getFontMetricsInt()), 0, gift.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    textView.setText(TextUtils.concat(
                        AndroidUtilities.replaceTags(getString(R.string.GiftCraftText1)), "\n",
                        gift,
                        " ",
                        AndroidUtilities.replaceTags(formatString(R.string.GiftCraftText2, collectionTitle, LocaleController.formatNumber(firstGift.num, ',')))
                    ));
                } else {
                    final SpannableString gift = new SpannableString("x");
                    gift.setSpan(new AnimatedEmojiSpan(document, textView.getPaint().getFontMetricsInt()), 0, gift.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    textView.setText(TextUtils.concat(
                        AndroidUtilities.replaceTags(getString(R.string.GiftCraftTextEmpty1)), "\n",
                        gift,
                        " ",
                        AndroidUtilities.replaceTags(formatString(R.string.GiftCraftTextEmpty2, collectionTitle))
                    ));
                }
            }

            updateAttributeFreq();
            updateGiftButtonIcons();
        }

        private void removeFromParent(View child) {
            if (child == null) return;
            ViewParent p = child.getParent();
            if (!(p instanceof ViewGroup)) return;
            ViewGroup oldParent = (ViewGroup) p;

            LayoutTransition lt = oldParent.getLayoutTransition();
            boolean hadTransition = lt != null;

            if (hadTransition) lt.disableTransitionType(LayoutTransition.DISAPPEARING);
            oldParent.removeView(child);
            if (hadTransition) lt.enableTransitionType(LayoutTransition.DISAPPEARING);

            child.animate().cancel();
            child.clearAnimation();
            child.setTranslationX(0f);
            child.setTranslationY(0f);
            child.setTranslationZ(0f);
            child.setAlpha(0f);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setRotation(0f);
            child.setRotationX(0f);
            child.setRotationY(0f);
        }

        private void updateAttributeFreq() {
            final int[][] stargiftsCraftAttributesPermilles = MessagesController.getInstance(currentAccount).stargiftsCraftAttributesPermilles;
            final HashMap<Integer, Integer> backdropFreq = new HashMap<>();
            final HashMap<Long, Integer> patternFreq = new HashMap<>();
            final ArrayList<AttributeView> attributes = new ArrayList<>();
            int giftsCount = 0;
            for (int j = 0; j < gifts.length; ++j) {
                if (gifts[j] != null && gifts[j].getGift() != null) {
                    giftsCount++;
                    final TL_stars.StarGift gift = gifts[j].getGift();
                    final TLGen_StarGiftAttribute_starGiftAttributePattern pattern = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
                    final TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
                    backdropFreq.put(backdrop.backdrop_id, backdropFreq.getOrDefault(backdrop.backdrop_id, 0) + 1);
                    patternFreq.put(pattern.document.id, patternFreq.getOrDefault(pattern.document.id, 0) + 1);
                }
            }
            if (backdropFreq.isEmpty()) {
                int index = 0;
                final AttributeView backdropAttr = backdropAttributes[index++];
                backdropAttr.setBackdrop(null);
                backdropAttr.setProgress(0, true);
                attributes.add(backdropAttr);
                for (int i = index; i < 4; ++i) {
                    backdropAttributes[i].setVisibility(View.GONE);
                }
            } else {
                int index = 0;
                List<Map.Entry<Integer, Integer>> list = new ArrayList<>(backdropFreq.entrySet());
                Collections.sort(list, Map.Entry.comparingByValue());
                for (Map.Entry<Integer, Integer> entry : list) {
                    final int backdrop_id = entry.getKey();
                    final int freq = entry.getValue();
                    TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = null;
                    for (int j = 0; j < gifts.length; ++j) {
                        if (gifts[j] != null && gifts[j].getGift() != null) {
                            final TL_stars.StarGift gift = gifts[j].getGift();
                            final TLGen_StarGiftAttribute_starGiftAttributeBackdrop b = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
                            if (b.backdrop_id == backdrop_id) {
                                backdrop = b;
                                break;
                            }
                        }
                    }
                    if (backdrop != null) {
                        final AttributeView backdropAttr = backdropAttributes[index++];
                        backdropAttr.setBackdrop(backdrop);
                        final int[] permilles = stargiftsCraftAttributesPermilles[Utilities.clamp(giftsCount - 1, stargiftsCraftAttributesPermilles.length - 1, 0)];
                        final int permille = permilles[Utilities.clamp(freq - 1, permilles.length - 1, 0)];
                        backdropAttr.setProgress(permille / 1000.0f, true);
                        attributes.add(backdropAttr);
                    }
                }
                for (int i = index; i < 4; ++i) {
                    backdropAttributes[i].setVisibility(View.GONE);
                }
            }
            if (patternFreq.isEmpty()) {
                int index = 0;
                final AttributeView patternAttr = patternAttributes[index++];
                patternAttr.setIcon(null);
                patternAttr.setProgress(0, true);
                attributes.add(patternAttr);
                for (int i = index; i < 4; ++i) {
                    patternAttributes[i].setVisibility(View.GONE);
                }
            } else {
                int index = 0;
                List<Map.Entry<Long, Integer>> list = new ArrayList<>(patternFreq.entrySet());
                Collections.sort(list, Map.Entry.comparingByValue());
                for (Map.Entry<Long, Integer> entry : list) {
                    final long pattern_id = entry.getKey();
                    final int freq = entry.getValue();
                    TLGen_StarGiftAttribute_starGiftAttributePattern pattern = null;
                    for (int j = 0; j < gifts.length; ++j) {
                        if (gifts[j] != null && gifts[j].getGift() != null) {
                            final TL_stars.StarGift gift = gifts[j].getGift();
                            final TLGen_StarGiftAttribute_starGiftAttributePattern p = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
                            if (p != null && p.document.id == pattern_id) {
                                pattern = p;
                                break;
                            }
                        }
                    }
                    if (pattern != null) {
                        final AttributeView patternAttr = patternAttributes[index++];
                        patternAttr.setIcon(pattern);
                        final int[] permilles = stargiftsCraftAttributesPermilles[Utilities.clamp(giftsCount - 1, stargiftsCraftAttributesPermilles.length - 1, 0)];
                        final int permille = permilles[Utilities.clamp(freq - 1, permilles.length - 1, 0)];
                        patternAttr.setProgress(permille / 1000.0f, true);
                        attributes.add(patternAttr);
                    }
                }
                for (int i = index; i < 4; ++i) {
                    patternAttributes[i].setVisibility(View.GONE);
                }
            }
            attributesTwoLines = attributes.size() > 5;
            for (int i = 0; i < attributes.size(); ++i) {
                final AttributeView view = attributes.get(i);
                final LinearLayout line = attributesTwoLines && i >= attributes.size() / 2.0f ? attributesLayoutLine2 : attributesLayoutLine1;
                if (view.getParent() != line) {
                    removeFromParent(view);
                    line.addView(view, LayoutHelper.createLinear(48, 54, 0, 0, 0, 0));
                }
                view.setVisibility(View.VISIBLE);
            }
            attributesLayoutLine2.animate().alpha(attributesTwoLines ? 1.0f : 0.0f);
            variantsButton.animate().alpha(attributesTwoLines ? 0.0f : previewAttributes != null ? 1.0f : 0.25f);
        }

        public int getGiftsSelectedCount() {
            int count = 0;
            for (int i = 0; i < gifts.length; ++i) {
                if (gifts[i] != null && gifts[i].getGift() != null) {
                    count++;
                }
            }
            return count;
        }

        public int getGiftsSuccessChance() {
            int chance = 0;
            for (int i = 0; i < gifts.length; ++i) {
                if (gifts[i] != null && gifts[i].getGift() != null) {
                    chance += gifts[i].getGift().craft_chance_permille;
                }
            }
            return chance;
        }

        public TL_stars.StarGift getFirstGift() {
            for (int i = 0; i < gifts.length; ++i) {
                if (gifts[i] != null && gifts[i].getGift() != null) {
                    return gifts[i].getGift();
                }
            }
            return null;
        }

        private final class SelectGiftView extends FrameLayout {

            private final FrameLayout layout;
            private final ImageView plus;
            private final GiftSheet.CardBackground giftBackground;
            private final FrameLayout giftLayout;
            private final BackupImageView giftImage;

            private final TextView chance;
            private final FrameLayout closeLayout;
            private final ImageView closeIcon;
            private final RadialProgressView pendingProgress;
            /** Bought on chain, not through yet: see {@link CraftTopView#setPending}. */
            public boolean pending;

            public void setPending(boolean pending) {
                this.pending = pending;
                closeIcon.setVisibility(pending ? View.GONE : View.VISIBLE);
                pendingProgress.setVisibility(pending ? View.VISIBLE : View.GONE);
            }

            public SelectGiftView(Context context) {
                super(context);

                layout = new FrameLayout(context);
                addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 6, 6, 6, 6));

                layout.setBackground(Theme.createRoundRectDrawable(dp(18), Theme.multAlpha(0xFFBADFFF, .12f)));
                layout.setForeground(new RoundRectStrokeDrawable(dp(18), 0));

                plus = new ImageView(context);
                plus.setImageResource(R.drawable.filled_add_album);
                plus.setScaleX(1.25f);
                plus.setScaleY(1.25f);
                layout.addView(plus, LayoutHelper.createFrame(24, 24, Gravity.CENTER));

                giftLayout = new FrameLayout(context);
                giftLayout.setBackground(giftBackground = new GiftSheet.CardBackground(giftLayout, null, false));
                giftBackground.setRoundRadius(dp(18));
                giftBackground.setPadding(false);
                layout.addView(giftLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL));
                giftLayout.setAlpha(0.0f);
                giftLayout.setScaleX(0.6f);
                giftLayout.setScaleY(0.6f);

                giftImage = new BackupImageView(context);
                giftLayout.addView(giftImage, LayoutHelper.createFrame(52, 52, Gravity.CENTER));

                chance = new TextView(context);
                chance.setPadding(dp(5), 0, dp(5), 0);
                chance.setGravity(Gravity.CENTER);
                chance.setTypeface(AndroidUtilities.bold());
                chance.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
                chance.setTextColor(0xFFFFFFFF);
                chance.setAlpha(0.0f);
                addView(chance, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 15.33f, Gravity.TOP | Gravity.LEFT, 2, 0, 2, 0));

                closeLayout = new FrameLayout(context);
                closeLayout.setAlpha(0.0f);
                addView(closeLayout, LayoutHelper.createFrame(20, 20, Gravity.TOP | Gravity.RIGHT, 2, 0, 2, 0));

                closeIcon = new ImageView(context);
                closeIcon.setImageResource(R.drawable.msg_close);
                closeIcon.setScaleType(ImageView.ScaleType.CENTER);
                closeLayout.addView(closeIcon, LayoutHelper.createFrame(12, 12, Gravity.CENTER));

                pendingProgress = new RadialProgressView(context);
                pendingProgress.setSize(dp(13));
                pendingProgress.setStrokeWidth(2f);
                pendingProgress.setProgressColor(0xFFFFFFFF);
                pendingProgress.setVisibility(View.GONE);
                closeLayout.addView(pendingProgress, LayoutHelper.createFrame(16, 16, Gravity.CENTER));

                setGiftVisible(false, false);
            }

            public TL_stars.StarGift gift;
            public TLGen_SavedStarGift savedGift;
            public TLGen_SavedStarGift getSavedGift() {
                return savedGift;
            }
            public TL_stars.StarGift getGift() {
                if (gift != null) return gift;
                if (savedGift != null) return savedGift.gift;
                return null;
            }

            public boolean isReplaceIcon;
            public void setReplaceIcon(boolean replaceIcon) {
                final float scale = replaceIcon ? 0.8f : 0.8f;
                closeIcon.setScaleX(scale);
                closeIcon.setScaleY(scale);
                // the replace arrows are drawn wider than the icon's box: fitted, not cut at the sides
                closeIcon.setScaleType(replaceIcon ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER);
                closeIcon.setImageResource((isReplaceIcon = replaceIcon) ? R.drawable.mini_replace2 : R.drawable.msg_close);
            }

            public void setGift(TLGen_SavedStarGift gift, boolean animated) {
                setPending(false);
                this.savedGift = gift;
                if (gift != null) {
                    final TL_stars.TL_starGiftUnique starGiftUnique = (TL_stars.TL_starGiftUnique) gift.gift;
                    final TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = findAttribute(starGiftUnique.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
                    final TLGen_StarGiftAttribute_starGiftAttributePattern pattern = findAttribute(starGiftUnique.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
                    final TLGen_StarGiftAttribute_starGiftAttributeModel model = findAttribute(starGiftUnique.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class);
                    giftBackground.setBackdrop(backdrop);
                    giftBackground.setPattern(pattern);
                    setGiftImage(giftImage.getImageReceiver(), model.document, 52);

                    final int btnColor = Theme.adaptHSV(Theme.multAlpha(backdrop.edge_color | 0xFF000000, .88f), -0.05f, -.15f);
                    chance.setText(percents(gift.gift.craft_chance_permille));
                    chance.setBackground(new RoundRectStrokeDrawable(dp(10), btnColor));
                    closeLayout.setBackground(new RoundRectStrokeDrawable(dp(10), btnColor));
                }
                setGiftVisible(gift != null, animated);
            }

            public void setGift(TL_stars.StarGift gift, boolean animated) {
                setPending(false);
                this.gift = gift;
                if (gift != null) {
                    final TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
                    final TLGen_StarGiftAttribute_starGiftAttributePattern pattern = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
                    final TLGen_StarGiftAttribute_starGiftAttributeModel model = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeModel.class);
                    giftBackground.setBackdrop(backdrop);
                    giftBackground.setPattern(pattern);
                    setGiftImage(giftImage.getImageReceiver(), model.document, 52);

                    final int btnColor = Theme.adaptHSV(Theme.multAlpha(backdrop.edge_color | 0xFF000000, .88f), -0.05f, -.15f);
                    chance.setText(percents(gift.craft_chance_permille));
                    chance.setBackground(new RoundRectStrokeDrawable(dp(10), btnColor));
                    closeLayout.setBackground(new RoundRectStrokeDrawable(dp(10), btnColor));
                }
                setGiftVisible(gift != null, animated);
            }

            public void setHideButtons(float t) {
                chance.setAlpha(1.0f - t);
                closeLayout.setAlpha(1.0f - t);
            }

            public void setGiftVisible(boolean visible, boolean animated) {
                giftLayout.animate().cancel();
                chance.animate().cancel();
                closeLayout.animate().cancel();
                if (!animated) {
                    giftLayout.setVisibility(visible ? View.VISIBLE : View.GONE);
                    giftLayout.setScaleX(visible ? 1.0f : 0.6f);
                    giftLayout.setScaleY(visible ? 1.0f : 0.6f);
                    giftLayout.setAlpha(visible ? 1.0f : 0.0f);
                    chance.setVisibility(visible ? View.VISIBLE : View.GONE);
                    chance.setAlpha(visible ? 1.0f : 0.0f);
                    closeLayout.setVisibility(visible ? View.VISIBLE : View.GONE);
                    closeLayout.setAlpha(visible ? 1.0f : 0.0f);
                } else {
                    giftLayout.setVisibility(View.VISIBLE);
                    giftLayout.animate()
                        .scaleX(visible ? 1.0f : 0.6f)
                        .scaleY(visible ? 1.0f : 0.6f)
                        .alpha(visible ? 1.0f : 0.0f)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                        .setDuration(420)
                        .withEndAction(() -> { if (!visible) closeLayout.setVisibility(View.GONE); })
                        .start();
                    chance.setVisibility(View.VISIBLE);
                    chance.animate()
                        .alpha(visible ? 1.0f : 0.0f)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                        .setDuration(420)
                        .withEndAction(() -> { if (!visible) closeLayout.setVisibility(View.GONE); })
                        .start();
                    closeLayout.setVisibility(View.VISIBLE);
                    closeLayout.animate()
                        .alpha(visible ? 1.0f : 0.0f)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                        .setDuration(420)
                        .withEndAction(() -> { if (!visible) closeLayout.setVisibility(View.GONE); })
                        .start();
                }
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(
                    MeasureSpec.makeMeasureSpec(dp(76), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(76), MeasureSpec.EXACTLY)
                );
            }
        }

        private static class Face extends FrameLayout {

            private FrameLayout layout;
            private BackupImageView image;
            private AnimatedTextView counter;
            private ProgressView progress;

            public Face(Context context, boolean isFront) {
                super(context);

                layout = new FrameLayout(context);
                layout.setBackground(new RoundRectStrokeDrawable(dp(24), Theme.multAlpha(0xFFFFFFFF, 0.08f)));
                addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 2, 2, 2, 2));

                image = new BackupImageView(context);
                image.setImageResource(R.drawable.large_forge);
                image.setAlpha(isFront ? 1.0f : .45f);
                layout.addView(image, LayoutHelper.createFrame(isFront ? 42 : 64, isFront ? 42 : 64, Gravity.CENTER));

                if (isFront) {
                    image.setTranslationX(dp(-4));

                    progress = new ProgressView(context);
                    progress.setRadius(dp(37));
                    progress.setStrokeWidth(dpf2(4.66f));
                    layout.addView(progress, LayoutHelper.createFrame(90, 90, Gravity.CENTER));

                    counter = new AnimatedTextView(context);
                    counter.getDrawable().setHacks(false, true, true);
                    counter.setTypeface(AndroidUtilities.bold());
                    counter.setTextColor(0xFFFFFFFF);
                    counter.setTextSize(dp(14));
                    counter.setGravity(Gravity.CENTER);
                    counter.setText("0%");
                    layout.addView(counter, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 16, Gravity.TOP | Gravity.FILL_HORIZONTAL, 12, 80, 12, 0));
                }
            }

            public void setChance(float percents, boolean animated) {
                if (counter == null) return;
                counter.setText(Math.round(percents) + "%", animated);
                progress.setProgress(percents / 100.f, animated);
            }
        }
        private static class ProgressView extends View {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final AnimatedFloat animatedProgress = new AnimatedFloat(this::invalidate, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
            private final AnimatedFloat animatedProgressAlpha = new AnimatedFloat(this::invalidate, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
            private float progress;
            private float radius;
            public ProgressView(Context context) {
                super(context);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
            }
            public void setProgress(float p, boolean animated) {
                this.progress = p;
                if (!animated) {
                    animatedProgress.force(this.progress);
                }
                invalidate();
            }
            public void setRadius(float r) {
                this.radius = r;
            }
            public void setStrokeWidth(float sw) {
                paint.setStrokeWidth(sw);
            }
            @Override
            protected void dispatchDraw(@NonNull Canvas canvas) {
                final float progress = animatedProgress.set(this.progress);
                final float alpha = animatedProgressAlpha.set(this.progress > 0);
                final float cx = getWidth() / 2f, cy = getHeight() / 2f;
                final float r = radius;

                AndroidUtilities.rectTmp.set(cx - r, cy - r, cx + r, cy + r);
                paint.setColor(Theme.multAlpha(0xFFFFFFFF, .25f));
                canvas.drawArc(AndroidUtilities.rectTmp, 135, 270, false, paint);

                if (alpha > 0) {
                    paint.setColor(Theme.multAlpha(0xFFFFFFFF, alpha));
                    canvas.drawArc(AndroidUtilities.rectTmp, 135, 270 * progress, false, paint);
                }
            }
        }
        private static class RaysView extends View {

            private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

            private RadialGradient[] gradient = new RadialGradient[2];
            private Matrix gradientMatrix = new Matrix();
            private AnimatedFloat swapGradient = new AnimatedFloat(1f, this, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
            private RadialGradient maskGradient = new RadialGradient(0, 0, 100, new int[] { 0, 0xFFFFFFFF, 0xFFFFFFFF, 0 }, new float[] { 0.15f, 0.35f, 0.65f, 0.88f }, Shader.TileMode.CLAMP);

            private final Path path = new Path();

            public RaysView(Context context) {
                super(context);

                maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            }

            private int leftColor, rightColor;
            public void setColor(int leftColor, int rightColor) {
                if (this.leftColor == leftColor && this.rightColor == rightColor) return;
                gradient[0] = gradient[1];
                gradient[1] = new RadialGradient(0, 0, 100, new int [] {this.leftColor = leftColor, this.rightColor = rightColor}, new float[] {0, 1}, Shader.TileMode.CLAMP);
                swapGradient.force(0);
                invalidate();
            }

            @Override
            protected void onDraw(@NonNull Canvas canvas) {
                final float swapGradient = this.swapGradient.set(1f);
                final float rotation = ((System.currentTimeMillis() % 15_000L) / 15_000.0f) * 360;
                if (getAlpha() > 0) invalidate();

                strokePaint.setStyle(Paint.Style.STROKE);
                strokePaint.setStrokeWidth(dp(2));

                path.rewind();
                final int raysCount = 6;
                final float angleStep = 25;

                final float cx = getWidth() / 2.0f;
                final float cy = getHeight() / 2.0f;
                final float r = Math.min(getWidth(), getHeight()) / 2.0f;

                for (int i = 0; i < raysCount; ++i) {
                    final float angleCenter = 360f / raysCount * i + angleStep / 2.0f + rotation;

                    path.moveTo(cx, cy);
                    path.lineTo(
                        cx + (float) Math.cos((angleCenter - angleStep / 2.0f) / 180f * Math.PI) * r,
                        cy + (float) Math.sin((angleCenter - angleStep / 2.0f) / 180f * Math.PI) * r
                    );
                    path.lineTo(
                        cx + (float) Math.cos((angleCenter + angleStep / 2.0f) / 180f * Math.PI) * r,
                        cy + (float) Math.sin((angleCenter + angleStep / 2.0f) / 180f * Math.PI) * r
                    );
                    path.lineTo(cx, cy);
                }

                canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), 0xFF, Canvas.ALL_SAVE_FLAG);

                for (int i = 0; i < gradient.length; ++i) {
                    if (gradient[i] == null) continue;
                    final float alpha = (float) Math.pow(1.0f - Math.abs(i - swapGradient), 0.5);
                    if (alpha <= 0) continue;

                    gradientMatrix.reset();
                    gradientMatrix.postScale(r / 100, r / 100);
                    gradientMatrix.postTranslate(cx, cy);
                    gradient[i].setLocalMatrix(gradientMatrix);
                    fillPaint.setShader(gradient[i]);
                    fillPaint.setAlpha((int) (0xFF * alpha * 0.3f));
                    strokePaint.setShader(gradient[i]);
                    strokePaint.setAlpha((int) (0xFF * alpha));

                    canvas.drawPath(path, fillPaint);
                    canvas.drawPath(path, strokePaint);
                }

                gradientMatrix.reset();
                gradientMatrix.postScale(r / 100f, r / 100f);
                gradientMatrix.postTranslate(cx, cy);
                maskGradient.setLocalMatrix(gradientMatrix);
                maskPaint.setShader(maskGradient);
                canvas.drawRect(0, 0, getWidth(), getHeight(), maskPaint);
                canvas.restore();
            }
        }
        private static class Cube3D extends FrameLayout {
            public static final int FACE_LEFT = 0;
            public static final int FACE_RIGHT = 1;
            public static final int FACE_DOWN = 2;
            public static final int FACE_UP = 3;
            public static final int FACE_BACK = 4;
            public static final int FACE_FRONT = 5;

            private View[] faces;
            private final Matrix cameraMatrix = new Matrix();
            private final float[] rotationMatrix = new float[16];
            private float vx = 0, vy = 0;
            private final float friction = 0.96f;
            private boolean frictionEnabled = true;

            private final float[][] faceNormals = {
                    {-1, 0, 0, 0}, {1, 0, 0, 0}, {0, 1, 0, 0},
                    {0, -1, 0, 0}, {0, 0, -1, 0}, {0, 0, 1, 0},
            };
            private final float[] transformedNormal = new float[4];
            private final float[] faceDepths = new float[6];
            private final Integer[] drawOrder = {0, 1, 2, 3, 4, 5};

            private final HashSet<Integer> usedFaces = new HashSet<>();
            private final HashMap<Integer, Integer> index2face = new HashMap<>();
            private final HashMap<Integer, RectF> index2Position = new HashMap<>();

            private final float[] faceRotations = new float[6];

            private float pullingT;
            private int pullingIndex = -1;
            private ValueAnimator pulling;

            private AnimSequence sequence;

            public Cube3D(Context context, View[] faces) {
                super(context);
                setClipToOutline(false);
                setClipToPadding(false);
                android.opengl.Matrix.setIdentityM(rotationMatrix, 0);

                this.faces = faces;
                for (int i = 0; i < faces.length; ++i) {
                    addView(faces[i], LayoutHelper.createFrame(108, 108, Gravity.CENTER));
                }
            }

            public int putView(int face, View view) {
                if (face == -1) face = FACE_FRONT;

                AndroidUtilities.removeFromParent(view);
                final int index = getChildCount();
                addView(view, LayoutHelper.createFrame(64, 64, Gravity.CENTER));

                usedFaces.add(face);
                index2face.put(index, face);

                return face;
            }

            public static class AnimSequence {
                private final Cube3D cube;
                private final ArrayList<Cmd> commands = new ArrayList<>();
                private int currentIndex = 0;
                private Runnable onComplete;
                private boolean cancelled = false;

                private int framesRemaining;
                private int totalFrames;
                private float[] startMatrix = new float[16];
                private float[] targetMatrix = new float[16];
                private float startVx, startVy;

                private boolean waitingForPull = false;

                public AnimSequence(Cube3D cube) {
                    this.cube = cube;
                }

                public AnimSequence run(Runnable r) {
                    commands.add(new Cmd(CmdType.RUN, 0, 0, 0, -1, 0, null, r));
                    return this;
                }

                public AnimSequence fling(float x, float y) {
                    commands.add(new Cmd(CmdType.FLING, x, y, 0, -1, 0, null, null));
                    return this;
                }

                public AnimSequence delay(int frames) {
                    commands.add(new Cmd(CmdType.DELAY, 0, 0, frames, -1, 0, null, null));
                    return this;
                }

                public AnimSequence steerTo(int face, int frames) {
                    return steerTo(face, frames, 0);
                }

                public AnimSequence steerTo(int face, int frames, float rotation) {
                    commands.add(new Cmd(CmdType.STEER, 0, 0, frames, face, rotation, null, null));
                    return this;
                }

                public AnimSequence put(View view, int face, int frames) {
                    return put(view, face, frames, 0);
                }

                public AnimSequence put(View view, int face, int frames, float rotation) {
                    commands.add(new Cmd(CmdType.PUT, 0, 0, frames, face, rotation, view, null));
                    return this;
                }

                public AnimSequence friction(boolean enable) {
                    commands.add(new Cmd(CmdType.FRICTION, enable ? 1 : -1, 0, 0, -1, 0, null, null));
                    return this;
                }

                public void start(Runnable onComplete) {
                    this.onComplete = onComplete;
                    this.cancelled = false;
                    this.currentIndex = 0;
                    this.waitingForPull = false;

                    for (Cmd cmd : commands) {
                        if (cmd.face >= 0 && cmd.face < 6 && cmd.rotation != 0) {
                            cube.faceRotations[cmd.face] = cmd.rotation;
                        }
                    }

                    cube.sequence = this;
                    executeNext();
                }

                public void cancel() {
                    cancelled = true;
                    waitingForPull = false;
                    cube.sequence = null;
                }

                void onPullComplete() {
                    if (waitingForPull) {
                        waitingForPull = false;
                        executeNext();
                    }
                }

                private void executeNext() {
                    if (cancelled || currentIndex >= commands.size()) {
                        cube.sequence = null;
                        if (!cancelled && onComplete != null) {
                            onComplete.run();
                        }
                        return;
                    }

                    Cmd cmd = commands.get(currentIndex);
                    currentIndex++;

                    switch (cmd.type) {
                        case RUN:
                            if (cmd.runnable != null) {
                                cmd.runnable.run();
                            }
                            executeNext();
                            break;

                        case FLING:
                            cube.fling(cmd.x, cmd.y);
                            framesRemaining = 1;
                            totalFrames = 1;
                            break;

                        case FRICTION:
                            cube.frictionEnabled = cmd.x > 0;
                            executeNext();
                            break;

                        case DELAY:
                            framesRemaining = cmd.frames;
                            totalFrames = cmd.frames;
                            break;

                        case STEER:
                            System.arraycopy(cube.rotationMatrix, 0, startMatrix, 0, 16);
                            targetMatrix = cube.createFaceMatrix(cmd.face, cmd.rotation);
                            totalFrames = cmd.frames;
                            framesRemaining = cmd.frames;
                            startVx = cube.vx;
                            startVy = cube.vy;
                            break;

                        case PUT:
                            waitingForPull = true;
                            cube.doPull(cmd.view, cmd.face, cmd.frames);
                            break;
                    }
                }

                void tick() {
                    if (cancelled || currentIndex == 0) return;

                    if (waitingForPull) {
                        cube.applyPhysics();
                        return;
                    }

                    Cmd cmd = commands.get(currentIndex - 1);

                    switch (cmd.type) {
                        case FLING:
                        case DELAY:
                            cube.applyPhysics();
                            framesRemaining--;
                            if (framesRemaining <= 0) {
                                executeNext();
                            }
                            break;

                        case STEER:
                            float t = easeOutCubic(1f - (float) framesRemaining / totalFrames);

                            float velDecay = 1f - t;
                            if (Math.abs(startVx * velDecay) > 0.0001f || Math.abs(startVy * velDecay) > 0.0001f) {
                                float[] delta = new float[16];
                                cube.axisAngleToMatrix(1, 0, 0, startVx * velDecay * cube.friction, delta);
                                cube.multiplyMatrix(delta, startMatrix, startMatrix);
                                cube.axisAngleToMatrix(0, 1, 0, startVy * velDecay * cube.friction, delta);
                                cube.multiplyMatrix(delta, startMatrix, startMatrix);
                            }

                            cube.lerpMatrix(startMatrix, targetMatrix, t, cube.rotationMatrix);

                            framesRemaining--;
                            if (framesRemaining <= 0) {
                                System.arraycopy(targetMatrix, 0, cube.rotationMatrix, 0, 16);
                                cube.vx = 0;
                                cube.vy = 0;
                                executeNext();
                            }
                            break;
                    }
                }

                private float easeOutCubic(float t) {
                    return 1f - (float) Math.pow(1 - t, 3);
                }

                private enum CmdType { RUN, FLING, DELAY, STEER, PUT, FRICTION }

                private static class Cmd {
                    final CmdType type;
                    final float x, y;
                    final int frames;
                    final int face;
                    final float rotation;
                    final View view;
                    final Runnable runnable;

                    Cmd(CmdType type, float x, float y, int frames, int face, float rotation, View view, Runnable runnable) {
                        this.type = type;
                        this.x = x;
                        this.y = y;
                        this.frames = frames;
                        this.face = face;
                        this.rotation = rotation;
                        this.view = view;
                        this.runnable = runnable;
                    }
                }
            }

            public void fling(float forceX, float forceY) {
                vx += forceY * 0.01f;
                vy += forceX * 0.01f;
            }

            public void reset() {
                if (sequence != null) {
                    sequence.cancel();
                    sequence = null;
                }
                if (pulling != null) {
                    pulling.cancel();
                    pulling = null;
                }
                pullingIndex = -1;
                pullingT = 0;

                usedFaces.clear();
                index2face.clear();
                index2Position.clear();

                // Reset face rotations
                for (int i = 0; i < 6; i++) {
                    faceRotations[i] = 0;
                }

                removeAllViews();
                for (int i = 0; i < faces.length; ++i) {
                    faces[i].setAlpha(1.0f);
                    faces[i].setVisibility(View.VISIBLE);
                    addView(faces[i], LayoutHelper.createFrame(108, 108, Gravity.CENTER));
                }

                android.opengl.Matrix.setIdentityM(rotationMatrix, 0);
                vx = vy = 0;
                frictionEnabled = true;
            }

            public int getClosestFace() {
                int closestFace = -1;
                float closestFaceDepth = Float.NEGATIVE_INFINITY;
                for (int i = 0; i < 6; i++) {
                    if (usedFaces.contains(i)) continue;
                    android.opengl.Matrix.multiplyMV(transformedNormal, 0, rotationMatrix, 0, faceNormals[i], 0);
                    float depth = transformedNormal[2];
                    if (depth > closestFaceDepth) {
                        closestFace = i;
                        closestFaceDepth = depth;
                    }
                }
                return closestFace;
            }

            private void doPull(View view, int face, int durationFrames) {
                if (pulling != null) {
                    pulling.cancel();
                    pulling = null;
                }

                RectF pos = new RectF();
                pos.left = view.getX() - getX();
                pos.top = view.getY() - getY();
                pos.right = pos.left + view.getWidth();
                pos.bottom = pos.top + view.getHeight();

                AndroidUtilities.removeFromParent(view);
                int index = getChildCount();
                addView(view, LayoutHelper.createFrame(64, 64, Gravity.CENTER));

                usedFaces.add(face);
                index2face.put(index, face);
                index2Position.put(index, pos);

                pullingIndex = index;
                pullingT = 0.0f;

                long durationMs = durationFrames * 16L;

                pulling = ValueAnimator.ofFloat(0f, 1f);
                pulling.addUpdateListener(a -> {
                    pullingT = (float) a.getAnimatedValue();
                    if (pullingT >= 0.8f && sequence != null && sequence.waitingForPull) {
                        sequence.onPullComplete();
                    }
                    invalidate();
                });
                pulling.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        pullingT = 1.0f;
                        pullingIndex = -1;
                        if (sequence != null && sequence.waitingForPull) {
                            sequence.onPullComplete();
                        }
                        pulling = null;
                    }
                });
                pulling.setDuration(durationMs);
                pulling.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                pulling.start();
            }

            public void pullFace(SelectGiftView view, float force, long delay, Runnable whenDone) {
                if (pulling != null) {
                    pulling.end();
                    pulling = null;
                }

                RectF pos = new RectF();
                pos.left = view.getX() - getX();
                pos.top = view.getY() - getY();
                pos.right = pos.left + view.getWidth();
                pos.bottom = pos.top + view.getHeight();

                float fx = pos.centerX() - (getWidth() / 2.0f);
                float fy = pos.centerY() - (getHeight() / 2.0f);
                float l = (float) Math.sqrt(fx * fx + fy * fy);
                fx /= l; fy /= l;
                fx *= force;
                fy *= force;
                final float flingX = -fx, flingY = fy;

                AndroidUtilities.removeFromParent(view);
                int index = getChildCount();
                addView(view, LayoutHelper.createFrame(64, 64, Gravity.CENTER));
                int face = getClosestFace();
                if (face == -1) face = FACE_FRONT;
                usedFaces.add(face);
                index2face.put(index, face);
                index2Position.put(index, pos);

                pullingIndex = index;
                pullingT = 0.0f;

                final boolean[] didDone = new boolean[1];
                pulling = ValueAnimator.ofFloat(0f, 1f);
                pulling.addUpdateListener(a -> {
                    pullingT = (float) a.getAnimatedValue();
                });
                pulling.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        pullingT = 1.0f;
                        pullingIndex = -1;
                        fling(flingX, flingY);
                        if (!didDone[0]) {
                            didDone[0] = true;
                            AndroidUtilities.runOnUIThread(whenDone, delay);
                        }
                    }
                });
                pulling.setDuration(520);
                pulling.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                pulling.start();
            }

            private float[] createFaceMatrix(int face, float rotation) {
                float[] m = new float[16];
                android.opengl.Matrix.setIdentityM(m, 0);
                if (rotation != 0) {
                    android.opengl.Matrix.rotateM(m, 0, -rotation, 0, 0, 1);
                }
                switch (face) {
                    case FACE_FRONT: break;
                    case FACE_BACK: android.opengl.Matrix.rotateM(m, 0, 180, 0, 1, 0); break;
                    case FACE_LEFT: android.opengl.Matrix.rotateM(m, 0, 90, 0, 1, 0); break;
                    case FACE_RIGHT: android.opengl.Matrix.rotateM(m, 0, -90, 0, 1, 0); break;
                    case FACE_UP: android.opengl.Matrix.rotateM(m, 0, -90, 1, 0, 0); break;
                    case FACE_DOWN: android.opengl.Matrix.rotateM(m, 0, 90, 1, 0, 0); break;
                }
                return m;
            }

            private void axisAngleToMatrix(float ax, float ay, float az, float angle, float[] m) {
                float c = (float) Math.cos(angle);
                float s = (float) Math.sin(angle);
                float t = 1 - c;

                m[0] = t*ax*ax + c;      m[4] = t*ax*ay - s*az;  m[8]  = t*ax*az + s*ay;  m[12] = 0;
                m[1] = t*ax*ay + s*az;   m[5] = t*ay*ay + c;     m[9]  = t*ay*az - s*ax;  m[13] = 0;
                m[2] = t*ax*az - s*ay;   m[6] = t*ay*az + s*ax;  m[10] = t*az*az + c;     m[14] = 0;
                m[3] = 0;                m[7] = 0;               m[11] = 0;               m[15] = 1;
            }

            private void multiplyMatrix(float[] a, float[] b, float[] result) {
                float[] temp = new float[16];
                android.opengl.Matrix.multiplyMM(temp, 0, a, 0, b, 0);
                System.arraycopy(temp, 0, result, 0, 16);
            }

            private void lerpMatrix(float[] a, float[] b, float t, float[] out) {
                for (int i = 0; i < 16; i++) {
                    out[i] = a[i] + (b[i] - a[i]) * t;
                }
                orthonormalize(out);
            }

            private void orthonormalize(float[] m) {
                float[] x = {m[0], m[1], m[2]};
                float[] y = {m[4], m[5], m[6]};
                float[] z = new float[3];

                normalize(x);
                cross(x, y, z);
                normalize(z);
                cross(z, x, y);

                m[0] = x[0]; m[1] = x[1]; m[2] = x[2];
                m[4] = y[0]; m[5] = y[1]; m[6] = y[2];
                m[8] = z[0]; m[9] = z[1]; m[10] = z[2];
            }

            private void normalize(float[] v) {
                float l = (float) Math.sqrt(v[0]*v[0] + v[1]*v[1] + v[2]*v[2]);
                if (l > 0) { v[0] /= l; v[1] /= l; v[2] /= l; }
            }

            private void cross(float[] a, float[] b, float[] out) {
                out[0] = a[1]*b[2] - a[2]*b[1];
                out[1] = a[2]*b[0] - a[0]*b[2];
                out[2] = a[0]*b[1] - a[1]*b[0];
            }

            private void getFaceBasis(int face, float[] center, float[] right, float[] up) {
                System.arraycopy(faceNormals[face], 0, center, 0, 4);
                switch (face) {
                    case FACE_FRONT:  right[0]= 1; right[1]= 0; right[2]= 0; up[0]= 0; up[1]=-1; up[2]= 0; break;
                    case FACE_BACK:   right[0]=-1; right[1]= 0; right[2]= 0; up[0]= 0; up[1]=-1; up[2]= 0; break;
                    case FACE_LEFT:   right[0]= 0; right[1]= 0; right[2]= 1; up[0]= 0; up[1]=-1; up[2]= 0; break;
                    case FACE_RIGHT:  right[0]= 0; right[1]= 0; right[2]=-1; up[0]= 0; up[1]=-1; up[2]= 0; break;
                    case FACE_UP:     right[0]= 1; right[1]= 0; right[2]= 0; up[0]= 0; up[1]= 0; up[2]=-1; break;
                    case FACE_DOWN:   right[0]= 1; right[1]= 0; right[2]= 0; up[0]= 0; up[1]= 0; up[2]= 1; break;
                }
                right[3] = 0;
                up[3] = 0;
            }

            private void applyPhysics() {
                if (Math.abs(vx) > 0.0001f || Math.abs(vy) > 0.0001f) {
                    float[] delta = new float[16];
                    axisAngleToMatrix(1, 0, 0, vx, delta);
                    multiplyMatrix(delta, rotationMatrix, rotationMatrix);
                    axisAngleToMatrix(0, 1, 0, vy, delta);
                    multiplyMatrix(delta, rotationMatrix, rotationMatrix);
                    if (frictionEnabled) {
                        vx *= friction;
                        vy *= friction;
                    }
                }
            }

            private final Runnable updateRunnable = () -> update();

            @Override
            protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                AndroidUtilities.runOnUIThread(updateRunnable, 16);
            }

            @Override
            protected void onDetachedFromWindow() {
                super.onDetachedFromWindow();
                AndroidUtilities.cancelRunOnUIThread(updateRunnable);
            }

            private void update() {
                boolean updated = false;

                if (sequence != null) {
                    sequence.tick();
                    updated = true;
                } else if (Math.abs(vx) > 0.0001f || Math.abs(vy) > 0.0001f) {
                    applyPhysics();
                    updated = true;
                }

                if (pulling != null) {
                    updated = true;
                }

                if (updated) {
                    for (int i = 0; i < 6; i++) {
                        android.opengl.Matrix.multiplyMV(transformedNormal, 0, rotationMatrix, 0, faceNormals[i], 0);
                        faceDepths[i] = transformedNormal[2];
                    }
                    Arrays.sort(drawOrder, (a, b) -> Float.compare(faceDepths[a], faceDepths[b]));
                    invalidate();
                }

                if (isAttachedToWindow()) {
                    AndroidUtilities.runOnUIThread(updateRunnable, 16);
                }
            }

            @Override
            protected int getChildDrawingOrder(int childCount, int drawingPosition) {
                if (drawingPosition < 6 && drawingPosition < drawOrder.length) {
                    return drawOrder[drawingPosition];
                }
                return drawingPosition;
            }

            @Override
            protected boolean drawChild(@NonNull Canvas canvas, View child, long drawingTime) {
                boolean pulled = false;
                boolean isPulling = false;
                RectF position = null;
                int faceIndex = indexOfChild(child);

                if (faceIndex >= 6) {
                    pulled = true;
                    isPulling = pullingIndex == faceIndex;
                    position = index2Position.get(faceIndex);
                    Integer face = index2face.get(faceIndex);
                    if (face != null) {
                        faceIndex = face;
                    }

                    if (child instanceof SelectGiftView) {
                        ((SelectGiftView) child).setHideButtons(isPulling ? pullingT : 1.0f);
                        if (!isPulling || pullingT >= 1) {
                            faces[faceIndex].setVisibility(View.GONE);
                        }
                    }
                }

                android.opengl.Matrix.multiplyMV(transformedNormal, 0, rotationMatrix, 0, faceNormals[faceIndex], 0);

                if (transformedNormal[2] < 0.001f) {
                    return false;
                }
                child.setAlpha(Math.min(1f, transformedNormal[2] / 0.3f));

                float childHalfSize = child.getWidth() / 2f;
                float pad = pulled && child instanceof SelectGiftView ? dp(-6) + (isPulling ? pullingT : 1.0f) * dp(2) : 0;
                float halfSize = dp(108) / 2f;
                float cx = getWidth() / 2f;
                float cy = getHeight() / 2f;

                float[] faceCenter = new float[4];
                float[] faceRight = new float[4];
                float[] faceUp = new float[4];

                getFaceBasis(faceIndex, faceCenter, faceRight, faceUp);

                float rotation = faceRotations[faceIndex];
                if (rotation != 0) {
                    float rad = (float) Math.toRadians(rotation);
                    float cos = (float) Math.cos(rad);
                    float sin = (float) Math.sin(rad);
                    float newRightX = faceRight[0] * cos + faceUp[0] * sin;
                    float newRightY = faceRight[1] * cos + faceUp[1] * sin;
                    float newRightZ = faceRight[2] * cos + faceUp[2] * sin;
                    float newUpX = -faceRight[0] * sin + faceUp[0] * cos;
                    float newUpY = -faceRight[1] * sin + faceUp[1] * cos;
                    float newUpZ = -faceRight[2] * sin + faceUp[2] * cos;
                    faceRight[0] = newRightX; faceRight[1] = newRightY; faceRight[2] = newRightZ;
                    faceUp[0] = newUpX; faceUp[1] = newUpY; faceUp[2] = newUpZ;
                }

                float[] tc = new float[4], tr = new float[4], tu = new float[4];
                android.opengl.Matrix.multiplyMV(tc, 0, rotationMatrix, 0, faceCenter, 0);
                android.opengl.Matrix.multiplyMV(tr, 0, rotationMatrix, 0, faceRight, 0);
                android.opengl.Matrix.multiplyMV(tu, 0, rotationMatrix, 0, faceUp, 0);

                float cameraDistance = 64f * halfSize;

                float[][] corners3D = new float[4][3];
                for (int i = 0; i < 4; i++) {
                    float rx = (i == 1 || i == 2) ? 1 : -1;
                    float uy = (i == 0 || i == 1) ? 1 : -1;
                    corners3D[i][0] = (tc[0] + tr[0] * rx + tu[0] * uy) * halfSize;
                    corners3D[i][1] = (tc[1] + tr[1] * rx + tu[1] * uy) * halfSize;
                    corners3D[i][2] = (tc[2] + tr[2] * rx + tu[2] * uy) * halfSize;
                }

                float[] dst = new float[8];
                for (int i = 0; i < 4; i++) {
                    float z = corners3D[i][2];
                    float scale = cameraDistance / (cameraDistance - z);
                    dst[i * 2]     = cx + corners3D[i][0] * scale;
                    dst[i * 2 + 1] = cy + corners3D[i][1] * scale;
                }

                float[] src = new float[] {
                        cx - childHalfSize - pad, cy - childHalfSize - pad,
                        cx + childHalfSize + pad, cy - childHalfSize - pad,
                        cx + childHalfSize + pad, cy + childHalfSize + pad,
                        cx - childHalfSize - pad, cy + childHalfSize + pad
                };

                if (isPulling && position != null) {
                    AndroidUtilities.lerp(new float[] {
                            position.left, position.top,
                            position.right, position.top,
                            position.right, position.bottom,
                            position.left, position.bottom
                    }, dst, pullingT, dst);
                }

                cameraMatrix.reset();
                cameraMatrix.setPolyToPoly(src, 0, dst, 0, 4);

                canvas.save();
                canvas.concat(cameraMatrix);
                boolean result = super.drawChild(canvas, child, drawingTime);
                canvas.restore();

                return result;
            }
        }
        private static class AttributeView extends FrameLayout {

            private final BackupImageView imageView;
            private final ProgressView progressView;
            private final AnimatedTextView textView;

            public TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop;
            public TLGen_StarGiftAttribute_starGiftAttributePattern pattern;
            public float progress;

            public AttributeView(Context context) {
                super(context);

                imageView = new BackupImageView(context);
                imageView.setRoundRadius(dp(13));
                addView(imageView, LayoutHelper.createFrame(26, 26, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 11.33f, 0, 0));

                progressView = new ProgressView(context);
                progressView.setRadius(dp(18));
                progressView.setStrokeWidth(dp(3));
                addView(progressView, LayoutHelper.createFrame(48, 48, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0.66f, 0, 0));

                textView = new AnimatedTextView(context);
                textView.setTypeface(AndroidUtilities.bold());
                textView.setGravity(Gravity.CENTER);
                textView.setTextSize(dp(12));
                textView.setTextColor(0xFFFFFFFF);
                addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 14, Gravity.TOP, 0, 39, 0, 0));

                setProgress(0, false);

                ScaleStateListAnimator.apply(this);
            }

            public void setBackdrop(TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop) {
                this.backdrop = backdrop;
                this.pattern = null;

                imageView.setScaleX(1.0f);
                imageView.setScaleY(1.0f);
                if (backdrop != null) {
                    imageView.setAlpha(1f);
                    final OvalShape ovalShape = new OvalShape();
                    ovalShape.resize(dp(26), dp(26));
                    final ShapeDrawable defaultDrawable = new ShapeDrawable(ovalShape);
                    defaultDrawable.setIntrinsicWidth(dp(26));
                    defaultDrawable.setIntrinsicHeight(dp(26));
                    defaultDrawable.getPaint().setShader(
                        new RadialGradient(dp(13), dp(13), dp(13), new int[] {
                            backdrop.center_color | 0xFF000000,
                            backdrop.edge_color | 0xFF000000
                        }, new float[] { 0, 1 }, Shader.TileMode.CLAMP)
                    );
                    imageView.setImageDrawable(defaultDrawable);
                } else {
                    imageView.setAlpha(1f);
                    imageView.setImageDrawable(Theme.createCircleDrawable(dp(26), Theme.multAlpha(0xFFFFFFFF, 0.25f)));
                }
            }

            public void setIcon(TLGen_StarGiftAttribute_starGiftAttributePattern pattern) {
                this.backdrop = null;
                this.pattern = pattern;

                if (pattern == null) {
                    imageView.setAlpha(0.25f);
                    imageView.setScaleX(0.75f);
                    imageView.setScaleY(0.75f);
                    imageView.setTranslationY(0);
                    imageView.setAnimatedEmojiDrawable(null);
                    imageView.setImageResource(R.drawable.mini_roll);
                } else {
                    imageView.setAlpha(1.0f);
                    imageView.setScaleX(0.95f);
                    imageView.setScaleY(0.95f);
                    imageView.setTranslationY(dp(2));
                    final AnimatedEmojiDrawable drawable = AnimatedEmojiDrawable.make(UserConfig.selectedAccount, AnimatedEmojiDrawable.CACHE_TYPE_ALERT_EMOJI_STATUS, pattern.document);
                    drawable.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
                    imageView.setAnimatedEmojiDrawable(drawable);
                }
            }

            public void setProgress(float p, boolean animated) {
                this.progress = p;
                this.progressView.setProgress(p, animated);
                textView.setText(Math.round(p * 100) + "%", animated);
            }
        }
        private static class SwitchGradientDrawable extends Drawable {
            public static final int TYPE_LINEAR = 0;
            public static final int TYPE_RADIAL = 1;

            private final int type;
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private Shader[] gradient = new Shader[2];
            private Matrix gradientMatrix = new Matrix();
            private AnimatedFloat swapGradient = new AnimatedFloat(1f, this::invalidateSelf, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
            private final RectF rect = new RectF();
            private Drawable icon;

            private float r = 0;

            public SwitchGradientDrawable(int type) {
                this.type = type;
            }
            private int color1, color2;
            public void setColors(int color1, int color2) {
                if (this.color1 == color1 && this.color2 == color2) return;
                gradient[0] = gradient[1];
                if (type == TYPE_LINEAR) {
                    gradient[1] = new LinearGradient(0, 0, 100, 0, new int [] {this.color1 = color1, this.color2 = color2}, new float[] {0, 1}, Shader.TileMode.CLAMP);
                } else {
                    gradient[1] = new RadialGradient(0, 0, dp(340), new int[] {this.color1 = color1, this.color2 = color2}, new float[] {0, 1}, Shader.TileMode.CLAMP);
                }
                swapGradient.force(0);
                invalidateSelf();
            }
            public void setIcon(Drawable icon) {
                this.icon = icon;
            }

            public void setRoundRadius(float r) {
                this.r = r;
            }

            @Override
            public void draw(@NonNull Canvas canvas) {
                rect.set(getBounds());
                rect.right = rect.left + rect.width();
                final float swapGradient = this.swapGradient.set(1f);
                for (int i = 0; i < gradient.length; ++i) {
                    if (gradient[i] == null) continue;
                    final float alpha = (float) Math.pow(1.0f - Math.abs(i - swapGradient), 0.25);
                    if (alpha <= 0) continue;

                    gradientMatrix.reset();
                    if (type == TYPE_RADIAL) {
                        gradientMatrix.postTranslate(rect.centerX(), dp(145));
                    } else {
                        gradientMatrix.postScale(getBounds().width() / 100f, 1f);
                    }
                    gradient[i].setLocalMatrix(gradientMatrix);
                    paint.setShader(gradient[i]);
                    paint.setAlpha((int) (0xFF * alpha));
                    canvas.drawRoundRect(rect, r, r, paint);
                }

                if (icon != null) {
                    canvas.save();
                    canvas.translate(rect.centerX(), dp(145));
                    StarGiftPatterns.drawPattern(
                        canvas,
                        StarGiftPatterns.TYPE_DEFAULT,
                        icon,
                        rect.width(), dp(145 * 2),
                        2.0f,
                        1.0f
                    );
                    canvas.restore();
                }
            }

            @Override
            public void setAlpha(int alpha) {}
            @Override
            public void setColorFilter(@Nullable ColorFilter colorFilter) {}
            @Override
            public int getOpacity() {
                return PixelFormat.TRANSPARENT;
            }
        }
        private static class ButtonBackground extends Drawable {
            private final Paint paintStrokeTop = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint paintStrokeBottom = new Paint(Paint.ANTI_ALIAS_FLAG);

            private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private LinearGradient[] gradient = new LinearGradient[2];
            private Matrix gradientMatrix = new Matrix();
            private AnimatedFloat swapGradient = new AnimatedFloat(1f, this::invalidateSelf, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
            private final Path clipPath = new Path();

            private StarsReactionsSheet.Particles particles = new StarsReactionsSheet.Particles(StarsReactionsSheet.Particles.TYPE_RADIAL, 45);

            public ButtonBackground() {
                paintStrokeTop.setStyle(Paint.Style.STROKE);
                paintStrokeTop.setColor(0x06FFFFFF);
                paintStrokeTop.setStrokeWidth(dpf2(1));
                paintStrokeBottom.setStyle(Paint.Style.STROKE);
                paintStrokeBottom.setColor(0x11FFFFFF);
                paintStrokeBottom.setStrokeWidth(dpf2(2 / 3f));
            }
            private int leftColor, rightColor;
            public void setColor(int leftColor, int rightColor) {
                if (this.leftColor == leftColor && this.rightColor == rightColor) return;
                gradient[0] = gradient[1];
                gradient[1] = new LinearGradient(0, 0, 100, 0, new int [] {this.leftColor = leftColor, this.rightColor = rightColor}, new float[] {0, 1}, Shader.TileMode.CLAMP);
                swapGradient.force(0);
                invalidateSelf();
            }
            @Override
            public void draw(@NonNull Canvas canvas) {
                AndroidUtilities.rectTmp.set(getBounds());
                final float r = dp(24);

                final float swapGradient = this.swapGradient.set(1f);
                for (int i = 0; i < gradient.length; ++i) {
                    if (gradient[i] == null) continue;
                    final float alpha = (float) Math.pow(1.0f - Math.abs(i - swapGradient), 0.5);
                    if (alpha <= 0) continue;

                    gradientMatrix.reset();
                    gradientMatrix.postScale(AndroidUtilities.rectTmp.width() / 100, 1f);
                    gradient[i].setLocalMatrix(gradientMatrix);
                    backgroundPaint.setShader(gradient[i]);
                    backgroundPaint.setAlpha((int) (0xFF * alpha));
                    canvas.drawRoundRect(AndroidUtilities.rectTmp, r, r, backgroundPaint);
                }

                clipPath.rewind();
                clipPath.addRoundRect(AndroidUtilities.rectTmp, r, r, Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clipPath);
                particles.setBounds(AndroidUtilities.rectTmp);
                particles.setSpeed(30f);
                particles.process();
                particles.draw(canvas, Theme.multAlpha(0xFFFFFFFF, 0.60f));
                invalidateSelf();
                canvas.restore();

                AndroidUtilities.drawStroke(canvas, AndroidUtilities.rectTmp, r);
            }
            @Override
            public void setAlpha(int alpha) {}
            @Override
            public void setColorFilter(@Nullable ColorFilter colorFilter) {}
            @Override
            public int getOpacity() {
                return PixelFormat.TRANSPARENT;
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                heightMeasureSpec
            );
        }
    }

    public static final class RoundRectStrokeDrawable extends Drawable {
        private float radius;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public RoundRectStrokeDrawable(float r, int color) {
            radius = r;
            paint.setColor(color);
        }

        public void setColor(int color) {
            paint.setColor(color);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            AndroidUtilities.rectTmp.set(getBounds());
            canvas.drawRoundRect(AndroidUtilities.rectTmp, radius, radius, paint);
            AndroidUtilities.drawStroke(canvas, AndroidUtilities.rectTmp, radius);
        }

        @Override
        public void setAlpha(int alpha) {

        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {

        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSPARENT;
        }
    }
}

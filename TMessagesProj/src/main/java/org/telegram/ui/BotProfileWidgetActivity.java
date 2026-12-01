package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenuItem;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.BotProfileWidgetPage;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ChatAvatarContainer;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.blur3.utils.Blur3Utils;
import org.telegram.ui.bots.BotWebViewAttachedSheet;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.twidget.WidgetProfileDebug;
import org.telegram.utils.twidget.WidgetSandboxSession;

import java.util.List;

/**
 * A bot's profile page (widget-sandbox docs/integration.md, "The bot's profile page"; docs/sdk-v1.md §2.19, §5.15): the
 * bot's widget full screen ({@link BotProfileWidgetPage}) under the simple glass header (back, a glass pill with the
 * name and the username, the menu), shown instead of ProfileActivity while the server sets bot_profile_widget. "View
 * Info" opens the profile itself.
 *
 * <p>Opened from the bot's chat header it grows out of it: the chat's title pill becomes the page's (it narrows to the
 * centre, the chat's avatar and status give way to the username, the name moves along), and the page opens out of the
 * pill to the whole screen; closing runs it back into the chat's header. The page waits for the widget's first loaded
 * frame (up to {@link #LOAD_WAIT_MS}) so that it never opens blank.
 */
public class BotProfileWidgetActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int MENU_INFO = 1, MENU_CHAT = 2, MENU_SEARCH = 3, MENU_MUTE = 4, MENU_UNMUTE = 5, MENU_SHARE = 6,
            MENU_STOP = 7, MENU_RESTART = 8, MENU_PRIVACY = 9, MENU_REPORT = 10;
    private static final long OPEN_MS = 260, CLOSE_MS = 220, LOAD_WAIT_MS = 250;
    /**
     * A decelerate that keeps more of its way for the second half (72% at the middle, not 80%) and arrives still moving
     * a little: no long crawl into place at the end.
     */
    private static final CubicBezierInterpolator EMPHASIZED = new CubicBezierInterpolator(0.2, 0.1, 0.35, 0.9);

    private final long userId;
    private TLRPC.UserFull userFull;
    private RootLayout root;
    private BotProfileWidgetPage page;
    private TitlePill pill;
    private SimpleActionBarMenuItem menuItem;
    private boolean closingToProfile;

    /** The page that shows `userId`'s widget, or null when the bot has none (as far as the client knows): a ProfileActivity then. */
    public static BotProfileWidgetActivity of(int account, long userId) {
        TLRPC.User user = MessagesController.getInstance(account).getUser(userId);
        if (user == null || !user.bot || WidgetSandboxSession.disabledByConfig()) return null;
        TLRPC.UserFull full = MessagesController.getInstance(account).getUserFull(userId);
        if (WidgetProfileDebug.override(userId) == null && (full == null || full.bot_profile_widget == null)) return null;
        Bundle args = new Bundle();
        args.putLong("user_id", userId);
        return new BotProfileWidgetActivity(args);
    }

    /** `of`, else the profile: what an entry point presents for `userId`. */
    public static BaseFragment profileOf(int account, long userId) {
        BotProfileWidgetActivity page = of(account, userId);
        return page != null ? page : ProfileActivity.of(userId);
    }

    public BotProfileWidgetActivity(Bundle args) {
        super(args);
        userId = args.getLong("user_id");
        // The page draws its own background: the bot's chat shows around it while it opens out of the header.
        hasOwnBackground = true;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    /** Edge to edge: the bot's design goes under the status bar and the navigation bar, which get no band of their own. */
    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return false;
    }



    @Override
    public boolean onFragmentCreate() {
        TLRPC.User user = getMessagesController().getUser(userId);
        if (user == null) return false;
        userFull = getMessagesController().getUserFull(userId);
        if (userFull == null) getMessagesController().loadFullUser(user, classGuid, true);
        getNotificationCenter().addObserver(this, NotificationCenter.userInfoDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().addObserver(this, NotificationCenter.dialogsNeedReload);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.userInfoDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
        if (page != null) page.release();
        super.onFragmentDestroy();
    }

    private TL_bots.TL_botProfileWidget widget() {
        TL_bots.TL_botProfileWidget debug = WidgetProfileDebug.override(userId);
        if (debug != null) return debug;
        return userFull != null ? userFull.bot_profile_widget : null;
    }

    @Override
    public View createView(Context context) {
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                onMenu(id);
            }
        });
        menuItem = simpleActionBar.createMenu().addItem(0, R.drawable.ic_ab_other);
        menuItem.setContentDescription(LocaleController.getString(R.string.AccDescrMoreOptions));
        menuItem.addSubItem(MENU_INFO, R.drawable.msg_info, LocaleController.getString(R.string.BotProfileViewInfo));
        menuItem.addSubItem(MENU_CHAT, R.drawable.msg_discussion, LocaleController.getString(R.string.BotProfileOpenChat));
        menuItem.addSubItem(MENU_SEARCH, R.drawable.msg_search, LocaleController.getString(R.string.Search));
        menuItem.addSubItem(MENU_MUTE, R.drawable.msg_mute, LocaleController.getString(R.string.Mute));
        menuItem.addSubItem(MENU_UNMUTE, R.drawable.msg_unmute, LocaleController.getString(R.string.Unmute));
        menuItem.addSubItem(MENU_SHARE, R.drawable.msg_share, LocaleController.getString(R.string.BotShare));
        menuItem.addSubItem(MENU_STOP, R.drawable.msg_block2, LocaleController.getString(R.string.BotProfileStopBot));
        menuItem.addSubItem(MENU_RESTART, R.drawable.msg_retry, LocaleController.getString(R.string.BotRestart));
        menuItem.addSubItem(MENU_PRIVACY, R.drawable.menu_privacy_policy, LocaleController.getString(R.string.BotPrivacyPolicy));
        menuItem.addSubItem(MENU_REPORT, R.drawable.msg_report, LocaleController.getString(R.string.ReportBot));
        updateMenu();

        root = new RootLayout(context);
        page = new BotProfileWidgetPage(context, currentAccount, userId, getResourceProvider(), pageDelegate());
        // Without its own navigation bar the screen gets the window's insets itself (as ProfileActivity).
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars = AndroidUtilities.getDefaultWindowInsets(insets, false);
            page.setInsets(bars.left, bars.top, bars.right, bars.bottom);
            return androidx.core.view.WindowInsetsCompat.CONSUMED;
        });
        root.addView(page, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        fragmentView = root;

        BaseFragmentSimpleGlass glass = getBaseSimpleGlass();
        glass.setViews(root, simpleActionBar, getResourceProvider());
        glass.setCapture((canvas, position) -> {
            if (transitionFrom == null) {
                Blur3Utils.captureRelativeParent(page, canvas, position, page, root);
                return;
            }
            // While it opens or closes the glass sees the page only where it is, fading with it: the chat's pill
            // has its plain glass at both ends.
            pageRect(captureRect);
            canvas.save();
            canvas.clipRect(captureRect);
            Blur3Utils.captureRelativeParent(page, canvas, position, page, root, (int) (255 * pageAlpha()));
            canvas.restore();
        });
        // The page is the bot's own design: no fade of the header over it, the glass pills only.
        simpleActionBar.setBackground(null);

        pill = new TitlePill(context, glass);
        root.addView(pill, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        pill.glass.setColorProvider(BlurredBackgroundProviderImpl.simpleActionBar(getResourceProvider())).setPadding(dp(6));
        pill.updateTexts();

        updateWidget();
        return fragmentView;
    }

    private void updateWidget() {
        TL_bots.TL_botProfileWidget widget = widget();
        if (page == null) return;
        if (widget == null) {
            // The bot took its widget away (a block, "Delete and stop"): the profile in its place.
            if (userFull != null && !closingToProfile && !finishing) {
                closingToProfile = true;
                Bundle args = new Bundle();
                args.putLong("user_id", userId);
                presentFragment(new ProfileActivity(args), true);
            }
            return;
        }
        page.setWidget(widget);
        page.updateState();
    }

    private void updateMenu() {
        if (menuItem == null) return;
        boolean muted = getMessagesController().isDialogMuted(userId, 0);
        boolean blocked = isBlocked();
        setShown(MENU_MUTE, !muted);
        setShown(MENU_UNMUTE, muted);
        setShown(MENU_STOP, !blocked);
        setShown(MENU_RESTART, blocked);
    }

    private void setShown(int id, boolean shown) {
        if (shown) menuItem.showSubItem(id);
        else menuItem.hideSubItem(id);
    }

    private boolean isBlocked() {
        return getMessagesController().blockePeers.indexOfKey(userId) >= 0 || userFull != null && userFull.blocked;
    }

    private void onMenu(int id) {
        TLRPC.User user = getMessagesController().getUser(userId);
        if (id == -1) {
            finishFragment();
        } else if (id == MENU_INFO) {
            Bundle args = new Bundle();
            args.putLong("user_id", userId);
            presentFragment(new ProfileActivity(args));
        } else if (id == MENU_CHAT || id == MENU_SEARCH) {
            openChat(id == MENU_SEARCH);
        } else if (id == MENU_MUTE || id == MENU_UNMUTE) {
            boolean mute = id == MENU_MUTE;
            getNotificationsController().muteDialog(userId, 0, mute);
            BulletinFactory.createMuteBulletin(this, mute, getResourceProvider()).show();
            updateMenu();
        } else if (id == MENU_SHARE) {
            share(user);
        } else if (id == MENU_STOP && user != null) {
            AlertsCreator.createClearOrDeleteDialogAlert(this, false, null, user, false, true, false, true, param -> {
                removePreviousChat();
                finishFragment();
                getNotificationCenter().postNotificationName(NotificationCenter.needDeleteDialog, userId, user, null, param);
            });
        } else if (id == MENU_RESTART) {
            start();
        } else if (id == MENU_PRIVACY) {
            BotWebViewAttachedSheet.openPrivacy(currentAccount, userId);
        } else if (id == MENU_REPORT) {
            ReportBottomSheet.openChat(currentAccount, getContext(), BulletinFactory.of(this), userId);
        }
    }

    private void share(TLRPC.User user) {
        String username = user == null ? null : UserObject.getPublicUsername(user);
        if (TextUtils.isEmpty(username)) return;
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT, "https://" + getMessagesController().linkPrefix + "/" + username);
            startActivityForResult(Intent.createChooser(intent, LocaleController.getString(R.string.BotShare)), 500);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** The bot's chat under this page, when the page was opened from it. */
    private ChatActivity previousChat() {
        if (getParentLayout() == null) return null;
        List<BaseFragment> stack = getParentLayout().getFragmentStack();
        int index = stack == null ? -1 : stack.indexOf(this);
        BaseFragment previous = index > 0 ? stack.get(index - 1) : null;
        return previous instanceof ChatActivity && ((ChatActivity) previous).getDialogId() == userId ? (ChatActivity) previous : null;
    }

    private void removePreviousChat() {
        ChatActivity chat = previousChat();
        if (chat != null) chat.removeSelfFromStack();
    }

    private void openChat(boolean search) {
        ChatActivity previous = previousChat();
        if (previous != null && !search) {
            finishFragment();
            return;
        }
        Bundle args = new Bundle();
        args.putLong("user_id", userId);
        ChatActivity chat = new ChatActivity(args);
        presentFragment(chat);
        if (search) AndroidUtilities.runOnUIThread(() -> chat.openSearchWithText(""), 300);
    }

    private void start() {
        Runnable start = () -> getSendMessagesHelper().sendMessage(SendMessagesHelper.SendMessageParams.of("/start", userId, null, null, null, false, null, null, null, true, 0, 0, null, false));
        if (isBlocked()) getMessagesController().unblockPeer(userId, start);
        else start.run();
    }

    private final Runnable sampleTopLater = this::sampleTop;

    private BotProfileWidgetPage.Delegate pageDelegate() {
        return new BotProfileWidgetPage.Delegate() {
            @Override
            public boolean isBlocked() {
                return BotProfileWidgetActivity.this.isBlocked();
            }

            @Override
            public boolean isStarted() {
                TLRPC.Dialog dialog = getMessagesController().getDialog(userId);
                return dialog != null && dialog.top_message != 0;
            }

            @Override
            public boolean hasMainApp() {
                TLRPC.User bot = getMessagesController().getUser(userId);
                return bot != null && bot.bot_has_main_app;
            }

            @Override
            public void onStart() {
                start();
            }

            @Override
            public void onOpenApp() {
                getMessagesController().openApp(BotProfileWidgetActivity.this, getMessagesController().getUser(userId), null, getClassGuid(), null);
            }

            @Override
            public void onOpenChat() {
                openChat(false);
            }

            @Override
            public void onContentChanged() {
                glassEngine.invalidate();
                if (root != null) root.invalidate();
                if (transitionFrom == null) {
                    AndroidUtilities.cancelRunOnUIThread(sampleTopLater);
                    AndroidUtilities.runOnUIThread(sampleTopLater, 300);
                }
            }
        };
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.userInfoDidLoad) {
            if ((Long) args[0] != userId) return;
            userFull = (TLRPC.UserFull) args[1];
            updateWidget();
            updateMenu();
        } else if (id == NotificationCenter.updateInterfaces) {
            if (pill != null) pill.updateTexts();
            updateMenu();
        } else if (id == NotificationCenter.dialogsNeedReload) {
            if (page != null) page.updateState();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (page != null) {
            page.setActive(true);
            page.updateState();
        }
        updateMenu();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (page != null) page.setActive(false);
    }

    /** The brightness of the page under the status bar, -1 before it was seen. */
    private float topBrightness = -1;

    @Override
    public boolean isLightStatusBar() {
        // The status bar is over the bot's design: dark icons over a light top, light over a dark one; the page's own
        // background decides until the widget's top was seen.
        float brightness = topBrightness >= 0 ? topBrightness : AndroidUtilities.computePerceivedBrightness(getThemedColor(Theme.key_windowBackgroundWhite));
        return brightness > .721f;
    }

    /** Looks at what the window shows under the status bar (the widget's top) and sets the icons for it. */
    private void sampleTop() {
        if (android.os.Build.VERSION.SDK_INT < 26 || root == null || getParentActivity() == null || !root.isAttachedToWindow()) return;
        int[] at = new int[2];
        root.getLocationInWindow(at);
        int top = Math.max(1, page.deviceTop());
        android.graphics.Rect area = new android.graphics.Rect(at[0], at[1], at[0] + root.getWidth(), at[1] + top);
        if (area.width() <= 0) return;
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(16, 4, android.graphics.Bitmap.Config.ARGB_8888);
        try {
            android.view.PixelCopy.request(getParentActivity().getWindow(), area, bitmap, result -> {
                if (result != android.view.PixelCopy.SUCCESS) return;
                float sum = 0;
                for (int x = 0; x < 16; x++) for (int y = 0; y < 4; y++) sum += AndroidUtilities.computePerceivedBrightness(bitmap.getPixel(x, y));
                float brightness = sum / 64f;
                bitmap.recycle();
                if (Math.abs(brightness - topBrightness) < .02f) return;
                topBrightness = brightness;
                checkSystemBarColors();
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @Override
    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        if (isOpen) AndroidUtilities.runOnUIThread(this::sampleTop, 32);
    }

    // ── the transition from the bot's chat header ──

    /** Where the chat's header pill, its avatar and its texts are, in this screen's coordinates. */
    private static final class From {
        final RectF pill = new RectF(), avatar = new RectF(), title = new RectF(), subtitle = new RectF();
        ChatActivity chat;
        ActionBar actionBar;
        ChatAvatarContainer container;
    }

    private From transitionFrom;
    /** The transition's animator runs: until then (the widget's first frame) the chat's header stays as it is. */
    private boolean transitionRunning;
    private float progress = 1f;
    private AnimatorSet transition;
    private final RectF captureRect = new RectF();

    /** The page fades into the pill over the first and the last stretch of the way. */
    private float pageAlpha() {
        return transitionFrom == null ? 1f : Math.min(1f, progress / .22f);
    }

    private From readFrom() {
        ChatActivity chat = previousChat();
        if (chat == null || root == null || AndroidUtilities.isTablet()) return null;
        ActionBar bar = chat.getActionBar();
        ChatAvatarContainer container = chat.getAvatarContainer();
        Rect glass = new Rect();
        if (bar == null || container == null || container.getVisibility() != View.VISIBLE || !bar.getCenterGlassRect(glass)) return null;
        From from = new From();
        from.chat = chat;
        from.actionBar = bar;
        from.container = container;
        int[] here = new int[2], there = new int[2];
        root.getLocationInWindow(here);
        bar.getLocationInWindow(there);
        from.pill.set(glass);
        from.pill.offset(there[0] - here[0], there[1] - here[1]);
        rectOf(container.avatarImageView, here, from.avatar);
        rectOf(container.getTitleTextView(), here, from.title);
        rectOf(container.getSubtitleTextView(), here, from.subtitle);
        return from;
    }

    private static void rectOf(View view, int[] origin, RectF out) {
        if (view == null) return;
        int[] at = new int[2];
        view.getLocationInWindow(at);
        out.set(at[0] - origin[0], at[1] - origin[1], at[0] - origin[0] + view.getWidth(), at[1] - origin[1] + view.getHeight());
    }

    private void setChatHeaderHidden(From from, boolean hidden) {
        if (from == null || from.actionBar == null) return;
        from.actionBar.setAlpha(hidden ? 0f : 1f);
    }

    @Override
    public AnimatorSet onCustomTransitionAnimation(boolean isOpen, Runnable callback) {
        From from = readFrom();
        if (from == null || page == null) return null;
        transitionFrom = from;
        transitionRunning = false;
        setProgress(isOpen ? 0f : 1f);

        AnimatorSet set = new AnimatorSet();
        ValueAnimator animator = ValueAnimator.ofFloat(isOpen ? 0f : 1f, isOpen ? 1f : 0f);
        animator.addUpdateListener(a -> setProgress((float) a.getAnimatedValue()));
        set.playTogether(animator);
        set.setDuration(isOpen ? OPEN_MS : CLOSE_MS);
        set.setInterpolator(isOpen ? EMPHASIZED : CubicBezierInterpolator.EASE_OUT);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                setChatHeaderHidden(from, false);
                page.setLayerType(View.LAYER_TYPE_NONE, null);
                transitionRunning = false;
                transitionFrom = null;
                transition = null;
                setProgress(1f);
                callback.run();
            }
        });
        transition = set;
        // From here the header is this screen's: the chat's pill becomes the page's. The page fades and is clipped
        // every frame from a layer drawn once, not the widget's layers again. That first frame (the layer, the glass's
        // first capture) is the costly one: it is drawn standing still, and the animator starts on the frames after it.
        Runnable prepareAndStart = () -> {
            if (transition != set) return;
            transitionRunning = true;
            setChatHeaderHidden(from, true);
            page.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            setProgress(progress);
            root.postOnAnimation(() -> root.postOnAnimation(() -> {
                if (transition == set) set.start();
            }));
        };
        if (isOpen) {
            // The page opens on the widget's first loaded frame, never blank: it boots meanwhile.
            long since = System.currentTimeMillis();
            Runnable check = new Runnable() {
                @Override
                public void run() {
                    if (transition != set) return;
                    if (page.hasLoadedFrame() || System.currentTimeMillis() - since >= LOAD_WAIT_MS) prepareAndStart.run();
                    else AndroidUtilities.runOnUIThread(this, 16);
                }
            };
            AndroidUtilities.runOnUIThread(check, 16);
        } else {
            prepareAndStart.run();
        }
        return set;
    }

    @Override
    public boolean needDelayOpenAnimation() {
        return false;
    }

    private void setProgress(float value) {
        progress = value;
        if (root != null) {
            root.invalidate();
            page.invalidateOutline();
            page.setAlpha(transitionFrom != null && !transitionRunning ? 0f : pageAlpha());
            simpleActionBar.setAlpha(transitionFrom != null && !transitionRunning ? 0f : 1f);
        }
        if (pill != null) pill.invalidate();
        glassEngine.invalidate();
    }

    /** The radius of the display's rounded corners (0 where the system does not say). */
    private float screenCornerRadius() {
        if (android.os.Build.VERSION.SDK_INT >= 31 && root != null && root.getRootWindowInsets() != null) {
            android.view.RoundedCorner corner = root.getRootWindowInsets().getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT);
            if (corner != null) return corner.getRadius();
        }
        return 0;
    }

    /** The page's visible rect at `progress`: the chat's pill opening out to the whole screen. */
    private void pageRect(RectF out) {
        From from = transitionFrom;
        if (from == null || progress >= 1f) {
            out.set(0, 0, root.getWidth(), root.getHeight());
            return;
        }
        float t = progress;
        out.set(lerp(from.pill.left, 0, t), lerp(from.pill.top, 0, t), lerp(from.pill.right, root.getWidth(), t), lerp(from.pill.bottom, root.getHeight(), t));
    }

    /** The screen: the page clipped to its rect while it opens or closes, over the chat dimmed a little. */
    private final class RootLayout extends FrameLayout {
        private final RectF rect = new RectF();

        RootLayout(Context context) {
            super(context);
            setClipChildren(false);
        }

        @Override
        public void onViewAdded(View child) {
            super.onViewAdded(child);
            if (child instanceof BotProfileWidgetPage) {
                child.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        pageRect(rect);
                        // From the pill's corners to the display's own (at the end the page's are under the screen's
                        // mask), never rounder than either: the growing rect must not turn into a stadium on the way.
                        float radius = 0;
                        if (transitionFrom != null) {
                            float pillRadius = transitionFrom.pill.height() / 2f, screenRadius = screenCornerRadius();
                            radius = Math.min(lerp(pillRadius, screenRadius, progress), Math.max(pillRadius, screenRadius));
                        }
                        outline.setRoundRect((int) rect.left, (int) rect.top, (int) rect.right, (int) rect.bottom, radius);
                    }
                });
                child.setClipToOutline(true);
            }
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            if (transitionFrom != null && transitionRunning) {
                // The chat stays under the opening page, a little dimmed.
                canvas.drawColor(Color.argb((int) (56 * progress), 0, 0, 0));
            }
            super.dispatchDraw(canvas);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (page != null) page.setChromeTop(Math.max(0, simpleActionBar.getBottom() - page.deviceTop()));
            if (pill != null) pill.updateLayout();
        }
    }

    /**
     * The glass pill of the header with the bot's name and username, centred between the back and the menu buttons.
     * While the page opens from the chat it starts as the chat's title pill, with the chat's avatar and status in it.
     */
    private final class TitlePill extends View {
        final BlurredBackgroundDrawable glass;
        private final TextPaint titlePaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG), subtitlePaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        private final RectF target = new RectF(), current = new RectF();
        private StaticLayout title, subtitle;
        private float titleWidth, subtitleWidth, titleScale = 1f;

        TitlePill(Context context, BaseFragmentSimpleGlass simpleGlass) {
            super(context);
            this.glass = simpleGlass.factory.create(this);
            glass.setRadius(dp(23));
            titlePaint.setTypeface(AndroidUtilities.bold());
            titlePaint.setTextSize(dp(16));
            subtitlePaint.setTextSize(dp(13));
            setOnClickListener(v -> onMenu(MENU_INFO));
        }

        void updateTexts() {
            TLRPC.User bot = getMessagesController().getUser(userId);
            titlePaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            subtitlePaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            String name = bot == null ? "" : UserObject.getUserName(bot);
            String username = bot == null ? null : UserObject.getPublicUsername(bot);
            String sub = TextUtils.isEmpty(username) ? LocaleController.getString(R.string.Bot) : "@" + username;
            int max = Math.max(dp(40), getWidth() - dp(2 * (6 + 46 + 10) + 32));
            CharSequence t = TextUtils.ellipsize(name, titlePaint, max, TextUtils.TruncateAt.END);
            CharSequence s = TextUtils.ellipsize(sub, subtitlePaint, max, TextUtils.TruncateAt.END);
            titleWidth = titlePaint.measureText(t, 0, t.length());
            subtitleWidth = subtitlePaint.measureText(s, 0, s.length());
            title = new StaticLayout(t, titlePaint, (int) Math.ceil(titleWidth) + 1, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
            subtitle = new StaticLayout(s, subtitlePaint, (int) Math.ceil(subtitleWidth) + 1, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
            updateLayout();
        }

        /** The pill's place when the page is open: the height and the centre line of the header's back button. */
        void updateLayout() {
            View back = simpleActionBar.getBackButton();
            if (back == null || title == null || simpleActionBar.getHeight() == 0) return;
            float cy = simpleActionBar.getTop() + back.getY() + back.getHeight() / 2f;
            float h = back.getHeight();
            float w = Math.max(titleWidth, subtitleWidth) + dp(36);
            target.set(getWidth() / 2f - w / 2f, cy - h / 2f, getWidth() / 2f + w / 2f, cy + h / 2f);
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w != oldw) updateTexts();
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent event) {
            if (!current.contains(event.getX(), event.getY()) && event.getAction() == android.view.MotionEvent.ACTION_DOWN) return false;
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            if (title == null || target.isEmpty()) return;
            if (transitionFrom != null && !transitionRunning) return;
            From from = transitionFrom;
            float t = from == null ? 1f : progress;
            // The geometry settles a little before the colours and the texts: the pill leads, the content follows.
            float move = from == null ? 1f : CubicBezierInterpolator.EASE_OUT.getInterpolation(Math.min(1f, t * 1.15f));
            if (from != null) {
                current.set(lerp(from.pill.left, target.left, move), lerp(from.pill.top, target.top, move),
                        lerp(from.pill.right, target.right, move), lerp(from.pill.bottom, target.bottom, move));
            } else {
                current.set(target);
            }
            int p = dp(6);
            glass.setRadius(current.height() / 2f);
            glass.setBounds((int) current.left - p, (int) current.top - p, (int) current.right + p, (int) current.bottom + p);
            glass.draw(canvas);

            float textTop = current.centerY() - (title.getHeight() + subtitle.getHeight()) / 2f;
            float titleX = current.centerX() - titleWidth / 2f, subtitleX = current.centerX() - subtitleWidth / 2f;
            canvas.save();
            canvas.clipRect(current);
            if (from != null) {
                // The chat's own avatar, name and status, drawn as they are, leaving towards the centre.
                float out = 1f - Math.min(1f, t * 1.6f);
                float dx = current.left - from.pill.left;
                if (out > 0) {
                    drawFrom(canvas, from.container.avatarImageView, from.avatar, dx, out, lerp(1f, .6f, 1f - out), 0);
                    drawFrom(canvas, from.container.getSubtitleTextView(), from.subtitle, dx, out, 1f, 0);
                }
                // The name moves from the chat's title to its place here, scaled between the two sizes, the chat's
                // fading into the page's on the first stretch: both are drawn about the same centre.
                org.telegram.ui.ActionBar.SimpleTextView chatTitle = from.container.getTitleTextView();
                float chatSize = chatTitle.getTextPaint().getTextSize();
                float ratio = chatSize > 0 ? titlePaint.getTextSize() / chatSize : 1f;
                float chatCx = from.title.left + chatTitle.getPaddingLeft() + chatTitle.getTextWidth() / 2f, chatCy = from.title.centerY();
                float ownCx = current.centerX(), ownCy = textTop + title.getHeight() / 2f;
                float cx = lerp(chatCx, ownCx, move), cy = lerp(chatCy, ownCy, move);
                float cross = Math.min(1f, t * 2.4f);
                if (cross < 1f) {
                    canvas.saveLayerAlpha(current.left, current.top, current.right, current.bottom, (int) (255 * (1f - cross)));
                    float scale = lerp(1f, ratio, move);
                    canvas.translate(cx, cy);
                    canvas.scale(scale, scale);
                    canvas.translate(-(chatTitle.getPaddingLeft() + chatTitle.getTextWidth() / 2f), -from.title.height() / 2f);
                    chatTitle.draw(canvas);
                    canvas.restore();
                }
                titleScale = lerp(1f / ratio, 1f, move);
                titleX = cx - titleWidth / 2f;
                textTop = cy - title.getHeight() / 2f;
                titlePaint.setAlpha((int) (255 * cross));
                subtitlePaint.setAlpha((int) (255 * Math.max(0f, (t - .25f) / .75f)));
            } else {
                titlePaint.setAlpha(255);
                subtitlePaint.setAlpha(255);
            }
            canvas.save();
            canvas.translate(titleX, textTop);
            canvas.scale(titleScale, titleScale, titleWidth / 2f, title.getHeight() / 2f);
            title.draw(canvas);
            canvas.restore();
            titleScale = 1f;
            canvas.save();
            canvas.translate(subtitleX, textTop + title.getHeight());
            subtitle.draw(canvas);
            canvas.restore();
            canvas.restore();
        }

        /** A view of the chat's header at its place there, moved by `dx`, `dy`, faded to `alpha`, scaled about its centre. */
        private void drawFrom(Canvas canvas, View view, RectF at, float dx, float alpha, float scale, float dy) {
            if (view == null || at.isEmpty() || alpha <= 0) return;
            canvas.saveLayerAlpha(at.left + dx - at.width(), at.top + dy - at.height(), at.right + dx + at.width(), at.bottom + dy + at.height(), (int) (255 * alpha));
            canvas.translate(at.left + dx, at.top + dy);
            canvas.scale(scale, scale, at.width() / 2f, at.height() / 2f);
            view.draw(canvas);
            canvas.restore();
        }
    }
}

/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.ActionBar;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.app.Activity;
import android.app.Dialog;
import android.app.assist.AssistContent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Trace;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.ScrollCaptureSession;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.ScrollView;

import androidx.annotation.CallSuper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DownloadController;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.GiftAuctionController;
import org.telegram.messenger.LocationController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.SecretChatHelper;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.utils.LeakDetector;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.ArticleViewer;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SectionsScrollView;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.Stories.StoryViewer;
import org.telegram.ui.bots.BotWebViewAttachedSheet;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;
import org.telegram.utils.glass.GlassEngine;

import java.util.ArrayList;
import java.util.HashSet;

import tw.nekomimi.nekogram.helpers.MessageHelper;
import tw.nekomimi.nekogram.helpers.UserHelper;

public abstract class BaseFragment {

    public boolean isFinished;
    protected boolean finishing;
    public Dialog visibleDialog;
    protected int currentAccount = UserConfig.selectedAccount;

    public View fragmentView;
    protected INavigationLayout parentLayout;
    protected ActionBar actionBar;
    /** Lightweight header of the simple glass screens, used instead of {@link #actionBar} when {@link #useSimpleActionBar()}. */
    protected SimpleActionBar simpleActionBar;
    protected boolean inPreviewMode;
    protected boolean inMenuMode;
    protected boolean inBubbleMode;
    protected int classGuid;
    protected Bundle arguments;
    protected boolean hasOwnBackground = false;
    protected boolean isPaused = true;
    protected Dialog parentDialog;
    protected boolean inTransitionAnimation = false;
    protected boolean fragmentBeginToShow;
    private boolean removingFromStack;
    private PreviewDelegate previewDelegate;
    protected View navigationBarFadeView;
    protected Theme.ResourcesProvider resourceProvider;
    private boolean isFullyVisible;
//    public ArrayList<StoryViewer> storyViewerStack;
//    public ArrayList<BotWebViewAttachedSheet> botsStack;
//
    public ArrayList<AttachedSheet> sheetsStack;

    public static interface AttachedSheet {
        public View getWindowView();
        public boolean isShown();
        public void dismiss();
        default void dismiss(boolean tabs) { dismiss(); }
        public void release();

        public boolean isFullyVisible();

        public boolean attachedToParent();

        public boolean onAttachedBackPressed();
        public boolean showDialog(Dialog dialog);

        public void setKeyboardHeightFromParent(int keyboardHeight);

        public boolean isAttachedLightStatusBar();
        public int getNavigationBarColor(int color);

        public void setOnDismissListener(Runnable onDismiss);

        default void setLastVisible(boolean lastVisible) {};

        default public BulletinFactory getBulletinFactory() {
            return null;
        }
    }

    public static interface AttachedSheetWindow {}

    @Nullable
    public StoryViewer getLastStoryViewer() {
        if (sheetsStack == null || sheetsStack.isEmpty())
            return null;
        for (int i = sheetsStack.size() - 1; i >= 0; --i) {
            if (sheetsStack.get(i) instanceof StoryViewer && sheetsStack.get(i).isShown()) {
                return (StoryViewer) sheetsStack.get(i);
            }
        }
        return null;
    }

    public AttachedSheet getLastSheet() {
        if (sheetsStack == null || sheetsStack.isEmpty())
            return null;
        for (int i = sheetsStack.size() - 1; i >= 0; --i) {
            if (sheetsStack.get(i).isShown()) {
                return sheetsStack.get(i);
            }
        }
        return null;
    }

    public boolean hasStoryViewer() {
        return getLastStoryViewer() != null;
    }

    public boolean hasSheet() {
        return sheetsStack != null && !sheetsStack.isEmpty();
    }

    public boolean hasShownSheet() {
        if (!hasSheet()) return false;
        for (int i = sheetsStack.size() - 1; i >= 0; --i) {
            if (sheetsStack.get(i).isShown()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasShownFullyVisibleSheet() {
        if (!hasSheet()) return false;
        for (int i = sheetsStack.size() - 1; i >= 0; --i) {
            if (sheetsStack.get(i).isShown() && sheetsStack.get(i).isFullyVisible()) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasSheets(BaseFragment fragment) {
        if (fragment == null) return false;
        if (fragment.hasShownSheet()) return true;
        if (!(fragment.getParentLayout() instanceof ActionBarLayout)) return false;
        final BaseFragment sheetFragment = ((ActionBarLayout) fragment.getParentLayout()).getSheetFragment(false);
        return sheetFragment != null && sheetFragment.hasShownSheet();
    }

    public static boolean hasFullyVisibleSheets(BaseFragment fragment) {
        if (fragment == null) return false;
        if (fragment.hasShownFullyVisibleSheet()) return true;
        if (!(fragment.getParentLayout() instanceof ActionBarLayout)) return false;
        final BaseFragment sheetFragment = ((ActionBarLayout) fragment.getParentLayout()).getSheetFragment(false);
        return sheetFragment != null && sheetFragment.hasShownFullyVisibleSheet();
    }

    public void clearSheets() {
        if (sheetsStack == null || sheetsStack.isEmpty())
            return;
        for (int i = sheetsStack.size() - 1; i >= 0; --i) {
            sheetsStack.get(i).dismiss(true);
        }
        sheetsStack.clear();
    }

    public BaseFragment() {
        this(null);
    }

    public BaseFragment(Bundle args) {
        arguments = args;
        classGuid = ConnectionsManager.generateClassGuid();
        if (BuildConfig.DEBUG_PRIVATE_VERSION) {
            LeakDetector.getInstance().add(this);
        }

        Bulletin.addDelegate(this, new Bulletin.Delegate() {
            @Override
            public int getBottomOffset(int tag) {
                return isSupportEdgeToEdge() ? AndroidUtilities.navigationBarHeight : 0;
            }
        });
    }

    public void setCurrentAccount(int account) {
        if (fragmentView != null) {
            throw new IllegalStateException("trying to set current account when fragment UI already created");
        }
        currentAccount = account;
    }

    public boolean hasOwnBackground() {
        return hasOwnBackground;
    }

    public void setHasOwnBackground(boolean hasOwnBackground) {
        this.hasOwnBackground = hasOwnBackground;
    }

    public boolean getFragmentBeginToShow() {
        return fragmentBeginToShow;
    }

    public ActionBar getActionBar() {
        return actionBar;
    }

    public View getFragmentView() {
        return fragmentView;
    }

    public void setFragmentView(View fragmentView) {
        this.fragmentView = fragmentView;
    }

    protected final GlassEngine glassEngine = new GlassEngine();

    public View performCreateView(Context context) {
        if (!BuildConfig.DEBUG_PRIVATE_VERSION) {
            return performCreateViewImpl(context);
        }

        final String className = getClass().getSimpleName();
        final String sectionNameBase = "Fragment#createView#";
        final String sectionName = TextUtils.isEmpty(className) ? sectionNameBase : (sectionNameBase + className);
        Trace.beginSection(sectionName);
        try {
            return performCreateViewImpl(context);
        } finally {
            Trace.endSection();
        }
    }

    private View performCreateViewImpl(Context context) {
        final View view = createView(context);

        final RecyclerListView listViewForGlass = getListViewForSimpleGlass();
        final SectionsScrollView scrollViewForGlass = getScrollViewForSimpleGlass();

        listViewForSimpleGlass = listViewForGlass != null ? listViewForGlass : scrollViewForGlass;
        if (listViewForSimpleGlass != null && view instanceof FrameLayout) {
            final BaseFragmentSimpleGlass simpleGlass = getBaseSimpleGlass();

            final View header = simpleActionBar != null ? simpleActionBar : actionBar;
            if (listViewForGlass != null) {
                simpleGlass.setViews((FrameLayout) view, listViewForGlass, header, resourceProvider);
            } else if (scrollViewForGlass != null) {
                simpleGlass.setViews((FrameLayout) view, scrollViewForGlass, header, resourceProvider);
            }

            if (useFadeDrawableForActionBar() && header != null) {
                header.setBackground(simpleGlass.createActionBarFadeDrawable(header));
            }
            BaseFragmentSimpleGlass.setListViewParams(listViewForSimpleGlass, getSimpleGlassTopInset(), mSystemInsets.bottom, ActionBar.getCurrentActionBarHeight(), 0);

            if (drawEdgeNavigationBar()) {
                navigationBarFadeView = new View(context);
                navigationBarFadeView.setBackground(simpleGlass.createNavigationBarFadeDrawable(navigationBarFadeView));
                FrameLayout.LayoutParams lp = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 0, Gravity.BOTTOM);
                lp.height = mSystemInsets.bottom;
                ((FrameLayout) view).addView(navigationBarFadeView, lp);
            }
        }

        onViewCreated(view);
        return view;
    }

    protected boolean useFadeDrawableForActionBar() {
        return true;
    }

    @CallSuper
    protected void onViewCreated(View view) {
        glassEngine.setRoot(view);
    }

    protected View createView(Context context) {
        return null;
    }

    public Bundle getArguments() {
        return arguments;
    }

    public int getCurrentAccount() {
        return currentAccount;
    }

    public int getClassGuid() {
        return classGuid;
    }

    public boolean isSwipeBackEnabled(MotionEvent event) {
        return true;
    }

    public void setInBubbleMode(boolean value) {
        inBubbleMode = value;
    }

    public boolean isInBubbleMode() {
        return inBubbleMode;
    }

    public boolean isInPreviewMode() {
        return inPreviewMode;
    }

    public boolean getInPassivePreviewMode() {
        return parentLayout != null && parentLayout.isInPassivePreviewMode();
    }

    public boolean isActionBarCrossfadeEnabled() {
        return actionBar != null;
    }

    public INavigationLayout.BackButtonState getBackButtonState() {
        return actionBar != null ? actionBar.getBackButtonState() : null;
    }

    public void setInPreviewMode(boolean value) {
        inPreviewMode = value;
        if (actionBar != null) {
            actionBar.setOccupyStatusBar(!inPreviewMode);
        }
        if (simpleActionBar != null) {
            simpleActionBar.setOccupyStatusBar(!inPreviewMode);
        }
    }

    public void setInMenuMode(boolean value) {
        inMenuMode = value;
    }

    public void onPreviewOpenAnimationEnd() {
    }

    protected boolean hideKeyboardOnShow() {
        return true;
    }

    public void clearViews() {
        if (fragmentView != null) {
            ViewGroup parent = (ViewGroup) fragmentView.getParent();
            if (parent != null) {
                try {
                    onRemoveFromParent();
                    parent.removeViewInLayout(fragmentView);
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
            fragmentView = null;
        }
        if (actionBar != null) {
            ViewGroup parent = (ViewGroup) actionBar.getParent();
            if (parent != null) {
                try {
                    parent.removeViewInLayout(actionBar);
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
            actionBar = null;
        }
        if (simpleActionBar != null) {
            AndroidUtilities.removeFromParent(simpleActionBar);
            simpleActionBar = null;
        }
        clearSheets();
        parentLayout = null;
    }

    public void onRemoveFromParent() {
        if (sheetsStack == null || sheetsStack.isEmpty())
            return;
        updateSheetsVisibility();
    }

    public void setParentFragment(BaseFragment fragment) {
        setParentLayout(fragment.parentLayout);
        fragmentView = createView(parentLayout.getView().getContext());
    }

    public void setParentLayout(INavigationLayout layout) {
        if (parentLayout != layout) {
            parentLayout = layout;
            inBubbleMode = parentLayout != null && parentLayout.isInBubbleMode();
            if (fragmentView != null) {
                ViewGroup parent = (ViewGroup) fragmentView.getParent();
                if (parent != null) {
                    try {
                        onRemoveFromParent();
                        parent.removeViewInLayout(fragmentView);
                    } catch (Exception e) {
                        FileLog.e(e);
                    }
                }
                if (parentLayout != null && parentLayout.getView().getContext() != fragmentView.getContext()) {
                    fragmentView = null;
                    clearSheets();
                }
            }
            if (actionBar != null) {
                boolean differentParent = parentLayout != null && parentLayout.getView().getContext() != actionBar.getContext();
                if (actionBar.shouldAddToContainer() || differentParent) {
                    ViewGroup parent = (ViewGroup) actionBar.getParent();
                    if (parent != null) {
                        try {
                            parent.removeViewInLayout(actionBar);
                        } catch (Exception e) {
                            FileLog.e(e);
                        }
                    }
                }
                if (differentParent) {
                    actionBar = null;
                }
            }
            if (simpleActionBar != null && parentLayout != null && parentLayout.getView().getContext() != simpleActionBar.getContext()) {
                AndroidUtilities.removeFromParent(simpleActionBar);
                simpleActionBar = null;
            }
            if (parentLayout != null && useSimpleActionBar()) {
                if (simpleActionBar == null) {
                    simpleActionBar = createSimpleActionBar(parentLayout.getView().getContext());
                    simpleActionBar.setMenuOverlayProvider(this::getSimpleMenuOverlay);
                }
            } else if (parentLayout != null && actionBar == null) {
                actionBar = createActionBar(parentLayout.getView().getContext());
                if (actionBar != null) {
                    actionBar.parentFragment = this;
                }
            }
        }
    }

    /**
     * Screens with simple glass header return true to get {@link #simpleActionBar} instead of {@link #actionBar}.
     * Warn: the result must not change after the fragment is created.
     */
    protected boolean useSimpleActionBar() {
        return false;
    }

    /**
     * Whether an {@link org.telegram.ui.Components.ItemOptions} item lifted out of this screen's content passes under the
     * views declaring themselves {@link org.telegram.ui.Components.ItemOptions.ScrimOccluder} (glass pills floating over
     * the content) instead of being clipped to the content's rect. For screens whose content runs under its header.
     */
    public boolean clipsScrimUnderOccluders() {
        return false;
    }

    public SimpleActionBar createSimpleActionBar(Context context) {
        final SimpleActionBar simpleActionBar = new SimpleActionBar(context, getResourceProvider());
        if (inPreviewMode || inBubbleMode || parentLayout != null && parentLayout.isLayersLayout()) {
            simpleActionBar.setOccupyStatusBar(false);
        }
        return simpleActionBar;
    }

    @Nullable
    public SimpleActionBar getSimpleActionBar() {
        return simpleActionBar;
    }

    private SimpleActionBarMenuOverlay simpleMenuOverlay;

    /**
     * The layer where the menus of {@link #simpleActionBar} open, above the content and the header.
     * Created on first use in the root {@link FrameLayout} of the screen (or the parent of the header).
     */
    @Nullable
    private BaseFragment simpleMenuOverlayHost;

    /**
     * A fragment shown inside another one (a page of the main tabs) opens its menus in the host's overlay:
     * over the host's views too (the tabs), dimmed with the rest of the screen.
     */
    public void setSimpleMenuOverlayHost(@Nullable BaseFragment host) {
        simpleMenuOverlayHost = host;
    }

    @Nullable
    public SimpleActionBarMenuOverlay getSimpleMenuOverlay() {
        if (simpleMenuOverlayHost != null && simpleMenuOverlayHost.fragmentView != null) {
            return simpleMenuOverlayHost.getSimpleMenuOverlay();
        }
        final ViewGroup root;
        if (fragmentView instanceof FrameLayout) {
            root = (ViewGroup) fragmentView;
        } else if (simpleActionBar != null && simpleActionBar.getParent() instanceof FrameLayout) {
            root = (ViewGroup) simpleActionBar.getParent();
        } else {
            return null;
        }
        if (simpleMenuOverlay == null || simpleMenuOverlay.getParent() != root) {
            if (simpleMenuOverlay != null) {
                simpleMenuOverlay.close(false);
                AndroidUtilities.removeFromParent(simpleMenuOverlay);
            }
            simpleMenuOverlay = new SimpleActionBarMenuOverlay(root.getContext());
            root.addView(simpleMenuOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return simpleMenuOverlay;
    }

    @Nullable
    private SimpleButtonMenuHost simpleButtonMenuHost;

    /**
     * Shows the menu of {@code options} growing out of {@code button}, a button of the content without glass of its own
     * (an icon, a value of a row), on the glass of this screen's simple header; as a popup on other screens.
     * With {@code down} the menu grows down out of the button and rises over it only as far as it has to.
     */
    public void showSimpleMenu(View button, ItemOptions options, boolean down) {
        showSimpleMenu(button, options, down, 0, 0);
    }

    /** As {@link #showSimpleMenu(View, ItemOptions, boolean)}, the open menu moved by {@code shiftX, shiftY} px. */
    public void showSimpleMenu(View button, ItemOptions options, boolean down, int shiftX, int shiftY) {
        if (!(options.getLayout() instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) || !showSimpleMenu(button, null, shiftX, shiftY, (ActionBarPopupWindow.ActionBarPopupWindowLayout) options.getLayout(), down, null)) {
            options.show();
            return;
        }
        // without a popup window ItemOptions#dismiss only runs this
        options.setOnDismiss(() -> closeOpenMenuOverlay(true));
    }

    /**
     * As {@link #showSimpleMenu(View, ItemOptions, boolean)} for a ready menu layout (without a background of its own);
     * false when this screen has no simple glass or the button is not laid out, then nothing is shown.
     */
    public boolean showSimpleMenu(View button, ActionBarPopupWindow.ActionBarPopupWindowLayout content, boolean down, @Nullable Runnable onClosed) {
        return showSimpleMenu(button, null, 0, 0, content, down, onClosed);
    }

    /**
     * As {@link #showSimpleMenu(View, ActionBarPopupWindow.ActionBarPopupWindowLayout, boolean, Runnable)}, the glass
     * starting at {@code startRect} of the button (null for the whole button), the open menu moved by {@code shiftX, shiftY} px.
     */
    public boolean showSimpleMenu(View button, @Nullable RectF startRect, int shiftX, int shiftY, ActionBarPopupWindow.ActionBarPopupWindowLayout content, boolean down, @Nullable Runnable onClosed) {
        if (simpleGlass == null || simpleActionBar == null || !button.isAttachedToWindow() || button.getWidth() <= 0) {
            return false;
        }
        final SimpleActionBarMenuOverlay overlay = getSimpleMenuOverlay();
        if (overlay == null) {
            return false;
        }
        if (overlay.isOpened()) {
            return true;
        }
        if (simpleButtonMenuHost == null) {
            simpleButtonMenuHost = new SimpleButtonMenuHost(overlay, simpleGlass, getResourceProvider());
        }
        simpleButtonMenuHost.setButton(button);
        simpleButtonMenuHost.setMenuDown(down);
        simpleButtonMenuHost.setStartRect(startRect);
        simpleButtonMenuHost.setMenuShift(shiftX, shiftY);
        overlay.setOnClosed(onClosed);
        overlay.open(simpleButtonMenuHost, content);
        return true;
    }

    public ActionBar createActionBar(Context context) {
        ActionBar actionBar = new ActionBar(context, getResourceProvider());
        ThemeBind.backgroundColor(actionBar, Theme.key_actionBarDefault, themedColors);
        ThemeBind.actionBarItemsBackgroundColor(actionBar, Theme.key_actionBarDefaultSelector, themedColors, false);
        ThemeBind.actionBarItemsBackgroundColor(actionBar, Theme.key_actionBarActionModeDefaultSelector, themedColors, true);
        ThemeBind.actionBarItemsColor(actionBar, Theme.key_actionBarDefaultIcon, themedColors, false);
        ThemeBind.actionBarItemsColor(actionBar, Theme.key_actionBarActionModeDefaultIcon, themedColors, true);
        if (inPreviewMode || inBubbleMode || parentLayout != null && parentLayout.isLayersLayout()) {
            actionBar.setOccupyStatusBar(false);
        }
        return actionBar;
    }

    public void movePreviewFragment(float dy) {
        parentLayout.movePreviewFragment(dy);
    }

    public void finishPreviewFragment() {
        if (parentLayout != null) {
            parentLayout.finishPreviewFragment();
        }
    }

    public void finishFragment() {
        if (parentDialog != null) {
            parentDialog.dismiss();
            return;
        }
        if (inPreviewMode && previewDelegate != null) {
            previewDelegate.finishFragment();
        } else {
            finishFragment(true);
        }
    }

    public void setFinishing(boolean finishing) {
        this.finishing = finishing;
    }

    public boolean finishFragment(boolean animated) {
        if (isFinished || parentLayout == null) {
            return false;
        }
        finishing = true;
        parentLayout.closeLastFragment(animated);
        return true;
    }

    public void removeSelfFromStack() {
        removeSelfFromStack(false);
    }

    public void removeSelfFromStack(boolean immediate) {
        if (isFinished || parentLayout == null) {
            return;
        }
        if (parentDialog != null) {
            parentDialog.dismiss();
            return;
        }
        parentLayout.removeFragmentFromStack(this, immediate);
    }

    public boolean allowFinishFragmentInsteadOfRemoveFromStack() {
        return true;
    }

    protected boolean isFinishing() {
        return finishing;
    }

    public boolean onFragmentCreate() {
        return true;
    }

    @CallSuper
    public void onFragmentDestroy() {
        getConnectionsManager().cancelRequestsForGuid(classGuid);
        getMessagesStorage().cancelTasksForGuid(classGuid);
        isFinished = true;
        if (actionBar != null) {
            actionBar.setEnabled(false);
        }
        if (simpleActionBar != null) {
            simpleActionBar.setEnabled(false);
        }

        if (hasForceLightStatusBar() && !AndroidUtilities.isTablet() && getParentLayout().getLastFragment() == this && getParentActivity() != null && !finishing) {
            AndroidUtilities.setLightStatusBar(getParentActivity(), ColorUtils.calculateLuminance(Theme.getColor(Theme.key_actionBarDefault)) > 0.7f);
        }

        if (sheetsStack != null) {
            for (int i = sheetsStack.size() - 1; i >= 0; --i) {
                AttachedSheet sheet = sheetsStack.get(i);
                sheet.setLastVisible(false);
                sheet.dismiss(true);
                sheetsStack.remove(i);
            }
        }
    }

    public boolean needDelayOpenAnimation() {
        return false;
    }

    protected void resumeDelayedFragmentAnimation() {
        if (parentLayout != null) {
            parentLayout.resumeDelayedFragmentAnimation();
        }
    }

    public void onUserLeaveHint() {}

    @CallSuper
    public void onResume() {
        isPaused = false;
        if (actionBar != null) {
            actionBar.onResume();
        }
        if (getLastStoryViewer() != null) {
            getLastStoryViewer().onResume();
            getLastStoryViewer().updatePlayingMode();
        }
    }

    @CallSuper
    public void onPause() {
        if (actionBar != null) {
            actionBar.onPause();
        }
        if (simpleMenuOverlay != null) {
            simpleMenuOverlay.close(false);
        }
        isPaused = true;
        try {
            if (visibleDialog != null && visibleDialog.isShowing() && dismissDialogOnPause(visibleDialog)) {
                visibleDialog.dismiss();
                visibleDialog = null;
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        if (getLastStoryViewer() != null) {
            getLastStoryViewer().onPause();
            getLastStoryViewer().updatePlayingMode();
        }
    }

    public void setPaused(boolean paused) {
        if (isPaused == paused) {
            return;
        }

        if (paused) {
            onPause();
        } else {
            onResume();
        }
    }

    public boolean isPaused() {
        return isPaused;
    }

    public BaseFragment getFragmentForAlert(int offset) {
        if (parentLayout == null || parentLayout.getFragmentStack().size() <= 1 + offset) {
            return this;
        }
        return parentLayout.getFragmentStack().get(parentLayout.getFragmentStack().size() - 2 - offset);
    }

    public void onConfigurationChanged(android.content.res.Configuration newConfig) {

    }

    /**
     * Closes a menu open in the screen's overlay. A back press must close it first: a focused text field in it
     * (a search of the menu) keeps the keys, so the press reaches the screen (or its sheet) instead of the overlay.
     */
    public boolean closeOpenMenuOverlay(boolean invoked) {
        if (simpleMenuOverlay != null && simpleMenuOverlay.isOpened()) {
            if (invoked) simpleMenuOverlay.close(true);
            return true;
        }
        return false;
    }

    public boolean onBackPressed(boolean invoked) {
        if (closeOpenMenuOverlay(invoked)) {
            return false;
        }
        if (hasShownSheet()) {
            if (invoked) closeSheet();
            return false;
        }
        return true;
    }

    public boolean closeSheet() {
        if (sheetsStack != null) {
            for (int i = sheetsStack.size() - 1; i >= 0; --i) {
                if (sheetsStack.get(i).isShown()) {
                    return sheetsStack.get(i).onAttachedBackPressed();
                }
            }
        }
        return false;
    }

    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {

    }

    public void onRequestPermissionsResultFragment(int requestCode, String[] permissions, int[] grantResults) {

    }

    public void saveSelfArgs(Bundle args) {

    }

    public void restoreSelfArgs(Bundle args) {

    }

    public boolean isLastFragment() {
        return parentLayout != null && parentLayout.getLastFragment() == this;
    }

    public INavigationLayout getParentLayout() {
        return parentLayout;
    }

    public FrameLayout getLayoutContainer() {
        if (fragmentView != null) {
            final ViewParent parent = fragmentView.getParent();
            if (parent instanceof FrameLayout) {
                return (FrameLayout) parent;
            }
        }
        return null;
    }

    public FrameLayout getBulletinLayoutContainer() {
        return getLayoutContainer();
    }

    public boolean presentFragmentAsPreview(BaseFragment fragment) {
        return allowPresentFragment() && parentLayout != null && parentLayout.presentFragmentAsPreview(fragment);
    }

    public boolean presentFragmentAsPreviewWithMenu(BaseFragment fragment, ActionBarPopupWindow.ActionBarPopupWindowLayout menu) {
        return allowPresentFragment() && parentLayout != null && parentLayout.presentFragmentAsPreviewWithMenu(fragment, menu);
    }

    public boolean presentFragment(BaseFragment fragment) {
        return allowPresentFragment() && parentLayout != null && parentLayout.presentFragment(fragment);
    }

    public boolean presentFragment(BaseFragment fragment, boolean removeLast) {
        return allowPresentFragment() && parentLayout != null && parentLayout.presentFragment(fragment, removeLast);
    }

    public boolean presentFragment(BaseFragment fragment, boolean removeLast, boolean forceWithoutAnimation) {
        return allowPresentFragment() && parentLayout != null && parentLayout.presentFragment(fragment, removeLast, forceWithoutAnimation, true, false, null);
    }

    public boolean presentFragment(INavigationLayout.NavigationParams params) {
        return allowPresentFragment() && parentLayout != null && parentLayout.presentFragment(params);
    }

    public Activity getParentActivity() {
        if (parentLayout != null) {
            return parentLayout.getParentActivity();
        }
        return null;
    }

    public Context getContext() {
        return getParentActivity();
    }

    protected void setParentActivityTitle(CharSequence title) {
        Activity activity = getParentActivity();
        if (activity != null) {
            activity.setTitle(title);
        }
    }

    public void startActivityForResult(final Intent intent, final int requestCode) {
        if (parentLayout != null) {
            parentLayout.startActivityForResult(intent, requestCode);
        }
    }

    public void dismissCurrentDialog() {
        if (visibleDialog == null) {
            return;
        }
        try {
            visibleDialog.dismiss();
            visibleDialog = null;
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public boolean dismissDialogOnPause(Dialog dialog) {
        return true;
    }

    public boolean canBeginSlide() {
        return true;
    }

    public void onBeginSlide() {
        try {
            if (visibleDialog != null && visibleDialog.isShowing()) {
                visibleDialog.dismiss();
                visibleDialog = null;
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        if (actionBar != null) {
            actionBar.onPause();
        }
    }

    public void onSlideProgress(boolean isOpen, float progress) {

    }

    public void onTransitionAnimationProgress(boolean isOpen, float progress) {

    }

    public void onTransitionAnimationStart(boolean isOpen, boolean backward) {
        inTransitionAnimation = true;
        if (isOpen) {
            fragmentBeginToShow = true;
        }
    }

    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        inTransitionAnimation = false;
    }

    public void onBecomeFullyVisible() {
        isFullyVisible = true;
        AccessibilityManager mgr = (AccessibilityManager) ApplicationLoader.applicationContext.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (mgr.isEnabled()) {
            ActionBar actionBar = getActionBar();
            if (actionBar != null || simpleActionBar != null) {
                String title = actionBar != null ? actionBar.getTitle() : simpleActionBar.getTitle();
                if (!TextUtils.isEmpty(title)) {
                    setParentActivityTitle(title);
                }
            }
        }
        if (fullyVisibleListener != null) {
            Runnable c = fullyVisibleListener;
            fullyVisibleListener = null;
            c.run();
        }
        updateSheetsVisibility();
        checkSystemBarColors();
    }

    protected void checkSystemBarColors() {
        Activity activity = getParentActivity();
        if (activity instanceof LaunchActivity) {
            ((LaunchActivity) activity).checkSystemBarColors(true, true, true);
        }
    }

    protected void updateSheetsVisibility() {
        if (sheetsStack == null) return;
        for (int i = 0; i < sheetsStack.size(); ++i) {
            AttachedSheet sheet = sheetsStack.get(i);
            sheet.setLastVisible(i == sheetsStack.size() - 1 && isFullyVisible);
        }
    }

    private Runnable fullyVisibleListener;
    public void whenFullyVisible(Runnable callback) {
        fullyVisibleListener = callback;
    }

    public int getPreviewHeight() {
        return LayoutHelper.MATCH_PARENT;
    }

    public void onBecomeFullyHidden() {
        isFullyVisible = false;
        updateSheetsVisibility();
    }

    public AnimatorSet onCustomTransitionAnimation(boolean isOpen, Runnable callback) {
        return null;
    }

    public void onLowMemory() {

    }

    public Dialog showDialog(Dialog dialog) {
        return showDialog(dialog, false, null);
    }

    public Dialog showDialog(Dialog dialog, Dialog.OnDismissListener onDismissListener) {
        return showDialog(dialog, false, onDismissListener);
    }

    public Dialog showDialog(Dialog dialog, boolean allowInTransition, final Dialog.OnDismissListener onDismissListener) {
        if (dialog == null || parentLayout == null || parentLayout.isTransitionAnimationInProgress() || parentLayout.isSwipeInProgress() || !allowInTransition && parentLayout.checkTransitionAnimation()) {
            return null;
        }
        if (sheetsStack != null) {
            for (int i = sheetsStack.size() - 1; i >= 0; --i) {
                if (sheetsStack.get(i).isShown()) {
                    if (sheetsStack.get(i).showDialog(dialog)) {
                        return dialog;
                    }
                }
            }
        }
        try {
            if (visibleDialog != null) {
                visibleDialog.dismiss();
                visibleDialog = null;
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        try {
            visibleDialog = dialog;
            visibleDialog.setCanceledOnTouchOutside(true);
            visibleDialog.setOnDismissListener(dialog1 -> {
                if (onDismissListener != null) {
                    onDismissListener.onDismiss(dialog1);
                }
                onDialogDismiss((Dialog) dialog1);
                if (dialog1 == visibleDialog) {
                    visibleDialog = null;
                }
            });
            visibleDialog.show();
            return visibleDialog;
        } catch (Exception e) {
            FileLog.e(e);
        }
        return null;
    }

    protected void onDialogDismiss(Dialog dialog) {

    }

    protected void onPanTranslationUpdate(float y) {

    }

    protected void onPanTransitionStart() {

    }

    protected void onPanTransitionEnd() {

    }

    public Dialog getVisibleDialog() {
        return visibleDialog;
    }

    public void setVisibleDialog(Dialog dialog) {
        visibleDialog = dialog;
    }

    public boolean extendActionMode(Menu menu) {
        return false;
    }

    /**
     * Called on every theme color update (each frame of a theme animation, and after a theme change), after the views
     * of every window were updated by {@link ThemeBind#updateAll}. Recolor here whatever is not a view binding or a
     * {@link Theme.Colorable}: map styles, popup menus, cached bitmaps, ...
     */
    public void onThemeColorsChanged() {
    }

    /** theme editor: color keys this page shows that no ThemeBind binding / Theme.Colorable view on screen reports */
    public void addThemeColorKeys(HashSet<Integer> keys) {
    }

    public ArrayList<ThemeDescription> getThemeDescriptions() {
        return new ArrayList<>();
    }

    public AccountInstance getAccountInstance() {
        return AccountInstance.getInstance(currentAccount);
    }

    public MessagesController getMessagesController() {
        return getAccountInstance().getMessagesController();
    }

    public GiftAuctionController getGiftAuctionsController() {
        return getAccountInstance().getGiftAuctionsController();
    }

    protected ContactsController getContactsController() {
        return getAccountInstance().getContactsController();
    }

    public MediaDataController getMediaDataController() {
        return getAccountInstance().getMediaDataController();
    }

    public ConnectionsManager getConnectionsManager() {
        return getAccountInstance().getConnectionsManager();
    }

    public LocationController getLocationController() {
        return getAccountInstance().getLocationController();
    }

    protected NotificationsController getNotificationsController() {
        return getAccountInstance().getNotificationsController();
    }

    public MessagesStorage getMessagesStorage() {
        return getAccountInstance().getMessagesStorage();
    }

    public SendMessagesHelper getSendMessagesHelper() {
        return getAccountInstance().getSendMessagesHelper();
    }

    public FileLoader getFileLoader() {
        return getAccountInstance().getFileLoader();
    }

    protected SecretChatHelper getSecretChatHelper() {
        return getAccountInstance().getSecretChatHelper();
    }

    public DownloadController getDownloadController() {
        return getAccountInstance().getDownloadController();
    }

    protected SharedPreferences getNotificationsSettings() {
        return getAccountInstance().getNotificationsSettings();
    }

    public NotificationCenter getNotificationCenter() {
        return getAccountInstance().getNotificationCenter();
    }

    public MediaController getMediaController() {
        return MediaController.getInstance();
    }

    public UserConfig getUserConfig() {
        return getAccountInstance().getUserConfig();
    }

    public MessageHelper getMessageHelper() {
        return getAccountInstance().getMessageHelper();
    }

    public UserHelper getUserHelper() {
        return getAccountInstance().getUserHelper();
    }

    public void setFragmentPanTranslationOffset(int offset) {
        if (parentLayout != null) {
            parentLayout.setFragmentPanTranslationOffset(offset);
        }
    }

    public void saveKeyboardPositionBeforeTransition() {

    }

    public Animator getCustomSlideTransition(boolean topFragment, boolean backAnimation, float distanceToMove) {
        return null;
    }

    protected boolean shouldOverrideSlideTransition(boolean topFragment, boolean backAnimation) {
        return false;
    }

    public void prepareFragmentToSlide(boolean topFragment, boolean beginSlide) {

    }

    public INavigationLayout[] showAsSheet(BaseFragment fragment) {
        return showAsSheet(fragment, null);
    }

    public INavigationLayout[] showAsSheet(BaseFragment fragment, BottomSheetParams params) {
        if (getParentActivity() == null) {
            return null;
        }
        BottomSheet[] bottomSheet = new BottomSheet[1];
        INavigationLayout[] actionBarLayout = new INavigationLayout[]{INavigationLayout.newLayout(getParentActivity(), false, () -> bottomSheet[0])};
        actionBarLayout[0].setIsSheet(true);
        LaunchActivity.instance.sheetFragmentsStack.add(actionBarLayout[0]);
        fragment.onTransitionAnimationStart(true, false);
        // an edge-to-edge screen lies under the navigation bar and gets the window insets the sheet's container takes
        final boolean edgeToEdge = fragment.isSupportEdgeToEdge();
        bottomSheet[0] = new BottomSheet(getParentActivity(), true, fragment.getResourceProvider()) {
            {
                occupyNavigationBar = params != null && params.occupyNavigationBar;
                occupyNavigationBarWithoutKeyboard = edgeToEdge && !occupyNavigationBar;
                // stays at the top of the window; with the keyboard it ends above it
                useSmoothKeyboard = edgeToEdge && !occupyNavigationBar;
                drawNavigationBar = !occupyNavigationBar && !edgeToEdge;
                if (!edgeToEdge && fragment.useSimpleActionBar()) {
                    // the simple glass screens have the gray window background under their sections
                    behindKeyboardColorKey = Theme.key_windowBackgroundGray;
                }
                actionBarLayout[0].setFragmentStack(new ArrayList<>());
                actionBarLayout[0].addFragmentToStack(fragment);
                actionBarLayout[0].showLastFragment();
                actionBarLayout[0].getView().setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
                ViewGroup view = actionBarLayout[0].getView();
                containerView = view;
                setApplyBottomPadding(false);
                setOnDismissListener(dialog -> {
                    fragment.onPause();
                    fragment.onFragmentDestroy();
                    if (params != null && params.onDismiss != null) {
                        params.onDismiss.run();
                    }
                });
            }

            @Override
            protected void onCreate(Bundle savedInstanceState) {
                super.onCreate(savedInstanceState);
                actionBarLayout[0].setWindow(bottomSheet[0].getWindow());
                if (edgeToEdge && (params == null || !params.occupyNavigationBar)) {
                    AndroidUtilities.setLightNavigationBar(bottomSheet[0], AndroidUtilities.computePerceivedBrightness(fragment.getNavigationBarColor()) >= .721f);
                } else if (params == null || !params.occupyNavigationBar) {
                    fixNavigationBarKey(fragment.useSimpleActionBar() ? Theme.key_windowBackgroundGray : Theme.key_dialogBackgroundGray);
                } else {
                    AndroidUtilities.setLightNavigationBar(bottomSheet[0], true);
                }
                AndroidUtilities.setLightStatusBar(this, fragment.isLightStatusBar());
                fragment.onBottomSheetCreated();
            }

            @Override
            protected boolean canDismissWithSwipe() {
                return false;
            }

            @Override
            protected boolean canSwipeToBack(MotionEvent event) {
                if (params != null && params.transitionFromLeft && actionBarLayout[0] != null && actionBarLayout[0].getFragmentStack().size() <= 1) {
                    if (actionBarLayout[0].getFragmentStack().size() == 1) {
                        BaseFragment lastFragment = actionBarLayout[0].getFragmentStack().get(0);
                        if (!lastFragment.isSwipeBackEnabled(event)) {
                            return false;
                        }
                        // as in ActionBarLayout: a row that can scroll back under the finger takes the swipe
                        final View root = lastFragment.getFragmentView();
                        if (event != null && root instanceof ViewGroup && root.isAttachedToWindow()) {
                            final int[] location = new int[2];
                            root.getLocationOnScreen(location);
                            if (ActionBarLayout.findScrollingChild((ViewGroup) root, event.getRawX() - location[0], event.getRawY() - location[1]) != null) {
                                return false;
                            }
                        }
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onBackPressed() {
                if (actionBarLayout[0] == null || actionBarLayout[0].getFragmentStack().size() <= 1) {
                    // the screen's open menu, its header's search field or its own back action (a selection) goes first, the sheet stays
                    if (actionBarLayout[0] != null && !actionBarLayout[0].getFragmentStack().isEmpty()) {
                        final BaseFragment fragment = actionBarLayout[0].getFragmentStack().get(0);
                        if (fragment.closeOpenMenuOverlay(true) || fragment.simpleActionBar != null && fragment.simpleActionBar.onBackPressed() || !fragment.onBackPressed(true)) {
                            return;
                        }
                    }
                    super.onBackPressed();
                } else {
                    actionBarLayout[0].onBackPressed();
                }
            }

            @Override
            public void dismiss() {
                if (!isDismissed()) {
                    if (params != null && params.onPreFinished != null) {
                        params.onPreFinished.run();
                    }
                }
                super.dismiss();
                LaunchActivity.instance.sheetFragmentsStack.remove(actionBarLayout[0]);
                actionBarLayout[0] = null;
            }

            @Override
            public void onOpenAnimationEnd() {
                fragment.onTransitionAnimationEnd(true, false);
                if (params != null && params.onOpenAnimationFinished != null) {
                    params.onOpenAnimationFinished.run();
                }
            }

            @Override
            protected void onInsetsChanged() {
                final WindowInsets lastInsets = getLastInsets();
                if (edgeToEdge && actionBarLayout[0] != null && lastInsets != null) {
                    // the container ends above the keyboard and takes the side insets itself
                    final Insets systemInsets = AndroidUtilities.getDefaultWindowInsets(WindowInsetsCompat.toWindowInsetsCompat(lastInsets), false);
                    final boolean keyboardShown = lastInsets.getSystemWindowInsetBottom() > AndroidUtilities.navigationBarHeight + dp(10);
                    final Insets insets = Insets.of(0, systemInsets.top, 0, keyboardShown ? 0 : systemInsets.bottom);
                    ViewCompat.dispatchApplyWindowInsets(actionBarLayout[0].getView(), new WindowInsetsCompat.Builder()
                        .setInsets(WindowInsetsCompat.Type.systemBars(), insets)
                        .setInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars(), insets)
                        .build());
                }
                if (actionBarLayout[0] != null) {
                    for (BaseFragment baseFragment : actionBarLayout[0].getFragmentStack()) {
                        if (baseFragment.getFragmentView() != null) {
                            if (!edgeToEdge && baseFragment.listViewForSimpleGlass != null) {
                                // the sheet consumes the window insets: the fragment goes under the status bar,
                                // while the sheet keeps the navigation bar below it
                                final WindowInsetsCompat insets = new WindowInsetsCompat.Builder()
                                    .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, getStatusBarHeight(), 0, occupyNavigationBar ? getBottomInset() : 0))
                                    .build();
                                baseFragment.onInsetsInternal(baseFragment.getFragmentView(), insets);
                            }
                            baseFragment.getFragmentView().requestLayout();
                        }
                    }
                }
            }
        };
        if (params != null) {
            bottomSheet[0].setAllowNestedScroll(params.allowNestedScroll);
            bottomSheet[0].transitionFromRight(params.transitionFromLeft);
        }
        fragment.setParentDialog(bottomSheet[0]);
        bottomSheet[0].setOpenNoDelay(true);
        bottomSheet[0].show();

        return actionBarLayout;
    }

    public int getThemedColor(int key) {
        return Theme.getColor(key, getResourceProvider());
    }

    /**
     * Theme provider for ThemeBind bindings that resolves through getThemedColor() (subclasses override it). A named
     * class held by this fragment (not a lambda): bindings keep it weakly, so it lives exactly as long as the fragment.
     */
    private final Theme.ResourcesProvider themedColors = new ThemedColors();

    private class ThemedColors implements Theme.ResourcesProvider {
        @Override
        public int getColor(int key) {
            return getThemedColor(key);
        }
    }

    public Paint getThemedPaint(String paintKey) {
        Paint paint = getResourceProvider() != null ? getResourceProvider().getPaint(paintKey) : null;
        return paint != null ? paint : Theme.getThemePaint(paintKey);
    }

    public Drawable getThemedDrawable(String key) {
        return Theme.getThemeDrawable(key);
    }

    /**
     * @return If this fragment should have light status bar even if it's disabled in debug settings
     */
    public boolean hasForceLightStatusBar() {
        return false;
    }

    public int getNavigationBarColor() {
        int color = Theme.getColor(Theme.key_windowBackgroundGray, getResourceProvider());
        if (sheetsStack != null) {
            for (int i = 0; i < sheetsStack.size(); ++i) {
                AttachedSheet sheet = sheetsStack.get(i);
                if (sheet.attachedToParent()) {
                    color = sheet.getNavigationBarColor(color);
                }
            }
        }
        return color;
    }

    public void setNavigationBarColor(int color) {
        if (isSupportEdgeToEdge()) {
            return;
        }

        Activity activity = getParentActivity();
        if (activity instanceof LaunchActivity) {
            LaunchActivity launchActivity = (LaunchActivity) activity;
            launchActivity.setNavigationBarColor(color);
        } else {
            if (activity != null) {
                Window window = activity.getWindow();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && window != null && window.getNavigationBarColor() != color) {
                    // window.setNavigationBarColor(color);
                }
            }
        }

        final float brightness = AndroidUtilities.computePerceivedBrightness(color);
        AndroidUtilities.setLightNavigationBar(activity, brightness >= 0.721f);

        if (parentLayout != null) {
            parentLayout.setNavigationBarColor(color);
        }
    }

    public boolean isBeginToShow() {
        return fragmentBeginToShow;
    }

    private void setParentDialog(Dialog dialog) {
        parentDialog = dialog;
    }

    public Theme.ResourcesProvider getResourceProvider() {
        return resourceProvider;
    }

    protected boolean allowPresentFragment() {
        return true;
    }

    public boolean isRemovingFromStack() {
        return removingFromStack;
    }

    public void setRemovingFromStack(boolean b) {
        removingFromStack = b;
    }

    public boolean isLightStatusBar() {
        if (getLastStoryViewer() != null && getLastStoryViewer().isShown()) {
            return false;
        }
        if (hasForceLightStatusBar() && !Theme.getActiveTheme().isDark()) {
            return true;
        }
        Theme.ResourcesProvider resourcesProvider = getResourceProvider();
        int color;
        int key = Theme.key_actionBarDefault;
        if (actionBar != null && actionBar.isActionModeShowed()) {
            key = Theme.key_actionBarActionModeDefault;
        } else if (simpleActionBar != null) {
            key = Theme.key_windowBackgroundGray;
        }
        if (resourcesProvider != null) {
            color = resourcesProvider.getColorOrDefault(key);
        } else {
            color = Theme.getColor(key, null, true);
        }
        return ColorUtils.calculateLuminance(color) > 0.7f;
    }

    public void onProvideAssistContent(AssistContent outContent) {

    }

    public void setPreviewOpenedProgress(float progress) {

    }

    public void setPreviewReplaceProgress(float progress) {

    }

    public boolean closeLastFragment() {
        return false;
    }

    public void setPreviewDelegate(PreviewDelegate previewDelegate) {
        this.previewDelegate = previewDelegate;
    }

    public void resetFragment() {
        if (isFinished) {
            clearViews();
            isFinished = false;
            finishing = false;
        }
    }

    public void setResourceProvider(Theme.ResourcesProvider resourceProvider) {
        this.resourceProvider = resourceProvider;
    }

    public void onFragmentClosed() {

    }

    public void attachSheets(ActionBarLayout.LayoutContainer parentLayout) {
        if (sheetsStack != null) {
            for (int i = 0; i < sheetsStack.size(); ++i) {
                AttachedSheet sheet = sheetsStack.get(i);
                if (sheet != null && sheet.attachedToParent()) {
                    AndroidUtilities.removeFromParent(sheet.getWindowView());
                    parentLayout.addView(sheet.getWindowView());
                }
            }
        }
    }

    public void detachSheets() {
        if (sheetsStack != null) {
            for (int i = 0; i < sheetsStack.size(); ++i) {
                AttachedSheet sheet = sheetsStack.get(i);
                if (sheet != null && sheet.attachedToParent()) {
                    AndroidUtilities.removeFromParent(sheet.getWindowView());
                }
            }
        }
    }

    public boolean isStoryViewer(View child) {
        if (sheetsStack != null) {
            for (int i = 0; i < sheetsStack.size(); ++i) {
                AttachedSheet sheet = sheetsStack.get(i);
                if (sheet instanceof StoryViewer && child == sheet.getWindowView()) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isBotView(View child) {
        if (sheetsStack != null) {
            for (int i = 0; i < sheetsStack.size(); ++i) {
                AttachedSheet sheet = sheetsStack.get(i);
                if (sheet instanceof BotWebViewAttachedSheet && child == sheet.getWindowView()) {
                    return true;
                }
            }
        }
        return false;
    }

    public void setKeyboardHeightFromParent(int keyboardHeight) {
        if (sheetsStack != null) {
            for (int i = 0; i < sheetsStack.size(); ++i) {
                AttachedSheet storyViewer = sheetsStack.get(i);
                if (storyViewer != null) {
                    storyViewer.setKeyboardHeightFromParent(keyboardHeight);
                }
            }
        }
    }

    public interface PreviewDelegate {
        void finishFragment();
    }

    public StoryViewer getOrCreateStoryViewer() {
        if (sheetsStack == null) {
            sheetsStack = new ArrayList<>();
        }
        StoryViewer storyViewer = null;
        if (!sheetsStack.isEmpty() && sheetsStack.get(sheetsStack.size() - 1) instanceof StoryViewer) {
            storyViewer = (StoryViewer) sheetsStack.get(sheetsStack.size() - 1);
        }
        if (storyViewer == null) {
            storyViewer = new StoryViewer(this);
            if (parentLayout != null && parentLayout.isSheet()) {
                storyViewer.fromBottomSheet = true;
            }
            sheetsStack.add(storyViewer);
            updateSheetsVisibility();
        }
        return storyViewer;
    }

    public StoryViewer getOrCreateStoryViewer(int account) {
        if (sheetsStack == null) {
            sheetsStack = new ArrayList<>();
        }
        StoryViewer storyViewer = null;
        if (!sheetsStack.isEmpty() && sheetsStack.get(sheetsStack.size() - 1) instanceof StoryViewer) {
            storyViewer = (StoryViewer) sheetsStack.get(sheetsStack.size() - 1);
        }
        if (storyViewer != null && storyViewer.currentAccount != account) {
            storyViewer.close(true);
            removeSheet(storyViewer);
            storyViewer = null;
        }
        if (storyViewer == null) {
            storyViewer = new StoryViewer(this);
            if (parentLayout != null && parentLayout.isSheet()) {
                storyViewer.fromBottomSheet = true;
            }
            sheetsStack.add(storyViewer);
            updateSheetsVisibility();
        }
        return storyViewer;
    }

    private @Nullable BaseFragmentSimpleGlass simpleGlass;

    /**
     * The colours of the glass of this screen's long-press menus ({@code ItemOptions}), the look of its header's menus;
     * null for the usual popup menus.
     */
    @Nullable
    public BlurredBackgroundColorProvider getItemOptionsGlassColors() {
        return null;
    }

    /** The background of this screen, the color of its simple glass where there is nothing under it. */
    protected int getSimpleGlassBackgroundColorKey() {
        return Theme.key_windowBackgroundGray;
    }

    protected BaseFragmentSimpleGlass getBaseSimpleGlass() {
        if (simpleGlass == null) {
            simpleGlass = new BaseFragmentSimpleGlass(glassEngine, () -> getThemedColor(getSimpleGlassBackgroundColorKey()));
        }
        return simpleGlass;
    }

    /**
     * A bulletin of this screen with the simple glass goes on its glass, like the header; its usual background stays on
     * other screens, or when the bulletin has a background of its own.
     */
    public void setupBulletinGlass(@NonNull Bulletin bulletin) {
        final Bulletin.Layout layout = bulletin.getLayout();
        if (simpleGlass == null || fragmentView == null || layout == null || !layout.canHaveGlassBackground()) {
            return;
        }
        final BlurredBackgroundDrawable glass = simpleGlass.factory.create(layout)
            .setColorProvider(BlurredBackgroundProviderImpl.bulletin(getResourceProvider()))
            .setRadius(dp(bulletin.isPillStyle() ? 24 : 16));
        layout.setGlassBackground(glass, () -> glassEngine.unregisterDrawable(glass));
    }

    /**
     * A glass of the parent over this fragment, e.g. the tabs, on the capture of the simple glass: its area in the
     * coordinates of the fragment's view, null for none. Does nothing without the simple glass.
     */
    public void setParentGlass(@Nullable RectF position, @Nullable Runnable onCaptured) {
        if (simpleGlass != null) {
            glassEngine.setExternalCapturePosition(position);
            simpleGlass.setOnCaptured(onCaptured);
        }
    }

    private ViewGroup listViewForSimpleGlass;

    @Nullable
    protected RecyclerListView getListViewForSimpleGlass() {
        return null;
    }

    @Nullable
    protected SectionsScrollView getScrollViewForSimpleGlass() {
        return null;
    }


    public void setTitleOverlayTextIfActionBarAttached(String title, int titleId, Runnable action) {
        if (actionBar != null && actionBar.shouldAddToContainer()) {
            setTitleOverlayText(title, titleId, action);
        }
    }

    public void setTitleOverlayText(String title, int titleId, Runnable action) {
        if (actionBar != null) {
            actionBar.setTitleOverlayText(title, titleId, action);
        }
    }

    public void removeSheet(BaseFragment.AttachedSheet sheet) {
        if (sheetsStack == null) return;
        sheetsStack.remove(sheet);
        updateSheetsVisibility();
    }

    public void addSheet(BaseFragment.AttachedSheet sheet) {
        if (sheetsStack == null) {
            sheetsStack = new ArrayList<>();
        }
        StoryViewer storyViewer = getLastStoryViewer();
        if (storyViewer != null) {
            storyViewer.listenToAttachedSheet(sheet);
        }
        sheetsStack.add(sheet);
        updateSheetsVisibility();
    }

    public StoryViewer createOverlayStoryViewer() {
        if (sheetsStack == null) {
            sheetsStack = new ArrayList<>();
        }
        StoryViewer storyViewer = new StoryViewer(this);
        if (parentLayout != null && parentLayout.isSheet()) {
            storyViewer.fromBottomSheet = true;
        }
        sheetsStack.add(storyViewer);
        updateSheetsVisibility();
        return storyViewer;
    }

    public ArticleViewer getArticleViewer() {
        if (getLastSheet() instanceof ArticleViewer.Sheet && getLastSheet().isShown()) {
            return ((ArticleViewer.Sheet) getLastSheet()).getArticleViewer();
        }
        if (
            parentLayout instanceof ActionBarLayout &&
            ((ActionBarLayout) parentLayout).getSheetFragment(false) != null &&
            ((ActionBarLayout) parentLayout).getSheetFragment(false).getLastSheet() instanceof ArticleViewer.Sheet
        ) {
            ArticleViewer.Sheet lastSheet = (ArticleViewer.Sheet) ((ActionBarLayout) parentLayout).getSheetFragment(false).getLastSheet();
            if (lastSheet.isShown()) {
                return lastSheet.getArticleViewer();
            }
        }
        return null;
    }

    public ArticleViewer createArticleViewer(boolean forceRecreate) {
        if (sheetsStack == null) {
            sheetsStack = new ArrayList<>();
        }
        if (!forceRecreate) {
            if (getLastSheet() instanceof ArticleViewer.Sheet && getLastSheet().isShown()) {
                return ((ArticleViewer.Sheet) getLastSheet()).getArticleViewer();
            }
            if (
                parentLayout instanceof ActionBarLayout &&
                ((ActionBarLayout) parentLayout).getSheetFragment(false) != null &&
                ((ActionBarLayout) parentLayout).getSheetFragment(false).getLastSheet() instanceof ArticleViewer.Sheet
            ) {
                ArticleViewer.Sheet lastSheet = (ArticleViewer.Sheet) ((ActionBarLayout) parentLayout).getSheetFragment(false).getLastSheet();
                if (lastSheet.isShown()) {
                    return lastSheet.getArticleViewer();
                }
            }
        }
        ArticleViewer articleViewer = ArticleViewer.makeSheet(this);
        addSheet(articleViewer.sheet);
        BottomSheetTabDialog.checkSheet(articleViewer.sheet);
        return articleViewer;
    }

    public void onBottomSheetCreated() {

    }

    public static class BottomSheetParams {
        public boolean transitionFromLeft;
        public boolean allowNestedScroll;
        public Runnable onDismiss;
        public Runnable onOpenAnimationFinished;
        public Runnable onPreFinished;
        public boolean occupyNavigationBar;
    }

    public EdgeToEdgeSupportMode getEdgeToEdgeSupportMode() {
        return isSupportEdgeToEdge() ?
            EdgeToEdgeSupportMode.VERTICAL :
            EdgeToEdgeSupportMode.NONE;
    }

    @Deprecated
    public boolean isSupportEdgeToEdge() {
        // warn: overridden method must return a constant
        return false;
    }

    public boolean drawEdgeNavigationBar() {
        return isSupportEdgeToEdge();
    }

    protected Insets mSystemInsets = Insets.NONE;

    /**
     * The top inset of a simple glass list: the header's. A header occupying the status bar keeps its row under it even
     * where the window gives the fragment no top inset (a sheet), and the list starts under that row.
     */
    protected int getSimpleGlassTopInset() {
        if (simpleActionBar != null && simpleActionBar.getOccupyStatusBar()) {
            return Math.max(mSystemInsets.top, AndroidUtilities.statusBarHeight);
        }
        return mSystemInsets.top;
    }

    public WindowInsetsCompat onInsetsInternal(@NonNull View view, @NonNull WindowInsetsCompat windowInsets) {
        // stable: bars hidden over the fragment (the photo viewer hiding its controls) do not move its content
        // away from the headers, which keep their place under the status bar
        final Insets insets = AndroidUtilities.getDefaultWindowInsets(windowInsets, false);
        mSystemInsets = insets;
        if (listViewForSimpleGlass != null) {
            BaseFragmentSimpleGlass.setListViewParams(listViewForSimpleGlass, getSimpleGlassTopInset(), mSystemInsets.bottom, ActionBar.getCurrentActionBarHeight(), 0);
        }
        if (navigationBarFadeView != null) {
            final int visibility = mSystemInsets.bottom >= dp(40) ? View.VISIBLE : View.GONE;
            navigationBarFadeView.getLayoutParams().height = mSystemInsets.bottom;
            navigationBarFadeView.setVisibility(visibility);
        }

        onInsets(insets.left, insets.top, insets.right, bottomInset = insets.bottom);
        return WindowInsetsCompat.CONSUMED;
    }

    private int bottomInset;
    public int getBottomInset() {
        return bottomInset;
    }

    public void onInsets(int left, int top, int right, int bottom) {

    }


    private Bulletin.Delegate bulletinDelegate;

    public void setBulletinDelegate(Bulletin.Delegate bulletinDelegate) {
        this.bulletinDelegate = bulletinDelegate;
    }

    public Bulletin.Delegate getBulletinDelegate() {
        return bulletinDelegate;
    }


    protected void dumpCanvas() {
        AndroidUtilities.dumpCanvas(fragmentView);
    }
}
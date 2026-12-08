package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.telegram.messenger.R;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.TranslateAlert2;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** [NEWS-TRANSLATE] Language menu with a pinned search: single choice (the target) or multiple (Don't translate). */
public class NewsLanguageMenu {

    /** With the keyboard open the menu ends 8dp above it, moving up only as far as ~4.5 result rows need. */
    private static void followKeyboard(ItemOptions o, LinearLayout column, int fullHeight) {
        final int needed = Math.min(fullHeight, dp(48) + 1 + dp(48 * 4.5f));
        final int[] state = new int[] {Integer.MIN_VALUE, 0}; // keyboard top applied, menu's resting top
        final float[] now = new float[] {0, fullHeight};
        final android.animation.ValueAnimator[] anim = new android.animation.ValueAnimator[1];
        column.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (!column.isAttachedToWindow()) {
                    column.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    return;
                }
                if (state[1] == 0) {
                    final int[] loc = new int[2];
                    column.getLocationOnScreen(loc);
                    state[1] = loc[1];
                }
                // the popup window moves with the menu, so the keyboard is read once from its insets
                final androidx.core.view.WindowInsetsCompat insets = androidx.core.view.ViewCompat.getRootWindowInsets(column);
                final boolean keyboard = insets != null && insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                int keyboardTop = Integer.MAX_VALUE;
                if (keyboard) {
                    if (state[0] != Integer.MAX_VALUE && state[0] != Integer.MIN_VALUE) return;
                    final int overlap = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom;
                    if (overlap <= 0) return;
                    final View root = column.getRootView();
                    final int[] rootLoc = new int[2];
                    root.getLocationOnScreen(rootLoc);
                    keyboardTop = rootLoc[1] + root.getHeight() - overlap;
                }
                if (keyboardTop == state[0]) return;
                state[0] = keyboardTop;
                float toY = 0, toH = fullHeight;
                if (keyboard) {
                    final int top = state[1];
                    final int avail = keyboardTop - dp(8) - top;
                    if (avail < fullHeight) {
                        toH = Math.max(avail, needed);
                        if (avail < needed) {
                            final int headerBottom = org.telegram.messenger.AndroidUtilities.statusBarHeight + org.telegram.ui.ActionBar.ActionBar.getCurrentActionBarHeight() + dp(8);
                            final int shift = Math.max(0, Math.min(needed - avail, top - headerBottom));
                            toY = -shift;
                            toH = Math.min(fullHeight, avail + shift);
                        }
                    }
                }
                if (anim[0] != null) anim[0].cancel();
                final float fromY = now[0], fromH = now[1], ty = toY, th = toH;
                if (fromY == ty && fromH == th) return;
                anim[0] = android.animation.ValueAnimator.ofFloat(0, 1);
                anim[0].addUpdateListener(a -> {
                    final float t = (float) a.getAnimatedValue();
                    now[0] = fromY + (ty - fromY) * t;
                    now[1] = fromH + (th - fromH) * t;
                    o.setTranslationY(now[0]);
                    column.getLayoutParams().height = Math.round(now[1]);
                    column.requestLayout();
                });
                anim[0].setDuration(250);
                anim[0].setInterpolator(new org.telegram.ui.Components.CubicBezierInterpolator(0.2, 0, 0, 1));
                anim[0].start();
            }
        });
    }

    /**
     * The target's menu. The anchor (the language selector, its arrow on the right) is lifted over the dim as the menu
     * shows.
     */
    public static void showSingle(BaseFragment fragment, View anchor, String current, Utilities.Callback<String> onPick) {
        show(fragment, anchor, current, null, onPick, null);
    }

    public static void showMulti(BaseFragment fragment, View anchor, String exclude, Set<String> checked, Utilities.Callback<HashSet<String>> onClose) {
        show(fragment, anchor, exclude, new HashSet<>(checked), null, onClose);
    }

    /**
     * Ordered as the chat's translate panel orders them: the current (and checked) ones, the suggested languages (the
     * app's and the device's, the chats' Do Not Translate ones, the keyboards'), then every language.
     */
    private static void show(BaseFragment fragment, View anchor, String current, HashSet<String> checked,
                             Utilities.Callback<String> onPick, Utilities.Callback<HashSet<String>> onClose) {
        final Context context = fragment.getContext();
        if (context == null) return;
        final Theme.ResourcesProvider rp = fragment.getResourceProvider();
        final boolean multi = checked != null;
        final ItemOptions o = ItemOptions.makeOptions(fragment, anchor);
        // no max height: the popup would size its inner layout to exactly that, padding included, and cut the list's
        // last rows (the column below has its own height)
        o.setBlur(false, true);
        o.setMenuGlassRadius(dp(16));
        // the More menu opens under its chip when ~4 rows fit there, else over it
        int belowRoom = 0;
        if (multi) {
            final int[] at = new int[2];
            anchor.getLocationOnScreen(at);
            final android.graphics.Rect frame = new android.graphics.Rect();
            anchor.getWindowVisibleDisplayFrame(frame);
            belowRoom = frame.bottom - dp(8) - (at[1] + anchor.getHeight() + dp(6));
        }
        final boolean multiBelow = multi && belowRoom >= dp(48) + 1 + dp(48 * 4);
        if (multi) {
            o.setGravity(android.view.Gravity.RIGHT);
            final int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            final int chipRight = loc[0] + anchor.getWidth();
            final int screenWidth = anchor.getRootView().getWidth();
            final int right = Math.min(screenWidth - dp(12), Math.max(dp(12) + dp(220), chipRight));
            if (multiBelow) {
                // on top of the scrim the menu is placed from the chip's top: it goes under the chip and a gap
                o.forceBelow(true);
                o.translate(right - chipRight, anchor.getHeight() + dp(6));
            } else {
                o.forceTop(true);
                o.translate(right - chipRight, -dp(6) + dp(8));
            }
        } else {
            // the selector stands lifted over the dim, the menu under it; it is never flipped above it
            o.forceBelow(true);
            o.setGravity(android.view.Gravity.LEFT);
            // on top of the scrim the menu is placed from the selector's top: it goes under the lifted selector, its
            // padding and a gap, and a little left of it
            // the selector reaches 6dp back over "to" (its own pressed background): the scrim starts inside it
            // the scrim around the language: 4dp before it, 2dp over and under, the arrows' box 1dp cut on the right (the
            // selector's own padding is 6, 1, 2, 1)
            final int scrimPadY = dp(1);
            o.translate(-dp(16), anchor.getHeight() + scrimPadY + dp(6));
            o.setViewAdditionalOffsets(-dp(2), scrimPadY, -dp(3), scrimPadY);
            o.setScrimViewBackground(Theme.createRoundRectDrawable(dp(10), Theme.getColor(Theme.key_windowBackgroundWhite, rp)));
        }
        o.setDrawScrim(!multi);
        o.setOnTopOfScrim();
        o.setDimAlpha(0x33);
        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        final int textColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, rp);
        final int iconColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, rp);
        o.needsFocus();
        final android.widget.FrameLayout searchRow = new android.widget.FrameLayout(context);
        final android.widget.ImageView searchIcon = new android.widget.ImageView(context);
        searchIcon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        searchIcon.setImageResource(R.drawable.outline_search_1_24);
        // the search field's colour (FragmentSearchField): windowBackgroundWhiteGrayIcon is dark in this theme
        final int fieldIconColor = Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp), .6f);
        searchIcon.setColorFilter(fieldIconColor, android.graphics.PorterDuff.Mode.MULTIPLY);
        searchRow.addView(searchIcon, LayoutHelper.createFrame(24, 24, android.view.Gravity.LEFT | android.view.Gravity.CENTER_VERTICAL, 16, 0, 0, 0));
        final EditTextBoldCursor search = new EditTextBoldCursor(context);
        search.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        search.setTextColor(textColor);
        search.setHintText(getString(R.string.Search));
        search.setHintColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
        search.setCursorColor(Theme.getColor(Theme.key_featuredStickers_addButton, rp));
        search.setCursorSize(dp(18));
        search.setCursorWidth(1.5f);
        search.setBackground(null);
        search.setPadding(0, 0, 0, 0);
        search.setSingleLine(true);
        search.setMaxLines(1);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.LEFT);
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                org.telegram.messenger.AndroidUtilities.hideKeyboard(search);
                return true;
            }
            return false;
        });
        searchRow.addView(search, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, android.view.Gravity.FILL, 52, 0, 40, 0));
        final android.widget.ImageView clearButton = new android.widget.ImageView(context);
        clearButton.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        clearButton.setImageResource(R.drawable.miniplayer_close);
        clearButton.setColorFilter(fieldIconColor, android.graphics.PorterDuff.Mode.MULTIPLY);
        clearButton.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(textColor, .12f), Theme.RIPPLE_MASK_CIRCLE_20DP));
        clearButton.setContentDescription(getString(R.string.ClearButton));
        clearButton.setVisibility(View.GONE);
        clearButton.setOnClickListener(v -> search.setText(""));
        searchRow.addView(clearButton, LayoutHelper.createFrame(32, 32, android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        column.addView(searchRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        final View searchDivider = new View(context);
        searchDivider.setBackgroundColor(Theme.getColor(Theme.key_divider, rp));
        column.addView(searchDivider, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, 1));
        // the popup wraps its menu in a scroll view of its own, which took the drag and moved only by its padding:
        // the list claims a drag it can scroll
        final ScrollView scrollView = new ScrollView(context) {
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
                if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && getParent() != null && (canScrollVertically(1) || canScrollVertically(-1))) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return super.dispatchTouchEvent(ev);
            }
        };
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(list);
        column.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));
        final Runnable fill = () -> {
            list.removeAllViews();
            final String q = search.getText().toString().trim().toLowerCase();
            final HashSet<String> shownTop = new HashSet<>();
            final ArrayList<TranslateController.Language> all = TranslateController.getLanguages();
            if (q.isEmpty()) {
                // the current and checked ones, the suggested languages, a gap, then every language
                ArrayList<String> top = new ArrayList<>();
                if (current != null) top.add(current);
                if (multi) for (TranslateController.Language l : all) if (checked.contains(l.code) && !top.contains(l.code)) top.add(l.code);
                for (TranslateController.Language l : TranslateController.getSuggestedLanguages(null)) {
                    if (l.code != null && !top.contains(l.code)) top.add(l.code);
                }
                for (String code : top) {
                    addItem(o, list, rp, code, name(code), multi, checked, current, onPick);
                    shownTop.add(code);
                }
                if (!top.isEmpty()) {
                    list.addView(new ActionBarPopupWindow.GapView(list.getContext(), rp), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
                }
            }
            for (TranslateController.Language l : all) {
                if (q.isEmpty() && shownTop.contains(l.code)) continue;
                if (!q.isEmpty()) {
                    String a = l.displayName == null ? "" : l.displayName.toLowerCase();
                    String b = l.ownDisplayName == null ? "" : l.ownDisplayName.toLowerCase();
                    if (!a.contains(q) && !b.contains(q) && !(l.code != null && l.code.equalsIgnoreCase(q))) continue;
                }
                addItem(o, list, rp, l.code, l.displayName, multi, checked, current, onPick);
            }
        };
        fill.run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                clearButton.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                fill.run();
                scrollView.scrollTo(0, 0);
            }
        });
        o.setOnDismiss(() -> {
            org.telegram.messenger.AndroidUtilities.hideKeyboard(search);
            if (multi && onClose != null) onClose.run(checked);
        });
        int height = dp(384);
        if (multiBelow) {
            height = Math.min(height, belowRoom);
        } else if (!multi) {
            final int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            final android.graphics.Rect frame = new android.graphics.Rect();
            anchor.getWindowVisibleDisplayFrame(frame);
            final int bottom = frame.bottom - dp(8);
            height = Math.max(dp(48 * 3), Math.min(height, bottom - (loc[1] + anchor.getHeight() + dp(2) + dp(6))));
        }
        o.addView(column, new LinearLayout.LayoutParams(dp(220), height));
        o.show();
        followKeyboard(o, column, height);
    }

    private static String name(String code) {
        String n = TranslateAlert2.appLanguageNameCapital(code);
        return n == null ? code : n;
    }

    private static void addItem(ItemOptions o, LinearLayout list, Theme.ResourcesProvider rp, String code, CharSequence text,
                                boolean multi, HashSet<String> checked, String current, Utilities.Callback<String> onPick) {
        final int textColorKey = Theme.key_actionBarDefaultSubmenuItem, iconColorKey = Theme.key_actionBarDefaultSubmenuItemIcon;
        final ActionBarMenuSubItem item = new ActionBarMenuSubItem(list.getContext(), false, false, false, rp);
        item.setPadding(dp(16), 0, dp(15), 0);
        item.setText(text);
        item.getTextView().setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        item.setColors(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp), Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp));
        item.setSelectorColor(Theme.multAlpha(Theme.getColor(textColorKey, rp), .12f));
        final Runnable applyCheck = () -> {
            boolean on = TextUtils.equals(code, current) || multi && checked.contains(code);
            item.setRightIcon(on ? R.drawable.news_menu_check : 0);
            // MULTIPLY can't lighten the dark glyph
            if (on && item.getRightIcon() != null) {
                item.getRightIcon().setColorFilter(new android.graphics.PorterDuffColorFilter(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp), android.graphics.PorterDuff.Mode.SRC_IN));
            }
            // setRightIcon resets the padding
            item.setPadding(dp(16), 0, dp(15), 0);
        };
        applyCheck.run();
        if (multi) {
            item.setOnClickListener(v -> {
                if (TextUtils.equals(code, current)) return;
                if (!checked.remove(code)) checked.add(code);
                applyCheck.run();
            });
        } else {
            final boolean isCurrent = TextUtils.equals(code, current);
            item.setOnClickListener(v -> {
                o.dismiss();
                if (!isCurrent && onPick != null) onPick.run(code);
            });
        }
        list.addView(item, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }
}

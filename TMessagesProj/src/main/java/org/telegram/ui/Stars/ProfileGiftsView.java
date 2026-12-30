package org.telegram.ui.Stars;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;
import static org.telegram.ui.Stars.StarsController.findAttribute;

import android.animation.TimeInterpolator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.ButtonBounce;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.ProfileActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * The pinned gifts around the profile's avatar. On Android 13+ with a GPU of the high class they are glass drops of liquid ({@link GiftDropShader})
 * going round the avatar as round a sphere: each on its own tilted orbit, larger and over the avatar in front of it,
 * smaller, shaded and under it behind it (the front ones are drawn by {@link #getFrontLayer()}, above the avatar). On the
 * others, flat gifts in fixed places around it.
 */
public class ProfileGiftsView extends View implements NotificationCenter.NotificationCenterDelegate {

    /** Bubbles or flat gifts, see {@link #setBubbles}. */
    private boolean bubbles = bubblesSupported();

    /** The drops need Android 13+ and a GPU of the high class: their shaders cost too much on the others. */
    private static boolean bubblesSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SharedConfig.getDevicePerformanceClass() >= SharedConfig.PERFORMANCE_CLASS_HIGH;
    }
    /** The bubble, in dp: its radius, the width of its glow, the gift in it. */
    private static final float BUBBLE_RADIUS = 21, BUBBLE_GLOW = 10, BUBBLE_GIFT = 26;
    /** How fast the liquid flows, in its phase a second; how much the edge breathes at rest; the rings' turn, rad/s. */
    private static final float DROP_FLOW_SPEED = 0.9f, DROP_WOBBLE = 1.05f, DROP_CRUISE = 0.35f;
    /** The shade of a drop behind the avatar, at its farthest (dp behind the avatar's plane for the whole of it). */
    private static final float DROP_DIM = 0.08f, DROP_DIM_DEPTH = 100;
    /** The system's animations are off: the rings stand and no spring overshoots. Read on attach. */
    private boolean reduceMotion;
    private final int currentAccount;
    private final long dialogId;
    private final View avatarContainer;
    private final ProfileActivity.AvatarImageView avatarImage;
    private final Theme.ResourcesProvider resourcesProvider;

    private boolean active = true;
    public void setActive(boolean f) {
        this.active = f;
    }

    public ProfileGiftsView(Context context, int currentAccount, long dialogId, @NonNull View avatarContainer, ProfileActivity.AvatarImageView avatarImage, Theme.ResourcesProvider resourcesProvider) {
        super(context);

        this.currentAccount = currentAccount;
        this.dialogId = dialogId;

        this.avatarContainer = avatarContainer;
        this.avatarImage = avatarImage;

        this.resourcesProvider = resourcesProvider;
    }

    private View frontLayer;

    /** Flat gifts in fixed places instead of the bubbles (where the device can draw them); before the gifts are loaded. */
    public void setBubbles(boolean enabled) {
        bubbles = bubblesSupported() && enabled;
        updateListening();
    }

    /** The header's colour at its centre, 0 for a standard header: only a coloured one goes dark in the club. */
    public void setClubColor(IntSupplier clubColor) {
        this.clubColor = clubColor;
    }

    private void updateListening() {
        final boolean listen = bubbles && isAttachedToWindow();
        if (listening != listen) {
            listening = listen;
            if (listen) {
                pulse.acquire();
            } else {
                pulse.release();
                setAvatarBeat(1f);
            }
        }
    }

    /** The avatar's scale on the beat. */
    private void setAvatarBeat(float scale) {
        if (avatarBeat != scale) {
            avatarBeat = scale;
            // round the middle while it beats; the avatar keeps its corner pivot otherwise
            avatarImage.setPivotX(scale == 1f ? 0 : avatarImage.getWidth() / 2f);
            avatarImage.setPivotY(scale == 1f ? 0 : avatarImage.getHeight() / 2f);
            avatarImage.setScaleX(scale);
            avatarImage.setScaleY(scale);
        }
    }

    /** The bubbles in front of the avatar, to be added right above it; null where the gifts are flat. */
    public View getFrontLayer() {
        if (!bubbles) {
            return null;
        }
        if (frontLayer == null) {
            frontLayer = new View(getContext()) {
                @Override
                protected void onDraw(@NonNull Canvas canvas) {
                    if (ProfileGiftsView.this.getVisibility() != VISIBLE) {
                        return;
                    }
                    final float alpha = ProfileGiftsView.this.getAlpha();
                    if (alpha <= 0f) {
                        return;
                    }
                    if (alpha < 1f) {
                        canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), (int) (0xFF * alpha));
                    }
                    drawBubbles(canvas, true);
                    if (alpha < 1f) {
                        canvas.restore();
                    }
                }
            };
        }
        return frontLayer;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (frontLayer != null) {
            frontLayer.invalidate();
        }
    }

    @Override
    public void setAlpha(float alpha) {
        super.setAlpha(alpha);
        if (frontLayer != null) {
            frontLayer.invalidate();
        }
    }

    public float expandProgress, collapseProgress;
    public boolean isOpening;

    public void setExpandProgress(float progress) {
        if (this.expandProgress != progress) {
            this.expandProgress = progress;
            invalidate();
        }
    }

    public void setCollapseProgress(float progress, boolean isOpening) {
        this.isOpening = isOpening;
        float newProgress = Utilities.clamp01((progress - 0.3f) / 0.7f);
        if (this.collapseProgress != newProgress) {
            this.collapseProgress = newProgress;
            invalidate();
        }
    }

    private float actionBarProgress;

    public void setActionBarActionMode(float progress) {
//        if (Theme.isCurrentThemeDark()) {
//            return;
//        }
        actionBarProgress = progress;
        invalidate();
    }


    private float left, right, cy;
    private float expandY, maxExpandY;
    private final AnimatedFloat rightAnimated = new AnimatedFloat(this, 0, 350, CubicBezierInterpolator.EASE_OUT_QUINT);

    public void setBounds(float left, float right, float cy, boolean animated, int maxExpandY) {
        boolean changed = Math.abs(left - this.left) > 0.1f || Math.abs(right - this.right) > 0.1f || Math.abs(cy - this.cy) > 0.1f;
        this.left = left;
        this.right = right;
        if (!animated) {
            this.rightAnimated.set(this.right, true);
        }
        this.cy = cy;
        this.maxExpandY = maxExpandY + cy;
        if (changed) {
            invalidate();
        }
    }

    public void setExpandCoords(float y) {
        this.expandY = y;
        invalidate();
    }

    private float progressToInsets = 1f;

    public void setProgressToStoriesInsets(float progressToInsets) {
        if (this.progressToInsets == progressToInsets) {
            return;
        }
        this.progressToInsets = progressToInsets;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        reduceMotion = AndroidUtilities.getAnimatorDurationScale() == 0f;

        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.starUserGiftsLoaded);

        for (Gift gift : gifts) {
            gift.emojiDrawable.addView(this);
            if (gift.symbol != null) {
                gift.symbol.attach(this);
            }
        }

        update();
        updateListening();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        updateListening();

        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starUserGiftsLoaded);

        for (Gift gift : gifts) {
            gift.emojiDrawable.removeView(this);
            if (gift.symbol != null) {
                gift.symbol.detach(this);
            }
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starUserGiftsLoaded) {
            if ((long) args[0] == dialogId) {
                update();
            }
        }
    }

    public final class Gift {

        public final long id;
        public final TLRPC.Document document;
        public final long documentId;
        public final int color;
        public final String slug;
        private final TLRPC.Document patternDocument;
        private StarsReactionsSheet.Particles particles;

        public int position = -1;

        public Gift(TL_stars.TL_starGiftUnique gift) {
            id = gift.id;
            document = gift.getDocument();
            documentId = document == null ? 0 : document.id;
            final TLGen_StarGiftAttribute_starGiftAttributeBackdrop backdrop = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributeBackdrop.class);
            color = backdrop.center_color | 0xFF000000;
            slug = gift.slug;
            final TLGen_StarGiftAttribute_starGiftAttributePattern pattern = findAttribute(gift.attributes, TLGen_StarGiftAttribute_starGiftAttributePattern.class);
            patternDocument = pattern == null ? null : pattern.document;
            initParticles();
        }

        public Gift(TLRPC.TL_emojiStatusCollectible status) {
            id = status.collectible_id;
            document = null;
            documentId = status.document_id;
            color = status.center_color | 0xFF000000;
            slug = status.slug;
            patternDocument = null;
            initParticles();
        }

        private void initParticles() {
            particles = new StarsReactionsSheet.Particles(StarsReactionsSheet.Particles.TYPE_RADIAL, 6);
            final float gsz = dp(36);
            particles.bounds.set(-gsz / 2.0f, -gsz / 2.0f, gsz / 2.0f, gsz / 2.0f);
        }

        public boolean equals(Gift b) {
            return b != null && b.id == id;
        }

        public RadialGradient gradient;
        public final Matrix gradientMatrix = new Matrix();
        public Paint gradientPaint;
        /** The drop's shaders, Android 13+. */
        public GiftDropShader drop;
        public AnimatedEmojiDrawable emojiDrawable;
        public AnimatedFloat animatedFloat;

        public final RectF bounds = new RectF();
        public final ButtonBounce bounce = new ButtonBounce(ProfileGiftsView.this);

        public void copy(Gift b) {
            gradient = b.gradient;
            emojiDrawable = b.emojiDrawable;
            gradientPaint = b.gradientPaint;
            drop = b.drop;
            sparkles = b.sparkles;
            symbol = b.symbol;
            hasIcon = b.hasIcon;
            animatedFloat = b.animatedFloat;
            particles = b.particles;
            position = b.position;
        }

        public void draw(
                Canvas canvas,
                float cx, float cy,
                float ascale, float rotate,
                float alpha,
                float gradientAlpha
        ) {
            if (alpha <= 0.0f) return;
            final float gsz = dp(45);
            bounds.set(cx - gsz / 2, cy - gsz / 2, cx + gsz / 2, cy + gsz / 2);
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(rotate);
            final float scale = ascale * bounce.getScale(0.1f);
            canvas.scale(scale, scale);
            particles.process();
            particles.draw(canvas, color, alpha);
            if (gradientPaint != null) {
                gradientPaint.setAlpha((int) (0xFF * alpha * gradientAlpha));
                canvas.drawRect(-gsz / 2.0f, -gsz / 2.0f, gsz / 2.0f, gsz / 2.0f, gradientPaint);
            }
            if (emojiDrawable != null) {
                final int sz = dp(24);
                emojiDrawable.setBounds(-sz / 2, -sz / 2, sz / 2, sz / 2);
                emojiDrawable.setAlpha((int) (0xFF * alpha));
                emojiDrawable.draw(canvas);
            }
            canvas.restore();
        }

        /* Where the drop is this frame, see layoutBubbles: its centre (px), radius and depth (dp, below 0 behind the avatar) */
        float bubbleX, bubbleY, bubbleRadius, bubbleZ, bubbleOrder, bubbleAlpha;
        ProfileGiftOrbit.Satellite satellite;
        ProfileGiftSparkles sparkles;
        ProfileGiftSymbol symbol;
        boolean hasIcon;

        void drawBubble(Canvas canvas, GiftDropShader.Backdrop backdrop) {
            // a drop's first frame has no size yet: its shaders divide by the radius, the lens would spill over the header
            if (bubbleAlpha <= 0f || bubbleRadius < 0.5f) return;
            final float dpScale = AndroidUtilities.density;
            final float radius = bubbleRadius;
            final float r = radius * dpScale;
            bounds.set(bubbleX - r, bubbleY - r, bubbleX + r, bubbleY + r);
            // RuntimeShader throws on software canvases
            final boolean liquid = drop != null && canvas.isHardwareAccelerated();
            if (liquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                final ProfileGiftOrbit.Satellite s = satellite;
                final float grow = s == null ? 0f : (float) s.grow;
                if (!hasIcon && symbol != null) {
                    final Bitmap atlas = symbol.atlas();
                    if (atlas != null) {
                        drop.setIcon(atlas);
                        hasIcon = true;
                    }
                }
                drop.setStars(starsData, sparkles.pack(starsData, radius, dropTime, grow, orbit.throb()));
                final float dim = DROP_DIM * Utilities.clamp01(-bubbleZ / DROP_DIM_DEPTH);
                final float liquidness = s == null ? 1f : (float) s.liquid;
                final float wobble = DROP_WOBBLE * (1f - 0.45f * Utilities.clamp01(grow)) * liquidness;
                // in the club the drops glow neon
                final float glow = (float) Math.min(s == null ? 0 : s.glow, 1.4) * (1f + 1.3f * night) + 0.25f * night;
                if (s != null) {
                    drop.set(radius, 1f / dpScale, dropTime, dropFlow, wobble, dim, glow, 1f + grow, (float) s.pullX, (float) s.pullY, (float) s.squashX, (float) s.squashY, bubbleAlpha);
                } else {
                    drop.set(radius, 1f / dpScale, dropTime, dropFlow, wobble, dim, glow, 1f, 0f, 0f, 0f, 0f, bubbleAlpha);
                }
                if (backdrop != null) {
                    drop.drawLens(canvas, backdrop.node, bubbleX, bubbleY, radius, dpScale, clubDim());
                }
                canvas.save();
                canvas.translate(bubbleX, bubbleY);
                canvas.scale(dpScale, dpScale);
                canvas.drawCircle(0, 0, drop.bodyReach(), drop.body);
                canvas.restore();
            } else {
                canvas.save();
                canvas.translate(bubbleX, bubbleY);
                final float scale = radius / BUBBLE_RADIUS;
                canvas.scale(scale, scale);
                if (gradientPaint != null) {
                    gradientPaint.setAlpha((int) (0xFF * bubbleAlpha));
                    canvas.drawCircle(0, 0, dp(BUBBLE_RADIUS) + dp(BUBBLE_GLOW), gradientPaint);
                }
                particles.process();
                particles.draw(canvas, Theme.multAlpha(0xFFFFFFFF, 0.9f), bubbleAlpha);
                canvas.restore();
            }
            if (emojiDrawable != null) {
                canvas.save();
                canvas.translate(bubbleX, bubbleY);
                final int side = (int) (r * BUBBLE_GIFT / BUBBLE_RADIUS);
                if (liquid) {
                    // the gift floats in the liquid, swaying ±5°
                    final float t = dropTime;
                    canvas.translate(r * 0.07f * (float) Math.sin(t * 0.43f), r * (0.06f * (float) Math.sin(t * 0.61f + 1f) + 0.03f * (float) Math.sin(t * 1.1f)));
                    canvas.rotate(5f * (float) Math.sin(t * 0.5f));
                }
                emojiDrawable.setBounds(-side / 2, -side / 2, side / 2, side / 2);
                emojiDrawable.setAlpha((int) (0xFF * bubbleAlpha));
                emojiDrawable.draw(canvas);
                canvas.restore();
            }
            if (liquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                canvas.save();
                canvas.translate(bubbleX, bubbleY);
                canvas.scale(dpScale, dpScale);
                final float reach = radius * 1.1f;
                canvas.drawRect(-reach, -reach, reach, reach, drop.front);
                canvas.restore();
            }
        }
    }

    private StarsController.GiftsList list;

    public final ArrayList<Gift> oldGifts = new ArrayList<>();
    public final ArrayList<Gift> gifts = new ArrayList<>();
    public final HashSet<Long> giftIds = new HashSet<>();
    public int maxCount;

    public void update() {
        if (!MessagesController.getInstance(currentAccount).config.enableGiftsInProfile.get()) {
            return;
        }

        maxCount = MessagesController.getInstance(currentAccount).config.stargiftsPinnedToTopLimit.get();
        oldGifts.clear();
        oldGifts.addAll(gifts);
        gifts.clear();
        giftIds.clear();

        final TLRPC.EmojiStatus emojiStatus;
        if (dialogId >= 0) {
            final TLGen_User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
            emojiStatus = user == null ? null : user.emoji_status;
        } else {
            final TLGen_User chat = MessagesController.getInstance(currentAccount).getUser(-dialogId);
            emojiStatus = chat == null ? null : chat.emoji_status;
        }
        if (emojiStatus instanceof TLRPC.TL_emojiStatusCollectible) {
            giftIds.add(((TLRPC.TL_emojiStatusCollectible) emojiStatus).collectible_id);
        }
        list = StarsController.getInstance(currentAccount).getProfileGiftsList(dialogId);
        if (list != null) {
            for (int i = 0; i < list.gifts.size(); i++) {
                final TLGen_SavedStarGift savedGift = list.gifts.get(i);
                if (!savedGift.unsaved && savedGift.pinned_to_top && savedGift.gift instanceof TL_stars.TL_starGiftUnique) {
                    final Gift gift = new Gift((TL_stars.TL_starGiftUnique) savedGift.gift);
                    if (!giftIds.contains(gift.id)) {
                        gifts.add(gift);
                        giftIds.add(gift.id);
                    }
                }
            }
        }

        boolean changed = false;
        if (gifts.size() != oldGifts.size()) {
            changed = true;
        } else for (int i = 0; i < gifts.size(); i++) {
            if (!gifts.get(i).equals(oldGifts.get(i))) {
                changed = true;
                break;
            }
        }

        for (int i = 0; i < gifts.size(); i++) {
            final Gift g = gifts.get(i);
            Gift oldGift = null;
            for (int j = 0; j < oldGifts.size(); ++j) {
                if (oldGifts.get(j).id == g.id) {
                    oldGift = oldGifts.get(j);
                    break;
                }
            }

            if (oldGift != null) {
                g.copy(oldGift);
            } else {
                g.gradient = new RadialGradient(0, 0, dp(22.5f), new int[]{g.color, Theme.multAlpha(g.color, 0.0f)}, new float[]{0, 1}, Shader.TileMode.CLAMP);
                g.gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                g.gradientPaint.setShader(g.gradient);
                if (bubbles && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.drop = GiftDropShader.create(g.color);
                    g.sparkles = new ProfileGiftSparkles(g.id);
                    if (g.patternDocument != null) {
                        g.symbol = new ProfileGiftSymbol(currentAccount, g.patternDocument);
                        if (isAttachedToWindow()) {
                            g.symbol.attach(this);
                        }
                    }
                }
                if (g.document != null) {
                    g.emojiDrawable = AnimatedEmojiDrawable.make(currentAccount, AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES, g.document);
                } else {
                    g.emojiDrawable = AnimatedEmojiDrawable.make(currentAccount, AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES, g.documentId);
                }
                g.animatedFloat = new AnimatedFloat(this, 0, 320, null);
                g.animatedFloat.force(0.0f);
                if (isAttachedToWindow()) {
                    g.emojiDrawable.addView(this);
                }
            }
        }

        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < maxCount; i++) {
            positions.add(i);
        }

        for (int i = 0; i < oldGifts.size(); i++) {
            final Gift g = oldGifts.get(i);
            Gift newGift = null;
            for (int j = 0; j < gifts.size(); ++j) {
                if (gifts.get(j).id == g.id) {
                    newGift = gifts.get(j);
                    break;
                }
            }
            if (newGift == null) {
                g.emojiDrawable.removeView(this);
                g.emojiDrawable = null;
                g.gradient = null;
                if (g.symbol != null) {
                    g.symbol.detach(this);
                    g.symbol = null;
                }
            } else {
                positions.remove((Object) g.position);
            }
        }

        if (!positions.isEmpty()) {
            BagRandomizer<Integer> bagRandomizer = new BagRandomizer<>(positions);
            for (int i = 0; i < gifts.size(); ++i) {
                final Gift g = gifts.get(i);
                if (g.position == -1) {
                    g.position = bagRandomizer.next();
                }
            }
        }

        if (bubbles) {
            final long[] ids = new long[gifts.size()];
            for (int i = 0; i < ids.length; ++i) {
                ids[i] = gifts.get(i).id;
            }
            orbit.setIds(ids, true);
        }

        if (changed)
            invalidate();
    }

    private final TimeInterpolator giftCollapseXInterpolator = new DecelerateInterpolator();
    private final TimeInterpolator giftCollapseYInterpolator = new LinearInterpolator();

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        if (bubbles) {
            layoutBubbles();
            drawBubbles(canvas, false);
            if (frontLayer != null) {
                frontLayer.invalidate();
            }
            return;
        }
        if (gifts.isEmpty() || expandProgress >= 1.0f || collapseProgress <= 0f) return;

        final float realX = avatarContainer.getX();
        final float realY = avatarContainer.getY();
        final float realW = (avatarContainer.getWidth()) * avatarContainer.getScaleX();
        final float realH = (avatarContainer.getHeight()) * avatarContainer.getScaleY();

        final float sz = dpf2(96);
        final float ax = Math.min(realX, (getWidth() - sz) / 2f);
        final float ay = Math.max(realY, (maxExpandY - sz) / 2f);
        final float aw = Math.max(realW, sz);
        final float ah = Math.max(realH, sz);


        canvas.save();
        canvas.clipRect(0, 0, getWidth(), expandY);

        final float acx = ax + aw / 2.0f;
        final float acy = ay + ah / 2.0f;

        final float realCX = realX + realW / 2.0f;
        final float realCY = realY + realH / 2.0f;

        float expandScale = expandY / maxExpandY;
        float closedAlpha = Utilities.clamp01((expandY - (AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight())) / dp(50));

        for (int i = 0; i < gifts.size(); ++i) {
            final Gift gift = gifts.get(i);
            final float enter = gift.animatedFloat.set(1.0f);
            float scale = lerp(0.5f, 1.0f, enter);
            final float alpha = enter * (1.0f - expandProgress) * (1.0f - actionBarProgress) * (closedAlpha);

            float gx, gy;
            float delayValue;

            switch (gift.position) {
                case 0: // left
                    gx = acx / 2f - (dp(20) * expandScale);
                    gy = acy - dp(13);
                    delayValue = 1.6f;
                    break;
                case 1: // top left
                    gx = acx * 2f / 3f - (dp(6) * expandScale);
                    gy = ay - dp(4);
                    delayValue = 0;
                    break;
                case 2: // bottom left
                    gx = acx * 2f / 3f - (dp(12) * expandScale);
                    gy = ay + ah - dp(16);
                    delayValue = 0.9f;
                    break;
                case 3: // right
                    gx = acx * 1.5f + (dp(20) * expandScale);
                    gy = acy - dp(13);
                    delayValue = 1.6f;
                    break;
                case 4: // top right
                    gx = acx * 4f / 3f + (dp(12) * expandScale);
                    gy = ay - dp(4);
                    delayValue = 0.9f;
                    break;
                default: // bottom right
                    gx = acx * 4f / 3f + (dp(12) * expandScale);
                    gy = ay + ah - dp(16);
                    delayValue = 0;
                    break;
            }

            final float collapseProgressWithEnter;
            if (isOpening || enter >= 1f) {
                collapseProgressWithEnter = collapseProgress;
            } else {
                collapseProgressWithEnter = Math.min(enter, collapseProgress);
            }

            final float delayFraction = 0.2f;
            final float maxDelayFraction = 1.6f * delayFraction;
            final float intervalFraction = 1f - maxDelayFraction;

            float delay = delayValue * delayFraction;
            float collapse = collapseProgressWithEnter >= 1f - delay ? 1f
                    : Utilities.clamp01((collapseProgressWithEnter - maxDelayFraction + delay) / intervalFraction);
            if (collapse < 1f) {
                gx = AndroidUtilities.lerp(realCX, gx, giftCollapseXInterpolator.getInterpolation(collapse));
                gy = AndroidUtilities.lerp(realCY, gy, giftCollapseYInterpolator.getInterpolation(collapse));
                scale = AndroidUtilities.lerp(scale / 2f, scale, collapse);
            }

            gift.draw(canvas, gx, gy, scale, 0, alpha, 1f);
        }

        canvas.restore();
    }

    private final ArrayList<Gift> sortedGifts = new ArrayList<>();
    private boolean bubblesVisible;

    /** The drops' rings and physics, in dp. */
    private final ProfileGiftOrbit orbit = new ProfileGiftOrbit();
    private final float[] ringsExtent = new float[2];
    private static final float[] starsData = new float[ProfileGiftSparkles.COUNT * ProfileGiftSparkles.STRIDE];
    /** The frame the orbit was last stepped at (ms); the drops' clock (s) and their liquid's flow phase. */
    private long orbitTime;
    private float dropTime, dropFlow;

    /** The drops gift_light.agsl takes, and its numbers a drop. */
    private static final int LIGHT_DROPS = 16, LIGHT_STRIDE = 7;
    private final ProfileMusicPulseSource pulse = ProfileMusicPulseSource.TAP;
    private boolean listening;
    private IntSupplier clubColor;
    /** The club channel: to 1 while this profile's analysed music plays (in over 0.9 s, out over 0.6 s, no bounce). */
    private double club, clubVelocity;
    /** How much the music is in force (every profile: the avatar's pulse, the drops' dance), and the club's dark (a coloured profile only). */
    private float groove, night;
    private float avatarBeat = 1f;
    private float avatarCX, avatarCY, avatarR;
    private Object lightShader;
    private final float[] lightsClub = new float[LIGHT_DROPS * LIGHT_STRIDE];
    private final float[] lightsRim = new float[LIGHT_DROPS * LIGHT_STRIDE];
    private int lightCount;

    private static float smooth(float x) {
        return x * x * (3 - 2 * x);
    }

    private static float ramp(float x, float from, float to) {
        return Utilities.clamp01((x - from) / (to - from));
    }

    /** Draws what is behind the drops (the header's background) in this view's coordinates, for their lenses. */
    public interface LensBackground {
        void draw(Canvas canvas);
    }

    private LensBackground lensBackground;
    private GiftDropShader.Backdrop backBackdrop, frontBackdrop;

    public void setLensBackground(LensBackground background) {
        lensBackground = background;
    }

    /**
     * The drops' places this frame, from their physics ({@link ProfileGiftOrbit}) round the avatar's place in the open
     * header, stepped once a frame for both layers; while the header opens or closes they come out of the avatar.
     */
    private void layoutBubbles() {
        sortedGifts.clear();
        bubblesVisible = !gifts.isEmpty() && expandProgress < 1.0f && collapseProgress > 0f;
        if (!bubblesVisible) {
            orbitTime = 0;
            setAvatarBeat(1f);
            return;
        }
        final float realX = avatarContainer.getX();
        final float realY = avatarContainer.getY();
        final float realW = avatarContainer.getWidth() * avatarContainer.getScaleX();
        final float realH = avatarContainer.getHeight() * avatarContainer.getScaleY();

        final float sz = dpf2(96);
        final float ax = Math.min(realX, (getWidth() - sz) / 2f);
        final float ay = Math.max(realY, (maxExpandY - sz) / 2f);
        final float aw = Math.max(realW, sz);
        final float ah = Math.max(realH, sz);
        final float acx = ax + aw / 2f, acy = ay + ah / 2f;
        final float realCX = realX + realW / 2f, realCY = realY + realH / 2f;

        final float density = AndroidUtilities.density;
        final boolean moving = LiteMode.isEnabled(LiteMode.FLAG_PARTICLES);
        orbit.centerX = acx / density;
        orbit.centerY = acy / density;
        orbit.avatarRadius = aw / 2f / density;
        // the outer ring with its drops inside the screen
        orbit.scale = Math.min(1.0, (getWidth() / 2f / density - 4) / (176 + 22 * 1.4));
        orbit.minX = 0;
        orbit.minY = AndroidUtilities.statusBarHeight / density;
        orbit.maxX = getWidth() / density;
        orbit.maxY = expandY / density;
        // the rings turn whatever the particles: the drops behind the avatar come round
        orbit.setCruise(reduceMotion ? 0 : DROP_CRUISE);
        final long now = SystemClock.uptimeMillis();
        double dt = 0;
        if (orbitTime != now) {
            dt = orbitTime == 0 ? 0 : Math.min(now - orbitTime, 100) / 1000.0;
            orbitTime = now;
            pulse.step(dt, currentAccount, dialogId);
            final double target = pulse.isAnalysed() ? 1 : 0;
            final double omega = 2 * Math.PI / (target > 0 ? 0.9 : 0.6);
            if (dt > 0) {
                clubVelocity += (omega * omega * (target - club) - 2 * omega * clubVelocity) * dt;
                club += clubVelocity * dt;
                if (Math.abs(club - target) < 0.001 && Math.abs(clubVelocity) < 0.001) {
                    club = target;
                    clubVelocity = 0;
                }
            }
            orbit.step(dt, now / 1000.0, reduceMotion, pulse);
            if (moving && dt > 0) {
                dropTime = (float) ((dropTime + dt) % 3600);
                dropFlow = (float) ((dropFlow + DROP_FLOW_SPEED * dt) % 3600);
            }
        }
        orbit.ringsExtent(ringsExtent);
        spinAreaCX = acx;
        spinAreaCY = acy;
        spinAreaHalfW = ringsExtent[0] * density;
        spinAreaHalfH = ringsExtent[1] * density;
        final float closedAlpha = Utilities.clamp01((expandY - (AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight())) / dp(50));

        for (int i = 0; i < gifts.size(); ++i) {
            final Gift gift = gifts.get(i);
            final ProfileGiftOrbit.Satellite s = orbit.find(gift.id);
            gift.satellite = s;
            if (s == null) {
                continue;
            }
            if (dt > 0 && gift.sparkles != null) {
                gift.sparkles.step(dt, s.x, s.y, s.radius, s.grow);
            }
            float gx = (float) s.x * density, gy = (float) s.y * density;
            float radius = (float) s.radius;

            final float enter = Utilities.clamp01((float) s.presence);
            final float collapseWithEnter = isOpening || enter >= 1f ? collapseProgress : Math.min(enter, collapseProgress);
            final float delay = s.ringIndex * 0.16f;
            final float collapse = collapseWithEnter >= 1f - delay ? 1f : Utilities.clamp01((collapseWithEnter - 0.32f + delay) / 0.68f);
            if (collapse < 1f) {
                gx = lerp(realCX, gx, giftCollapseXInterpolator.getInterpolation(collapse));
                gy = lerp(realCY, gy, giftCollapseYInterpolator.getInterpolation(collapse));
                radius = lerp(radius / 2f, radius, collapse);
            }

            gift.bubbleX = gx;
            gift.bubbleY = gy;
            gift.bubbleRadius = radius;
            gift.bubbleZ = (float) s.z;
            gift.bubbleOrder = (float) s.order();
            // the far side a bit fainter
            final float depth = Utilities.clamp((float) s.z / 100f, 1f, -1f);
            gift.bubbleAlpha = (1.0f - expandProgress) * (1.0f - actionBarProgress) * closedAlpha * lerp(0.75f, 1f, (depth + 1f) / 2f);
            sortedGifts.add(gift);
        }
        Collections.sort(sortedGifts, (a, b) -> Float.compare(a.bubbleOrder, b.bubbleOrder));

        avatarCX = realCX / density;
        avatarCY = realCY / density;
        avatarR = realW / 2f / density;
        // less as the photo opens and as the header closes
        groove = (float) Math.max(club, 0) * (1f - actionBarProgress) * (1f - smooth(ramp(expandProgress, 0.05f, 0.6f))) * smooth(ramp(collapseProgress, 0f, 0.5f));
        night = clubColor != null && clubColor.getAsInt() != 0 ? groove : 0f;
        setAvatarBeat(moving && groove > 0.001f ? 1f + (float) (0.05 * pulse.ripple(0)) * groove : 1f);
        lightCount = 0;
        for (int i = 0; i < sortedGifts.size() && lightCount < LIGHT_DROPS; ++i) {
            final Gift gift = sortedGifts.get(i);
            final ProfileGiftOrbit.Satellite s = gift.satellite;
            if (gift.drop == null || s == null) continue;
            final int o = lightCount * LIGHT_STRIDE;
            final float r = ((gift.color >> 16) & 0xFF) / 255f, g = ((gift.color >> 8) & 0xFF) / 255f, b = (gift.color & 0xFF) / 255f;
            lightsClub[o] = lightsRim[o] = gift.bubbleX / density;
            lightsClub[o + 1] = lightsRim[o + 1] = gift.bubbleY / density;
            lightsClub[o + 2] = gift.bubbleRadius * gift.bubbleAlpha;
            lightsRim[o + 2] = gift.bubbleRadius;
            lightsClub[o + 3] = lightsRim[o + 3] = r;
            lightsClub[o + 4] = lightsRim[o + 4] = g;
            lightsClub[o + 5] = lightsRim[o + 5] = b;
            lightsClub[o + 6] = (float) s.glow;
            // drops behind the avatar light it at 0.55
            lightsRim[o + 6] = (gift.bubbleZ > 0 ? 1f : 0.55f) * gift.bubbleAlpha;
            lightCount++;
        }
    }

    private void drawBubbles(Canvas canvas, boolean front) {
        if (!bubblesVisible) {
            return;
        }
        GiftDropShader.Backdrop backdrop = null;
        if (lensBackground != null && canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backdrop = recordBackdrop(front);
        }
        canvas.save();
        canvas.clipRect(0, 0, getWidth(), expandY);
        if (canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (front) {
                drawRim(canvas);
            } else {
                drawClub(canvas);
            }
        }
        for (int i = 0; i < sortedGifts.size(); ++i) {
            final Gift gift = sortedGifts.get(i);
            if (gift.bubbleOrder >= 0 == front) {
                gift.drawBubble(canvas, backdrop);
            }
        }
        canvas.restore();
        if (!front && (LiteMode.isEnabled(LiteMode.FLAG_PARTICLES) || orbit.isMoving() || pulse.needsFrames() || club != 0 || clubVelocity != 0)) {
            // they keep going round
            postInvalidateOnAnimation();
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private GiftLightShader light() {
        if (lightShader == null) {
            lightShader = GiftLightShader.create();
            if (lightShader == null) {
                lightShader = Boolean.FALSE;
            }
        }
        return lightShader instanceof GiftLightShader ? (GiftLightShader) lightShader : null;
    }

    /** How much the club darkens the background (without its light): the lenses show it so. */
    private float clubDim() {
        if (night <= 0.001f) {
            return 0f;
        }
        final float bass = LiteMode.isEnabled(LiteMode.FLAG_PARTICLES) ? (float) (pulse.on * pulse.music.bass) : 0f;
        return night * (0.5f - 0.14f * bass);
    }

    /** The night club over the header's background, under the drops and the photo. */
    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private void drawClub(Canvas canvas) {
        if (night <= 0.001f) {
            return;
        }
        final GiftLightShader light = light();
        if (light == null) {
            return;
        }
        final int color = clubColor.getAsInt();
        // the flash without gifts: the background's centre, 30 % towards white
        final int fallback = Theme.blendOver(color, 0x4DFFFFFF);
        final boolean beats = LiteMode.isEnabled(LiteMode.FLAG_PARTICLES);
        final float on = (float) pulse.on;
        light.setClub(avatarCX, avatarCY, avatarR, night, beats ? on * (float) pulse.music.beat : 0f, beats ? on * (float) pulse.music.bass : 0f, fallback, lightsClub, lightCount);
        light.drawClub(canvas, getWidth(), expandY, AndroidUtilities.density);
    }

    /** The drops' light on the avatar's rim, while the photo is a circle. */
    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private void drawRim(Canvas canvas) {
        final float alpha = (1f - smooth(ramp(expandProgress, 0f, 0.1f))) * (1f - actionBarProgress);
        if (lightCount == 0 || alpha <= 0.01f || avatarR <= 1f) {
            return;
        }
        final GiftLightShader light = light();
        if (light == null) {
            return;
        }
        light.setRim(avatarCX, avatarCY, avatarR, lightsRim, lightCount, alpha);
        final float density = AndroidUtilities.density;
        final float half = avatarR * 1.04f + 4f;
        canvas.save();
        canvas.scale(density, density);
        canvas.drawRect(avatarCX - half, avatarCY - half, avatarCX + half, avatarCY + half, light.rim);
        canvas.restore();
    }

    /** What the lenses of a layer refract: the header's background, and the avatar under the drops in front of it. */
    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private GiftDropShader.Backdrop recordBackdrop(boolean front) {
        GiftDropShader.Backdrop backdrop = front ? frontBackdrop : backBackdrop;
        if (backdrop == null) {
            backdrop = new GiftDropShader.Backdrop();
            if (front) {
                frontBackdrop = backdrop;
            } else {
                backBackdrop = backdrop;
            }
        }
        final Canvas c = backdrop.begin(getWidth(), getHeight());
        lensBackground.draw(c);
        if (front && avatarContainer.getVisibility() == VISIBLE && avatarContainer.getAlpha() > 0f) {
            c.save();
            c.translate(avatarContainer.getLeft(), avatarContainer.getTop());
            c.concat(avatarContainer.getMatrix());
            avatarContainer.draw(c);
            c.restore();
        }
        backdrop.end();
        return backdrop;
    }

    public Gift getGiftUnder(float x, float y) {
        for (int i = 0; i < gifts.size(); ++i) {
            if (gifts.get(i).bounds.contains(x, y))
                return gifts.get(i);
        }
        return null;
    }

    private float spinAreaCX, spinAreaCY, spinAreaHalfW, spinAreaHalfH;
    /** A finger on the drops: a drop held from the touch down, or the rings spun by a horizontal swipe. */
    private boolean touchHolding, touchSpinning, touchTracking;
    private float touchDownX, touchDownY;
    private VelocityTracker touchTracker;

    /** Whether a touch at (x, y) of this view is the drops': on one, or a horizontal swipe round the avatar. */
    public boolean isInSpinArea(float x, float y) {
        if (!bubbles || !active || !bubblesVisible || getVisibility() != VISIBLE || getAlpha() < 1f || expandProgress > 0f || collapseProgress < 1f || y > expandY) {
            return false;
        }
        return Math.abs(x - spinAreaCX) <= spinAreaHalfW && Math.abs(y - spinAreaCY) <= spinAreaHalfH;
    }

    /** Whether the touch is the drops' now. */
    public boolean isSpinning() {
        return touchHolding || touchSpinning;
    }

    /**
     * A touch of the screen, (x, y) in this view's coordinates, before its views get it: true while the touch is the
     * drops' (the others are to be cancelled then). A drop is taken at once and follows the finger; let go, it flies back
     * to its ring, a tap opens its gift. A horizontal swipe elsewhere round the avatar spins the rings.
     */
    public boolean onSpinTouchEvent(MotionEvent e, float x, float y) {
        final float density = AndroidUtilities.density;
        final double now = SystemClock.uptimeMillis() / 1000.0;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                touchHolding = touchSpinning = touchTracking = false;
                if (!isInSpinArea(x, y)) {
                    return false;
                }
                touchDownX = x;
                touchDownY = y;
                if (touchTracker == null) {
                    touchTracker = VelocityTracker.obtain();
                } else {
                    touchTracker.clear();
                }
                touchTracker.addMovement(e);
                // no swipe of the screens above starts here: a horizontal one is the drops'
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                final ProfileGiftOrbit.Satellite hit = orbit.hit(x / density, y / density);
                if (hit != null) {
                    orbit.grab(hit, now);
                    touchHolding = true;
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    invalidate();
                    return true;
                }
                touchTracking = true;
                return false;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!touchHolding && !touchSpinning && !touchTracking) {
                    return false;
                }
                if (touchTracker != null) {
                    touchTracker.addMovement(e);
                }
                final float dx = x - touchDownX, dy = y - touchDownY;
                if (touchTracking) {
                    final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        touchTracking = false;
                        touchSpinning = true;
                        orbit.startSpin();
                    } else {
                        if (Math.abs(dy) > slop) {
                            touchTracking = false;
                        }
                        return false;
                    }
                }
                orbit.drag(dx / density, dy / density);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                final boolean claimed = touchHolding || touchSpinning;
                if (claimed) {
                    if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        float vx = 0, vy = 0;
                        if (touchTracker != null) {
                            touchTracker.addMovement(e);
                            touchTracker.computeCurrentVelocity(1000);
                            vx = touchTracker.getXVelocity() / density;
                            vy = touchTracker.getYVelocity() / density;
                        }
                        final ProfileGiftOrbit.Satellite held = touchHolding ? orbit.holding() : null;
                        final int event = orbit.release((x - touchDownX) / density, (y - touchDownY) / density, vx, vy, now, reduceMotion);
                        if (event == ProfileGiftOrbit.EVENT_TAPPED && held != null) {
                            for (Gift gift : gifts) {
                                if (gift.id == held.id) {
                                    onGiftClick(gift);
                                    break;
                                }
                            }
                        }
                    } else {
                        orbit.cancelTouch();
                    }
                    invalidate();
                }
                touchHolding = touchSpinning = touchTracking = false;
                if (touchTracker != null) {
                    touchTracker.recycle();
                    touchTracker = null;
                }
                return claimed;
            }
        }
        return isSpinning();
    }

    private Gift pressedGift;

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!active || bubbles) return false;
        final Gift hit = getGiftUnder(event.getX(), event.getY());
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            pressedGift = hit;
            if (pressedGift != null) {
                pressedGift.bounce.setPressed(true);
            }
        } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
            if (pressedGift != hit && pressedGift != null) {
                pressedGift.bounce.setPressed(false);
                pressedGift = null;
            }
        } else if (event.getAction() == MotionEvent.ACTION_UP) {
            if (pressedGift != null) {
                onGiftClick(pressedGift);
                pressedGift.bounce.setPressed(false);
                pressedGift = null;
            }
        } else if (event.getAction() == MotionEvent.ACTION_CANCEL) {
            if (pressedGift != null) {
                pressedGift.bounce.setPressed(false);
                pressedGift = null;
            }
        }
        return pressedGift != null;
    }

    public void onGiftClick(Gift gift) {
        Browser.openUrl(getContext(), "https://t.me/nft/" + gift.slug);
    }
}

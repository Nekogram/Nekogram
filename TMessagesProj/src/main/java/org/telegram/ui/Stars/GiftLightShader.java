package org.telegram.ui.Stars;

import android.graphics.BlendMode;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RecordingCanvas;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

/**
 * The gifts' light round the profile's avatar (AGSL, Android 13+): the night club over the header's background while the
 * profile's music plays, and the drops' light on the avatar's rim. Local units are dp.
 */
@RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
public final class GiftLightShader {

    private static String code;

    /** Premultiplied over the background: the light adds, the alpha dims. */
    public final Paint club = new Paint();
    /** Added to what is under it. */
    public final Paint rim = new Paint();
    private final RuntimeShader clubShader, rimShader;
    /** The club is smooth light: computed at a quarter of the resolution in a layer, stretched over the header. */
    private static final float CLUB_SCALE = 0.25f;
    private final RenderNode clubNode = new RenderNode("giftClub");

    private GiftLightShader(RuntimeShader clubShader, RuntimeShader rimShader) {
        this.clubShader = clubShader;
        this.rimShader = rimShader;
        club.setShader(clubShader);
        rim.setShader(rimShader);
        rim.setBlendMode(BlendMode.PLUS);
    }

    @Nullable
    public static GiftLightShader create() {
        try {
            if (code == null) {
                code = AndroidUtilities.readRes(R.raw.gift_light);
            }
            final RuntimeShader clubShader = new RuntimeShader(code);
            final RuntimeShader rimShader = new RuntimeShader(code);
            clubShader.setFloatUniform("mode", 0f);
            rimShader.setFloatUniform("mode", 1f);
            for (RuntimeShader shader : new RuntimeShader[]{clubShader, rimShader}) {
                shader.setFloatUniform("music", 0f, 0f);
                shader.setFloatUniform("fallback", 1f, 1f, 1f);
                shader.setFloatUniform("dropCount", 0f);
            }
            return new GiftLightShader(clubShader, rimShader);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    /** The club: the avatar's centre and radius, how much of the night, the beat and the bass, the flash's colour without gifts. */
    public void setClub(float cx, float cy, float radius, float night, float beat, float bass, int fallback, float[] drops, int count) {
        clubShader.setFloatUniform("avatar", cx, cy, radius, night);
        clubShader.setFloatUniform("music", beat, bass);
        clubShader.setFloatUniform("fallback", Color.red(fallback) / 255f, Color.green(fallback) / 255f, Color.blue(fallback) / 255f);
        clubShader.setFloatUniform("drops", drops);
        clubShader.setFloatUniform("dropCount", count);
        club.setShader(clubShader);
    }

    /** The club over (0, 0, width, height) of the canvas, in pixels, {@code density} pixels a dp. After {@link #setClub}. */
    public void drawClub(Canvas canvas, float width, float height, float density) {
        final int w = (int) Math.ceil(width * CLUB_SCALE), h = (int) Math.ceil(height * CLUB_SCALE);
        if (w <= 0 || h <= 0) {
            return;
        }
        clubNode.setPosition(0, 0, w, h);
        clubNode.setUseCompositingLayer(true, null);
        final RecordingCanvas c = clubNode.beginRecording(w, h);
        c.scale(density * CLUB_SCALE, density * CLUB_SCALE);
        c.drawRect(0, 0, width / density, height / density, club);
        clubNode.endRecording();
        canvas.save();
        canvas.scale(1f / CLUB_SCALE, 1f / CLUB_SCALE);
        canvas.drawRenderNode(clubNode);
        canvas.restore();
    }

    /** The rim: the avatar's centre and radius, the drops' lights, the whole's opacity. */
    public void setRim(float cx, float cy, float radius, float[] drops, int count, float alpha) {
        rimShader.setFloatUniform("avatar", cx, cy, radius, 0f);
        rimShader.setFloatUniform("drops", drops);
        rimShader.setFloatUniform("dropCount", count);
        rim.setShader(rimShader);
        rim.setAlpha((int) (0xFF * alpha));
    }
}

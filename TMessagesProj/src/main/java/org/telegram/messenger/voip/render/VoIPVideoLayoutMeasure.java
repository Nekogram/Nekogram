package org.telegram.messenger.voip.render;

import android.graphics.Point;
import android.view.View;

import org.webrtc.RendererCommon;

/**
 * WebRTC's {@code RendererCommon.VideoLayoutMeasure} with the call renderers' rule: with {@code applyRotation} the
 * view takes the video's aspect size even when the spec is exact; without it an exact spec wins, and the height also
 * fills the space when the video and the view are both landscape or both portrait.
 */
public class VoIPVideoLayoutMeasure {

    private static final float BALANCED_VISIBLE_FRACTION = 0.5625f;

    private float visibleFractionMatchOrientation = convertScalingTypeToVisibleFraction(RendererCommon.ScalingType.SCALE_ASPECT_BALANCED);
    private float visibleFractionMismatchOrientation = convertScalingTypeToVisibleFraction(RendererCommon.ScalingType.SCALE_ASPECT_BALANCED);

    public void setScalingType(RendererCommon.ScalingType scalingType) {
        setScalingType(scalingType, scalingType);
    }

    public void setScalingType(RendererCommon.ScalingType scalingTypeMatchOrientation, RendererCommon.ScalingType scalingTypeMismatchOrientation) {
        this.visibleFractionMatchOrientation = convertScalingTypeToVisibleFraction(scalingTypeMatchOrientation);
        this.visibleFractionMismatchOrientation = convertScalingTypeToVisibleFraction(scalingTypeMismatchOrientation);
    }

    public void setVisibleFraction(float visibleFractionMatchOrientation, float visibleFractionMismatchOrientation) {
        this.visibleFractionMatchOrientation = visibleFractionMatchOrientation;
        this.visibleFractionMismatchOrientation = visibleFractionMismatchOrientation;
    }

    public Point measure(boolean applyRotation, int widthSpec, int heightSpec, int frameWidth, int frameHeight) {
        final int maxWidth = View.getDefaultSize(Integer.MAX_VALUE, widthSpec);
        final int maxHeight = View.getDefaultSize(Integer.MAX_VALUE, heightSpec);
        if (frameWidth == 0 || frameHeight == 0 || maxWidth == 0 || maxHeight == 0) {
            return new Point(maxWidth, maxHeight);
        }
        final float frameAspect = frameWidth / (float) frameHeight;
        final float displayAspect = maxWidth / (float) maxHeight;
        final float visibleFraction = (frameAspect > 1.0f) == (displayAspect > 1.0f)
            ? visibleFractionMatchOrientation
            : visibleFractionMismatchOrientation;
        final Point layoutSize = RendererCommon.getDisplaySize(visibleFraction, frameAspect, maxWidth, maxHeight);

        if (!applyRotation) {
            if (View.MeasureSpec.getMode(widthSpec) == View.MeasureSpec.EXACTLY) {
                layoutSize.x = maxWidth;
            }
            if (View.MeasureSpec.getMode(heightSpec) == View.MeasureSpec.EXACTLY || frameAspect > 1.0f == displayAspect > 1.0f) {
                layoutSize.y = maxHeight;
            }
        }
        return layoutSize;
    }

    private static float convertScalingTypeToVisibleFraction(RendererCommon.ScalingType scalingType) {
        switch (scalingType) {
            case SCALE_ASPECT_FIT:
                return 1.0f;
            case SCALE_ASPECT_FILL:
                return 0.0f;
            case SCALE_ASPECT_BALANCED:
                return BALANCED_VISIBLE_FRACTION;
            default:
                throw new IllegalArgumentException();
        }
    }
}

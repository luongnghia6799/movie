package com.animeneko.app;

import android.content.Context;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.widget.ScrollView;

/**
 * 60Hz VSync-locked continuous target-chasing ScrollView.
 * Maintains continuous velocity while holding DPAD up/down and eases smoothly on release,
 * eliminating the lurch-stop-lurch stutter of restarted ObjectAnimators.
 */
public class SmoothScrollView extends ScrollView {
    private float currentY = 0f;
    private int targetY = 0;
    private boolean isAnimating = false;
    private long lastFrameMs = 0L;

    private final Runnable frameRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAnimating) return;
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, Math.max(0.004f, (now - lastFrameMs) / 1000f));
            lastFrameMs = now;

            // Smooth vertical glide matching Android TV Homescreen row transitions
            float factor = 1f - (float) Math.exp(-14.5 * dt);
            currentY += (targetY - currentY) * factor;

            if (Math.abs(targetY - currentY) <= 0.75f) {
                currentY = targetY;
                isAnimating = false;
                scrollTo(getScrollX(), targetY);
                return;
            }

            scrollTo(getScrollX(), Math.round(currentY));
            postOnAnimation(this);
        }
    };

    public SmoothScrollView(Context context) {
        super(context);
    }

    public SmoothScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SmoothScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
        return 0;
    }

    public void smoothScrollToTargetY(int newTargetY) {
        if (getChildCount() > 0) {
            int maxY = Math.max(0, getChildAt(0).getHeight() - getHeight());
            newTargetY = Math.max(0, Math.min(newTargetY, maxY));
        } else {
            newTargetY = Math.max(0, newTargetY);
        }
        this.targetY = newTargetY;
        if (!isAnimating) {
            this.currentY = getScrollY();
            if (Math.abs(targetY - currentY) <= 1f) return;
            this.isAnimating = true;
            this.lastFrameMs = SystemClock.uptimeMillis();
            removeCallbacks(frameRunnable);
            postOnAnimation(frameRunnable);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        isAnimating = false;
        removeCallbacks(frameRunnable);
        super.onDetachedFromWindow();
    }
}

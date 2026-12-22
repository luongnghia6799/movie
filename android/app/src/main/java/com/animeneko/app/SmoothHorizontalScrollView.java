package com.animeneko.app;

import android.content.Context;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.widget.HorizontalScrollView;

/**
 * 60Hz VSync-locked continuous target-chasing HorizontalScrollView.
 * Unlike ObjectAnimator (which resets velocity to 0 on every DPAD keypress, causing choppy lurching),
 * this maintains continuous velocity while holding DPAD and eases to a velvet stop on release,
 * matching Android TV Leanback HorizontalGridView feel.
 */
public class SmoothHorizontalScrollView extends HorizontalScrollView {
    private float currentX = 0f;
    private int targetX = 0;
    private boolean isAnimating = false;
    private long lastFrameMs = 0L;

    private final Runnable frameRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAnimating) return;
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.05f, Math.max(0.004f, (now - lastFrameMs) / 1000f));
            lastFrameMs = now;

            // Frame-rate independent exponential smoothing (~16 rad/s -> crisp & velvety like Google TV)
            float factor = 1f - (float) Math.exp(-16.0 * dt);
            currentX += (targetX - currentX) * factor;

            if (Math.abs(targetX - currentX) <= 0.75f) {
                currentX = targetX;
                isAnimating = false;
                scrollTo(targetX, getScrollY());
                return;
            }

            scrollTo(Math.round(currentX), getScrollY());
            postOnAnimation(this);
        }
    };

    public SmoothHorizontalScrollView(Context context) {
        super(context);
    }

    public SmoothHorizontalScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SmoothHorizontalScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
        return 0;
    }

    public void smoothScrollToTargetX(int newTargetX) {
        if (getChildCount() > 0) {
            int maxX = Math.max(0, getChildAt(0).getWidth() - getWidth());
            newTargetX = Math.max(0, Math.min(newTargetX, maxX));
        } else {
            newTargetX = Math.max(0, newTargetX);
        }
        this.targetX = newTargetX;
        if (!isAnimating) {
            this.currentX = getScrollX();
            if (Math.abs(targetX - currentX) <= 1f) return;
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

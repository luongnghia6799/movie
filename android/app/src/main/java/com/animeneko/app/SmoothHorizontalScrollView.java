package com.animeneko.app;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.widget.HorizontalScrollView;

/**
 * Custom HorizontalScrollView that disables Android's abrupt default focus jump
 * (computeScrollDeltaToGetChildRectOnScreen) so our single GPU-friendly smooth
 * scroll animator glides rows cleanly without double-jump stutter on TVs.
 */
public class SmoothHorizontalScrollView extends HorizontalScrollView {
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
}

package com.animeneko.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;

public class OutlineTextView extends androidx.appcompat.widget.AppCompatTextView {
    private boolean isDrawing = false;
    private int strokeColor = 0xffd4a853; // Burnished Antique Gold
    private int fillColor = 0x22d4a853;   // Soft Translucent Gold Glass
    private float strokeWidthPx = 4.5f;

    public OutlineTextView(Context context) {
        super(context);
    }

    public OutlineTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public OutlineTextView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setLuxuryStyle(int strokeColor, int fillColor, float strokeWidthPx) {
        this.strokeColor = strokeColor;
        this.fillColor = fillColor;
        this.strokeWidthPx = strokeWidthPx;
        invalidate();
    }

    @Override
    public void invalidate() {
        if (!isDrawing) {
            super.invalidate();
        }
    }

    @Override
    public void requestLayout() {
        if (!isDrawing) {
            super.requestLayout();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        isDrawing = true;

        int originalColor = getCurrentTextColor();

        // 1. Draw refined Luxury Gold outline stroke
        getPaint().setStyle(Paint.Style.STROKE);
        getPaint().setStrokeJoin(Paint.Join.ROUND);
        getPaint().setStrokeWidth(strokeWidthPx);
        setTextColor(strokeColor);
        super.onDraw(canvas);

        // 2. Fill center with warm translucent gold tint
        getPaint().setStyle(Paint.Style.FILL);
        setTextColor(fillColor);
        super.onDraw(canvas);

        // Restore original
        setTextColor(originalColor);

        isDrawing = false;
    }
}

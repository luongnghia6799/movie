package com.animeneko.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;

public class OutlineTextView extends androidx.appcompat.widget.AppCompatTextView {
    private boolean isDrawing = false;

    public OutlineTextView(Context context) {
        super(context);
    }

    public OutlineTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public OutlineTextView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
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

        // 1. Draw outline stroke with a light gray border
        getPaint().setStyle(Paint.Style.STROKE);
        getPaint().setStrokeWidth(8f);
        setTextColor(0xccffffff); // semi-transparent white border
        super.onDraw(canvas);

        // 2. Fill center with a highly translucent/transparent center
        getPaint().setStyle(Paint.Style.FILL);
        setTextColor(0x18ffffff); // transparent/glassmorphic center fill
        super.onDraw(canvas);

        // Restore original
        setTextColor(originalColor);
        
        isDrawing = false;
    }
}

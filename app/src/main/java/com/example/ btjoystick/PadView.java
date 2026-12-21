package com.example.btjoystick;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.function.Consumer;

public class PadView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Consumer<byte[]> out;
    private final String[] labels = {"A", "B", "X", "Y"};
    private final float[][] sticks = new float[2][2];   // -1..1
    private final boolean[] pressed = new boolean[4];

    public PadView(Context c, Consumer<byte[]> out) { super(c); this.out = out; }

    private float radius() { return getHeight() * 0.22f; }
    private float stickX(int i) { return getWidth() * (i == 0 ? 0.18f : 0.62f); }
    private float stickY() { return getHeight() * 0.62f; }
    private float buttonX(int i) { return getWidth() * 0.85f + new float[]{0,1,-1,0}[i] * getHeight() * 0.17f; }
    private float buttonY(int i) { return getHeight() * 0.45f + new float[]{1,0,0,-1}[i] * getHeight() * 0.17f; }

    @Override protected void onDraw(Canvas c) {
        float r = radius();
        for (int i = 0; i < 2; i++) {
            paint.setColor(Color.DKGRAY);
            c.drawCircle(stickX(i), stickY(), r, paint);
            paint.setColor(Color.LTGRAY);
            c.drawCircle(stickX(i) + sticks[i][0] * r, stickY() + sticks[i][1] * r, r * 0.45f, paint);
        }
        paint.setTextSize(r * 0.4f);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 4; i++) {
            paint.setColor(pressed[i] ? Color.GREEN : Color.GRAY);
            c.drawCircle(buttonX(i), buttonY(i), r * 0.38f, paint);
            paint.setColor(Color.WHITE);
            c.drawText(labels[i], buttonX(i), buttonY(i) + r * 0.14f, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float r = radius();
        for (float[] s : sticks) { s[0] = 0; s[1] = 0; }
        java.util.Arrays.fill(pressed, false);
        int action = e.getActionMasked();
        for (int p = 0; p < e.getPointerCount(); p++) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) break;
            if (action == MotionEvent.ACTION_POINTER_UP && p == e.getActionIndex()) continue;
            float x = e.getX(p), y = e.getY(p);
            for (int i = 0; i < 2; i++) {
                float dx = (x - stickX(i)) / r, dy = (y - stickY()) / r;
                float len = (float) Math.hypot(dx, dy);
                if (len < 1.6f) {
                    float k = Math.max(1, len);
                    sticks[i][0] = dx / k; sticks[i][1] = dy / k;
                }
            }
            for (int i = 0; i < 4; i++)
                if (Math.hypot(x - buttonX(i), y - buttonY(i)) < r * 0.45f) pressed[i] = true;
        }
        byte buttons = 0;
        for (int i = 0; i < 4; i++) if (pressed[i]) buttons |= 1 << i;
        out.accept(new byte[]{buttons,
            (byte)(sticks[0][0] * 127), (byte)(sticks[0][1] * 127),
            (byte)(sticks[1][0] * 127), (byte)(sticks[1][1] * 127)});
        invalidate();
        return true;
    }
}

package com.example.btjoystick;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.function.*;

public class PadView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Consumer<byte[]> pad;
    private final IntConsumer remote;
    private boolean tv;
    private int key;
    private final float[][] sticks = new float[2][2];

    // label, x (part of width), y (part of height), x offset (part of height), code
    private final Object[][] game = {
        {"L1",.09f,.12f,0f,6}, {"R1",.91f,.12f,0f,7}, {"SEL",.38f,.15f,0f,10}, {"START",.62f,.15f,0f,11},
        {"▲",.15f,.30f,0f,100}, {"▶",.15f,.42f,.12f,101}, {"▼",.15f,.54f,0f,102}, {"◀",.15f,.42f,-.12f,103},
        {"Y",.85f,.29f,0f,4}, {"B",.85f,.43f,.14f,1}, {"A",.85f,.57f,0f,0}, {"X",.85f,.43f,-.14f,3}
    };
    private final Object[][] keys = {
        {"▲",.5f,.22f,0f,0x42}, {"▼",.5f,.78f,0f,0x43}, {"◀",.5f,.5f,-.28f,0x44},
        {"▶",.5f,.5f,.28f,0x45}, {"OK",.5f,.5f,0f,0x41},
        {"BACK",.18f,.28f,0f,0x224}, {"HOME",.18f,.55f,0f,0x223}, {"PLAY",.18f,.82f,0f,0xCD},
        {"VOL+",.82f,.28f,0f,0xE9}, {"VOL-",.82f,.55f,0f,0xEA}, {"MUTE",.82f,.82f,0f,0xE2}
    };
    private final boolean[] down = new boolean[12];

    public PadView(Context c, Consumer<byte[]> pad, IntConsumer remote) {
        super(c); this.pad = pad; this.remote = remote;
    }

    public boolean toggle() {
        tv = !tv;
        java.util.Arrays.fill(down, false);
        invalidate();
        return tv;
    }

    private float bx(Object[] b) { return (float) b[1] * getWidth() + (float) b[3] * getHeight(); }
    private float by(Object[] b) { return (float) b[2] * getHeight(); }
    private float sx(int i) { return getWidth() * (i == 0 ? .32f : .68f); }

    private void circle(Canvas c, float x, float y, float r, int color) {
        paint.setColor(color);
        c.drawCircle(x, y, r, paint);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        c.drawColor(0xFF10131A);
        paint.setColor(0xFFE9ECF2);
        c.drawRoundRect(w * .02f, h * .02f, w * .98f, h * .98f, h * .3f, h * .3f, paint);
        paint.setColor(0xFF1C1F27);
        c.drawRoundRect(w * .27f, h * .05f, w * .73f, h * .96f, h * .18f, h * .18f, paint);
        paint.setColor(0xFF2F8CFF);
        c.drawRoundRect(w * .4f, h * .03f, w * .6f, h * .06f, h * .02f, h * .02f, paint);
        if (!tv) for (int i = 0; i < 2; i++) {
            circle(c, sx(i), h * .72f, h * .2f, 0xFF2F8CFF);
            circle(c, sx(i), h * .72f, h * .185f, 0xFF0B0D12);
            circle(c, sx(i) + sticks[i][0] * h * .1f, h * .72f + sticks[i][1] * h * .1f, h * .11f, 0xFF4A5060);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(h * .05f);
        Object[][] set = tv ? keys : game;
        for (int i = 0; i < set.length; i++) {
            float x = bx(set[i]), y = by(set[i]);
            circle(c, x, y, h * (tv ? .11f : .07f), down[i] ? 0xFF2F8CFF : 0xFF353A48);
            paint.setColor(Color.WHITE);
            c.drawText((String) set[i][0], x, y + h * .018f, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float h = getHeight();
        Object[][] set = tv ? keys : game;
        java.util.Arrays.fill(down, false);
        for (float[] s : sticks) { s[0] = 0; s[1] = 0; }
        int action = e.getActionMasked();
        boolean end = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
        for (int p = 0; !end && p < e.getPointerCount(); p++) {
            if (action == MotionEvent.ACTION_POINTER_UP && p == e.getActionIndex()) continue;
            float x = e.getX(p), y = e.getY(p);
            for (int i = 0; i < set.length; i++)
                if (Math.hypot(x - bx(set[i]), y - by(set[i])) < h * (tv ? .13f : .08f)) down[i] = true;
            for (int i = 0; !tv && i < 2; i++) {
                float dx = (x - sx(i)) / (h * .2f), dy = (y - h * .72f) / (h * .2f);
                float len = (float) Math.hypot(dx, dy);
                if (len < 1.5f) {
                    sticks[i][0] = dx / Math.max(1, len);
                    sticks[i][1] = dy / Math.max(1, len);
                }
            }
        }
        int buttons = 0, k = 0;
        boolean[] dir = new boolean[4];
        for (int i = 0; i < set.length; i++) {
            if (!down[i]) continue;
            int code = (int) set[i][4];
            if (tv) k = code;
            else if (code >= 100) dir[code - 100] = true;
            else buttons |= 1 << code;
        }
        if (tv) {
            if (k != key) { key = k; remote.accept(k); }
        } else {
            int hat = dir[0] ? (dir[1] ? 1 : dir[3] ? 7 : 0)
                    : dir[2] ? (dir[1] ? 3 : dir[3] ? 5 : 4)
                    : dir[1] ? 2 : dir[3] ? 6 : 8;
            pad.accept(new byte[]{(byte) buttons, (byte) (buttons >> 8), (byte) hat,
                (byte) (sticks[0][0] * 127), (byte) (sticks[0][1] * 127),
                (byte) (sticks[1][0] * 127), (byte) (sticks[1][1] * 127)});
        }
        invalidate();
        return true;
    }
}

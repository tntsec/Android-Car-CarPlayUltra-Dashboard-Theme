package com.xlsyn.pillmask;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.os.SystemClock;

/** iOS 风格开关（51×31dp，开启绿色 #34C759，关闭 #E9E9EA，白色圆形滑块带滑动动画） */
public class IosSwitch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(IosSwitch v, boolean checked);
    }

    private boolean checked;
    private float anim; // 0=关 1=开
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;

    public IosSwitch(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        knobPaint.setColor(Color.WHITE);
        knobRingPaint.setColor(0x14000000);
        setClickable(true);
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
        listener = l;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean v) {
        setChecked(v, false);
    }

    public void setChecked(boolean v, boolean animate) {
        if (!animate) {
            if (animator != null) {
                animator.cancel();
            }
            checked = v;
            anim = v ? 1f : 0f;
            invalidate();
            return;
        }
        if (checked == v) {
            return;
        }
        checked = v;
        if (animator != null) {
            animator.cancel();
        }
        animator = ValueAnimator.ofFloat(anim, v ? 1f : 0f);
        animator.setDuration(180L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                anim = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension((int) (51 * density + 0.5f), (int) (31 * density + 0.5f));
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            downTime = SystemClock.uptimeMillis();
            pressed = true;
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            // 手指滑出开关范围（>24dp）则取消本次点击，避免父容器滚动时误触
            if (pressed && (Math.abs(event.getX() - downX) > 24 * density || Math.abs(event.getY() - downY) > 24 * density)) {
                pressed = false;
                invalidate();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            boolean click = pressed;
            pressed = false;
            invalidate();
            if (click) {
                setChecked(!checked, true);
                if (listener != null) {
                    listener.onCheckedChanged(this, checked);
                }
                performClick();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            pressed = false;
            invalidate();
            return true;
        }
        return super.onTouchEvent(event);
    }

    private boolean pressed = false;
    private float downX, downY;
    private long downTime;

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth();
        final float h = getHeight();
        final float r = h / 2f;
        rect.set(0f, 0f, w, h);
        trackPaint.setColor(blend(0xFFE9E9EA, 0xFF34C759, anim));
        canvas.drawRoundRect(rect, r, r, trackPaint);
        if (!isEnabled()) {
            trackPaint.setColor(0x33000000);
            canvas.drawRoundRect(rect, r, r, trackPaint);
        }
        final float pad = 2f * density;
        final float kr = r - pad;
        final float kx = pad + kr + (w - (pad + kr) * 2f) * anim;
        canvas.drawCircle(kx, h / 2f, kr + 0.8f * density, knobRingPaint);
        canvas.drawCircle(kx, h / 2f, kr, knobPaint);
    }

    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int rr = (int) (ar + (br - ar) * t);
        int rg = (int) (ag + (bg - ag) * t);
        int rb = (int) (ab + (bb - ab) * t);
        return 0xFF000000 | (rr << 16) | (rg << 8) | rb;
    }
}

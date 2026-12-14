package com.example.vrscreen;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Shows a virtual display twice (left eye / right eye) and forwards input to it.
 *
 * Controls
 *  - Phone touchscreen = trackpad: drag moves the cursor, tap clicks, hold = long press,
 *    two-finger drag = scroll/swipe.
 *  - Bluetooth mouse: move, left click, drag, wheel; right click = Back; middle click = app list.
 *  - Bluetooth keyboard: types into the focused field; Esc = Back; F1 = app list; PgUp/PgDn scroll.
 *  - Volume up/down = make the screen bigger/smaller.
 *  - Phone Back button = leave VR.
 */
public class VrActivity extends Activity implements StereoRenderer.Listener {

    static final int W = 1280, H = 720, DPI = 240;
    private static final float TOUCH_SENS = 1.3f;
    private static final float MOUSE_SENS = 1.0f;

    private GLSurfaceView gl;
    private StereoRenderer renderer;
    private VirtualDisplay vd;
    private Surface surface;
    private int displayId = -1;
    private float cx = W / 2f, cy = H / 2f;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    // touch state
    private float lastX, lastY, moved, scrollDX, scrollDY;
    private long downTime;
    private boolean twoFinger, longFired;
    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            longFired = true;
            InputService s = InputService.get();
            if (s != null && displayId >= 0) s.longPress(displayId, cx, cy);
        }
    };

    // mouse state
    private boolean mouseDown;
    private float downCx, downCy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("vr", Context.MODE_PRIVATE);

        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        gl.setPreserveEGLContextOnPause(true);
        renderer = new StereoRenderer(gl, W, H, this);
        applyPrefs();
        gl.setRenderer(renderer);
        gl.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        setContentView(gl);

        gl.setFocusable(true);
        gl.setFocusableInTouchMode(true);
        gl.requestFocus();

        gl.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                return handleTouch(e);
            }
        });
        gl.setOnCapturedPointerListener(new View.OnCapturedPointerListener() {
            @Override
            public boolean onCapturedPointer(View v, MotionEvent e) {
                return handleMouse(e);
            }
        });

        if (InputService.get() == null) {
            Toast.makeText(this, "Accessibility service is off: input will not work", Toast.LENGTH_LONG).show();
        }
    }

    private void applyPrefs() {
        float size = 0.3f + 0.9f * prefs.getInt("size", 61) / 100f;
        float d = prefs.getInt("lens", 50) / 50f;
        renderer.scale = size;
        renderer.k1 = 0.22f * d;
        renderer.k2 = 0.24f * d;
        renderer.shift = prefs.getInt("shift", 17) / 100f * 0.3f;
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
        gl.onResume();
    }

    @Override
    protected void onPause() {
        gl.onPause();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUi();
            gl.requestFocus();
            gl.requestPointerCapture();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(longPressRunnable);
        if (vd != null) {
            vd.release();
            vd = null;
        }
        super.onDestroy();
    }

    // ---- virtual display ----

    @Override
    public void onSurface(Surface s) {
        Surface old = surface;
        surface = s;
        try {
            if (vd == null) {
                DisplayManager dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
                int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC
                        | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                        | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
                vd = dm.createVirtualDisplay("VrScreen", W, H, DPI, s, flags);
                if (vd == null) {
                    Toast.makeText(this, "Could not create the virtual display", Toast.LENGTH_LONG).show();
                    return;
                }
                displayId = vd.getDisplay().getDisplayId();
                launchPicker();
            } else {
                vd.setSurface(s);
            }
        } catch (Exception ex) {
            Toast.makeText(this, "Virtual display failed: " + ex, Toast.LENGTH_LONG).show();
        }
        if (old != null) old.release();
    }

    private void launchPicker() {
        if (displayId < 0) return;
        Intent i = new Intent(this, PickerActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ActivityOptions opts = ActivityOptions.makeBasic();
        opts.setLaunchDisplayId(displayId);
        try {
            startActivity(i, opts.toBundle());
        } catch (Exception ex) {
            Toast.makeText(this, "Could not open the app list: " + ex, Toast.LENGTH_LONG).show();
        }
    }

    // ---- actions ----

    private void moveCursor(float dx, float dy) {
        cx = Math.max(0, Math.min(W - 1, cx + dx));
        cy = Math.max(0, Math.min(H - 1, cy + dy));
        renderer.curX = cx;
        renderer.curY = cy;
        gl.requestRender();
    }

    private float clampX(float x) {
        return Math.max(2, Math.min(W - 3, x));
    }

    private float clampY(float y) {
        return Math.max(2, Math.min(H - 3, y));
    }

    private void tap() {
        InputService s = InputService.get();
        if (s != null && displayId >= 0) s.tap(displayId, cx, cy);
    }

    private void swipe(float x1, float y1, float x2, float y2, long ms) {
        InputService s = InputService.get();
        if (s == null || displayId < 0) return;
        x1 = clampX(x1);
        y1 = clampY(y1);
        x2 = clampX(x2);
        y2 = clampY(y2);
        if (Math.abs(x2 - x1) + Math.abs(y2 - y1) < 2) return;
        s.swipe(displayId, x1, y1, x2, y2, ms);
    }

    private void back() {
        InputService s = InputService.get();
        if (s != null) s.back();
    }

    private void adjustSize(int delta) {
        int v = Math.max(0, Math.min(100, prefs.getInt("size", 61) + delta));
        prefs.edit().putInt("size", v).apply();
        renderer.scale = 0.3f + 0.9f * v / 100f;
        gl.requestRender();
    }

    // ---- phone touchscreen as a trackpad ----

    private boolean handleTouch(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downTime = e.getEventTime();
                lastX = e.getX();
                lastY = e.getY();
                moved = 0;
                scrollDX = 0;
                scrollDY = 0;
                twoFinger = false;
                longFired = false;
                handler.postDelayed(longPressRunnable, 600);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2) {
                    twoFinger = true;
                    handler.removeCallbacks(longPressRunnable);
                    lastX = (e.getX(0) + e.getX(1)) / 2f;
                    lastY = (e.getY(0) + e.getY(1)) / 2f;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerCount() >= 2) {
                    float mx = (e.getX(0) + e.getX(1)) / 2f;
                    float my = (e.getY(0) + e.getY(1)) / 2f;
                    scrollDX += mx - lastX;
                    scrollDY += my - lastY;
                    lastX = mx;
                    lastY = my;
                } else if (!twoFinger) {
                    float dx = e.getX() - lastX;
                    float dy = e.getY() - lastY;
                    lastX = e.getX();
                    lastY = e.getY();
                    moved += Math.abs(dx) + Math.abs(dy);
                    if (moved > 20) handler.removeCallbacks(longPressRunnable);
                    moveCursor(dx * TOUCH_SENS, dy * TOUCH_SENS);
                }
                return true;
            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(longPressRunnable);
                if (twoFinger) {
                    if (Math.hypot(scrollDX, scrollDY) > 30) {
                        swipe(cx, cy, cx + scrollDX * 2f, cy + scrollDY * 2f, 300);
                    }
                } else if (!longFired && moved < 25 && (e.getEventTime() - downTime) < 400) {
                    tap();
                }
                twoFinger = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPressRunnable);
                twoFinger = false;
                return true;
            default:
                return true;
        }
    }

    // ---- Bluetooth / USB mouse (pointer capture gives relative movement) ----

    private boolean handleMouse(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if ((e.getButtonState() & MotionEvent.BUTTON_SECONDARY) != 0) {
                    back();
                } else if ((e.getButtonState() & MotionEvent.BUTTON_TERTIARY) != 0) {
                    launchPicker();
                } else {
                    mouseDown = true;
                    downCx = cx;
                    downCy = cy;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                moveCursor(e.getX() * MOUSE_SENS, e.getY() * MOUSE_SENS);
                return true;
            case MotionEvent.ACTION_UP:
                if (mouseDown) {
                    mouseDown = false;
                    if (Math.hypot(cx - downCx, cy - downCy) < 12) {
                        tap();
                    } else {
                        swipe(downCx, downCy, cx, cy, 250);
                    }
                }
                return true;
            case MotionEvent.ACTION_SCROLL:
                float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
                if (v != 0) swipe(cx, cy, cx, cy + v * 150f, 200);
                return true;
            default:
                return true;
        }
    }

    // ---- keyboard and volume keys ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;

        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (down) adjustSize(code == KeyEvent.KEYCODE_VOLUME_UP ? 3 : -3);
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK) {
            return super.dispatchKeyEvent(e);
        }

        InputService s = InputService.get();
        switch (code) {
            case KeyEvent.KEYCODE_ESCAPE:
                if (down) back();
                return true;
            case KeyEvent.KEYCODE_F1:
                if (down) launchPicker();
                return true;
            case KeyEvent.KEYCODE_PAGE_UP:
                if (down) swipe(cx, cy, cx, cy + 350, 250);
                return true;
            case KeyEvent.KEYCODE_PAGE_DOWN:
                if (down) swipe(cx, cy, cx, cy - 350, 250);
                return true;
            case KeyEvent.KEYCODE_DEL:
                if (down && s != null) s.typeText(displayId, "", true);
                return true;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (down && s != null) s.pressEnter(displayId);
                return true;
            default:
                break;
        }

        int meta = e.getMetaState();
        if ((meta & (KeyEvent.META_CTRL_ON | KeyEvent.META_ALT_ON)) == 0) {
            int u = e.getUnicodeChar();
            if (u != 0 && (u & KeyCharacterMap.COMBINING_ACCENT) == 0) {
                if (down && s != null) s.typeText(displayId, new String(Character.toChars(u)), false);
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }
}

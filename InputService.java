package com.example.vrscreen;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Bundle;
import android.util.SparseArray;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

/**
 * Sends taps, swipes and typed text to the apps running on the VR virtual display.
 * Gestures are targeted at that display only (GestureDescription.Builder#setDisplayId, API 30).
 */
public class InputService extends AccessibilityService {

    private static InputService instance;

    public static InputService get() {
        return instance;
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    private void dispatch(int displayId, Path path, long durationMs) {
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.setDisplayId(displayId);
        b.addStroke(new GestureDescription.StrokeDescription(path, 0, Math.max(1, durationMs)));
        dispatchGesture(b.build(), null, null);
    }

    public void tap(int displayId, float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        dispatch(displayId, p, 50);
    }

    public void longPress(int displayId, float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        dispatch(displayId, p, 750);
    }

    public void swipe(int displayId, float x1, float y1, float x2, float y2, long durationMs) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        dispatch(displayId, p, durationMs);
    }

    public void back() {
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    /** Finds the text field that has input focus on the given display. */
    private AccessibilityNodeInfo findInputNode(int displayId) {
        SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
        List<AccessibilityWindowInfo> windows = all.get(displayId);
        if (windows == null) return null;
        for (AccessibilityWindowInfo w : windows) {
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null) continue;
            AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused != null) return focused;
        }
        return null;
    }

    /** Appends text to, or deletes the last character of, the focused text field. */
    public boolean typeText(int displayId, String text, boolean backspace) {
        AccessibilityNodeInfo node = findInputNode(displayId);
        if (node == null) return false;
        CharSequence cur = node.isShowingHintText() ? "" : node.getText();
        String current = cur == null ? "" : cur.toString();
        String next;
        if (backspace) {
            next = current.length() > 0 ? current.substring(0, current.length() - 1) : "";
        } else {
            next = current + text;
        }
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next);
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    public boolean pressEnter(int displayId) {
        AccessibilityNodeInfo node = findInputNode(displayId);
        if (node == null) return false;
        return node.performAction(
                AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }
}

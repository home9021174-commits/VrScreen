package com.example.vrscreen;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Setup screen: enable the input service, tune the picture, then enter VR. */
public class MainActivity extends Activity {

    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("VR Screen");
        title.setTextSize(28);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, 16, 0, 16);
        root.addView(status);

        Button a11y = new Button(this);
        a11y.setText("1. Turn on the input service (Accessibility)");
        a11y.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        root.addView(a11y);

        Button dev = new Button(this);
        dev.setText("2. Developer options: turn on 'Force activities to be resizable', then reboot");
        dev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            }
        });
        root.addView(dev);

        TextView tune = new TextView(this);
        tune.setText("3. Picture settings (applied the next time you enter VR)");
        tune.setTextSize(16);
        tune.setPadding(0, 24, 0, 8);
        root.addView(tune);

        addSeek(root, "Screen size", "size", 61);
        addSeek(root, "Lens correction", "lens", 50);
        addSeek(root, "Eye separation", "shift", 17);

        Button go = new Button(this);
        go.setText("4. Enter VR (then put the phone in the headset)");
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, VrActivity.class));
            }
        });
        root.addView(go);

        TextView help = new TextView(this);
        help.setText("\nIn VR:\n"
                + "- Phone screen = trackpad. Drag moves the cursor, tap clicks, hold = long press, two-finger drag = scroll.\n"
                + "- Bluetooth mouse: left click/drag/wheel, right click = Back, middle click = app list.\n"
                + "- Bluetooth keyboard types into the focused field. Esc = Back, F1 = app list.\n"
                + "- Volume keys = screen bigger/smaller.\n"
                + "- Phone Back button = leave VR.");
        help.setTextSize(14);
        root.addView(help);

        setContentView(scroll);
    }

    private void addSeek(LinearLayout root, String label, final String key, int def) {
        final SharedPreferences sp = getSharedPreferences("vr", Context.MODE_PRIVATE);
        TextView t = new TextView(this);
        t.setText(label);
        root.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(sp.getInt(key, def));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                sp.edit().putInt(key, progress).apply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        root.addView(sb);
    }

    @Override
    protected void onResume() {
        super.onResume();
        status.setText(InputService.get() != null
                ? "Input service: ON"
                : "Input service: OFF (turn it on below, or nothing can be tapped inside VR)");
    }
}

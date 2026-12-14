package com.example.vrscreen;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Simple app list. It runs on the VR virtual display and opens the chosen app on that same display.
 */
public class PickerActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final PackageManager pm = getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> all = pm.queryIntentActivities(query, 0);
        final List<ResolveInfo> apps = new ArrayList<ResolveInfo>();
        for (ResolveInfo ri : all) {
            if (!getPackageName().equals(ri.activityInfo.packageName)) apps.add(ri);
        }
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(pm));

        ListView list = new ListView(this);
        list.setBackgroundColor(0xFF101418);
        list.setAdapter(new ArrayAdapter<ResolveInfo>(this, 0, apps) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                Context ctx = getContext();
                TextView t = (convertView instanceof TextView)
                        ? (TextView) convertView : new TextView(ctx);
                ResolveInfo ri = getItem(position);
                t.setText(ri.loadLabel(pm));
                t.setTextColor(0xFFFFFFFF);
                t.setTextSize(26);
                t.setPadding(24, 20, 24, 20);
                Drawable icon = ri.loadIcon(pm);
                icon.setBounds(0, 0, 72, 72);
                t.setCompoundDrawables(icon, null, null, null);
                t.setCompoundDrawablePadding(24);
                return t;
            }
        });

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                ResolveInfo ri = apps.get(position);
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_LAUNCHER);
                i.setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                ActivityOptions opts = ActivityOptions.makeBasic();
                opts.setLaunchDisplayId(getDisplay().getDisplayId());
                try {
                    startActivity(i, opts.toBundle());
                } catch (Exception e) {
                    // The app refused to open on a secondary display.
                }
            }
        });

        setContentView(list);
    }
}

/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.Debug;
import android.view.Choreographer;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.AdapterView;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.Toast;
import java.util.ArrayDeque;
import java.util.Locale;
import android.graphics.SurfaceTexture;
import android.os.Bundle;
import android.view.Gravity;
import android.view.TextureView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Offline harness for the exact shared Orchard renderer. No network permissions or accounts. */
public final class OfflineGlassLabActivity extends Activity {
    private FrameLayout preview;
    private TextView status;
    private TextureView texture;
    private LegacyGlassSession session;
    private boolean active;
    private boolean glass = true;
    private int revision;
    private int quality=2, selection=0;
    private float refraction=.85f, blur=.65f, dispersion=.7f, light=.9f, tint=.32f;
    private boolean running;
    private long beginNs, lastTickNs;
    private Button benchmark;
    private final ArrayDeque<String> reports = new ArrayDeque<>();
    private final Choreographer.FrameCallback tick = this::onTick;

    private void updateMaterial() {
        if (session != null) session.setMaterial(new LegacyGlassSession.Material(quality,refraction,blur,dispersion,light,tint,selection));
    }
    private void onTick(long now) {
        if (!running || !active) return;
        if (beginNs == 0) beginNs = now;
        if (now-beginNs >= 30_000_000_000L) { stopBenchmark(); return; }
        if (lastTickNs==0 || now-lastTickNs >= 15_000_000L) {
            lastTickNs=now;
            revision=(revision+1)%10000;
            if (session!=null) session.request(revision);
        }
        Choreographer.getInstance().postFrameCallback(tick);
    }
    private void stopBenchmark() {
        if (running) {
            running=false;
            if(session!=null) session.endBenchmark();
        }
        Choreographer.getInstance().removeFrameCallback(tick);
        if(benchmark!=null) benchmark.setText("Start 30 s scroll test");
    }
    private void report(String message) {
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        Runtime rt=Runtime.getRuntime();
        String entry=message+String.format(Locale.US,"\nThermal %d | battery saver %s | Java heap %.1f MiB | native heap %.1f MiB",
                power.getCurrentThermalStatus(),power.isPowerSaveMode(),(rt.totalMemory()-rt.freeMemory())/1048576.0,Debug.getNativeHeapAllocatedSize()/1048576.0);
        status.setText(entry);
        if(reports.size()>=90) reports.removeFirst();
        reports.addLast(entry);
    }
    private void copyReport() {
        String text="Orchard Glass Lab v0.2 | "+Build.MODEL+" | Android "+Build.VERSION.RELEASE+" API "+Build.VERSION.SDK_INT+"\nDelivery and CPU-side timings, not GPU duration or displayed FPS.\n"+String.join("\n---\n",reports);
        ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Orchard diagnostics",text));
        Toast.makeText(this,"Diagnostics copied",Toast.LENGTH_SHORT).show();
    }
    private interface FloatSetter { void set(float value); }
    private void slider(LinearLayout parent,String name,float value,FloatSetter setter) {
        TextView label=new TextView(this); label.setText(name+" "+Math.round(value*100)+"%"); parent.addView(label);
        SeekBar bar=new SeekBar(this); bar.setMax(100); bar.setProgress(Math.round(value*100)); parent.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {} public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s,int progress,boolean user) {
                if(!user)return; setter.set(progress/100f); label.setText(name+" "+progress+"%"); updateMaterial();
            }
        });
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            revision = state.getInt("revision");
            glass = state.getBoolean("glass", true);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        TextView title = new TextView(this);
        title.setText("Orchard Glass Lab v0.2");
        title.setTextSize(24);
        root.addView(title);
        TextView description = new TextView(this);
        description.setText("Prismal optics · Android 10+ · tap a tab to select. Scroll controls below the preview.");
        root.addView(description);
        preview = new FrameLayout(this);
        preview.setBackgroundColor(0xff26394b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = lp.bottomMargin = dp(12);
        root.addView(preview, lp);
        status = new TextView(this);
        status.setText("Renderer not running");
        status.setTextSize(11);
        status.setTextIsSelectable(true);
        ScrollView controls = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        controls.addView(panel);
        root.addView(controls,new LinearLayout.LayoutParams(-1,0,1f));
        panel.addView(status);
        Spinner profiles = new Spinner(this);
        String[] names={"v0.1 reference","Performance","Balanced","Ultra"};
        profiles.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));
        profiles.setSelection(quality);
        profiles.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> p) {}
            public void onItemSelected(AdapterView<?> p,android.view.View v,int pos,long id) { quality=pos; updateMaterial(); }
        });
        panel.addView(profiles);
        LinearLayout tabs=new LinearLayout(this);
        for(int i=0;i<4;i++) {
            final int selected=i;
            Button tab=new Button(this);
            tab.setText(new String[]{"Chats","Calls","People","Settings"}[i]);
            tab.setTextSize(10);
            tab.setPadding(0,0,0,0);
            tab.setOnClickListener(v->{selection=selected;updateMaterial();});
            tabs.addView(tab,new LinearLayout.LayoutParams(0,-2,1f));
        }
        panel.addView(tabs);
        benchmark=new Button(this);
        benchmark.setText("Start 30 s scroll test");
        benchmark.setOnClickListener(v->{
            if(running) { stopBenchmark(); return; }
            if(session==null) return;
            running=true; beginNs=lastTickNs=0;
            session.beginBenchmark();
            benchmark.setText("Stop scroll test");
            Choreographer.getInstance().postFrameCallback(tick);
        });
        panel.addView(benchmark);
        Button copy=new Button(this);
        copy.setText("Copy diagnostics");
        copy.setOnClickListener(v->copyReport());
        panel.addView(copy);
        Switch toggle = new Switch(this);
        toggle.setText("Optical glass");
        toggle.setChecked(glass);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            glass = checked;
            if (session != null) session.setGlass(checked);
        });
        panel.addView(toggle);
        Button move = new Button(this);
        move.setText("Move sample backdrop");
        move.setOnClickListener(v -> {
            revision = (revision + 20) % 10000;
            if (session != null) session.request(revision);
        });
        panel.addView(move);
        slider(panel,"Refraction",refraction,v->refraction=v);
        slider(panel,"Blur",blur,v->blur=v);
        slider(panel,"Dispersion",dispersion,v->dispersion=v);
        slider(panel,"Light",light,v->light=v);
        slider(panel,"Tint",tint,v->tint=v);
        setContentView(root);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("revision", revision);
        out.putBoolean("glass", glass);
        super.onSaveInstanceState(out);
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        if (texture != null) return;
        final TextureView target = new TextureView(this);
        texture = target;
        target.setOpaque(true);
        target.setContentDescription("Synthetic optical glass sample");
        target.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            private LegacyGlassSession owned;
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                if (!active || texture != target) return;
                owned = new LegacyGlassSession(surface, width, height, revision, glass, message ->
                        runOnUiThread(() -> {
                            if (active && texture == target) report(message);
                        }));
                session = owned;
                owned.start();
                updateMaterial();
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int w, int h) {
                if (owned != null) owned.resize(w, h);
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                if (owned == null) return true;
                if (session == owned) session = null;
                owned.closeAndReleaseOutput();
                owned = null;
                return false;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        });
        preview.addView(target, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        status.setText("Starting API 29+ GPU capture...");
    }

    @Override protected void onPause() {
        active = false;
        stopBenchmark();
        TextureView old = texture;
        texture = null;
        LegacyGlassSession oldSession = session;
        session = null;
        if (oldSession != null) oldSession.close();
        if (old != null) preview.removeView(old);
        super.onPause();
    }
}

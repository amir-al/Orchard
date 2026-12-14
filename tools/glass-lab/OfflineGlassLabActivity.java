/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.app.Activity;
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
        title.setText("Orchard Glass Lab");
        title.setTextSize(24);
        root.addView(title);
        TextView description = new TextView(this);
        description.setText("Offline Android 10+ renderer test. No Telegram account or real chat content. Toggle optical glass and move the synthetic backdrop.");
        root.addView(description);
        preview = new FrameLayout(this);
        preview.setBackgroundColor(0xff26394b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = lp.bottomMargin = dp(12);
        root.addView(preview, lp);
        status = new TextView(this);
        status.setText("Renderer not running");
        root.addView(status);
        Switch toggle = new Switch(this);
        toggle.setText("Optical glass");
        toggle.setChecked(glass);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            glass = checked;
            if (session != null) session.setGlass(checked);
        });
        root.addView(toggle);
        Button move = new Button(this);
        move.setText("Move sample backdrop");
        move.setOnClickListener(v -> {
            revision = (revision + 1) % 10000;
            if (session != null) session.request(revision);
        });
        root.addView(move);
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
                            if (active && texture == target) status.setText(message);
                        }));
                session = owned;
                owned.start();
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
        TextureView old = texture;
        texture = null;
        LegacyGlassSession oldSession = session;
        session = null;
        if (oldSession != null) oldSession.close();
        if (old != null) preview.removeView(old);
        super.onPause();
    }
}

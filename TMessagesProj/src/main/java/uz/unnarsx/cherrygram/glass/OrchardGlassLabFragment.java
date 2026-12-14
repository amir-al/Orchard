/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.content.Context;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.os.Build;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.Locale;

/** Explicitly opt-in, synthetic content only. No chat, window or screen capture. */
@RequiresApi(29)
public final class OrchardGlassLabFragment extends BaseFragment {
    private FrameLayout preview;
    private TextView status;
    private TextureView texture;
    private LegacyGlassSession session;
    private boolean active;
    private boolean glass = true;
    private int revision;

    @Override
    public View createView(Context context) {
        actionBar.setTitle("Orchard Glass Lab");
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12),
                AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        TextView explanation = new TextView(context);
        explanation.setText("Experimental GPU optical glass • synthetic backdrop only. Move the sample to compare refraction and lighting. No app-wide appearance changes.");
        explanation.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        explanation.setTextSize(15);
        root.addView(explanation);
        preview = new FrameLayout(context);
        preview.setBackgroundColor(0xff26394b);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        previewParams.topMargin = previewParams.bottomMargin = AndroidUtilities.dp(12);
        root.addView(preview, previewParams);
        status = new TextView(context);
        status.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        status.setTextSize(13);
        status.setText("Renderer not running");
        root.addView(status);
        Switch toggle = new Switch(context);
        toggle.setText("Optical glass");
        toggle.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        toggle.setChecked(glass);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            glass = checked;
            if (session != null) session.setGlass(checked);
        });
        root.addView(toggle);
        Button move = new Button(context);
        move.setText("Move sample backdrop");
        move.setOnClickListener(v -> {
            revision = (revision + 1) % 10000;
            if (session != null) session.request(revision);
        });
        root.addView(move);
        fragmentView = root;
        return root;
    }

    @Override public void onResume() {
        super.onResume();
        active = true;
        attachPreview();
    }

    @Override public void onPause() {
        active = false;
        detachPreview();
        super.onPause();
    }

    @Override public void onFragmentDestroy() {
        active = false;
        detachPreview();
        super.onFragmentDestroy();
    }

    private void attachPreview() {
        if (!active || preview == null || texture != null || Build.VERSION.SDK_INT < 29) return;
        final TextureView target = new TextureView(preview.getContext());
        texture = target;
        target.setOpaque(true);
        target.setContentDescription("Experimental synthetic liquid glass sample");
        target.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            private LegacyGlassSession owned;

            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                if (!active || texture != target) return;
                owned = new LegacyGlassSession(surface, width, height, revision, glass, message ->
                        AndroidUtilities.runOnUIThread(() -> {
                            if (active && texture == target && status != null) status.setText(message);
                        }));
                session = owned;
                owned.start();
            }

            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
                if (owned != null) owned.resize(width, height);
            }

            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                if (owned == null) return true;
                if (session == owned) session = null;
                // The EGL owner releases the SurfaceTexture after producer shutdown.
                owned.closeAndReleaseOutput();
                owned = null;
                return false;
            }

            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        });
        preview.addView(target, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        status.setText("Starting API 29+ GPU capture...");
    }

    private void detachPreview() {
        TextureView old = texture;
        texture = null;
        LegacyGlassSession oldSession = session;
        session = null;
        if (oldSession != null) oldSession.close();
        if (old != null && preview != null) preview.removeView(old);
    }
}

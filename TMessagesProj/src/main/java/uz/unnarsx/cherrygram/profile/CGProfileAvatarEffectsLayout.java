/*
 * Orchard Messenger public-build compatibility adapter.
 * Licensed under GNU GPL v3 or later. This is not a recovered private implementation.
 * Based on the public Cherrygram/Telegram caller interfaces.
 */
package uz.unnarsx.cherrygram.profile;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import java.util.function.Consumer;

/** Normal FrameLayout behavior until optional avatar effects are independently implemented. */
public class CGProfileAvatarEffectsLayout extends FrameLayout {
    public CGProfileAvatarEffectsLayout(Context context) { super(context); }
    public void applyPatternPulse(Canvas canvas, View relativeTo) {}
    public boolean dispatchGiftTouch(MotionEvent event) { return false; }
    public void setStoryRingDim(float dim) {}
    public void setGiftsView(int account, CGProfileGiftsView giftsView, View avatarGooey,
            View avatarContainer, View storyView, View topView, Consumer<Boolean> onMusicPlaying) {}
}

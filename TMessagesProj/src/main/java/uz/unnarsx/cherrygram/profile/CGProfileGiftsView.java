/*
 * Orchard Messenger public-build compatibility adapter.
 * Licensed under GNU GPL v3 or later. This is not a recovered private implementation.
 * Based on the public Cherrygram/Telegram caller interfaces.
 */
package uz.unnarsx.cherrygram.profile;

import android.content.Context;
import android.view.View;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.Stars.ProfileGiftsView;

/** Future carousel extension point. The caller uses the existing Telegram view instead. */
public class CGProfileGiftsView extends ProfileGiftsView {
    public CGProfileGiftsView(Context context, int account, long dialogId, View avatarContainer,
            ProfileActivity.AvatarImageView avatarImage, Theme.ResourcesProvider resourcesProvider) {
        super(context, account, dialogId, avatarContainer, avatarImage, resourcesProvider);
    }

    public static boolean isAvailable() { return false; }
    public boolean isInCarouselZoneOnScreen(float x, float y) { return false; }
}

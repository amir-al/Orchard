/*
 * Orchard Messenger public-build compatibility adapter.
 * Licensed under GNU GPL v3 or later. This is not a recovered private implementation.
 * Based on the public Cherrygram/Telegram caller interfaces.
 */
package uz.unnarsx.cherrygram.chats.ui;

import android.graphics.Canvas;
import android.graphics.RectF;
import org.telegram.ui.ActionBar.Theme;

/** Inactive extension point: standard reaction rendering stays in use. */
public final class MessageMenuReactionsGlass {
    public MessageMenuReactionsGlass(Theme.ResourcesProvider resourcesProvider) {}
    public void draw(Canvas canvas, RectF rect, float radius, int alpha, boolean isWindow) {}
}

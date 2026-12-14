/*
 * Orchard Messenger public-build compatibility adapter.
 * Licensed under GNU GPL v3 or later. This is not a recovered private implementation.
 * Based on the public Cherrygram/Telegram caller interfaces.
 */
package uz.unnarsx.cherrygram.profile;

import java.nio.ByteBuffer;

/** Inactive audio effects adapter; does not consume or alter the playback buffer. */
public final class CGProfileMusicBeat {
    public static final long DISPATCH_DELAY_MS = 0L;
    public static boolean hasListeners() { return false; }
    public void configure(int sampleRateHz, int channelCount, int encoding) {}
    public float consume(ByteBuffer buffer) { return -1f; }
    public static void dispatch(float beat) {}
}

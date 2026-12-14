/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

/** Confined to the consumer thread. A producer submission and its buffer must both finish. */
final class GlassFrameGate {
    private int submitted = -1;
    private boolean busy, producerDone, bufferSeen, closed;

    boolean begin(int revision) {
        if (closed || busy || revision == submitted) return false;
        submitted = revision;
        busy = true;
        producerDone = bufferSeen = false;
        return true;
    }

    boolean producerDone() {
        if (!busy || closed) return false;
        producerDone = true;
        return finish();
    }

    boolean bufferSeen() {
        if (!busy || closed) return false;
        bufferSeen = true;
        return finish();
    }

    private boolean finish() {
        if (!producerDone || !bufferSeen) return false;
        busy = false;
        return true;
    }

    boolean isBusy() { return busy; }
    void close() { closed = true; busy = false; }
}

package uz.unnarsx.cherrygram.glass;

public final class GlassFrameGateTest {
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Glass frame gate invariant");
    }
    public static void main(String[] args) {
        GlassFrameGate gate = new GlassFrameGate();
        check(gate.begin(0));
        check(!gate.begin(1));
        check(!gate.producerDone());
        check(gate.isBusy());
        check(gate.bufferSeen());
        check(!gate.isBusy());
        check(!gate.begin(0));
        check(gate.begin(3));
        check(!gate.bufferSeen());
        check(!gate.begin(4));
        check(gate.producerDone());
        check(gate.begin(4));
        gate.close();
        check(!gate.isBusy());
        check(!gate.producerDone());
        check(!gate.bufferSeen());
        check(!gate.begin(5));
        System.out.println("GlassFrameGate invariants passed");
    }
}

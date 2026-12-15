/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.HardwareRenderer;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.RecordingCanvas;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Surface;

import androidx.annotation.RequiresApi;

import org.telegram.ui.Components.blur3.capture.IBlur3Capture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Locale;
import java.util.Arrays;
import android.util.Log;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * API 29 GPU-only capture experiment. HWUI producer and EGL consumer are separate
 * workers so the consumer can drain even while syncAndDraw is waiting.
 * All GL objects belong to the consumer; RenderNode/HardwareRenderer to producer.
 * Do not pass real Views to the producer-thread capture callback.
 */
@RequiresApi(29)
final class LegacyGlassSession {
    interface Reporter { void report(String text); }
    interface LiveSource {
        // Main thread only: record a bounded region, never traverse Views on a worker.
        boolean capture(Canvas canvas,int width,int height);
        void released();
    }
    private final LiveSource liveSource;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private RenderNode liveNode; // main-thread recording; immutable until producer and consumer complete
    private volatile float liveSelectionCenter=.5f,liveSelectionWidth;
    private int liveUniform, regionUniform, cornerUniform, surfaceUniform, compoundUniform;
    private final boolean multiSurface;
    /** Immutable UI-thread geometry snapshot; rectangles use page-local top-left pixel coordinates. */
    static final class Region {
        final int left,top,width,height;
        final float corner,center,selection,press,compoundLeft,compoundRight,compoundGap;
        Region(int left,int top,int width,int height,float corner,float center,float selection,float press){
            this(left,top,width,height,corner,center,selection,press,0f,0f,0f);
        }
        Region(int left,int top,int width,int height,float corner,float center,float selection,float press,
               float compoundLeft,float compoundRight,float compoundGap){
            this.left=left;this.top=top;this.width=width;this.height=height;
            this.corner=corner;this.center=center;this.selection=selection;this.press=press;
            this.compoundLeft=compoundLeft;this.compoundRight=compoundRight;this.compoundGap=compoundGap;
        }
        boolean same(Region r){return r!=null&&left==r.left&&top==r.top&&width==r.width&&height==r.height&&corner==r.corner&&center==r.center&&selection==r.selection&&press==r.press&&compoundLeft==r.compoundLeft&&compoundRight==r.compoundRight&&compoundGap==r.compoundGap;}
    }
    private volatile Region[] regions=new Region[0];
    void setRegions(Region[] value){regions=value;}
    void setLiveSelection(float center,float width) {
        liveSelectionCenter=center; liveSelectionWidth=width;
    }
    private static final int CAPTURE_MAX_EDGE = 640;
    private static final long FRAME_TIMEOUT_MS = 2500;
    private final SurfaceTexture output;
    private final Reporter reporter;
    private final HandlerThread glThread = new HandlerThread("OrchardGlassGL");
    private final HandlerThread captureThread = new HandlerThread("OrchardGlassCapture");
    private Handler gl, capture;
    private final AtomicBoolean closing = new AtomicBoolean();
    private final AtomicInteger latest;
    private final GlassFrameGate gate = new GlassFrameGate();
    private volatile boolean glass;
    private final AtomicBoolean requestPosted = new AtomicBoolean();
    private final AtomicInteger requested = new AtomicInteger();
    private volatile Material material = new Material(3, 0.85f, 0.65f, 0.55f, 0.9f, 0.32f, 0);
    private final AtomicBoolean redrawPosted = new AtomicBoolean();
    private int advancedProgram, aq, am, ast, ao, ai, ac;
    private int blurH, blurV, blurWidth, blurHeight;
    private final int[] blurTextures=new int[2], blurFbos=new int[2];
    private int hStep,hSigma,hTransform,vStep,vSigma;
    private boolean blurBroken, blurDirty=true;
    private float lastBlur=-1f;
    private double blurSubmitMs;
    private String blurError="";
    private int advancedPosition, advancedTransform, advancedDimensions, advancedInputSize, advancedEnabled;
    private int completedCount, lastReportedRequests, lastReportedCompleted;
    private long benchmarkStartNs;
    private int benchmarkStartRequests, benchmarkStartCompleted;
    private boolean benchmarkEnding;
    private long lastReportNs, windowStartNs;
    private final double[] deliveries = new double[240];
    private int sampleCount;
    private double producerMs, consumeMs, swapMs, recordMs, submitMs, sumProducer, sumConsume, sumSwap, sumRecord, sumSubmit;
    private String glVersion = "unknown";
    private String advancedError = "";
    private int hwuiResult;

    static final class Material {
        final int quality;
        final float refraction, blur, dispersion, light, tint, selection, bevel, press, angle;
        final boolean spectral, adaptiveTint, nestedLens, reflection, rim, gaussian, fusion;
        final float caustic, separation;
        Material(int quality,float refraction,float blur,float dispersion,float light,float tint,int selection) {
            this(quality,refraction,blur,dispersion,light,tint,selection,.72f,true,true,true,true,true,0f,2.28f);
        }
        Material(int quality,float refraction,float blur,float dispersion,float light,float tint,float selection,
                 float bevel,boolean spectral,boolean adaptiveTint,boolean nestedLens,boolean reflection,boolean rim,float press,float angle) {
            this(quality,refraction,blur,dispersion,light,tint,selection,bevel,spectral,adaptiveTint,nestedLens,reflection,rim,press,angle,true,true,.65f,.20f);
        }
        Material(int quality,float refraction,float blur,float dispersion,float light,float tint,float selection,
                 float bevel,boolean spectral,boolean adaptiveTint,boolean nestedLens,boolean reflection,boolean rim,float press,float angle,
                 boolean gaussian,boolean fusion,float caustic,float separation) {
            this.gaussian=gaussian; this.fusion=fusion; this.caustic=caustic; this.separation=separation;
            this.quality=quality; this.refraction=refraction; this.blur=blur; this.dispersion=dispersion;
            this.light=light; this.tint=tint; this.selection=selection; this.bevel=bevel; this.spectral=spectral;
            this.adaptiveTint=adaptiveTint; this.nestedLens=nestedLens; this.reflection=reflection; this.rim=rim;
            this.press=press; this.angle=angle;
        }
    }

    void beginBenchmark() {
        if (!closing.get() && gl != null) gl.post(() -> {
            benchmarkStartNs = System.nanoTime();
            benchmarkStartRequests = requested.get();
            benchmarkStartCompleted = completedCount;
            benchmarkEnding = false;
            lastReportNs=0; windowStartNs=benchmarkStartNs;
            lastReportedRequests=benchmarkStartRequests; lastReportedCompleted=completedCount;
            sampleCount=0; sumProducer=sumConsume=sumSwap=sumRecord=sumSubmit=0;
            reporter.report("Benchmark started (30 seconds maximum)");
        });
    }

    void endBenchmark() {
        if (!closing.get() && gl != null) gl.post(() -> {
            benchmarkEnding=true;
            finishBenchmarkIfIdle();
        });
    }

    private void finishBenchmarkIfIdle() {
        if (!benchmarkEnding || gate.isBusy() || benchmarkStartNs==0) return;
        double seconds=Math.max(0.001,(System.nanoTime()-benchmarkStartNs)/1e9);
        int requests=requested.get()-benchmarkStartRequests;
        int completions=completedCount-benchmarkStartCompleted;
        String report=String.format(Locale.US,"Benchmark end: %.2f s | requests %d | completed %d | %.1f completed/s (not displayed FPS)",seconds,requests,completions,completions/seconds);
        reporter.report(report); Log.i("OrchardGlass",report);
        benchmarkEnding=false; benchmarkStartNs=0;
    }

    void setMaterial(Material value) {
        material = value;
        if (!closing.get() && gl != null && redrawPosted.compareAndSet(false,true)) gl.post(() -> {
            redrawPosted.set(false);
            redraw();
        });
    }
    private final int captureWidth, captureHeight;
    private int width, height;
    private boolean ready, stopping, hasFrame;
    private boolean cleaned, outputDestroyed, outputReleased; // synchronized on this
    private final float[] matrix = new float[16];
    private final FloatBuffer quad = ByteBuffer.allocateDirect(8 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLSurface window = EGL14.EGL_NO_SURFACE;
    private SurfaceTexture input;
    private Surface inputSurface;
    private int textureId, program, position, transform, dimensions, inputSize, enabled;
    private String gpu = "unknown";
    private long startedNs;
    // Producer-thread-only fields.
    private HardwareRenderer renderer;
    private RenderNode node;
    private final Paint scenePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF sceneRegion = new RectF();
    private static final String[] SAMPLE_LABELS = {"Orchard • Design team", "Weekend plans", "New messages", "Photo collection", "Liquid glass study", "Family chat", "Travel ideas", "Saved messages"};
    private int sceneRevision;
    private final IBlur3Capture syntheticCapture = (canvas, region) -> drawScene(canvas, sceneRevision);
    private final Runnable timeout = () -> fail("Capture timed out");

    LegacyGlassSession(SurfaceTexture output, int width, int height, int revision,
                       boolean glass, Reporter reporter) {
        this(output,width,height,revision,glass,reporter,null);
    }
    LegacyGlassSession(SurfaceTexture output,int width,int height,int revision,boolean glass,Reporter reporter,LiveSource liveSource) {
        this(output,width,height,revision,glass,reporter,liveSource,false);
    }
    LegacyGlassSession(SurfaceTexture output,int width,int height,int revision,boolean glass,Reporter reporter,LiveSource liveSource,boolean multiSurface) {
        this.liveSource=liveSource;
        this.multiSurface=multiSurface;
        this.output = output;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.reporter = reporter;
        this.glass = glass;
        latest = new AtomicInteger(revision);
        // Full-page multi-surface source, bounded independently from the legacy regional path.
        float scale = Math.min(multiSurface?0.65f:0.5f, (multiSurface?1280:CAPTURE_MAX_EDGE) / (float) Math.max(this.width, this.height));
        captureWidth = Math.max(2, Math.round(this.width * scale));
        captureHeight = Math.max(2, Math.round(this.height * scale));
        quad.put(new float[]{-1,-1, 1,-1, -1,1, 1,1}).position(0);
    }

    void start() {
        glThread.start();
        captureThread.start();
        gl = new Handler(glThread.getLooper());
        capture = new Handler(captureThread.getLooper());
        gl.post(this::init);
    }

    void request(int revision) {
        latest.set(revision);
        requested.incrementAndGet();
        if (!closing.get() && gl != null && requestPosted.compareAndSet(false,true)) gl.post(() -> {
            requestPosted.set(false);
            submit();
        });
    }

    void setGlass(boolean enabled) {
        glass = enabled;
        if (!closing.get() && gl != null) gl.post(this::redraw);
    }

    void resize(int w, int h) {
        if (!closing.get() && gl != null) gl.post(() -> {
            width = Math.max(1, w);
            height = Math.max(1, h);
            redraw();
        });
    }

    void close() {
        if (closing.compareAndSet(false, true) && gl != null) gl.post(this::shutdown);
    }

    synchronized void closeAndReleaseOutput() {
        outputDestroyed = true;
        close();
        releaseOutputIfOwned();
    }

    private synchronized void releaseOutputIfOwned() {
        if (cleaned && outputDestroyed && !outputReleased) {
            outputReleased = true;
            output.release();
        }
    }

    private void init() {
        if (closing.get()) { shutdown(); return; }
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            require(display != EGL14.EGL_NO_DISPLAY, "EGL display");
            int[] version = new int[2];
            require(EGL14.eglInitialize(display, version, 0, version, 1), "EGL initialize");
            int[] attrs = { EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, liveSource==null?0:8,
                    EGL14.EGL_NONE };
            EGLConfig[] configs = new EGLConfig[1];
            int[] count = new int[1];
            require(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0)
                    && count[0] > 0, "EGL config");
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            require(context != EGL14.EGL_NO_CONTEXT, "EGL context");
            window = EGL14.eglCreateWindowSurface(display, configs[0], output,
                    new int[]{EGL14.EGL_NONE}, 0);
            require(window != EGL14.EGL_NO_SURFACE, "EGL output");
            require(EGL14.eglMakeCurrent(display, window, window, context), "EGL current");
            // Do not change global HWUI settings or EGL swap interval for the app.
            String extensions = GLES20.glGetString(GLES20.GL_EXTENSIONS);
            require(extensions != null && (" " + extensions + " ").contains(" GL_OES_EGL_image_external "),
                    "External texture extension unavailable");
            gpu = GLES20.glGetString(GLES20.GL_RENDERER);
            glVersion = GLES20.glGetString(GLES20.GL_VERSION);
            program = link(GlassShaders.VERTEX, GlassShaders.FRAGMENT);
            position = GLES20.glGetAttribLocation(program, "aPosition");
            transform = GLES20.glGetUniformLocation(program, "uTransform");
            dimensions = GLES20.glGetUniformLocation(program, "uSize");
            inputSize = GLES20.glGetUniformLocation(program, "uInputSize");
            enabled = GLES20.glGetUniformLocation(program, "uEnabled");
            try {
                advancedProgram = link(GlassShaders.VERTEX, GlassShaders.ADVANCED);
                advancedPosition = GLES20.glGetAttribLocation(advancedProgram,"aPosition");
                advancedTransform = GLES20.glGetUniformLocation(advancedProgram,"uTransform");
                advancedDimensions = GLES20.glGetUniformLocation(advancedProgram,"uSize");
                advancedInputSize = GLES20.glGetUniformLocation(advancedProgram,"uInputSize");
                advancedEnabled = GLES20.glGetUniformLocation(advancedProgram,"uEnabled");
                aq = GLES20.glGetUniformLocation(advancedProgram,"uQuality");
                am = GLES20.glGetUniformLocation(advancedProgram,"uMaterial");
                ast = GLES20.glGetUniformLocation(advancedProgram,"uStyle");
                ao = GLES20.glGetUniformLocation(advancedProgram,"uOptics");
                ai = GLES20.glGetUniformLocation(advancedProgram,"uInteraction");
                ac = GLES20.glGetUniformLocation(advancedProgram,"uCinema");
                liveUniform=GLES20.glGetUniformLocation(advancedProgram,"uLive");
                regionUniform=GLES20.glGetUniformLocation(advancedProgram,"uRegion");
                cornerUniform=GLES20.glGetUniformLocation(advancedProgram,"uCorner");
                surfaceUniform=GLES20.glGetUniformLocation(advancedProgram,"uSurface");
                compoundUniform=GLES20.glGetUniformLocation(advancedProgram,"uCompound");
                GLES20.glUseProgram(advancedProgram);
                GLES20.glUniform1i(GLES20.glGetUniformLocation(advancedProgram,"uBlurred"),1);
            } catch (RuntimeException e) {
                advancedError = "Advanced shader unavailable: " + e.getMessage();
                Log.w("OrchardGlass", advancedError);
                if(liveSource!=null) throw new IllegalStateException("Live shader unavailable");
            }
            int[] ids = new int[1];
            GLES20.glGenTextures(1, ids, 0);
            textureId = ids[0];
            require(textureId != 0, "External texture creation");
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            input = new SurfaceTexture(textureId);
            input.setDefaultBufferSize(captureWidth, captureHeight);
            input.setOnFrameAvailableListener(surface -> onBuffer(), gl);
            inputSurface = new Surface(input);
            capture.post(this::initProducer);
        } catch (RuntimeException e) {
            fail("GPU setup: " + e.getMessage());
        }
    }

    private void initProducer() {
        if (closing.get()) return;
        try {
            node = new RenderNode("Orchard synthetic glass scene");
            node.setPosition(0, 0, captureWidth, captureHeight);
            renderer = new HardwareRenderer();
            renderer.setOpaque(true);
            if(liveSource==null) renderer.setContentRoot(node);
            renderer.setSurface(inputSurface);
            gl.post(() -> { ready = true; submit(); });
        } catch (RuntimeException e) {
            gl.post(() -> fail("Capture setup: " + e.getMessage()));
        }
    }

    private void submit() {
        if (!ready || closing.get()) return;
        int revision = latest.get();
        if (!gate.begin(revision)) return;
        startedNs = System.nanoTime();
        gl.postDelayed(timeout, FRAME_TIMEOUT_MS);
        if(liveSource==null) capture.post(() -> produce(revision));
        else ui.post(this::recordLive);
    }

    private void recordLive() {
        if(closing.get())return;
        try {
            long start=System.nanoTime();
            if(liveNode==null) {
                liveNode=new RenderNode("Orchard regional live backdrop");
                liveNode.setPosition(0,0,captureWidth,captureHeight);
            }
            RecordingCanvas canvas=liveNode.beginRecording(captureWidth,captureHeight);
            boolean valid;
            try { valid=liveSource.capture(canvas,captureWidth,captureHeight); }
            finally { liveNode.endRecording(); }
            if(!valid) {
                gl.post(()->fail("Live source no longer eligible"));
                return;
            }
            final RenderNode frame=liveNode;
            final double record=(System.nanoTime()-start)/1e6;
            if(!closing.get()) capture.post(()->submitLive(frame,record));
        } catch(RuntimeException e) {
            gl.post(()->fail("Live recording failed: "+e.getClass().getSimpleName()));
        }
    }

    private void submitLive(RenderNode frame,double record) {
        if(closing.get())return;
        try {
            long start=System.nanoTime();
            renderer.setContentRoot(frame);
            int result=renderer.createRenderRequest().setWaitForPresent(false).syncAndDraw();
            final double submission=(System.nanoTime()-start)/1e6;
            gl.post(()->{
                if(closing.get())return;
                recordMs=record; submitMs=submission; producerMs=record+submission; hwuiResult=result;
                int fatal=HardwareRenderer.SYNC_CONTEXT_IS_STOPPED|HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND;
                if((result&fatal)!=0)fail("Live HWUI result: "+result);
                else if(gate.producerDone())completed();
            });
        } catch(RuntimeException e) {
            gl.post(()->fail("Live submission failed: "+e.getClass().getSimpleName()));
        }
    }

    private void produce(int revision) {
        if (closing.get()) return;
        try {
            // The same callback contract as Telegram blur3, but a thread-owned
            // synthetic scene. View traversal on this worker would be unsafe.
            final long producerStart = System.nanoTime();
            sceneRevision = revision;
            RecordingCanvas canvas = node.beginRecording(captureWidth, captureHeight);
            try {
                sceneRegion.set(0,0,captureWidth,captureHeight);
                syntheticCapture.capture(canvas, sceneRegion);
            } finally {
                node.endRecording();
            }
            final long recorded = System.nanoTime();
            int result = renderer.createRenderRequest().setWaitForPresent(false).syncAndDraw();
            final long submitted = System.nanoTime();
            gl.post(() -> {
                producerMs = (submitted - producerStart)/1e6;
                recordMs = (recorded-producerStart)/1e6;
                submitMs = (submitted-recorded)/1e6;
                hwuiResult = result;
                if (closing.get()) return;
                int fatal = HardwareRenderer.SYNC_CONTEXT_IS_STOPPED | HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND;
                if ((result & fatal) != 0) fail("HWUI capture result: " + result);
                else if (gate.producerDone()) completed();
                // SYNC_FRAME_DROPPED is rescheduled by HWUI; watchdog bounds waiting.
            });
        } catch (RuntimeException e) {
            gl.post(() -> fail("Capture: " + e.getMessage()));
        }
    }

    private void drawScene(Canvas canvas, int revision) {
        canvas.drawColor(0xff203d55);
        float w = captureWidth, h = captureHeight;
        float rowH=h/7f;
        int step=Math.floorMod(revision,240);
        float offset=(step%30)*rowH/30f;
        int first=step/30;
        scenePaint.setColor(0xffe6ae63);
        canvas.drawCircle(w*.77f,h*.22f,w*.17f,scenePaint);
        for(int i=-1;i<9;i++) {
            int index=Math.floorMod(first+i,SAMPLE_LABELS.length);
            float top=i*rowH-offset;
            scenePaint.setColor((index&1)==0?0xff70bcac:0xff467aa0);
            float left=(index&1)==0?w*.07f:w*.28f;
            canvas.drawRoundRect(left,top,left+w*.65f,top+rowH*.72f,h*.025f,h*.025f,scenePaint);
            scenePaint.setColor(Color.WHITE);
            scenePaint.setTextSize(Math.max(8f,w*.035f));
            canvas.drawText(SAMPLE_LABELS[index],left+w*.035f,top+rowH*.43f,scenePaint);
        }
    }

    private void onBuffer() {
        if (input == null) return;
        try {
            // Always drain, including during shutdown while HWUI may still submit.
            long consumeStart = System.nanoTime();
            input.updateTexImage();
            input.getTransformMatrix(matrix);
            blurDirty=true;
            consumeMs = (System.nanoTime()-consumeStart)/1e6;
            hasFrame = true;
            if (!closing.get()) {
                redraw();
                if (gate.bufferSeen()) completed();
            }
        } catch (RuntimeException e) {
            fail("Texture consumer: " + e.getMessage());
        }
    }

    private void completed() {
        gl.removeCallbacks(timeout);
        long now = System.nanoTime();
        double latency = (now - startedNs) / 1e6;
        completedCount++;
        if (windowStartNs == 0) windowStartNs = startedNs;
        if (sampleCount < deliveries.length) deliveries[sampleCount++] = latency;
        sumProducer += producerMs; sumConsume += consumeMs; sumSwap += swapMs;
        sumRecord += recordMs; sumSubmit += submitMs;
        if (lastReportNs == 0 || now - lastReportNs >= 1000000000L) {
            double elapsed = Math.max(0.001,(now-windowStartNs)/1e9);
            int req = requested.get();
            int delta = completedCount-lastReportedCompleted;
            int requestDelta = req-lastReportedRequests;
            Arrays.sort(deliveries,0,sampleCount);
            double p50 = deliveries[(sampleCount-1)/2];
            double p95 = deliveries[Math.max(0,(int)Math.ceil(sampleCount*0.95)-1)];
            Material m = material;
            String report = String.format(Locale.US,
                    "%s | %s\nCapture %d×%d → %d×%d | %s\nDelivery last %.1f / p50 %.1f / p95 %.1f / max %.1f ms\nProducer avg %.2f (record %.2f / submit %.2f) ms | consume %.2f | swap %.2f ms\nCompleted %.1f/s | requested %d / completed %d in window | HWUI %d | total %d\nGlass %s | Material q%d R%.2f B%.2f D%.2f L%.2f T%.2f",
                    gpu,glVersion,captureWidth,captureHeight,width,height,
                    advancedProgram!=0 && m.quality>0 ? "advanced" : "reference",
                    latency,p50,p95,deliveries[sampleCount-1],sumProducer/delta,sumRecord/delta,sumSubmit/delta,
                    sumConsume/delta,sumSwap/delta,delta/elapsed,requestDelta,delta,hwuiResult,completedCount,
                    glass ? "on" : "off",m.quality,m.refraction,m.blur,m.dispersion,m.light,m.tint);
            if(multiSurface)report+="\nShared backdrop surfaces: "+regions.length;
            report += String.format(Locale.US,"\nBevel %.2f | spectrum %s | adaptive tint %s | inner lens %s | reflection %s | rim %s | light angle %.2f",m.bevel,m.spectral,m.adaptiveTint,m.nestedLens,m.reflection,m.rim,m.angle);
            double p99=deliveries[Math.max(0,(int)Math.ceil(sampleCount*.99)-1)];
            report += String.format(Locale.US,"\nP99 %.1f ms | Gaussian %s %dx%d | blur submit last %.2f ms | fusion %s | caustic %.2f | separation %.2f",p99,m.gaussian&&!blurBroken&&m.quality==3,blurWidth,blurHeight,blurSubmitMs,m.fusion,m.caustic,m.separation);
            if(!blurError.isEmpty())report+="\n"+blurError;
            if (!advancedError.isEmpty()) report += "\n"+advancedError;
            reporter.report(report);
            Log.i("OrchardGlass",report);
            lastReportNs=now; windowStartNs=now; lastReportedRequests=req; lastReportedCompleted=completedCount;
            sampleCount=0; sumProducer=sumConsume=sumSwap=sumRecord=sumSubmit=0;
        }
        submit(); // coalesce requests to the latest revision
        finishBenchmarkIfIdle();
    }

    // Two reusable downsampled FBOs. Only allocated if high-quality blur is requested.
    private void initBlur() {
        // Reuse two blur targets across every surface. No per-control FBOs.
        blurWidth=Math.max(2,captureWidth/2);
        blurHeight=Math.max(2,captureHeight/2);
        blurH=link(GlassShaders.VERTEX,GlassShaders.BLUR_H);
        hStep=GLES20.glGetUniformLocation(blurH,"uStep");
        hSigma=GLES20.glGetUniformLocation(blurH,"uSigma");
        hTransform=GLES20.glGetUniformLocation(blurH,"uTransform");
        blurV=link(GlassShaders.VERTEX,GlassShaders.BLUR_V);
        vStep=GLES20.glGetUniformLocation(blurV,"uStep");
        vSigma=GLES20.glGetUniformLocation(blurV,"uSigma");
        GLES20.glGenTextures(2,blurTextures,0);
        GLES20.glGenFramebuffers(2,blurFbos,0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        for(int i=0;i<2;i++) {
            require(blurTextures[i]!=0 && blurFbos[i]!=0,"Blur resource allocation");
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,blurTextures[i]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,blurWidth,blurHeight,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,blurFbos[i]);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,blurTextures[i],0);
            require(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)==GLES20.GL_FRAMEBUFFER_COMPLETE,"Blur framebuffer incomplete");
        }
        require(GLES20.glGetError()==GLES20.GL_NO_ERROR,"Blur allocation GL error");
    }
    private void blurQuad() {
        quad.position(0);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0,2,GLES20.GL_FLOAT,false,0,quad);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
        GLES20.glDisableVertexAttribArray(0);
    }
    private boolean prepareBlur(Material m,boolean useAdvanced) {
        blurSubmitMs=0;
        if(!glass || !useAdvanced || m.quality<3 || !m.gaussian || m.blur<=0.01f || blurBroken) return false;
        if(!blurDirty && Float.compare(lastBlur,m.blur)==0 && blurV!=0) return true;
        long start=System.nanoTime();
        try {
            if(blurV==0) initBlur();
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,blurFbos[0]);
            GLES20.glViewport(0,0,blurWidth,blurHeight);
            GLES20.glUseProgram(blurH);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,textureId);
            GLES20.glUniformMatrix4fv(hTransform,1,false,matrix,0);
            float sigma=0.5f+2.0f*m.blur;
            float stride=0.8f+1.6f*m.blur;
            GLES20.glUniform2f(hStep,stride/blurWidth,0);
            GLES20.glUniform1f(hSigma,sigma);
            blurQuad();
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,blurFbos[1]);
            GLES20.glUseProgram(blurV);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,blurTextures[0]);
            GLES20.glUniform2f(vStep,0,stride/blurHeight);
            GLES20.glUniform1f(vSigma,sigma);
            blurQuad();
            require(GLES20.glGetError()==GLES20.GL_NO_ERROR,"Gaussian pass GL error");
            blurDirty=false;
            lastBlur=m.blur;
            return true;
        } catch(RuntimeException e) {
            blurBroken=true;
            blurError="Gaussian fallback: "+e.getMessage();
            Log.w("OrchardGlass",blurError);
            return false;
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            blurSubmitMs=(System.nanoTime()-start)/1e6;
        }
    }

    private void redraw() {
        if (closing.get() || !hasFrame || program == 0) return;
        try {
            Material m = material;
            boolean useAdvanced = advancedProgram != 0 && m.quality > 0;
            boolean useBlur=prepareBlur(m,useAdvanced);
            GLES20.glViewport(0, 0, width, height);
            int drawProgram = useAdvanced ? advancedProgram : program;
            int drawPosition = useAdvanced ? advancedPosition : position;
            GLES20.glUseProgram(drawProgram);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
            GLES20.glUniformMatrix4fv(useAdvanced ? advancedTransform : transform, 1, false, matrix, 0);
            GLES20.glUniform2f(useAdvanced ? advancedDimensions : dimensions, width, height);
            GLES20.glUniform2f(useAdvanced ? advancedInputSize : inputSize, captureWidth, captureHeight);
            GLES20.glUniform1f(useAdvanced ? advancedEnabled : enabled, glass ? 1f : 0f);
            if (useAdvanced) {
                GLES20.glUniform1f(aq,m.quality);
                GLES20.glUniform4f(am,m.refraction,m.blur,m.dispersion,m.light);
                GLES20.glUniform2f(ast,m.tint,m.selection);
                GLES20.glUniform4f(ao,m.bevel,m.spectral?1f:0f,m.adaptiveTint?1f:0f,m.nestedLens?1f:0f);
                GLES20.glUniform4f(ai,m.reflection?1f:0f,m.rim?1f:0f,m.press,m.angle);
                GLES20.glUniform4f(ac,useBlur?m.blur:0f,liveSource==null&&m.fusion?1f:0f,m.caustic,m.separation);
                GLES20.glUniform3f(liveUniform,liveSource==null?0f:1f,liveSelectionCenter,liveSelectionWidth);
                GLES20.glUniform4f(regionUniform,0f,0f,1f,1f);
                GLES20.glUniform1f(cornerUniform,1f);
                GLES20.glUniform1f(surfaceUniform,multiSurface?1f:0f);
                GLES20.glUniform4f(compoundUniform,0f,0f,0f,0f);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
                // Distinct sampler units required even with blur disabled.
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,useBlur?blurTextures[1]:0);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            }
            quad.position(0);
            GLES20.glEnableVertexAttribArray(drawPosition);
            GLES20.glVertexAttribPointer(drawPosition, 2, GLES20.GL_FLOAT, false, 0, quad);
            if(multiSurface) {
                require(useAdvanced,"Multi-surface shader unavailable");
                GLES20.glClearColor(0,0,0,0);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                GLES20.glEnable(GLES20.GL_BLEND);
                GLES20.glBlendFunc(GLES20.GL_ONE,GLES20.GL_ONE_MINUS_SRC_ALPHA);
                for(Region r:regions) {
                    if(!GlassSurfaceGeometry.fits(r.left,r.top,r.width,r.height,width,height))continue;
                    int bottom=GlassSurfaceGeometry.glBottom(r.top,r.height,height);
                    GLES20.glViewport(r.left,bottom,r.width,r.height);
                    GLES20.glUniform2f(advancedDimensions,r.width,r.height);
                    GLES20.glUniform2f(advancedInputSize,Math.max(1f,captureWidth*r.width/(float)width),Math.max(1f,captureHeight*r.height/(float)height));
                    GLES20.glUniform4f(regionUniform,r.left/(float)width,bottom/(float)height,r.width/(float)width,r.height/(float)height);
                    GLES20.glUniform1f(cornerUniform,r.corner);
                    GLES20.glUniform4f(compoundUniform,r.compoundLeft>0f?1f:0f,r.compoundLeft,r.compoundRight,r.compoundGap);
                    GLES20.glUniform3f(liveUniform,1f,r.center,r.selection);
                    GLES20.glUniform4f(ai,m.reflection?1f:0f,m.rim?1f:0f,r.press,m.angle);
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
                }
                GLES20.glDisable(GLES20.GL_BLEND);
            } else {
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            }
            GLES20.glDisableVertexAttribArray(drawPosition);
            require(GLES20.glGetError() == GLES20.GL_NO_ERROR, "GL drawing error");
            long swapStart=System.nanoTime();
            require(EGL14.eglSwapBuffers(display, window), "EGL swap");
            swapMs=(System.nanoTime()-swapStart)/1e6;
        } catch (RuntimeException e) {
            fail("Composition: " + e.getMessage());
        }
    }

    private void fail(String message) {
        if (closing.compareAndSet(false, true)) {
            Log.e("OrchardGlass",message);
            reporter.report("Glass unavailable: " + message + ". Close the lab to return to the normal UI.");
        }
        shutdown();
    }

    private void shutdown() {
        if (stopping) return;
        stopping = true;
        gate.close();
        gl.removeCallbacks(timeout);
        // Keep the GL consumer alive until the producer is destroyed.
        capture.post(() -> {
            try {
                if (renderer != null) renderer.destroy();
            } catch (RuntimeException ignored) {
            } finally {
                renderer = null;
                node = null;
                gl.post(this::releaseGl);
                captureThread.quitSafely();
            }
        });
    }

    private void releaseGl() {
        try {
            if (input != null) {
                input.setOnFrameAvailableListener(null);
                input.release();
                input = null;
            }
            if (inputSurface != null) { inputSurface.release(); inputSurface = null; }
            if (context != EGL14.EGL_NO_CONTEXT && window != EGL14.EGL_NO_SURFACE) {
                if (program != 0) GLES20.glDeleteProgram(program);
                if (advancedProgram != 0) GLES20.glDeleteProgram(advancedProgram);
                if(blurH!=0)GLES20.glDeleteProgram(blurH);
                if(blurV!=0)GLES20.glDeleteProgram(blurV);
                GLES20.glDeleteFramebuffers(2,blurFbos,0);
                GLES20.glDeleteTextures(2,blurTextures,0);
                if (textureId != 0) GLES20.glDeleteTextures(1, new int[]{textureId}, 0);
            }
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window);
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
                EGL14.eglTerminate(display);
                EGL14.eglReleaseThread();
            }
            synchronized (this) {
                cleaned = true;
                releaseOutputIfOwned();
            }
            glThread.quitSafely();
            if(liveSource!=null)ui.post(()->{liveNode=null;liveSource.released();});
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }

    private static int compile(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        require(shader != 0, "Shader allocation");
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String error = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new IllegalStateException(error);
        }
        return shader;
    }

    private static int link(String vertex, String fragment) {
        int vs = compile(GLES20.GL_VERTEX_SHADER, vertex);
        int fs = 0, p = 0;
        try {
            fs = compile(GLES20.GL_FRAGMENT_SHADER, fragment);
            p = GLES20.glCreateProgram();
            require(p != 0, "Program allocation");
            GLES20.glAttachShader(p, vs);
            GLES20.glAttachShader(p, fs);
            GLES20.glBindAttribLocation(p, 0, "aPosition");
            GLES20.glLinkProgram(p);
            int[] status = new int[1];
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0);
            require(status[0] != 0, GLES20.glGetProgramInfoLog(p));
            GLES20.glUseProgram(p);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(p, "uBackdrop"), 0);
            return p;
        } catch (RuntimeException e) {
            if (p != 0) GLES20.glDeleteProgram(p);
            throw e;
        } finally {
            GLES20.glDeleteShader(vs);
            if (fs != 0) GLES20.glDeleteShader(fs);
        }
    }
}

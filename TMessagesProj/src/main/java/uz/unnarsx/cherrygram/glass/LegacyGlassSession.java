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
import android.view.Surface;

import androidx.annotation.RequiresApi;

import org.telegram.ui.Components.blur3.capture.IBlur3Capture;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Locale;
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
    private final Runnable timeout = () -> fail("Capture timed out");

    LegacyGlassSession(SurfaceTexture output, int width, int height, int revision,
                       boolean glass, Reporter reporter) {
        this.output = output;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.reporter = reporter;
        this.glass = glass;
        latest = new AtomicInteger(revision);
        float scale = Math.min(0.5f, CAPTURE_MAX_EDGE / (float) Math.max(this.width, this.height));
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
        if (!closing.get() && gl != null) gl.post(this::submit);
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
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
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
            program = link(GlassShaders.VERTEX, GlassShaders.FRAGMENT);
            position = GLES20.glGetAttribLocation(program, "aPosition");
            transform = GLES20.glGetUniformLocation(program, "uTransform");
            dimensions = GLES20.glGetUniformLocation(program, "uSize");
            inputSize = GLES20.glGetUniformLocation(program, "uInputSize");
            enabled = GLES20.glGetUniformLocation(program, "uEnabled");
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
            renderer.setContentRoot(node);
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
        capture.post(() -> produce(revision));
    }

    private void produce(int revision) {
        if (closing.get()) return;
        try {
            // The same callback contract as Telegram blur3, but a thread-owned
            // synthetic scene. View traversal on this worker would be unsafe.
            IBlur3Capture source = (canvas, region) -> drawScene(canvas, revision);
            RecordingCanvas canvas = node.beginRecording(captureWidth, captureHeight);
            try {
                source.capture(canvas, new RectF(0, 0, captureWidth, captureHeight));
            } finally {
                node.endRecording();
            }
            int result = renderer.createRenderRequest().setWaitForPresent(false).syncAndDraw();
            gl.post(() -> {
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
        float offset = (revision % 12) * h / 12f;
        scenePaint.setColor(0xffe6ae63);
        canvas.drawCircle(w * .77f, h * .22f, w * .17f, scenePaint);
        for (int i = -2; i < 10; i++) {
            float y = i * h / 7f - offset;
            scenePaint.setColor((i & 1) == 0 ? 0xff70bcac : 0xff467aa0);
            float left = (i & 1) == 0 ? w * .07f : w * .28f;
            canvas.drawRoundRect(left, y, left + w * .65f, y + h * .10f,
                    h * .025f, h * .025f, scenePaint);
            scenePaint.setColor(Color.WHITE);
            scenePaint.setTextSize(Math.max(8f, w * .039f));
            canvas.drawText("Orchard sample " + (i + 3), left + w * .035f, y + h * .06f, scenePaint);
        }
    }

    private void onBuffer() {
        if (input == null) return;
        try {
            // Always drain, including during shutdown while HWUI may still submit.
            input.updateTexImage();
            input.getTransformMatrix(matrix);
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
        double latency = (System.nanoTime() - startedNs) / 1e6;
        reporter.report(String.format(Locale.US, "%s • capture %d×%d • %.1f ms delivery (not GPU time)",
                gpu, captureWidth, captureHeight, latency));
        submit(); // coalesce requests to the latest revision
    }

    private void redraw() {
        if (closing.get() || !hasFrame || program == 0) return;
        try {
            GLES20.glViewport(0, 0, width, height);
            GLES20.glUseProgram(program);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
            GLES20.glUniformMatrix4fv(transform, 1, false, matrix, 0);
            GLES20.glUniform2f(dimensions, width, height);
            GLES20.glUniform2f(inputSize, captureWidth, captureHeight);
            GLES20.glUniform1f(enabled, glass ? 1f : 0f);
            quad.position(0);
            GLES20.glEnableVertexAttribArray(position);
            GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glDisableVertexAttribArray(position);
            require(GLES20.glGetError() == GLES20.GL_NO_ERROR, "GL drawing error");
            require(EGL14.eglSwapBuffers(display, window), "EGL swap");
        } catch (RuntimeException e) {
            fail("Composition: " + e.getMessage());
        }
    }

    private void fail(String message) {
        if (closing.compareAndSet(false, true)) {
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

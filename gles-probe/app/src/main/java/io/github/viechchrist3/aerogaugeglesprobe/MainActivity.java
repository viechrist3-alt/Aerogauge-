package io.github.viechchrist3.aerogaugeglesprobe;

import android.app.Activity;
import android.opengl.GLES32;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Locale;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public final class MainActivity extends Activity {
    static { System.loadLibrary("aerogauge_gles_native"); }
    private static native String nativeDescribeCurrentContext();
    private TextView status;
    private ProbeView surface;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101820);
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF);
        status.setTextSize(14);
        status.setPadding(16, 12, 16, 12);
        status.setText("Testing OpenGL ES 3.2 on this device…");
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));
        surface = new ProbeView();
        root.addView(surface, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void report(String value) {
        runOnUiThread(() -> status.setText(value));
    }

    @Override protected void onResume() {
        super.onResume();
        if (surface != null) surface.onResume();
    }

    @Override protected void onPause() {
        if (surface != null) surface.onPause();
        super.onPause();
    }

    private final class ProbeView extends GLSurfaceView {
        ProbeView() {
            super(MainActivity.this);
            setEGLContextClientVersion(3);
            setPreserveEGLContextOnPause(false);
            setRenderer(new ProbeRenderer());
            setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        }
    }

    private final class ProbeRenderer implements GLSurfaceView.Renderer {
        private int program;
        private int position;
        private FloatBuffer vertices;
        private boolean ready;
        private String testSummary = "";

        @Override public void onSurfaceCreated(GL10 ignored, EGLConfig config) {
            int[] version = new int[2];
            GLES32.glGetIntegerv(GLES32.GL_MAJOR_VERSION, version, 0);
            GLES32.glGetIntegerv(GLES32.GL_MINOR_VERSION, version, 1);
            String nativeInfo = nativeDescribeCurrentContext();
            String glVersion = GLES32.glGetString(GLES32.GL_VERSION);
            String renderer = GLES32.glGetString(GLES32.GL_RENDERER);
            String vendor = GLES32.glGetString(GLES32.GL_VENDOR);
            if (version[0] < 3 || (version[0] == 3 && version[1] < 2)) {
                ready = false;
                report("NOT SUPPORTED: OpenGL ES 3.2 required\nDetected: " + glVersion
                        + "\nGPU: " + renderer + "\nVendor: " + vendor);
                return;
            }

            String vertex = "#version 320 es\n"
                    + "in vec2 aPosition;\n"
                    + "void main(){ gl_Position=vec4(aPosition,0.0,1.0); }";
            String fragment = "#version 320 es\n"
                    + "precision mediump float;\n"
                    + "out vec4 color;\n"
                    + "void main(){ color=vec4(0.15,0.78,0.52,1.0); }";
            int vs = compile(GLES32.GL_VERTEX_SHADER, vertex);
            int fs = compile(GLES32.GL_FRAGMENT_SHADER, fragment);
            if (vs == 0 || fs == 0) {
                ready = false;
                report("GLES 3.2 detected, but graphics shader compilation FAILED\n"
                        + glVersion + "\nGPU: " + renderer);
                return;
            }
            program = GLES32.glCreateProgram();
            GLES32.glAttachShader(program, vs);
            GLES32.glAttachShader(program, fs);
            GLES32.glLinkProgram(program);
            int[] linked = new int[1];
            GLES32.glGetProgramiv(program, GLES32.GL_LINK_STATUS, linked, 0);
            GLES32.glDeleteShader(vs);
            GLES32.glDeleteShader(fs);
            if (linked[0] == 0) {
                String log = GLES32.glGetProgramInfoLog(program);
                ready = false;
                report("GLES 3.2 graphics shader link FAILED\n" + log + "\nGPU: " + renderer);
                return;
            }

            position = GLES32.glGetAttribLocation(program, "aPosition");
            float[] data = {-0.65f,-0.55f, 0.65f,-0.55f, 0.0f,0.68f};
            vertices = ByteBuffer.allocateDirect(data.length * 4)
                    .order(ByteOrder.nativeOrder()).asFloatBuffer();
            vertices.put(data).position(0);

            boolean framebufferOk = testOffscreenFramebuffer();
            boolean computeOk = testComputeDispatch();
            ready = true;
            testSummary = String.format(Locale.US,
                    "OpenGL ES %d.%d\nGPU: %s\nVendor: %s\n"
                    + "GLSL graphics: PASS\nOffscreen color+depth framebuffer: %s\n"
                    + "Compute shader + dispatch: %s\nVersion: %s",
                    version[0], version[1], renderer, vendor,
                    framebufferOk ? "PASS" : "FAIL",
                    computeOk ? "PASS" : "FAIL", nativeInfo, glVersion);
            report(testSummary);
        }

        private boolean testOffscreenFramebuffer() {
            int[] ids = new int[1];
            int framebuffer = 0;
            int texture = 0;
            int depth = 0;
            try {
                GLES32.glGenFramebuffers(1, ids, 0);
                framebuffer = ids[0];
                GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, framebuffer);

                GLES32.glGenTextures(1, ids, 0);
                texture = ids[0];
                GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, texture);
                GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MIN_FILTER, GLES32.GL_NEAREST);
                GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MAG_FILTER, GLES32.GL_NEAREST);
                GLES32.glTexImage2D(GLES32.GL_TEXTURE_2D, 0, GLES32.GL_RGBA8,
                        128, 128, 0, GLES32.GL_RGBA, GLES32.GL_UNSIGNED_BYTE, null);
                GLES32.glFramebufferTexture2D(GLES32.GL_FRAMEBUFFER,
                        GLES32.GL_COLOR_ATTACHMENT0, GLES32.GL_TEXTURE_2D, texture, 0);

                GLES32.glGenRenderbuffers(1, ids, 0);
                depth = ids[0];
                GLES32.glBindRenderbuffer(GLES32.GL_RENDERBUFFER, depth);
                GLES32.glRenderbufferStorage(GLES32.GL_RENDERBUFFER,
                        GLES32.GL_DEPTH_COMPONENT24, 128, 128);
                GLES32.glFramebufferRenderbuffer(GLES32.GL_FRAMEBUFFER,
                        GLES32.GL_DEPTH_ATTACHMENT, GLES32.GL_RENDERBUFFER, depth);

                boolean complete = GLES32.glCheckFramebufferStatus(GLES32.GL_FRAMEBUFFER)
                        == GLES32.GL_FRAMEBUFFER_COMPLETE;
                return complete && GLES32.glGetError() == GLES32.GL_NO_ERROR;
            } finally {
                GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
                if (depth != 0) { ids[0] = depth; GLES32.glDeleteRenderbuffers(1, ids, 0); }
                if (texture != 0) { ids[0] = texture; GLES32.glDeleteTextures(1, ids, 0); }
                if (framebuffer != 0) { ids[0] = framebuffer; GLES32.glDeleteFramebuffers(1, ids, 0); }
            }
        }

        private boolean testComputeDispatch() {
            String source = "#version 310 es\n"
                    + "layout(local_size_x=1, local_size_y=1, local_size_z=1) in;\n"
                    + "void main(){ memoryBarrier(); }";
            int shader = compile(GLES32.GL_COMPUTE_SHADER, source);
            if (shader == 0) return false;
            int computeProgram = GLES32.glCreateProgram();
            GLES32.glAttachShader(computeProgram, shader);
            GLES32.glLinkProgram(computeProgram);
            GLES32.glDeleteShader(shader);
            int[] linked = new int[1];
            GLES32.glGetProgramiv(computeProgram, GLES32.GL_LINK_STATUS, linked, 0);
            if (linked[0] == 0) {
                GLES32.glDeleteProgram(computeProgram);
                return false;
            }
            GLES32.glUseProgram(computeProgram);
            GLES32.glDispatchCompute(1, 1, 1);
            GLES32.glMemoryBarrier(GLES32.GL_ALL_BARRIER_BITS);
            GLES32.glFinish();
            int error = GLES32.glGetError();
            GLES32.glUseProgram(0);
            GLES32.glDeleteProgram(computeProgram);
            return error == GLES32.GL_NO_ERROR;
        }

        private int compile(int type, String source) {
            int shader = GLES32.glCreateShader(type);
            GLES32.glShaderSource(shader, source);
            GLES32.glCompileShader(shader);
            int[] ok = new int[1];
            GLES32.glGetShaderiv(shader, GLES32.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) {
                String log = GLES32.glGetShaderInfoLog(shader);
                GLES32.glDeleteShader(shader);
                report("GLSL ES shader compilation FAILED:\n" + log);
                return 0;
            }
            return shader;
        }

        @Override public void onSurfaceChanged(GL10 ignored, int width, int height) {
            GLES32.glViewport(0, 0, width, height);
        }

        @Override public void onDrawFrame(GL10 ignored) {
            GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
            GLES32.glClearColor(0.055f, 0.075f, 0.10f, 1.0f);
            GLES32.glClear(GLES32.GL_COLOR_BUFFER_BIT | GLES32.GL_DEPTH_BUFFER_BIT);
            if (!ready) return;
            GLES32.glUseProgram(program);
            GLES32.glEnableVertexAttribArray(position);
            GLES32.glVertexAttribPointer(position, 2, GLES32.GL_FLOAT, false, 0, vertices);
            GLES32.glDrawArrays(GLES32.GL_TRIANGLES, 0, 3);
            GLES32.glDisableVertexAttribArray(position);
        }
    }
}

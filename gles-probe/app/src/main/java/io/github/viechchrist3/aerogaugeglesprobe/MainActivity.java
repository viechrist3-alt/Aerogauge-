package io.github.viechchrist3.aerogaugeglesprobe;

import android.app.Activity;
import android.opengl.GLES32;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Locale;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public final class MainActivity extends Activity {
    private TextView status;
    private ProbeView surface;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101820);
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF);
        status.setTextSize(15);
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

        @Override public void onSurfaceCreated(GL10 ignored, EGLConfig config) {
            int[] version = new int[2];
            GLES32.glGetIntegerv(GLES32.GL_MAJOR_VERSION, version, 0);
            GLES32.glGetIntegerv(GLES32.GL_MINOR_VERSION, version, 1);
            String glVersion = GLES32.glGetString(GLES32.GL_VERSION);
            String renderer = GLES32.glGetString(GLES32.GL_RENDERER);
            String vendor = GLES32.glGetString(GLES32.GL_VENDOR);
            if (version[0] < 3 || (version[0] == 3 && version[1] < 2)) {
                ready = false;
                report("NOT SUPPORTED: OpenGL ES 3.2 required\n"
                        + "Detected: " + glVersion + "\nGPU: " + renderer
                        + "\nVendor: " + vendor);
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
                report("GLES 3.2 detected, but shader compilation FAILED\n"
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
                report("GLES 3.2 shader link FAILED\n" + log + "\nGPU: " + renderer);
                return;
            }
            position = GLES32.glGetAttribLocation(program, "aPosition");
            float[] data = {-0.65f,-0.55f, 0.65f,-0.55f, 0.0f,0.68f};
            vertices = ByteBuffer.allocateDirect(data.length * 4)
                    .order(ByteOrder.nativeOrder()).asFloatBuffer();
            vertices.put(data).position(0);
            ready = true;
            report(String.format(Locale.US,
                    "PASS — OpenGL ES %d.%d\nGPU: %s\nVendor: %s\nVersion: %s\n"
                    + "GLSL ES 3.20 shader compiled and linked. Triangle rendering test active.",
                    version[0], version[1], renderer, vendor, glVersion));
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
                report("GLSL ES 3.20 compilation FAILED:\n" + log);
                return 0;
            }
            return shader;
        }

        @Override public void onSurfaceChanged(GL10 ignored, int width, int height) {
            GLES32.glViewport(0, 0, width, height);
        }

        @Override public void onDrawFrame(GL10 ignored) {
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

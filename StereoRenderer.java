package com.example.vrscreen;

import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Draws the virtual display's frames twice, side by side, with lens (barrel) distortion
 * and a cursor dot, for a Cardboard-style viewer.
 */
public class StereoRenderer implements GLSurfaceView.Renderer {

    public interface Listener {
        /** Called on the main thread when a Surface for the virtual display is ready. */
        void onSurface(Surface surface);
    }

    // Tunable from the UI thread
    public volatile float scale = 0.85f;   // fraction of one eye's width the screen occupies
    public volatile float k1 = 0.22f;      // lens distortion terms
    public volatile float k2 = 0.24f;
    public volatile float shift = 0.05f;   // eye separation tweak (ndc)
    public volatile float curX, curY;      // cursor in virtual display pixels

    private final GLSurfaceView view;
    private final int dispW, dispH;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean frameReady = new AtomicBoolean(false);

    private SurfaceTexture st;
    private int texId, program;
    private int aPos, uTex, uTexMat, uHalf, uK1, uK2, uShift, uCursor, uDisp;
    private final float[] texMat = new float[16];
    private int width = 1, height = 1;
    private final FloatBuffer quad;

    private static final String VERT =
            "attribute vec2 aPos;\n" +
            "varying vec2 vP;\n" +
            "void main() {\n" +
            "  vP = aPos;\n" +
            "  gl_Position = vec4(aPos, 0.0, 1.0);\n" +
            "}\n";

    private static final String FRAG =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision highp float;\n" +
            "varying vec2 vP;\n" +
            "uniform samplerExternalOES uTex;\n" +
            "uniform mat4 uTexMat;\n" +
            "uniform vec2 uHalf;\n" +
            "uniform float uK1;\n" +
            "uniform float uK2;\n" +
            "uniform float uShift;\n" +
            "uniform vec2 uCursor;\n" +
            "uniform vec2 uDisp;\n" +
            "void main() {\n" +
            "  vec2 q = vec2(vP.x - uShift, vP.y);\n" +
            "  float r2 = dot(q, q);\n" +
            "  vec2 u = q * (1.0 + uK1 * r2 + uK2 * r2 * r2);\n" +
            "  vec2 s = u / uHalf;\n" +
            "  if (abs(s.x) > 1.0 || abs(s.y) > 1.0) {\n" +
            "    gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);\n" +
            "    return;\n" +
            "  }\n" +
            "  vec2 tc = s * 0.5 + 0.5;\n" +
            "  vec4 col = texture2D(uTex, (uTexMat * vec4(tc, 0.0, 1.0)).xy);\n" +
            "  vec2 px = vec2(tc.x * uDisp.x, (1.0 - tc.y) * uDisp.y);\n" +
            "  float d = length(px - uCursor);\n" +
            "  if (d < 11.0) col = vec4(1.0);\n" +
            "  else if (d < 15.0) col = vec4(0.0, 0.0, 0.0, 1.0);\n" +
            "  gl_FragColor = col;\n" +
            "}\n";

    public StereoRenderer(GLSurfaceView view, int dispW, int dispH, Listener listener) {
        this.view = view;
        this.dispW = dispW;
        this.dispH = dispH;
        this.listener = listener;
        this.curX = dispW / 2f;
        this.curY = dispH / 2f;
        float[] verts = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
        quad = ByteBuffer.allocateDirect(verts.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(verts).position(0);
        android.opengl.Matrix.setIdentityM(texMat, 0);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        program = buildProgram(VERT, FRAG);
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        uTex = GLES20.glGetUniformLocation(program, "uTex");
        uTexMat = GLES20.glGetUniformLocation(program, "uTexMat");
        uHalf = GLES20.glGetUniformLocation(program, "uHalf");
        uK1 = GLES20.glGetUniformLocation(program, "uK1");
        uK2 = GLES20.glGetUniformLocation(program, "uK2");
        uShift = GLES20.glGetUniformLocation(program, "uShift");
        uCursor = GLES20.glGetUniformLocation(program, "uCursor");
        uDisp = GLES20.glGetUniformLocation(program, "uDisp");

        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        texId = t[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        st = new SurfaceTexture(texId);
        st.setDefaultBufferSize(dispW, dispH);
        st.setOnFrameAvailableListener(new SurfaceTexture.OnFrameAvailableListener() {
            @Override
            public void onFrameAvailable(SurfaceTexture s) {
                frameReady.set(true);
                view.requestRender();
            }
        });
        final Surface surface = new Surface(st);
        main.post(new Runnable() {
            @Override
            public void run() {
                listener.onSurface(surface);
            }
        });
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = Math.max(2, w);
        height = Math.max(1, h);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (frameReady.getAndSet(false)) {
            st.updateTexImage();
            st.getTransformMatrix(texMat);
        }
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);

        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId);
        GLES20.glUniform1i(uTex, 0);
        GLES20.glUniformMatrix4fv(uTexMat, 1, false, texMat, 0);

        int vw = width / 2;
        int vh = height;
        float aspect = (float) dispW / dispH;
        float halfW = scale;
        float halfH = scale * vw / (aspect * vh);
        GLES20.glUniform2f(uHalf, halfW, halfH);
        GLES20.glUniform1f(uK1, k1);
        GLES20.glUniform1f(uK2, k2);
        GLES20.glUniform2f(uCursor, curX, curY);
        GLES20.glUniform2f(uDisp, dispW, dispH);

        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 8, quad);
        for (int eye = 0; eye < 2; eye++) {
            GLES20.glViewport(eye * vw, 0, vw, vh);
            GLES20.glUniform1f(uShift, eye == 0 ? -shift : shift);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }
        GLES20.glDisableVertexAttribArray(aPos);
    }

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(s);
            GLES20.glDeleteShader(s);
            throw new RuntimeException("Shader compile failed: " + log);
        }
        return s;
    }

    private static int buildProgram(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            throw new RuntimeException("Program link failed: " + GLES20.glGetProgramInfoLog(p));
        }
        return p;
    }
}

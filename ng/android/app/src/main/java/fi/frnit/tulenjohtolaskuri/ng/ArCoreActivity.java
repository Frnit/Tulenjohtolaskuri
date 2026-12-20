package fi.frnit.tulenjohtolaskuri.ng;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Matrix;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.ar.core.Anchor;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Config;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Session;
import com.google.ar.core.exceptions.CameraNotAvailableException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

public class ArCoreActivity extends AppCompatActivity {
    private FrameLayout root;
    private GLSurfaceView surface;
    private Session session;
    private ArRenderer renderer;
    private boolean installRequested;
    private boolean resumed;
    private final List<PlacedLabel> labels = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(this);
        surface = new GLSurfaceView(this); surface.setEGLContextClientVersion(2); surface.setPreserveEGLContextOnPause(true);
        renderer = new ArRenderer(); surface.setRenderer(renderer); surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY); root.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        TextView notice = new TextView(this); notice.setText("AR-huonetila käyttää Google Play -palveluita AR:lle. Ei pilviankkureita tai sijaintia. Tietosuoja: policies.google.com/privacy"); notice.setTextColor(Color.WHITE); notice.setTextSize(11); notice.setAutoLinkMask(1); notice.setBackgroundColor(0xB0000000); notice.setPadding(12, 8, 12, 8); FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP); root.addView(notice, np);
        TextView close = new TextView(this); close.setText("Sulje AR"); close.setTextColor(Color.WHITE); close.setTextSize(14); close.setGravity(Gravity.CENTER); close.setBackgroundColor(0xB0000000); close.setOnClickListener(v -> finish()); FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(120, 56, Gravity.BOTTOM | Gravity.END); cp.setMargins(0,0,12,12); root.addView(close, cp);
        surface.setOnTouchListener((v,e) -> { if(e.getAction()==MotionEvent.ACTION_UP && session!=null){ placeAt(e.getX(),e.getY()); return true;} return true; });
        setContentView(root);
    }

    private void ensureSession() {
        try {
            ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(this);
            if (availability.isTransient()) return;
            if (!availability.isSupported()) { fallback("ARCore ei ole yhteensopiva tällä laitteella."); return; }
            if (ArCoreApk.getInstance().requestInstall(this, !installRequested) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) { installRequested = true; return; }
            session = new Session(this); Config config = new Config(session); config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL); session.configure(config); renderer.session = session;
        } catch (Exception e) { fallback("ARCore ei käynnistynyt; CameraX-esikatselu jatkuu."); }
    }

    private void fallback(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); finish(); }
    @Override protected void onResume() { super.onResume(); resumed=true; ensureSession(); if(session!=null) try { session.resume(); surface.onResume(); } catch(CameraNotAvailableException e){ fallback("Kamera ei ole saatavilla ARCorelle."); } }
    @Override protected void onPause() { resumed=false; if(session!=null) { surface.onPause(); session.pause(); } super.onPause(); }
    @Override protected void onDestroy() { if(session!=null) session.close(); super.onDestroy(); }

    private void placeAt(float x,float y) { try { Frame frame=renderer.lastFrame; if(frame==null)return; for(HitResult hit:frame.hitTest(x,y)){ if(hit.getTrackable() instanceof Plane && ((Plane)hit.getTrackable()).isPoseInPolygon(hit.getHitPose())) { Anchor a=hit.createAnchor(); askName(a,x,y); return; } } Toast.makeText(this,"Pinta ei ole seurattavalla pinnalla.",Toast.LENGTH_SHORT).show(); } catch(Exception e){Toast.makeText(this,"Pinnan seuranta ei ole valmis.",Toast.LENGTH_SHORT).show();} }
    private void askName(Anchor anchor,float x,float y){ EditText input=new EditText(this); input.setHint("Esim. Ovi"); new AlertDialog.Builder(this).setTitle("Nimeä paikallinen ankkuri").setView(input).setNegativeButton("Peruuta",(d,w)->anchor.detach()).setPositiveButton("Tallenna",(d,w)->{String n=input.getText().toString().trim(); if(n.isEmpty()){anchor.detach();return;} TextView label=new TextView(this); label.setText(n);label.setTextColor(Color.WHITE);label.setBackgroundColor(0xB0000000);label.setPadding(10,6,10,6);root.addView(label,new FrameLayout.LayoutParams(-2,-2));labels.add(new PlacedLabel(anchor,label));}).show(); }
    private class PlacedLabel { Anchor anchor; TextView view; PlacedLabel(Anchor a,TextView v){anchor=a;view=v;} }

    private class ArRenderer implements GLSurfaceView.Renderer {
        Session session; Frame lastFrame; int texture; int program; boolean textureBound; FloatBuffer quad,texCoords; float[] ndc={-1,-1,1,-1,-1,1,1,1};
        public void onSurfaceCreated(javax.microedition.khronos.opengles.GL10 gl,javax.microedition.khronos.egl.EGLConfig c){ texture=createTexture(); program=program(); quad=ByteBuffer.allocateDirect(ndc.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();quad.put(ndc).position(0);texCoords=ByteBuffer.allocateDirect(8*4).order(ByteOrder.nativeOrder()).asFloatBuffer(); }
        public void onSurfaceChanged(javax.microedition.khronos.opengles.GL10 gl,int w,int h){ GLES20.glViewport(0,0,w,h); }
        public void onDrawFrame(javax.microedition.khronos.opengles.GL10 gl){ if(session==null)return; try { if(!textureBound){session.setCameraTextureName(texture);textureBound=true;} session.setDisplayGeometry(getWindowManager().getDefaultDisplay().getRotation(),surface.getWidth(),surface.getHeight()); lastFrame=session.update(); float[] transformed=new float[8]; lastFrame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,ndc,Coordinates2d.TEXTURE_NORMALIZED,transformed); texCoords.clear();texCoords.put(transformed).position(0); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); drawCamera(); projectLabels(lastFrame); } catch(Exception ignored){} }
        private void drawCamera(){ GLES20.glUseProgram(program); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture); int pos=GLES20.glGetAttribLocation(program,"aPos"); int uv=GLES20.glGetAttribLocation(program,"aTex"); GLES20.glEnableVertexAttribArray(pos);GLES20.glEnableVertexAttribArray(uv); GLES20.glVertexAttribPointer(pos,2,GLES20.GL_FLOAT,false,0,quad);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,0,texCoords);GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"s"),0); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4); GLES20.glDisableVertexAttribArray(pos);GLES20.glDisableVertexAttribArray(uv); }
        private void projectLabels(Frame frame) {
            if (labels.isEmpty()) return;
            float[] view = new float[16], proj = new float[16], vp = new float[16];
            frame.getCamera().getViewMatrix(view, 0);
            frame.getCamera().getProjectionMatrix(proj, 0, .1f, 100);
            android.opengl.Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
            for (PlacedLabel p : labels) {
                if (p.anchor.getTrackingState() != com.google.ar.core.TrackingState.TRACKING) continue;
                float[] out = new float[4];
                float[] point = {p.anchor.getPose().tx(), p.anchor.getPose().ty(), p.anchor.getPose().tz(), 1};
                android.opengl.Matrix.multiplyMV(out, 0, vp, 0, point, 0);
                if (out[3] <= 0) continue;
                float sx = (out[0] / out[3] * .5f + .5f) * root.getWidth();
                float sy = (1 - (out[1] / out[3] * .5f + .5f)) * root.getHeight();
                runOnUiThread(() -> { p.view.setX(sx); p.view.setY(sy); });
            }
        }
        private int createTexture(){int[] t=new int[1];GLES20.glGenTextures(1,t,0);GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,t[0]);GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);return t[0];}
        private int program(){String vs="attribute vec2 aPos;attribute vec2 aTex;varying vec2 vTex;void main(){gl_Position=vec4(aPos,0.,1.);vTex=aTex;}";String fs="#extension GL_OES_EGL_image_external : require\nprecision mediump float;uniform samplerExternalOES s;varying vec2 vTex;void main(){gl_FragColor=texture2D(s,vTex);}";int v=GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER);GLES20.glShaderSource(v,vs);GLES20.glCompileShader(v);int f=GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER);GLES20.glShaderSource(f,fs);GLES20.glCompileShader(f);int p=GLES20.glCreateProgram();GLES20.glAttachShader(p,v);GLES20.glAttachShader(p,f);GLES20.glLinkProgram(p);return p;}
    }
}

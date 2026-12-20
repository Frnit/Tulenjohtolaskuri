package fi.frnit.tulenjohtolaskuri.ng;

import android.app.AlertDialog;
import android.graphics.Color;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.text.util.Linkify;
import android.text.method.LinkMovementMethod;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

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
import java.util.concurrent.CopyOnWriteArrayList;

public class ArCoreActivity extends AppCompatActivity {
    private FrameLayout root;
    private GLSurfaceView surface;
    private Session session;
    private ArRenderer renderer;
    private boolean installRequested;
    private volatile boolean resumed;
    private int availabilityRetries;
    private TextView status;
    private static final int MAX_AVAILABILITY_RETRIES = 6;
    private static final String AR_PRIVACY_URL = "https://policies.google.com/privacy";
    private final CopyOnWriteArrayList<PlacedLabel> labels = new CopyOnWriteArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(this);
        surface = new GLSurfaceView(this);
        surface.setEGLContextClientVersion(2);
        surface.setPreserveEGLContextOnPause(true);
        renderer = new ArRenderer();
        surface.setRenderer(renderer);
        surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));

        TextView notice = new TextView(this);
        notice.setTextColor(Color.WHITE); notice.setTextSize(11); notice.setAutoLinkMask(Linkify.WEB_URLS);
        notice.setMovementMethod(LinkMovementMethod.getInstance()); notice.setBackgroundColor(0xB0000000);
        notice.setText("AR-huonetila käyttää Google Play -palveluita AR:lle. Ei pilviankkureita, sijaintia tai tallennusta. Tietosuoja: " + AR_PRIVACY_URL);
        notice.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.addView(notice, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        status = new TextView(this); status.setTextColor(Color.WHITE); status.setTextSize(13);
        status.setBackgroundColor(0xB0000000); status.setPadding(dp(12), dp(6), dp(12), dp(6));
        status.setText("ARCore käynnistyy…");
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        sp.topMargin = dp(58); root.addView(status, sp);

        Button close = new Button(this); close.setText("Sulje AR"); close.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        cp.setMargins(dp(8), dp(8), dp(12), dp(12)); root.addView(close, cp);
        surface.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_UP) renderer.queueHitTest(e.getX(), e.getY());
            return true;
        });
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        setContentView(root);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void setStatus(String text) { runOnUiThread(() -> { if (!isFinishing() && status != null) status.setText(text); }); }

    private void ensureSession() {
        if (!resumed || isFinishing() || isDestroyed()) return;
        try {
            ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(this);
            if (availability.isTransient()) {
                if (++availabilityRetries <= MAX_AVAILABILITY_RETRIES && resumed) {
                    setStatus("ARCore tarkistaa laitteen tukea…");
                    root.postDelayed(this::ensureSession, 500L);
                } else fallback("ARCore-laitetukea ei saatu tarkistettua. CameraX-esikatselu jatkuu.");
                return;
            }
            if (!availability.isSupported()) { fallback("ARCore ei ole yhteensopiva tällä laitteella."); return; }
            if (ArCoreApk.getInstance().requestInstall(this, !installRequested) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) { installRequested = true; return; }
            if (session == null) {
                Session created = new Session(this); Config config = new Config(created);
                config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL); created.configure(config); session = created;
            }
            if (resumed) resumeSession();
        } catch (Exception e) { fallback("ARCore ei käynnistynyt; CameraX-esikatselu jatkuu."); }
    }

    private void resumeSession() {
        try { session.resume(); renderer.setSession(session); renderer.requestTextureRebind(); surface.onResume(); setStatus("Etsitään pintoja… Napauta ovea, kun pinta näkyy."); }
        catch (CameraNotAvailableException e) { fallback("Kamera ei ole saatavilla ARCorelle. CameraX-esikatselu jatkuu."); }
    }

    private void fallback(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); finish(); }
    @Override protected void onResume() { super.onResume(); resumed=true; ensureSession(); }
    @Override protected void onPause() { resumed=false; if(session!=null) { surface.onPause(); renderer.setSession(null); session.pause(); } super.onPause(); }
    @Override protected void onDestroy() { resumed=false; if(session!=null) { renderer.setSession(null); session.close(); session=null; } super.onDestroy(); }

    private void askName(Anchor anchor){ if(!resumed||isFinishing()||(android.os.Build.VERSION.SDK_INT>=17&&isDestroyed())){anchor.detach();return;} EditText input=new EditText(this); input.setHint("Esim. Ovi"); new AlertDialog.Builder(this).setTitle("Nimeä paikallinen ankkuri").setView(input).setNegativeButton("Peruuta",(d,w)->anchor.detach()).setPositiveButton("Tallenna",(d,w)->{String n=input.getText().toString().trim(); if(n.isEmpty()){anchor.detach();return;} TextView label=new TextView(this); label.setText(n);label.setTextColor(Color.WHITE);label.setBackgroundColor(0xB0000000);label.setPadding(dp(10),dp(6),dp(10),dp(6));label.setOnClickListener(v->editLabel(findLabel(label)));root.addView(label,new FrameLayout.LayoutParams(-2,-2));labels.add(new PlacedLabel(anchor,label));}).show(); }
    private PlacedLabel findLabel(TextView view){for(PlacedLabel label:labels)if(label.view==view)return label;return null;}
    private void editLabel(PlacedLabel placed){if(placed==null)return;EditText input=new EditText(this);input.setText(placed.view.getText());new AlertDialog.Builder(this).setTitle("Muokkaa nimilappua").setView(input).setNegativeButton("Poista",(d,w)->{placed.anchor.detach();root.removeView(placed.view);labels.remove(placed);}).setPositiveButton("Tallenna",(d,w)->{String name=input.getText().toString().trim();if(!name.isEmpty())placed.view.setText(name);}).show();}
    private class PlacedLabel { Anchor anchor; TextView view; PlacedLabel(Anchor a,TextView v){anchor=a;view=v;} }

    private class ArRenderer implements GLSurfaceView.Renderer {
        private volatile Session activeSession; private volatile boolean textureNeedsRebind=true; private volatile float tapX=Float.NaN,tapY=Float.NaN;
        int texture; int program; boolean textureBound; FloatBuffer quad,texCoords; float[] ndc={-1,-1,1,-1,-1,1,1,1}; String lastStatus;
        void setSession(Session value){activeSession=value;textureNeedsRebind=true;}
        void requestTextureRebind(){textureNeedsRebind=true;}
        void queueHitTest(float x,float y){tapX=x;tapY=y;}
        public void onSurfaceCreated(javax.microedition.khronos.opengles.GL10 gl,javax.microedition.khronos.egl.EGLConfig c){ texture=createTexture(); program=program(); quad=ByteBuffer.allocateDirect(ndc.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();quad.put(ndc).position(0);texCoords=ByteBuffer.allocateDirect(8*4).order(ByteOrder.nativeOrder()).asFloatBuffer();textureBound=false;textureNeedsRebind=true; }
        public void onSurfaceChanged(javax.microedition.khronos.opengles.GL10 gl,int w,int h){ GLES20.glViewport(0,0,w,h); }
        public void onDrawFrame(javax.microedition.khronos.opengles.GL10 gl){ Session current=activeSession; if(current==null||!resumed)return; try { if(!textureBound||textureNeedsRebind){current.setCameraTextureName(texture);textureBound=true;textureNeedsRebind=false;} current.setDisplayGeometry(getWindowManager().getDefaultDisplay().getRotation(),surface.getWidth(),surface.getHeight()); Frame frame=current.update(); if(frame.getCamera().getTrackingState()!=com.google.ar.core.TrackingState.TRACKING){tapX=Float.NaN;tapY=Float.NaN;updateStatus("Seuranta käynnistyy… osoita tekstuuripintaista aluetta.");hideLabels();}else{updateStatus("Seuranta valmis. Napauta pintaa nimilapun lisäämiseksi.");performQueuedHitTest(frame);projectLabels(frame);} float[] transformed=new float[8];frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,ndc,Coordinates2d.TEXTURE_NORMALIZED,transformed);texCoords.clear();texCoords.put(transformed).position(0);GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);drawCamera(); }catch(Exception e){updateStatus("ARCore-kamera katkesi. Palaa ja yritä uudelleen.");hideLabels();} }
        private void updateStatus(String value){if(value.equals(lastStatus))return;lastStatus=value;setStatus(value);}
        private void hideLabels(){synchronized(labels){for(PlacedLabel p:labels)p.view.post(()->p.view.setVisibility(View.INVISIBLE));}}
        private void performQueuedHitTest(Frame frame){float x=tapX,y=tapY;if(Float.isNaN(x)||Float.isNaN(y))return;tapX=Float.NaN;tapY=Float.NaN;for(HitResult hit:frame.hitTest(x,y)){if(hit.getTrackable() instanceof Plane){Plane plane=(Plane)hit.getTrackable();if(plane.getTrackingState()==com.google.ar.core.TrackingState.TRACKING&&plane.isPoseInPolygon(hit.getHitPose())){Anchor anchor=hit.createAnchor();runOnUiThread(()->askName(anchor));return;}}}runOnUiThread(()->Toast.makeText(ArCoreActivity.this,"Pintaa ei voitu ankkuroida. Osoita seinää tai ovea uudelleen.",Toast.LENGTH_SHORT).show());}
        private void drawCamera(){ GLES20.glUseProgram(program); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture); int pos=GLES20.glGetAttribLocation(program,"aPos"); int uv=GLES20.glGetAttribLocation(program,"aTex"); GLES20.glEnableVertexAttribArray(pos);GLES20.glEnableVertexAttribArray(uv); GLES20.glVertexAttribPointer(pos,2,GLES20.GL_FLOAT,false,0,quad);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,0,texCoords);GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"s"),0); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4); GLES20.glDisableVertexAttribArray(pos);GLES20.glDisableVertexAttribArray(uv); }
        private void projectLabels(Frame frame) {
            if (labels.isEmpty()) return;
            float[] view = new float[16], proj = new float[16], vp = new float[16];
            frame.getCamera().getViewMatrix(view, 0);
            frame.getCamera().getProjectionMatrix(proj, 0, .1f, 100);
            android.opengl.Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
            for (PlacedLabel p : labels) {
                if (p.anchor.getTrackingState() != com.google.ar.core.TrackingState.TRACKING) { p.view.post(() -> p.view.setVisibility(View.INVISIBLE)); continue; }
                float[] out = new float[4];
                float[] point = {p.anchor.getPose().tx(), p.anchor.getPose().ty(), p.anchor.getPose().tz(), 1};
                android.opengl.Matrix.multiplyMV(out, 0, vp, 0, point, 0);
                final boolean visible = out[3] > 0 && Math.abs(out[0]) <= out[3] && Math.abs(out[1]) <= out[3];
                final float sx = visible ? surface.getLeft() + (out[0] / out[3] * .5f + .5f) * surface.getWidth() : 0;
                final float sy = visible ? surface.getTop() + (1 - (out[1] / out[3] * .5f + .5f)) * surface.getHeight() : 0;
                runOnUiThread(() -> { p.view.setVisibility(visible ? View.VISIBLE : View.INVISIBLE); if (visible) { p.view.setX(sx - p.view.getWidth()/2f); p.view.setY(sy - p.view.getHeight()/2f); } });
            }
        }
        private int createTexture(){int[] t=new int[1];GLES20.glGenTextures(1,t,0);GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,t[0]);GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);return t[0];}
        private int program(){String vs="attribute vec2 aPos;attribute vec2 aTex;varying vec2 vTex;void main(){gl_Position=vec4(aPos,0.,1.);vTex=aTex;}";String fs="#extension GL_OES_EGL_image_external : require\nprecision mediump float;uniform samplerExternalOES s;varying vec2 vTex;void main(){gl_FragColor=texture2D(s,vTex);}";int v=GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER);GLES20.glShaderSource(v,vs);GLES20.glCompileShader(v);int f=GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER);GLES20.glShaderSource(f,fs);GLES20.glCompileShader(f);int p=GLES20.glCreateProgram();GLES20.glAttachShader(p,v);GLES20.glAttachShader(p,f);GLES20.glLinkProgram(p);return p;}
    }
}

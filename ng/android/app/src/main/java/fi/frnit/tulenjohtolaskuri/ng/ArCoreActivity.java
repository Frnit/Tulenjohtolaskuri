package fi.frnit.tulenjohtolaskuri.ng;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.text.util.Linkify;
import android.text.method.LinkMovementMethod;
import android.text.InputFilter;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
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
    private TextView capability;
    private PlaneOverlayView planeOverlay;
    private volatile boolean showPlanes;
    private volatile boolean verticalOnly;
    private boolean depthSupported;
    private float downX, downY;
    private boolean multiTouch;
    private static final int MAX_AVAILABILITY_RETRIES = 6;
    private static final String AR_PRIVACY_URL = "https://policies.google.com/privacy";
    private final CopyOnWriteArrayList<PlacedLabel> labels = new CopyOnWriteArrayList<>();
    private SharedPreferences stability;
    private int recordedVertical = -1, recordedOther = -1;
    private String stabilityMode = "Kaikki", stabilityHit = "Ei osumaa";
    private String recordedTracking, recordedStatus;
    private final Object stabilityLock = new Object();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        stability = getSharedPreferences("ng_stability", MODE_PRIVATE);
        stability.edit().remove("ar_status").remove("ar_hit").remove("ar_depth").remove("ar_tracking").remove("ar_vertical").remove("ar_other").apply();
        recordStatus("ARCore käynnistyy…");
        recordTracking("Odottaa ensilukkoa");
        recordHit("Ei osumaa");
        root = new FrameLayout(this);
        surface = new GLSurfaceView(this);
        surface.setEGLContextClientVersion(2);
        surface.setPreserveEGLContextOnPause(true);
        renderer = new ArRenderer();
        surface.setRenderer(renderer);
        surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        root.addView(surface, new FrameLayout.LayoutParams(-1, -1));

        planeOverlay = new PlaneOverlayView();
        planeOverlay.setVisibility(View.GONE);
        root.addView(planeOverlay, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout topControls = new LinearLayout(this);
        topControls.setOrientation(LinearLayout.VERTICAL);
        topControls.setPadding(dp(8), dp(8), dp(8), 0);
        TextView notice = new TextView(this);
        notice.setTextColor(Color.WHITE); notice.setTextSize(11); notice.setAutoLinkMask(Linkify.WEB_URLS);
        notice.setMovementMethod(LinkMovementMethod.getInstance()); notice.setBackgroundColor(0xB0000000);
        notice.setText("ARCore · Google Play Services for AR · Ei pilviankkureita tai tallennusta. Tietosuoja: " + AR_PRIVACY_URL);
        notice.setPadding(dp(12), dp(8), dp(12), dp(8));
        topControls.addView(notice, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this); status.setTextColor(Color.WHITE); status.setTextSize(13);
        status.setBackgroundColor(0xB0000000); status.setPadding(dp(12), dp(6), dp(12), dp(6));
        status.setText("ARCore käynnistyy…");
        topControls.addView(status, new LinearLayout.LayoutParams(-1, -2));

        capability = new TextView(this);
        capability.setTextColor(Color.rgb(156, 244, 199));
        capability.setTextSize(11);
        capability.setBackgroundColor(0xD9152928);
        capability.setPadding(dp(10), dp(5), dp(10), dp(5));
        Button planes = chip("Pinnat: pois");
        Button mode = chip("Tila: Kaikki");
        planes.setOnClickListener(v -> {
            showPlanes = !showPlanes;
            planeOverlay.setVisibility(showPlanes ? View.VISIBLE : View.GONE);
            planes.setText(showPlanes ? "Pinnat: päällä" : "Pinnat: pois");
        });
        mode.setOnClickListener(v -> {
            verticalOnly = !verticalOnly;
            mode.setText(verticalOnly ? "Tila: Seinä" : "Tila: Kaikki");
            renderer.clearPendingTap();
            recordMode(verticalOnly ? "Seinä" : "Kaikki");
        });
        LinearLayout featureRow = new LinearLayout(this);
        featureRow.setOrientation(LinearLayout.HORIZONTAL);
        featureRow.setGravity(Gravity.CENTER_VERTICAL);
        featureRow.addView(capability, new LinearLayout.LayoutParams(0, -2, 1));
        featureRow.addView(mode, new LinearLayout.LayoutParams(-2, -2));
        featureRow.addView(planes, new LinearLayout.LayoutParams(-2, -2));
        topControls.addView(featureRow, new LinearLayout.LayoutParams(-1, -2));
        root.addView(topControls, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        Button close = chip("Sulje AR"); close.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        cp.setMargins(dp(8), dp(8), dp(12), dp(12)); root.addView(close, cp);
        surface.setOnTouchListener((v, e) -> {
            renderer.handleTouch(e);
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
    private Button chip(String text) {
        Button button = new Button(this);
        button.setText(text); button.setTextColor(Color.rgb(156, 244, 199));
        button.setTextSize(11); button.setMinHeight(dp(48)); button.setMinWidth(dp(48));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xD9152928); background.setCornerRadius(dp(14));
        button.setBackground(background); return button;
    }
    private void setStatus(String text) { recordStatus(text); runOnUiThread(() -> { if (!isFinishing() && status != null) status.setText(text); }); }
    private void recordStatus(String text) { if (text.equals(recordedStatus)) return; recordedStatus = text; if (stability != null) stability.edit().putString("ar_status", text).apply(); }
    private void recordTracking(String text) { if (text.equals(recordedTracking)) return; recordedTracking = text; if (stability != null) stability.edit().putString("ar_tracking", text).apply(); }
    private void recordHit(String text) { synchronized (stabilityLock) { stabilityHit = text; persistHit(); } }
    private void recordMode(String text) { synchronized (stabilityLock) { stabilityMode = text; stabilityHit = "Ei osumaa"; persistHit(); } }
    private void persistHit() { if (stability != null) stability.edit().putString("ar_hit", "Tila: " + stabilityMode + "; " + stabilityHit).apply(); }
    private void recordDepth(boolean supported) { if (stability != null) stability.edit().putString("ar_depth", supported ? "Syvyystuki saatavilla, ei käytössä" : "Syvyystuki ei saatavilla").apply(); }
    private void recordCounts(int vertical, int other) { if (vertical == recordedVertical && other == recordedOther) return; recordedVertical = vertical; recordedOther = other; if (stability != null) stability.edit().putInt("ar_vertical", vertical).putInt("ar_other", other).apply(); }

    private class PlaneOverlayView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        private volatile List<float[]> polygons = new ArrayList<>();

        PlaneOverlayView() {
            super(ArCoreActivity.this); setWillNotDraw(false); setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            fill.setColor(0x3515A886); fill.setStyle(Paint.Style.FILL);
            outline.setColor(0xB09CF4C7); outline.setStyle(Paint.Style.STROKE); outline.setStrokeWidth(dp(2));
        }

        void update(List<float[]> next) { polygons = new ArrayList<>(next); postInvalidateOnAnimation(); }
        void clear() { if (!polygons.isEmpty()) { polygons = Collections.emptyList(); postInvalidateOnAnimation(); } }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save(); canvas.clipRect(0, 0, getWidth(), getHeight());
            for (float[] points : polygons) {
                if (points.length < 6) continue;
                Path path = new Path(); path.moveTo(points[0], points[1]);
                for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
                path.close(); canvas.drawPath(path, fill); canvas.drawPath(path, outline);
            }
            canvas.restore();
        }
    }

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
                try { depthSupported = created.isDepthModeSupported(Config.DepthMode.AUTOMATIC); }
                catch (RuntimeException ignored) { depthSupported = false; }
                setStatus("ARCore valmis. Syvyystuki: " + (depthSupported ? "kyllä" : "ei") + "."); recordDepth(depthSupported);
                capability.setText("Syvyystuki: " + (depthSupported ? "kyllä" : "ei") + " · ei käytössä");
            }
            if (resumed) resumeSession();
        } catch (Exception e) { fallback("ARCore ei käynnistynyt; CameraX-esikatselu jatkuu."); }
    }

    private void resumeSession() {
        try { session.resume(); renderer.setSession(session); renderer.requestTextureRebind(); surface.onResume(); setStatus("Etsitään pintoja… Napauta ovea, kun pinta näkyy."); }
        catch (CameraNotAvailableException e) { fallback("Kamera ei ole saatavilla ARCorelle. CameraX-esikatselu jatkuu."); }
    }

    private void fallback(String message) { recordStatus(message); Toast.makeText(this, message, Toast.LENGTH_LONG).show(); finish(); }
    @Override protected void onResume() { super.onResume(); resumed=true; planeOverlay.setVisibility(showPlanes?View.VISIBLE:View.GONE); ensureSession(); }
    @Override protected void onPause() { resumed=false; renderer.clearPendingTap(); renderer.hideLabels(); planeOverlay.setVisibility(View.GONE); if(session!=null) { surface.onPause(); renderer.setSession(null); session.pause(); } super.onPause(); }
    @Override protected void onDestroy() { resumed=false; if(session!=null) { renderer.setSession(null); session.close(); session=null; } super.onDestroy(); }

    private void askName(Anchor anchor) {
        if (!resumed || isFinishing() || (android.os.Build.VERSION.SDK_INT >= 17 && isDestroyed())) {
            cancelPendingAnchor(anchor);
            return;
        }
        EditText input = new EditText(this);
        input.setHint("Esim. Ovi");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        final boolean[] resolved = {false};
        Runnable cancel = () -> {
            if (resolved[0]) return;
            resolved[0] = true;
            cancelPendingAnchor(anchor);
        };
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Nimeä paikallinen ankkuri")
                .setView(input)
                .setNegativeButton("Peruuta", (d, w) -> cancel.run())
                .setPositiveButton("Tallenna", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty() || !resumed || isFinishing()) {
                cancel.run();
                dialog.dismiss();
                return;
            }
            resolved[0] = true;
            TextView label = new TextView(this);
            label.setText(name);
            label.setTextColor(Color.WHITE);
            label.setTextSize(15);
            GradientDrawable labelBackground = new GradientDrawable();
            labelBackground.setColor(0xD9152928);
            labelBackground.setCornerRadius(dp(12));
            labelBackground.setStroke(dp(1), 0xFF9CF4C7);
            label.setBackground(labelBackground);
            label.setPadding(dp(10), dp(6), dp(10), dp(6));
            label.setOnClickListener(v2 -> editLabel(findLabel(label)));
            root.addView(label, new FrameLayout.LayoutParams(-2, -2));
            labels.add(new PlacedLabel(anchor, label));
            renderer.temporaryStatus("Nimilappu kiinnitettiin paikalliseen ankkuriin.");
            recordHit("Nimilappu kiinnitetty");
            dialog.dismiss();
        }));
        dialog.setOnCancelListener(ignored -> cancel.run());
        dialog.show();
    }
    private void cancelPendingAnchor(Anchor anchor) {
        anchor.detach();
        recordHit("Nimilapun nimeäminen peruutettiin");
        renderer.temporaryStatus("Nimilapun nimeäminen peruutettiin.");
    }
    private PlacedLabel findLabel(TextView view){for(PlacedLabel label:labels)if(label.view==view)return label;return null;}
    private void editLabel(PlacedLabel placed){if(placed==null)return;EditText input=new EditText(this);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});input.setText(placed.view.getText());new AlertDialog.Builder(this).setTitle("Muokkaa nimilappua").setView(input).setNegativeButton("Poista",(d,w)->{placed.anchor.detach();root.removeView(placed.view);labels.remove(placed);}).setPositiveButton("Tallenna",(d,w)->{String name=input.getText().toString().trim();if(!name.isEmpty())placed.view.setText(name);}).show();}
    private class PlacedLabel { Anchor anchor; TextView view; PlacedLabel(Anchor a,TextView v){anchor=a;view=v;} }

    private class ArRenderer implements GLSurfaceView.Renderer {
        private volatile Session activeSession; private volatile boolean textureNeedsRebind=true; private volatile float tapX=Float.NaN,tapY=Float.NaN;
        int texture; int program; boolean textureBound; boolean hasTrackingLock; FloatBuffer quad,texCoords; float[] ndc={-1,-1,1,-1,-1,1,1,1}; String lastStatus; long temporaryStatusUntil; int totalPlaneCount; int verticalPlaneCount; int framesSincePlaneCount;
        void setSession(Session value){activeSession=value;textureNeedsRebind=true;}
        void requestTextureRebind(){textureNeedsRebind=true;}
        void queueHitTest(float x,float y){tapX=x;tapY=y;}
        void clearPendingTap(){tapX=Float.NaN;tapY=Float.NaN;}
        void handleTouch(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downX=event.getX(); downY=event.getY(); multiTouch=false; break;
                case MotionEvent.ACTION_POINTER_DOWN: multiTouch=true; break;
                case MotionEvent.ACTION_MOVE: if (event.getPointerCount()>1 || distanceMoved(event)) multiTouch=true; break;
                case MotionEvent.ACTION_UP: if (!multiTouch && !distanceMoved(event)) queueHitTest(event.getX(), event.getY()); break;
                case MotionEvent.ACTION_CANCEL: multiTouch=true; break;
                default: break;
            }
        }
        private boolean distanceMoved(MotionEvent event) {
            float dx=event.getX()-downX, dy=event.getY()-downY;
            return dx*dx+dy*dy>dp(18)*dp(18);
        }
        public void onSurfaceCreated(javax.microedition.khronos.opengles.GL10 gl,javax.microedition.khronos.egl.EGLConfig c){ texture=createTexture(); program=program(); quad=ByteBuffer.allocateDirect(ndc.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();quad.put(ndc).position(0);texCoords=ByteBuffer.allocateDirect(8*4).order(ByteOrder.nativeOrder()).asFloatBuffer();textureBound=false;textureNeedsRebind=true; }
        public void onSurfaceChanged(javax.microedition.khronos.opengles.GL10 gl,int w,int h){ GLES20.glViewport(0,0,w,h); }
        @Override public void onDrawFrame(javax.microedition.khronos.opengles.GL10 gl) {
            Session current = activeSession;
            if (current == null || !resumed) return;
            try {
                if (!textureBound || textureNeedsRebind) {
                    current.setCameraTextureName(texture);
                    textureBound = true;
                    textureNeedsRebind = false;
                }
                current.setDisplayGeometry(getWindowManager().getDefaultDisplay().getRotation(), surface.getWidth(), surface.getHeight());
                Frame frame = current.update();
                if (frame.getCamera().getTrackingState() != com.google.ar.core.TrackingState.TRACKING) {
                    clearPendingTap();
                    String reason = finnishTrackingReason(frame.getCamera());
                    if (hasTrackingLock) {
                        recordTracking(reason);
                        updateStatus("Seuranta katosi (" + reason + "). Palaa näkyvälle pinnalle.");
                    } else {
                        recordTracking("Odottaa ensilukkoa");
                        updateStatus("Seuranta käynnistyy. Liiku hitaasti ja pidä näkyvä pinta kuvassa.");
                    }
                    totalPlaneCount=0;
                    verticalPlaneCount=0;
                    recordCounts(0, 0);
                    hideLabels();
                } else {
                    hasTrackingLock=true;
                    updatePlaneOverlay(current, frame);
                    performQueuedHitTest(frame);
                    projectLabels(frame);
                    String message;
                    if (verticalOnly && verticalPlaneCount == 0) {
                        message = "Pystypintaa ei ole vielä kartoitettu. Liiku hitaasti sivuttain ovenkarmia kohti ja vältä täysin tyhjää seinää.";
                    } else if (totalPlaneCount > 0) {
                        message = "Seuranta valmis. Pystypintoja: " + verticalPlaneCount
                                + ", muita pintoja: " + (totalPlaneCount - verticalPlaneCount) + ".";
                    } else {
                        message = "Seuranta valmis. Etsitään pintoja…";
                    }
                    recordTracking("Seuranta toimii");
                    updateStatus(message);
                }
                float[] transformed = new float[8];
                frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, ndc, Coordinates2d.TEXTURE_NORMALIZED, transformed);
                texCoords.clear();
                texCoords.put(transformed).position(0);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                drawCamera();
            } catch (Exception exception) {
                updateStatus("ARCore-kamera katkesi. Palaa ja yritä uudelleen.");
                hideLabels();
            }
        }
        private String finnishTrackingReason(com.google.ar.core.Camera camera){String reason=String.valueOf(camera.getTrackingFailureReason());if(reason.contains("INSUFFICIENT_LIGHT"))return "valo ei riitä";if(reason.contains("EXCESSIVE_MOTION"))return "liike on liian voimakasta";if(reason.contains("INSUFFICIENT_FEATURES"))return "pinnassa ei ole tarpeeksi yksityiskohtia";if(reason.contains("CAMERA_UNAVAILABLE"))return "kamera ei ole käytettävissä";return "seuranta ei ole valmis";}
        private void updateStatus(String value){if(System.currentTimeMillis()<temporaryStatusUntil)return;if(value.equals(lastStatus))return;lastStatus=value;recordStatus(value);setStatus(value);}
        private void temporaryStatus(String value){temporaryStatusUntil=System.currentTimeMillis()+3000L;lastStatus=value;recordStatus(value);setStatus(value);}
        private void hideLabels(){synchronized(labels){for(PlacedLabel p:labels)p.view.post(()->p.view.setVisibility(View.INVISIBLE));}planeOverlay.clear();}
        private void performQueuedHitTest(Frame frame){
            float x=tapX, y=tapY;
            if(Float.isNaN(x) || Float.isNaN(y)) return;
            tapX=Float.NaN; tapY=Float.NaN;

            List<HitResult> planeHits=new ArrayList<>();
            List<ArPlaneSelection.Candidate> candidates=new ArrayList<>();
            for(HitResult hit:frame.hitTest(x,y)){
                if(!(hit.getTrackable() instanceof Plane)) continue;
                Plane plane=(Plane)hit.getTrackable();
                boolean subsumed=plane.getSubsumedBy()!=null;
                boolean tracked=plane.getTrackingState()==com.google.ar.core.TrackingState.TRACKING;
                boolean inside=tracked && !subsumed && plane.isPoseInPolygon(hit.getHitPose());
                planeHits.add(hit);
                candidates.add(new ArPlaneSelection.Candidate(tracked,subsumed,inside,plane.getType()==Plane.Type.VERTICAL));
            }

            ArPlaneSelection.Decision decision=ArPlaneSelection.choose(verticalOnly,verticalPlaneCount,candidates);
            if(decision.result==ArPlaneSelection.Result.ACCEPTED){
                Anchor anchor=planeHits.get(decision.candidateIndex).createAnchor();
                recordHit("Pinta valittu");
                temporaryStatus("Nimilapun paikka löytyi. Anna sille nimi.");
                runOnUiThread(()->askName(anchor));
                return;
            }
            String message;
            if(decision.result==ArPlaneSelection.Result.CLOSER_NON_VERTICAL){
                message="Lähempi kartoitettu pinta ei ole seinä. Siirry hieman sivuun ovenkarmia kohti.";
                recordHit("Lähempi pinta ei ollut seinä");
            } else if(decision.result==ArPlaneSelection.Result.NO_VERTICAL_MAPPED){
                message="Pystypintaa ei ole vielä kartoitettu. Liiku hitaasti sivuttain ovenkarmia kohti ja vältä täysin tyhjää seinää.";
                recordHit("Pystypintaa ei ole kartoitettu");
            } else if(decision.result==ArPlaneSelection.Result.OUTSIDE_POLYGON){
                message="Napautus osui pinnan ulkopuolelle. Napauta näkyvää seinä- tai ovipintaa.";
                recordHit("Napautus pinnan ulkopuolelle");
            } else {
                message="Pintaa ei voitu ankkuroida. Osoita näkyvää seinä- tai ovipintaa uudelleen.";
                recordHit("Ei kelvollista pintaa");
            }
            temporaryStatus(message);
            runOnUiThread(()->Toast.makeText(ArCoreActivity.this,message,Toast.LENGTH_SHORT).show());
        }
        private int updatePlaneOverlay(Session current, Frame frame){
            boolean drawPlanes=showPlanes;
            boolean wallMode=verticalOnly;
            if(!drawPlanes && ++framesSincePlaneCount<8) return 0;
            framesSincePlaneCount=0;
            totalPlaneCount=0; verticalPlaneCount=0;
            List<float[]> next=drawPlanes?new ArrayList<>():Collections.emptyList(); int count=0;
            float[] viewProjection=null;
            if(drawPlanes){
                float[] view=new float[16],projection=new float[16];
                frame.getCamera().getViewMatrix(view,0); frame.getCamera().getProjectionMatrix(projection,0,.1f,100f);
                viewProjection=new float[16];
                android.opengl.Matrix.multiplyMM(viewProjection,0,projection,0,view,0);
            }
            for(Plane plane:current.getAllTrackables(Plane.class)){
                if(plane.getTrackingState()!=com.google.ar.core.TrackingState.TRACKING || plane.getSubsumedBy()!=null) continue;
                totalPlaneCount++; if(plane.getType()==Plane.Type.VERTICAL) verticalPlaneCount++;
                if(!drawPlanes) continue;
                if(wallMode && plane.getType()!=Plane.Type.VERTICAL) continue;
                java.nio.FloatBuffer polygon=plane.getPolygon(); polygon.rewind();
                List<float[]> clipVertices=new ArrayList<>();
                while(polygon.remaining()>=2){
                    float localX=polygon.get(),localZ=polygon.get();
                    float[] world=plane.getCenterPose().transformPoint(new float[]{localX,0f,localZ});
                    float[] clip=new float[4];
                    android.opengl.Matrix.multiplyMV(clip,0,viewProjection,0,new float[]{world[0],world[1],world[2],1f},0);
                    clipVertices.add(clip);
                }
                List<float[]> clipped=clipNearPlane(clipVertices); if(clipped.size()<3)continue;
                float[] screenPoints=new float[clipped.size()*2]; int pointCount=0;
                for(float[] clip:clipped){
                    screenPoints[pointCount++]=(clip[0]/clip[3]*.5f+.5f)*surface.getWidth();
                    screenPoints[pointCount++]=(1f-(clip[1]/clip[3]*.5f+.5f))*surface.getHeight();
                }
                next.add(screenPoints); count++;
            }
            recordCounts(verticalPlaneCount,totalPlaneCount-verticalPlaneCount);
            if(drawPlanes) planeOverlay.update(next); return count;
        }
        private List<float[]> clipNearPlane(List<float[]> input){
            List<float[]> output=new ArrayList<>(); if(input.isEmpty())return output;
            final float near=.01f; float[] previous=input.get(input.size()-1); boolean previousInside=previous[3]>near;
            for(float[] current:input){
                boolean currentInside=current[3]>near;
                if(currentInside!=previousInside){float ratio=(near-previous[3])/(current[3]-previous[3]);output.add(interpolate(previous,current,ratio));}
                if(currentInside)output.add(current); previous=current; previousInside=currentInside;
            }
            return output;
        }
        private float[] interpolate(float[] a,float[] b,float ratio){return new float[]{a[0]+(b[0]-a[0])*ratio,a[1]+(b[1]-a[1])*ratio,a[2]+(b[2]-a[2])*ratio,a[3]+(b[3]-a[3])*ratio};}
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

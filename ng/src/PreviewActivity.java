package fi.frnit.ng.preview12;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Standalone, preview-only screen. Camera ownership stays on one worker. */
@SuppressWarnings("deprecation")
public final class PreviewActivity extends Activity implements TextureView.SurfaceTextureListener {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Camera camera;
    private FrameLayout area;
    private TextureView view;
    private TextView message;
    private Button retry;
    private boolean foreground, asking, paused, denied;
    private volatile int generation;
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private boolean allowed(){return checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        area=new FrameLayout(this);
        root.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        view=new TextureView(this);
        view.setSurfaceTextureListener(this);
        area.addView(view,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        message=new TextView(this);
        message.setTextColor(Color.WHITE);
        message.setTextSize(17);
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(16),0,dp(16),0);
        message.setBackgroundColor(Color.BLACK);
        area.addView(message,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout controls=new LinearLayout(this);
        controls.setBackgroundColor(Color.rgb(17,35,34));
        controls.setPadding(dp(8),dp(4),dp(8),dp(4));
        retry=new Button(this);
        retry.setAllCaps(false);
        controls.addView(retry,new LinearLayout.LayoutParams(0,-2,1));
        Button stop=new Button(this);
        stop.setAllCaps(false);
        stop.setText("Sulje kamera");
        stop.setOnClickListener(v->finish());
        controls.addView(stop,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        setContentView(root);
        area.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol || b-t!=ob-ot) startIfReady();
        });
        retry.setOnClickListener(v->{
            if(!allowed() && denied && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
                return;
            }
            denied=false;paused=false;
            if(allowed())startIfReady();else ask();
        });
        status("Avataan kameraa…",null);
        if(!allowed())ask();
    }
    private void ask(){
        if(asking)return;
        asking=true;
        requestPermissions(new String[]{Manifest.permission.CAMERA},7);
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){
        super.onRequestPermissionsResult(code,names,grants);
        if(code!=7)return;
        asking=false;denied=!allowed();paused=false;
        startIfReady();
    }
    private void status(String msg,String action){
        message.setText(msg);
        message.setVisibility(msg==null?View.GONE:View.VISIBLE);
        retry.setVisibility(action==null?View.GONE:View.VISIBLE);
        retry.setText(action);
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;startIfReady();
    }
    @Override protected void onPause(){
        foreground=false;
        if(!asking)paused=true;
        invalidatePreview();
        status("Kamera pysäytetty.", "Jatka");
        super.onPause();
    }
    private void release(){
        Camera old=camera;camera=null;
        if(old!=null){
            try{old.stopPreview();}catch(RuntimeException ignored){}
            old.release();
        }
    }
    private void invalidatePreview(){
        generation++;
        if(!worker.isShutdown())worker.execute(this::release);
    }
    private void startIfReady(){
        if(!foreground || asking || isFinishing())return;
        if(!allowed()){
            boolean settings=denied&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
            status("Esikatselu tarvitsee kameraluvan. Kuvaa ei tallenneta.",settings?"Asetukset":"Salli kamera");
            return;
        }
        if(paused){status("Kamera pysäytetty.","Jatka");return;}
        int width=area.getWidth(),height=area.getHeight();
        SurfaceTexture texture=view.getSurfaceTexture();
        if(texture==null || width==0 || height==0)return;
        int rotation=getWindowManager().getDefaultDisplay().getRotation()*90;
        final int token=++generation;
        status("Avataan kameraa…",null);
        worker.execute(()->{
            release();
            if(token!=generation)return;
            try{
                Camera.CameraInfo info=new Camera.CameraInfo();
                int id=0,count=Camera.getNumberOfCameras();
                for(;id<count;id++){
                    Camera.getCameraInfo(id,info);
                    if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK)break;
                }
                if(id==count){fail(token,"Takakameraa ei löytynyt.");return;}
                camera=Camera.open(id);
                if(token!=generation){release();return;}
                int angle=(info.orientation-rotation+360)%360;
                camera.setDisplayOrientation(angle);
                Camera.Size size=camera.getParameters().getPreviewSize();
                texture.setDefaultBufferSize(size.width,size.height);
                int w=angle%180==0?size.width:size.height;
                int h=angle%180==0?size.height:size.width;
                double scale=Math.min((double)width/w,(double)height/h);
                camera.setPreviewTexture(texture);
                camera.setErrorCallback((error,device)->runOnUiThread(()->{
                    if(token==generation){invalidatePreview();status("Kamerayhteys katkesi.","Yritä uudelleen");}
                }));
                camera.startPreview();
                runOnUiThread(()->{
                    if(token!=generation)return;
                    view.setLayoutParams(new FrameLayout.LayoutParams((int)(w*scale),(int)(h*scale),Gravity.CENTER));
                    status(null,null);
                });
            }catch(Exception e){
                release();fail(token,"Kamera ei avautunut. Tarkista kameralupa ja sulje muut kameraa käyttävät sovellukset.");
            }
        });
    }
    private void fail(int token,String text){
        runOnUiThread(()->{if(token==generation)status(text,"Yritä uudelleen");});
    }
    public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){startIfReady();}
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
    public void onSurfaceTextureUpdated(SurfaceTexture t){}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
        invalidatePreview();
        if(worker.isShutdown())return true;
        worker.execute(t::release);return false;
    }
    @Override protected void onDestroy(){
        invalidatePreview();worker.shutdown();super.onDestroy();
    }
}

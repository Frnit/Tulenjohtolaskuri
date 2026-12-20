package fi.frnit.ng.preview12;
import android.app.Activity;
import android.os.*;
import android.view.*;
import android.webkit.*;
import java.io.*;

public final class MainActivity extends Activity {
    private static final String PAGE = "https://appassets.androidplatform.net/index.html";
    private WebView web;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams p = getWindow().getAttributes();
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(p);
        }
        web = new WebView(this);
        web.setBackgroundColor(0xff102524);
        setContentView(web);
        if (Build.VERSION.SDK_INT >= 28) {
            web.setOnApplyWindowInsetsListener((view, insets) -> {
                DisplayCutout cut = insets.getDisplayCutout();
                view.setPadding(cut==null?0:cut.getSafeInsetLeft(),cut==null?0:cut.getSafeInsetTop(),
                    cut==null?0:cut.getSafeInsetRight(),cut==null?0:cut.getSafeInsetBottom());
                return insets;
            });
        }
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
                if (r.isForMainFrame() && r.hasGesture() && "https://appassets.androidplatform.net/preview".equals(r.getUrl().toString())) {
                    startActivity(new android.content.Intent(MainActivity.this, PreviewActivity.class));
                }
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w, WebResourceRequest r) {
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError e) {
                if(r.isForMainFrame()) runOnUiThread(() -> {
                    android.widget.TextView msg = new android.widget.TextView(MainActivity.this);
                    msg.setText("NG 1.3 • Näkymä ei latautunut. Tarkista Android System WebView ja avaa sovellus uudelleen.");
                    msg.setPadding(48,96,48,48);
                    setContentView(msg);
                });
            }
        });
        if (Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        try (InputStream stream=getAssets().open("index.html");
             ByteArrayOutputStream page=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            int n;
            while((n=stream.read(buf))!=-1) page.write(buf,0,n);
            web.loadDataWithBaseURL(PAGE,page.toString("UTF-8"),"text/html","UTF-8",null);
        } catch(IOException e){
            web.loadDataWithBaseURL(PAGE,"NG 1.3 • Sovellustiedosto puuttuu. Asenna testiversio uudelleen.","text/html","UTF-8",null);
        }
    }
    private void back(){
        web.evaluateJavascript("typeof window.ngBack==='function' && window.ngBack()",v->{
            if (!"true".equals(v)) finish();
        });
    }
    @Override public void onBackPressed(){back();}
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus) return;
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        } else getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }
    @Override protected void onDestroy(){
        if(web!=null){if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);web.destroy();}
        super.onDestroy();
    }
}

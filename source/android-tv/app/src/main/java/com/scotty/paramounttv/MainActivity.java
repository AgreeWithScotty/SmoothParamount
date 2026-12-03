package com.scotty.paramounttv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.text.InputType;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.ConsoleMessage;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Local TV interface. Remote pages never load in this bridge-enabled WebView. */
public final class MainActivity extends Activity {
    private static final String ORIGIN = "https://appassets.androidplatform.net";
    private static final int EXPORT = 41;
    private WebView web;
    private FrameLayout root;
    private ProviderTrace providerLog;
    private ParamountApi api;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private ProviderTrace.Op authOperation,browseOperation;
    private AlertDialog authDialog;
    private NativePlayer player;
    private boolean restoreAttempted,destroyed;
    private final String operationId = UUID.randomUUID().toString();
    private final long started = SystemClock.elapsedRealtime();
    private boolean loggingFailure;
    private String exportAttempt;
    private static final Map<String,String> ROUTES = new HashMap<>();
    static {
        ROUTES.put("signin","https://www.paramountplus.com/account/signin/");
        ROUTES.put("signup","https://www.paramountplus.com/");
        ROUTES.put("account","https://www.paramountplus.com/account/");
        ROUTES.put("help","https://help.paramountplus.com/");
        ROUTES.put("recovery","https://www.paramountplus.com/account/signin/");
        ROUTES.put("devices","https://www.paramountplus.com/account/");
        ROUTES.put("activation","https://www.paramountplus.com/androidtv/");
    }
    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        providerLog=new ProviderTrace(this);api=new ParamountApi(this,providerLog);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        web = new WebView(this);
        web.setBackgroundColor(0xff070b16);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new Bridge(), "TV");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view,String url){if(!restoreAttempted){restoreAttempted=true;providerCommand("restore","");}}
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri uri = req.getUrl();
                if (!ORIGIN.equals(uri.getScheme()+"://"+uri.getHost())) return denied();
                String path = uri.getPath();
                if (path == null || path.contains("..") || !path.startsWith("/assets/")) return denied();
                String asset = path.substring(8);
                if(asset.startsWith("provider-image/"))return providerImage(asset.substring(15));
                try {
                    String mime = asset.endsWith(".js") ? "text/javascript" : asset.endsWith(".css") ? "text/css" : asset.endsWith(".jpg") ? "image/jpeg" : "text/html";
                    return new WebResourceResponse(mime,"UTF-8",getAssets().open(asset));
                } catch (IOException e) {
                    event("asset",UUID.randomUUID().toString(),"failure","ASSET_NOT_FOUND",e);
                    return denied();
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage msg) {
                if (msg.messageLevel()==ConsoleMessage.MessageLevel.ERROR) event("javascript",UUID.randomUUID().toString(),"failure","JS_ERROR_LINE_"+msg.lineNumber(),null);
                return true;
            }
        });
        root=new FrameLayout(this);root.addView(web,new FrameLayout.LayoutParams(-1,-1));setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::remoteBack);
        web.loadUrl(ORIGIN+"/assets/index.html");
        web.requestFocus();
        event("startup",UUID.randomUUID().toString(),"success","LOCAL_INTERFACE",null);
    }
    private WebResourceResponse denied() { return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",Collections.emptyMap(),new ByteArrayInputStream(new byte[0])); }
    private synchronized void event(String stage,String attempt,String outcome,String code,Throwable error) {
        try {
            JSONObject row = new JSONObject();
            row.put("time_utc",java.time.Instant.now().toString()); row.put("release",BuildConfig.VERSION_NAME);
            row.put("operation_id",operationId);row.put("attempt_id",attempt);row.put("stage",stage);
            row.put("elapsed_ms",SystemClock.elapsedRealtime()-started);row.put("outcome",outcome);row.put("code",code);
            row.put("environment", "Android API "+Build.VERSION.SDK_INT+"; WebView "+(WebView.getCurrentWebViewPackage()==null?"unavailable":WebView.getCurrentWebViewPackage().versionName));
            row.put("http_status",JSONObject.NULL);row.put("route_chain",new org.json.JSONArray());
            row.put("protocol","packaged_ui_or_external_activity; no provider HTTP request");
            row.put("server_error","not_applicable");row.put("logging_failure",loggingFailure);
            if(error!=null){row.put("exception",error.getClass().getSimpleName());row.put("location",error.getStackTrace().length>0?error.getStackTrace()[0].toString():"unknown");}
            File file = new File(getFilesDir(),"diagnostics.jsonl");
            if(file.length()>512_000) { File old = new File(getFilesDir(),"diagnostics.previous.jsonl"); if(old.exists()&&!old.delete()) throw new IOException("Cannot rotate previous report"); if(!file.renameTo(old))throw new IOException("Cannot rotate report"); }
            try(FileOutputStream out=new FileOutputStream(file,true)){out.write((row+"\n").getBytes(StandardCharsets.UTF_8));}
        } catch(Exception e){loggingFailure=true;Log.e("ParamountTVDiagnostics","REPORT_WRITE_FAILED",e);runOnUiThread(()->{if(web!=null)web.evaluateJavascript("window.nativeNotice && window.nativeNotice('REPORT_WRITE_FAILED')",null);});}
    }
    private void notice(String code) { web.evaluateJavascript("window.nativeNotice("+JSONObject.quote(code)+")",null); }
    private void openRoute(String key) {
        String attempt=UUID.randomUUID().toString();
        if(!ROUTES.containsKey(key)){event("external_route",attempt,"failure","ROUTE_NOT_ALLOWED",null);notice("ROUTE_NOT_ALLOWED");return;}
        try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(ROUTES.get(key))));event("external_route",attempt,"success","EXTERNAL_PAGE_DISPATCHED_"+key.toUpperCase(Locale.ROOT),null); }
        catch(Exception e){event("external_route",attempt,"failure","NO_BROWSER",e);notice("NO_BROWSER");}
    }
    public final class Bridge {
        @JavascriptInterface public void signIn(){runOnUiThread(()->showSignInOptions());}
        @JavascriptInterface public void provider(String action,String arg){runOnUiThread(()->providerCommand(action,arg));}
        @JavascriptInterface public void cancelProvider(){runOnUiThread(()->{if(browseOperation!=null)browseOperation.cancel();});}
        @JavascriptInterface public void open(String route) {runOnUiThread(()->openRoute(route));}
        @JavascriptInterface public void openOfficialApp() {runOnUiThread(()->{
            String attempt=UUID.randomUUID().toString();
            try {
                Intent intent=getPackageManager().getLeanbackLaunchIntentForPackage("com.cbs.ott");
                if(intent==null)intent=getPackageManager().getLaunchIntentForPackage("com.cbs.ott");
                if(intent==null){event("official_app",attempt,"failure","OFFICIAL_APP_NOT_INSTALLED",null);notice("OFFICIAL_APP_NOT_INSTALLED");return;}
                startActivity(intent);event("official_app",attempt,"success","OFFICIAL_APP_DISPATCHED_PLAYBACK_UNVERIFIED",null);
            } catch(Exception e){event("official_app",attempt,"failure","APP_LAUNCH_FAILED",e);notice("APP_LAUNCH_FAILED");}
        });}
        @JavascriptInterface public void record(String stage,String outcome,String code) {
            // Only fixed event identifiers accepted: no user text, names, searches, PINs or URLs.
            if(stage!=null&&outcome!=null&&code!=null&&stage.matches("[a-z_]{1,40}")&&outcome.matches("success|failure|cancel|blocked")&&code.matches("[A-Z_]{1,70}"))event(stage,UUID.randomUUID().toString(),outcome,code,null);
        }
        @JavascriptInterface public void exportReport() {runOnUiThread(()->showReport());}
        @JavascriptInterface public void exit() {runOnUiThread(()->finish());}
    }
    private String readReport() throws IOException {
        StringBuilder result=new StringBuilder();
        for(String name:new String[]{"diagnostics.previous.jsonl","diagnostics.jsonl"}){
            File file=new File(getFilesDir(),name);if(!file.exists())continue;
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)result.append(line).append('\n');}
        }
        if(loggingFailure)result.append("{\"logging_failure\":true,\"code\":\"REPORT_WRITE_FAILED\"}\n");
        result.append(providerLog.report());
        return result.toString();
    }
    private void showReport() {
        event("report_view",UUID.randomUUID().toString(),"success","COMPLETE_REPORT_OPENED",null);
        try {
            String report=readReport();
            TextView text=new TextView(this);text.setText(report);text.setTextSize(11);text.setTextIsSelectable(true);text.setPadding(24,16,24,16);
            ScrollView scroll=new ScrollView(this);scroll.addView(text);
            new AlertDialog.Builder(this).setTitle("Complete diagnostic report").setView(scroll)
                .setPositiveButton("Save file",(d,w)->saveReportFile())
                .setNeutralButton("Copy report",(d,w)->{
                    try{ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(ClipData.newPlainText("Paramount TV diagnostic report",report));event("report_export",UUID.randomUUID().toString(),"success","REPORT_COPIED_TO_CLIPBOARD",null);notice("REPORT_COPIED");}
                    catch(Exception e){event("report_export",UUID.randomUUID().toString(),"failure","CLIPBOARD_COPY_FAILED",e);notice("EXPORT_FAILED");}
                }).setNegativeButton("Close",(d,w)->event("report_view",UUID.randomUUID().toString(),"cancel","REPORT_VIEW_CLOSED",null)).show();
        } catch(Exception e){event("report_view",UUID.randomUUID().toString(),"failure","REPORT_READ_FAILED",e);notice("EXPORT_FAILED");}
    }
    private void saveReportFile() {
        exportAttempt=UUID.randomUUID().toString();event("report_export",exportAttempt,"success","DOCUMENT_PICKER_REQUESTED",null);
        try {Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/x-ndjson").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"paramount-tv-report.jsonl");startActivityForResult(intent,EXPORT);}
        catch(Exception e){event("report_export",exportAttempt,"failure","NO_DOCUMENT_PICKER",e);notice("NO_DOCUMENT_PICKER");showReport();}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=EXPORT)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){event("report_export",exportAttempt,"cancel","EXPORT_CANCELED",null);notice("EXPORT_CANCELED");return;}
        event("report_export",exportAttempt,"success","REPORT_COPY_BEGIN",null);
        try(OutputStream out=getContentResolver().openOutputStream(data.getData())){
            if(out==null)throw new IOException("Null output stream");
            for(String name:new String[]{"diagnostics.previous.jsonl","diagnostics.jsonl"}){
                File file=new File(getFilesDir(),name);if(!file.exists())continue;
                try(InputStream in=new FileInputStream(file)){byte[] bytes=new byte[8192];int n;while((n=in.read(bytes))!=-1)out.write(bytes,0,n);}
            }
            out.write(providerLog.report().getBytes(StandardCharsets.UTF_8));
            JSONObject receipt=new JSONObject();receipt.put("stage","report_export");receipt.put("operation_id",operationId);receipt.put("attempt_id",exportAttempt);receipt.put("outcome","success");receipt.put("code","REPORT_BYTES_WRITTEN");receipt.put("logging_failure",loggingFailure);
            out.write((receipt+"\n").getBytes(StandardCharsets.UTF_8));out.flush();
        } catch(Exception e){event("report_export",exportAttempt,"failure","EXPORT_FAILED",e);notice("EXPORT_FAILED");return;}
        event("report_export",exportAttempt,"success","EXPORT_COMPLETE",null);notice("EXPORT_COMPLETE");
    }
    // API 33+ uses the registered callback above. This override supports TV remotes on API 26–32.
    @SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){remoteBack();}
    private void remoteBack(){if(player!=null){closePlayer();return;}web.evaluateJavascript("window.tvBack && window.tvBack()",null);}
    private void callback(JSONObject result){if(!destroyed&&web!=null)web.evaluateJavascript("window.providerResult && window.providerResult("+result+")",null);}
    private void providerFailure(ProviderTrace.Op op,Exception error){providerLog.event(op,op.kind,op.canceled?"cancel":"failure",ProviderTrace.obj("exception",ProviderTrace.error(error),"code",error instanceof ParamountApi.Failure?((ParamountApi.Failure)error).code:"REQUEST_FAILED","http_status",error instanceof ParamountApi.Failure?((ParamountApi.Failure)error).http:null));if(op.canceled)return;String code=error instanceof ParamountApi.Failure?((ParamountApi.Failure)error).code:"REQUEST_FAILED";int status=error instanceof ParamountApi.Failure?((ParamountApi.Failure)error).http:0;main.post(()->callback(ProviderTrace.obj("type","error","code",code,"http_status",status,"operation",op.kind)));}
    private void providerCommand(String action,String arg){
        if(destroyed||arg==null||arg.length()>500)return;
        if(action.equals("signin")){showSignInOptions();return;}
        if(browseOperation!=null)browseOperation.cancel();ProviderTrace.Op op=new ProviderTrace.Op(action);browseOperation=op;
        worker.execute(()->{try{
            JSONObject result;
            switch(action){
                case "restore":result=api.restore(op);break;
                case "home":result=api.home(op);break;
                case "shows":result=api.shows(op);break;
                case "movies":result=api.movies(op,"",0);break;
                case "open":result=api.open(op,arg);break;
                case "search":result=api.search(op,arg.trim());break;
                case "live":result=api.channels(op);break;
                case "library":result=api.library(false);break;
                case "history":result=api.library(true);break;
                case "bookmark":result=api.bookmark(arg);break;
                case "profiles":result=api.state();break;
                case "profile":result=api.switchProfile(op,arg);break;
                case "logout":api.logout();result=ProviderTrace.obj("authenticated",false);break;
                case "play":case "resume":{
                    ParamountApi.Plan plan=api.plan(op,arg,action.equals("resume"));op.check();main.post(()->{if(op.canceled||destroyed)return;try{startPlayer(plan);}catch(Exception e){providerFailure(op,e);}});return;
                }
                default:throw new ParamountApi.Failure("dispatch","UNSUPPORTED_ACTION",0);
            }
            op.check();result.put("type",action);providerLog.event(op,"operation_finished","success",ProviderTrace.obj("action",action));main.post(()->{if(!op.canceled)callback(result);});
        }catch(Exception e){providerFailure(op,e);}});
    }
    private void showSignInOptions(){
        cancelAuth();
        new AlertDialog.Builder(this).setTitle("Sign in to Paramount+").setMessage("Sign in with your own Paramount+ account. Account credentials stay in the app/provider interface.")
            .setPositiveButton("TV activation code",(d,w)->beginCodeSignIn())
            .setNeutralButton("Email and password",(d,w)->passwordSignIn())
            .setNegativeButton("Cancel",(d,w)->cancelAuth()).show();
    }
    private void cancelAuth(){if(authOperation!=null){authOperation.cancel();providerLog.event(authOperation,"sign_in","cancel",ProviderTrace.obj("code","SIGN_IN_CANCELED"));authOperation=null;}}
    private void beginCodeSignIn(){
        cancelAuth();ProviderTrace.Op op=new ProviderTrace.Op("device_sign_in");authOperation=op;
        authDialog=new AlertDialog.Builder(this).setTitle("Sign in on another device").setMessage("Use the code displayed here at paramountplus.com/androidtv. Keep this screen open.").setNegativeButton("Cancel",(d,w)->cancelAuth()).setOnCancelListener(d->cancelAuth()).create();authDialog.show();
        worker.execute(()->{try{
            JSONObject challenge=api.beginDeviceCode(op);op.check();long expires=SystemClock.elapsedRealtime()+Math.min(900000,Math.max(60000,challenge.optLong("retryDuration",600000)));long interval=Math.min(30000,Math.max(2000,challenge.optLong("retryInterval",5000)));
            main.post(()->{if(!op.canceled&&authDialog!=null)authDialog.setMessage("On your phone or computer, open:\nparamountplus.com/androidtv\n\nEnter this code:\n"+challenge.optString("activationCode")+"\n\nThen follow Paramount+’s instructions. Do not share this code.");});
            Runnable poll=new Runnable(){@Override public void run(){if(op.canceled||destroyed)return;worker.execute(()->{try{op.check();if(SystemClock.elapsedRealtime()>expires)throw new ParamountApi.Failure("activation","ACTIVATION_CODE_EXPIRED",0);boolean done=api.pollDeviceCode(op,challenge);if(done){JSONObject state=api.state();state.put("type","signin");main.post(()->{if(op.canceled)return;if(authDialog!=null)authDialog.dismiss();authDialog=null;authOperation=null;callback(state);});}else main.postDelayed(this,interval);}catch(Exception e){authFailed(op,e);}});}};
            main.postDelayed(poll,interval);
        }catch(Exception e){authFailed(op,e);}});
    }
    private void passwordSignIn(){
        cancelAuth();ProviderTrace.Op op=new ProviderTrace.Op("password_sign_in");authOperation=op;
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(32,20,32,12);
        EditText email=new EditText(this);email.setHint("Paramount+ email");email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);fields.addView(email);
        EditText password=new EditText(this);password.setHint("Password");password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);fields.addView(password);
        TextView error=new TextView(this);error.setTextColor(0xffffb9c6);fields.addView(error);
        authDialog=new AlertDialog.Builder(this).setTitle("Sign in to Paramount+").setView(fields).setPositiveButton("Sign in",null).setNegativeButton("Cancel",(d,w)->cancelAuth()).setOnCancelListener(d->cancelAuth()).create();authDialog.setOnShowListener(d->{authDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String username=email.getText().toString().trim(),secret=password.getText().toString();if(username.isEmpty()||secret.isEmpty()){error.setText("Enter your email and password.");return;}password.setText("");email.setEnabled(false);password.setEnabled(false);authDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);worker.execute(()->{try{api.passwordLogin(op,username,secret);JSONObject state=api.state();state.put("type","signin");main.post(()->{if(op.canceled)return;if(authDialog!=null)authDialog.dismiss();authDialog=null;authOperation=null;callback(state);});}catch(Exception e){authFailed(op,e);}});});});authDialog.show();email.requestFocus();
    }
    private void authFailed(ProviderTrace.Op op,Exception e){providerFailure(op,e);main.post(()->{if(op.canceled)return;if(authDialog!=null)authDialog.dismiss();authDialog=null;authOperation=null;});}
    private void startPlayer(ParamountApi.Plan plan)throws Exception{
        closePlayer();player=new NativePlayer(this,plan,providerLog,new NativePlayer.Listener(){
            @Override public void progress(long position,boolean finished){ProviderTrace.Op op=new ProviderTrace.Op("progress");worker.execute(()->{try{api.progress(op,plan,position,finished);}catch(Exception e){providerLog.event(op,"progress_sync","failure",ProviderTrace.obj("exception",ProviderTrace.error(e)));}});callback(ProviderTrace.obj("type","progress","position_ms",position,"finished",finished));}
            @Override public void close(){closePlayer();}
            @Override public void report(){showReport();}
        });web.setVisibility(View.GONE);root.addView(player.view,new FrameLayout.LayoutParams(-1,-1));}
    private void closePlayer(){if(player==null)return;NativePlayer old=player;player=null;old.release();root.removeView(old.view);web.setVisibility(View.VISIBLE);web.requestFocus();}
    private WebResourceResponse providerImage(String handle){
        ProviderTrace.Op op=new ProviderTrace.Op("artwork");try{String url=api.artwork(handle);if(url.isEmpty())return denied();for(int hop=0;hop<4;hop++){java.net.URI u=java.net.URI.create(url);String host=u.getHost();if(!ParamountApi.https(url)||!(host.equals("www.paramountplus.com")||host.endsWith(".cbsig.net")||host.endsWith(".paramount.tech")))return denied();java.net.HttpURLConnection c=(java.net.HttpURLConnection)u.toURL().openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(15000);try{int status=c.getResponseCode();if(status>=300&&status<400){url=u.resolve(c.getHeaderField("Location")).toString();continue;}providerLog.event(op,"artwork_http",status==200?"success":"failure",ProviderTrace.obj("http_status",status,"route",ProviderTrace.route(url)));if(status!=200)return denied();String mime=c.getContentType();if(mime==null||!mime.startsWith("image/"))return denied();byte[] bytes=ParamountApi.readBounded(c.getInputStream(),6*1024*1024);return new WebResourceResponse(mime,null,new ByteArrayInputStream(bytes));}finally{c.disconnect();}}}catch(Exception e){providerLog.event(op,"artwork","failure",ProviderTrace.obj("exception",ProviderTrace.error(e)));}return denied();
    }
    @Override protected void onStop(){cancelAuth();if(player!=null)player.pause();super.onStop();}
    @Override protected void onDestroy(){destroyed=true;cancelAuth();if(browseOperation!=null)browseOperation.cancel();closePlayer();main.removeCallbacksAndMessages(null);worker.shutdownNow();if(web!=null){web.removeJavascriptInterface("TV");web.destroy();web=null;}super.onDestroy();}
}

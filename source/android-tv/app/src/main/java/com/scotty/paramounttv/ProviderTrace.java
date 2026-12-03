package com.scotty.paramounttv;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.net.URI;
import java.util.*;

/** Structured metadata only. Request/response bodies and sensitive values never enter reports. */
final class ProviderTrace {
    private final File current,previous;
    private boolean failed;
    ProviderTrace(Context c){current=new File(c.getFilesDir(),"provider-diagnostics.jsonl");previous=new File(c.getFilesDir(),"provider-diagnostics.previous.jsonl");}
    static JSONObject obj(Object... p){JSONObject o=new JSONObject();for(int i=0;i+1<p.length;i+=2)try{o.put(String.valueOf(p[i]),p[i+1]==null?JSONObject.NULL:p[i+1]);}catch(JSONException ignored){Log.e("SmoothParamount","DIAGNOSTIC_JSON_FAILED");}return o;}
    static final class Op {final String id=UUID.randomUUID().toString(),kind;final long start=SystemClock.elapsedRealtime();volatile boolean canceled;volatile java.net.HttpURLConnection connection;Op(String kind){this.kind=kind;}void check()throws InterruptedIOException{if(canceled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Canceled");}void cancel(){canceled=true;if(connection!=null)connection.disconnect();}}
    static JSONObject route(String url){try{URI u=new URI(url);String path=u.getPath();String host=u.getHost();boolean api="www.paramountplus.com".equals(host)||"sparrow.paramountplus.com".equals(host);
        if(api&&path!=null){path=path.replaceAll("/(switch|shows|section|homeshowgroup|group)/[^/]+","/$1/[id]");}
        return obj("scheme",u.getScheme(),"host",host,"path",api?path:"[media-path-redacted]","query_present",u.getRawQuery()!=null);
    }catch(Exception e){return obj("invalid_route",true);}}
    static JSONObject error(Throwable e){JSONArray frames=new JSONArray();for(StackTraceElement at:e.getStackTrace())if(at.getClassName().startsWith("com.scotty.paramounttv")){frames.put(obj("class",at.getClassName(),"method",at.getMethodName(),"line",at.getLineNumber()));if(frames.length()>6)break;}return obj("type",e.getClass().getSimpleName(),"locations",frames);}
    synchronized void event(Op op,String stage,String outcome,JSONObject details){String line=obj("time_utc",java.time.Instant.now().toString(),"release",BuildConfig.VERSION_NAME,"environment",obj("android_api",Build.VERSION.SDK_INT,"model",Build.MODEL),"operation_id",op.id,"operation",op.kind,"attempt_id",UUID.randomUUID().toString(),"stage",stage,"elapsed_ms",SystemClock.elapsedRealtime()-op.start,"outcome",outcome,"logging_failure",failed,"details",details).toString();
        try{if(current.length()>4*1024*1024){if(previous.exists()&&!previous.delete())throw new IOException("Rotate failed");if(!current.renameTo(previous))throw new IOException("Rotate failed");}try(FileOutputStream f=new FileOutputStream(current,true)){f.write((line+"\n").getBytes(StandardCharsets.UTF_8));}}
        catch(IOException e){failed=true;Log.e("SmoothParamount","PROVIDER_REPORT_WRITE_FAILED");}}
    synchronized String report(){StringBuilder b=new StringBuilder(obj("stage","provider_report_status","release",BuildConfig.VERSION_NAME,"logging_failure",failed).toString()).append('\n');for(File f:new File[]{previous,current})if(f.exists())try{b.append(new String(java.nio.file.Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));}catch(IOException e){failed=true;b.append(obj("stage","report_read","outcome","failure","exception",error(e))).append('\n');}return b.toString();}
}

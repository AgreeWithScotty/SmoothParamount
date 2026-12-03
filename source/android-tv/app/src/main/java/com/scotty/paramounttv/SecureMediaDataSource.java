package com.scotty.paramounttv;

import android.net.Uri;
import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.*;
import java.net.*;
import java.io.*;
import java.util.*;
import org.json.JSONArray;

/** Native media transport: no account cookies, no downgrade, origin-scoped playback authorization. */
@androidx.annotation.OptIn(markerClass=UnstableApi.class)
final class SecureMediaDataSource extends BaseDataSource {
    private final String authorizedHost,token,stage;
    private final boolean license;
    private final ProviderTrace log;
    private final ProviderTrace.Op op;
    private HttpURLConnection connection;
    private InputStream input;
    private Uri uri;
    private long remaining;
    private boolean opened;
    SecureMediaDataSource(String root,String token,boolean license,ProviderTrace log,ProviderTrace.Op op){super(true);authorizedHost=Uri.parse(root).getHost();this.token=token;this.license=license;this.log=log;this.op=op;stage=license?"license_http":"media_http";}
    @Override public long open(DataSpec spec)throws IOException{
        transferInitializing(spec);String address=spec.uri.toString();JSONArray chain=new JSONArray();String attempt=UUID.randomUUID().toString();long start=SystemClock.elapsedRealtime();
        try{
            for(int hop=0;hop<5;hop++){
                op.check();if(!ParamountApi.https(address))throw new IOException("HTTPS media required");URI target=URI.create(address);
                if(license&&!Objects.equals(authorizedHost,target.getHost()))throw new IOException("License origin changed");
                connection=(HttpURLConnection)target.toURL().openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(15000);connection.setReadTimeout(20000);connection.setRequestProperty("User-Agent",ParamountApi.UA);
                connection.setRequestMethod(spec.getHttpMethodString());
                for(Map.Entry<String,String> h:spec.httpRequestHeaders.entrySet())if(!h.getKey().equalsIgnoreCase("Authorization")&&!h.getKey().equalsIgnoreCase("Cookie"))connection.setRequestProperty(h.getKey(),h.getValue());
                if(!token.isEmpty()&&Objects.equals(authorizedHost,target.getHost()))connection.setRequestProperty("Authorization","Bearer "+token);
                if(spec.position>0||spec.length!=C.LENGTH_UNSET)connection.setRequestProperty("Range","bytes="+spec.position+"-"+(spec.length==C.LENGTH_UNSET?"":spec.position+spec.length-1));
                if(spec.httpBody!=null){connection.setDoOutput(true);connection.setFixedLengthStreamingMode(spec.httpBody.length);try(OutputStream out=connection.getOutputStream()){out.write(spec.httpBody);}}
                int status=connection.getResponseCode();chain.put(ProviderTrace.obj("route",ProviderTrace.route(address),"http_status",status));
                if(status>=300&&status<400){String next=connection.getHeaderField("Location");if(next==null)throw new IOException("Redirect without location");address=target.resolve(next).toString();connection.disconnect();connection=null;continue;}
                log.event(op,stage,status>=200&&status<300?"success":"failure",ProviderTrace.obj("request_attempt_id",attempt,"http_status",status,"route_chain",chain,"elapsed_request_ms",SystemClock.elapsedRealtime()-start,"content_type",connection.getContentType(),"authorization_sent",!token.isEmpty()&&Objects.equals(authorizedHost,target.getHost())));
                if(status<200||status>=300)throw new IOException("Media HTTP "+status);
                input=connection.getInputStream();if(status==200&&spec.position>0){long skip=spec.position;byte[] discard=new byte[8192];while(skip>0){int n=input.read(discard,0,(int)Math.min(skip,discard.length));if(n<0)throw new EOFException();skip-=n;}}
                uri=Uri.parse(address);long length=connection.getContentLengthLong();remaining=spec.length!=C.LENGTH_UNSET?spec.length:length<0?C.LENGTH_UNSET:Math.max(0,length-(status==200?spec.position:0));opened=true;transferStarted(spec);return remaining;
            }throw new IOException("Too many media redirects");
        }catch(Exception e){log.event(op,stage,op.canceled?"cancel":"failure",ProviderTrace.obj("request_attempt_id",attempt,"route_chain",chain,"exception",ProviderTrace.error(e)));close();if(e instanceof IOException)throw (IOException)e;throw new IOException("Media transport failed",e);}
    }
    @Override public int read(byte[] b,int offset,int length)throws IOException{if(length==0)return 0;if(remaining==0)return C.RESULT_END_OF_INPUT;op.check();int n=input.read(b,offset,(int)(remaining==C.LENGTH_UNSET?length:Math.min(length,remaining)));if(n<0)return C.RESULT_END_OF_INPUT;if(remaining!=C.LENGTH_UNSET)remaining-=n;bytesTransferred(n);return n;}
    @Override public Uri getUri(){return uri;}
    @Override public Map<String,List<String>> getResponseHeaders(){return connection==null?Collections.emptyMap():connection.getHeaderFields();}
    @Override public void close()throws IOException{try{if(input!=null)input.close();}finally{input=null;if(connection!=null)connection.disconnect();connection=null;uri=null;if(opened){opened=false;transferEnded();}}}
}

package com.scotty.paramounttv;

import android.content.Context;
import android.graphics.Color;
import android.media.MediaDrm;
import android.view.*;
import android.widget.*;
import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider;
import androidx.media3.datasource.DataSource;
import androidx.media3.ui.PlayerView;
import java.util.UUID;

/** Normal Android Widevine path. Records license acceptance, first frame and real advancement. */
@androidx.annotation.OptIn(markerClass=UnstableApi.class)
final class NativePlayer {
    interface Listener {void progress(long position,boolean finished);void close();void report();}
    final FrameLayout view;
    private final ExoPlayer player;
    private final PlayerView surface;
    private final ProviderTrace log;
    private final ProviderTrace.Op op=new ProviderTrace.Op("native_playback");
    private final Listener listener;
    private boolean frame,released,drmAccepted,ended;
    private long lastPosition;
    private final Handler timer=new Handler(Looper.getMainLooper());
    NativePlayer(Context c,ParamountApi.Plan plan,ProviderTrace log,Listener listener)throws Exception{
        this.log=log;this.listener=listener;
        androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF);
        if(plan.widevine){if(!MediaDrm.isCryptoSchemeSupported(C.WIDEVINE_UUID))throw new IllegalStateException("Widevine unavailable");MediaDrm drm=new MediaDrm(C.WIDEVINE_UUID);try{String level=drm.getPropertyString("securityLevel");log.event(op,"drm_environment","success",ProviderTrace.obj("security_level",level.matches("L[123]")?level:"other","security_level_modified",false));}finally{drm.release();}}
        DataSource.Factory streams=()->new SecureMediaDataSource(plan.manifest,plan.token,false,log,op);
        DataSource.Factory licenses=()->new SecureMediaDataSource(plan.license,plan.token,true,log,op);
        DefaultDrmSessionManagerProvider protection=new DefaultDrmSessionManagerProvider();protection.setDrmHttpDataSourceFactory(licenses);
        player=new ExoPlayer.Builder(c).setMediaSourceFactory(new DefaultMediaSourceFactory(c).setDataSourceFactory(streams).setDrmSessionManagerProvider(protection)).build();
        player.setAudioAttributes(AudioAttributes.DEFAULT,true);player.setHandleAudioBecomingNoisy(true);
        view=new FrameLayout(c);view.setBackgroundColor(Color.BLACK);surface=new PlayerView(c);surface.setPlayer(player);surface.setShowSubtitleButton(true);surface.setShowNextButton(false);surface.setShowPreviousButton(false);view.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout error=new LinearLayout(c);error.setOrientation(LinearLayout.VERTICAL);error.setPadding(28,20,28,20);error.setBackgroundColor(0xee10192c);error.setVisibility(View.GONE);TextView text=new TextView(c);text.setTextColor(Color.WHITE);text.setTextSize(19);error.addView(text);Button report=new Button(c);report.setText("Diagnostic report");report.setOnClickListener(v->listener.report());error.addView(report);view.addView(error,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        player.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state){log.event(op,"player_state",state==Player.STATE_ENDED?"success":"progress",ProviderTrace.obj("state",state));if(state==Player.STATE_ENDED){ended=true;listener.progress(player.getCurrentPosition(),true);error.setVisibility(View.VISIBLE);text.setText("Playback finished");}}
            @Override public void onRenderedFirstFrame(){frame=true;log.event(op,"first_frame","success",ProviderTrace.obj("width",player.getVideoFormat()==null?0:player.getVideoFormat().width,"height",player.getVideoFormat()==null?0:player.getVideoFormat().height));}
            @Override public void onIsPlayingChanged(boolean playing){log.event(op,"playing",playing?"success":"progress",ProviderTrace.obj("is_playing",playing,"frame_rendered",frame,"drm_keys_loaded",drmAccepted));}
            @Override public void onPlayerError(PlaybackException e){error.setVisibility(View.VISIBLE);text.setText("Playback failed: "+e.getErrorCodeName()+". Open the diagnostic report for details.");report.requestFocus();log.event(op,"player_error","failure",ProviderTrace.obj("error_code",e.errorCode,"error_name",e.getErrorCodeName(),"first_frame",frame,"drm_keys_loaded",drmAccepted,"exception",ProviderTrace.error(e)));}
        });
        player.addAnalyticsListener(new AnalyticsListener(){@Override public void onDrmKeysLoaded(EventTime time){drmAccepted=true;log.event(op,"drm_keys_loaded","success",ProviderTrace.obj("android_cdm_accepted_license",true));}});
        MediaItem.Builder item=new MediaItem.Builder().setUri(plan.manifest).setMediaId(UUID.randomUUID().toString()).setMimeType(android.net.Uri.parse(plan.manifest).getPath().toLowerCase(java.util.Locale.ROOT).contains(".mpd")?MimeTypes.APPLICATION_MPD:MimeTypes.APPLICATION_M3U8);
        if(plan.widevine)item.setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setLicenseUri(plan.license).setForceDefaultLicenseUri(true).setMultiSession(true).build());
        player.setMediaItem(item.build());if(plan.position>0&&!plan.live)player.seekTo(plan.position);player.prepare();player.play();surface.requestFocus();
        timer.postDelayed(new Runnable(){@Override public void run(){if(released)return;long p=player.getCurrentPosition();boolean advanced=player.isPlaying()&&frame&&p>lastPosition;log.event(op,"playback_heartbeat",advanced?"success":"progress",ProviderTrace.obj("position_advanced",p>lastPosition,"is_playing",player.isPlaying(),"first_frame",frame,"drm_keys_loaded",drmAccepted));if(advanced)listener.progress(p,false);lastPosition=p;timer.postDelayed(this,15000);}},15000);
    }
    void pause(){if(!released)player.pause();}
    void focus(){if(!released)surface.requestFocus();}
    void release(){if(released)return;released=true;timer.removeCallbacksAndMessages(null);if(frame&&player.getCurrentPosition()>0)listener.progress(player.getCurrentPosition(),ended);op.cancel();player.release();log.event(op,"player_closed",ended?"success":"cancel",ProviderTrace.obj("first_frame",frame,"drm_keys_loaded",drmAccepted,"ended",ended));}
}

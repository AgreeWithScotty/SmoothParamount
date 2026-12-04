package com.scotty.paramounttv;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Android Views throughout: remote focus, native text inputs, grids, dialogs and scroll restoration. */
final class NativeTvUi {
    interface Listener {
        void command(String action,String reference);
        void signIn();
        void cancel();
        void report();
        void artwork(String reference,ImageView target);
        void event(String code);
    }
    private static final int BG=0xff080e1c,PANEL=0xff14233b,BLUE=0xff196dff,TEXT=0xfff5f7ff,MUTED=0xffa9bad4;
    final FrameLayout view;
    private final Context context;
    private final Listener listener;
    private boolean authenticated,pending;
    private String profileName="",screen="home",lastAction="",lastArgument="",selected="";
    private JSONArray profiles=new JSONArray();
    private JSONObject document;
    private final Deque<Snapshot> history=new ArrayDeque<>();
    private final Map<String,JSONObject> items=new HashMap<>();
    private final Map<String,Button> menus=new HashMap<>();
    private final List<View> tiles=new ArrayList<>();
    private ScrollView scroll;
    private ProgressBar progress;
    private TextView pendingLabel;
    private String playbackFocus;
    private int nextFocus=View.NO_ID;
    private static final class Snapshot {
        final String screen,selected,focus;
        final JSONObject document;
        final int scroll;
        Snapshot(String screen,String selected,JSONObject document,String focus,int scroll){this.screen=screen;this.selected=selected;this.document=document;this.focus=focus;this.scroll=scroll;}
    }
    NativeTvUi(Context context,Listener listener){this.context=context;this.listener=listener;view=new FrameLayout(context);view.setBackgroundColor(BG);render(null);}
    private int dp(float n){return Math.round(context.getResources().getDisplayMetrics().density*n);}
    private GradientDrawable fill(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(6));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    private TextView text(String value,float size,int color){TextView v=new TextView(context);v.setText(value);v.setTextColor(color);v.setTextSize(size);return v;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(context);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(context);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void space(LinearLayout parent,int height){parent.addView(new View(context),new LinearLayout.LayoutParams(1,dp(height)));}
    private Button button(String label,String focus,Runnable action,boolean primary){Button b=new Button(context);b.setId(View.generateViewId());b.setText(label);b.setTextColor(TEXT);b.setTextSize(14);b.setAllCaps(false);b.setTag(focus);b.setPadding(dp(16),dp(5),dp(16),dp(5));b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setBackground(fill(primary?BLUE:PANEL,0));b.setOnClickListener(v->action.run());b.setOnFocusChangeListener((v,f)->v.setBackground(fill(f?0xff235394:primary?BLUE:PANEL,f?Color.WHITE:0)));return b;}
    private void action(LinearLayout parent,String label,String focus,Runnable callback,boolean primary){Button b=button(label,focus,callback,primary);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(44));p.setMargins(0,0,dp(10),0);parent.addView(b,p);}
    void notice(String message){Toast.makeText(context,message,Toast.LENGTH_LONG).show();}
    void playerStarted(){View focus=view.findFocus();playbackFocus=focus!=null&&focus.getTag() instanceof String?(String)focus.getTag():null;pending=false;setPending(false);}
    void playerClosed(){restoreFocus(playbackFocus);}
    private void remember(){View f=view.findFocus();history.push(new Snapshot(screen,selected,document,f!=null&&f.getTag() instanceof String?(String)f.getTag():null,scroll==null?0:scroll.getScrollY()));}
    private void request(String action,String argument,boolean push){if(push&&authenticated)remember();lastAction=action;lastArgument=argument;if(Arrays.asList("home","shows","movies","live","library","history","search").contains(action))screen=action;if(action.equals("open"))selected=argument;pending=true;setPending(true);listener.command(action,argument);}
    private void setPending(boolean value){if(progress!=null)progress.setVisibility(value?View.VISIBLE:View.GONE);if(pendingLabel!=null)pendingLabel.setVisibility(value?View.VISIBLE:View.GONE);}
    void receive(JSONObject result){
        String type=result.optString("type");
        if(type.equals("error")){pending=false;setPending(false);String code=result.optString("code","REQUEST_FAILED");int status=result.optInt("http_status");listener.event("SERVICE_ERROR_SHOWN");new AlertDialog.Builder(context).setTitle("Paramount+ request failed").setMessage("The "+result.optString("operation","service").replace('_',' ')+" request could not complete"+(status>0?" (HTTP "+status+")":"")+".\n\n"+code+"\n\nThe complete diagnostic report contains the request stage and redacted details.")
                .setPositiveButton("Retry",(d,w)->{if(result.optString("operation").contains("sign_in")||lastAction.isEmpty())listener.signIn();else request(lastAction,lastArgument,false);}).setNeutralButton("Diagnostic report",(d,w)->listener.report()).setNegativeButton("Close",null).show();return;}
        if(Arrays.asList("signin","restore","logout","profile","profiles").contains(type)){
            pending=false;
            if(result.optBoolean("authenticated")){authenticated=true;profiles=result.optJSONArray("profiles")==null?new JSONArray():result.optJSONArray("profiles");profileName=result.optString("profile_name","Profile");if(type.equals("profiles")){profilePicker();return;}history.clear();items.clear();document=null;selected="";screen="home";render(null);request("home","",false);}
            else{authenticated=false;document=null;history.clear();items.clear();screen="home";render(null);}return;
        }
        if(type.equals("progress"))return;
        pending=false;setPending(false);
        if(type.equals("bookmark")){notice(result.optBoolean("saved")?"Saved to this profile’s local My List.":"Removed from this profile’s local My List.");return;}
        JSONArray rows=result.optJSONArray("items");if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item!=null)items.put(item.optString("id"),item);}
        document=result;render(null);listener.event("NATIVE_SCREEN_RENDERED");
    }
    void back(){
        if(pending){listener.cancel();pending=false;setPending(false);if(!history.isEmpty())restoreParent();return;}
        if(!history.isEmpty()){restoreParent();return;}
        if(authenticated&&!screen.equals("home")){request("home","",false);return;}
        listener.event("LANDING_BACK_STAYED_IN_APP");
    }
    private void restoreParent(){Snapshot s=history.pop();screen=s.screen;selected=s.selected;document=s.document;render(s.focus);view.post(()->{if(scroll!=null)scroll.scrollTo(0,s.scroll);});listener.event("PARENT_SCREEN_RESTORED");}
    private void render(String focus){view.removeAllViews();menus.clear();tiles.clear();nextFocus=View.NO_ID;progress=null;pendingLabel=null;if(!authenticated){landing();return;}
        LinearLayout shell=row();shell.setGravity(Gravity.TOP);view.addView(shell,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout rail=column();rail.setPadding(dp(18),dp(24),dp(12),dp(16));rail.setBackgroundColor(0xff0b1426);shell.addView(rail,new LinearLayout.LayoutParams(dp(174),-1));
        TextView logo=text("Paramount+",23,TEXT);logo.setTypeface(Typeface.create("serif",Typeface.BOLD_ITALIC));rail.addView(logo);space(rail,25);
        String[][] nav={{"search","Search"},{"home","Home"},{"shows","Shows"},{"movies","Movies"},{"live","Live TV"},{"library","My List"},{"history","Continue Watching"}};
        for(String[] n:nav){Button b=button(n[1],"nav:"+n[0],()->navigate(n[0]),screen.equals(n[0]));b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setTextSize(13);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(39));p.bottomMargin=dp(5);rail.addView(b,p);menus.put(n[0],b);b.setOnKeyListener((v,key,e)->{if(key==KeyEvent.KEYCODE_DPAD_RIGHT&&e.getAction()==KeyEvent.ACTION_DOWN&&nextFocus!=View.NO_ID){View target=view.findViewById(nextFocus);if(target!=null){target.requestFocus();return true;}}return false;});}
        rail.addView(new View(context),new LinearLayout.LayoutParams(1,0,1));
        Button account=button(profileName,"profiles",()->listener.command("profiles",""),false);rail.addView(account,new LinearLayout.LayoutParams(-1,dp(37)));
        space(rail,5);rail.addView(button("Settings","settings",this::settings,false),new LinearLayout.LayoutParams(-1,dp(37)));
        space(rail,5);rail.addView(button("Sign out","signout",this::signOut,false),new LinearLayout.LayoutParams(-1,dp(37)));
        LinearLayout area=column();area.setPadding(dp(28),dp(20),dp(28),dp(20));shell.addView(area,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout top=row();TextView brand=text("SMOOTH PARAMOUNT",11,MUTED);brand.setLetterSpacing(.18f);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));progress=new ProgressBar(context,null,android.R.attr.progressBarStyleSmall);top.addView(progress,new LinearLayout.LayoutParams(dp(20),dp(20)));pendingLabel=text("Connecting to Paramount+…",11,MUTED);top.addView(pendingLabel);area.addView(top,new LinearLayout.LayoutParams(-1,dp(28)));
        scroll=new ScrollView(context);scroll.setFillViewport(true);scroll.setClipToPadding(false);area.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=column();body.setPadding(dp(3),dp(14),dp(3),dp(14));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        if(screen.equals("search")){searchBody(body);}
        else documentBody(body);
        setPending(pending);restoreFocus(focus);
    }
    private void landing(){
        GradientDrawable backdrop=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff0c347c,BG,BG});view.setBackground(backdrop);
        LinearLayout body=column();body.setPadding(dp(64),dp(45),dp(64),dp(40));body.setGravity(Gravity.CENTER_VERTICAL);view.addView(body,new FrameLayout.LayoutParams(-1,-1));
        TextView wordmark=text("Paramount+",33,TEXT);wordmark.setTypeface(Typeface.create("serif",Typeface.BOLD_ITALIC));body.addView(wordmark);space(body,28);
        TextView kicker=text("SMOOTH PARAMOUNT  •  ANDROID TV",12,0xff9cc7ff);kicker.setLetterSpacing(.15f);body.addView(kicker);space(body,13);
        TextView heading=text("A mountain of\nentertainment.",48,TEXT);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setLineSpacing(0,.98f);body.addView(heading);space(body,16);
        TextView intro=text("Sign in to your Paramount+ account to browse your profiles,\nexplore the current catalog and watch on this TV.",17,MUTED);intro.setLineSpacing(dp(5),1);body.addView(intro);space(body,25);
        LinearLayout actions=row();action(actions,"Sign in","signin",listener::signIn,true);action(actions,"Help & diagnostics","help",this::help,false);body.addView(actions);space(body,17);
        TextView note=text("Independent Android TV app • United States • Subscription required",11,MUTED);body.addView(note);view.post(()->{View signIn=view.findViewWithTag("signin");if(signIn!=null)signIn.requestFocus();});listener.event("NATIVE_LANDING_SHOWN");
    }
    private void navigate(String name){if(name.equals("search")){remember();screen=name;document=null;render("search:query");}else request(name,"",true);}
    private void searchBody(LinearLayout body){title(body,"What are you looking for?");TextView note=text("Search Paramount+’s current catalog.",14,MUTED);body.addView(note);space(body,16);LinearLayout input=row();EditText query=new EditText(context);query.setId(View.generateViewId());query.setTag("search:query");query.setHint("Shows, movies…");query.setTextColor(TEXT);query.setHintTextColor(MUTED);query.setSingleLine(true);query.setInputType(android.text.InputType.TYPE_CLASS_TEXT);query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);query.setBackground(fill(PANEL,0));query.setPadding(dp(14),dp(8),dp(14),dp(8));input.addView(query,new LinearLayout.LayoutParams(0,dp(44),1));Button submit=button("Search","search:submit",()->{String term=query.getText().toString().trim();if(!term.isEmpty()){hideKeyboard(query);request("search",term,true);}},true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(44));p.leftMargin=dp(10);input.addView(submit,p);query.setOnEditorActionListener((v,action,event)->{if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){submit.performClick();return true;}return false;});body.addView(input);space(body,20);nextFocus=query.getId();if(document!=null)grid(body,document.optJSONArray("items"));}
    private void hideKeyboard(View input){android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)context.getSystemService(Context.INPUT_METHOD_SERVICE);if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);}
    private void title(LinearLayout body,String title){TextView t=text(title,29,TEXT);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);body.addView(t);space(body,14);}
    private void documentBody(LinearLayout body){JSONObject data=document;title(body,data==null?"For You":data.optString("title","Paramount+"));if(data==null){body.addView(text("Your Paramount+ collections will appear here.",15,MUTED));return;}
        String description=data.optString("description");if(!description.isEmpty()){TextView copy=text(description,15,MUTED);copy.setLineSpacing(dp(3),1);body.addView(copy);space(body,16);}
        LinearLayout actions=row();String play=data.optString("play");
        if(!play.isEmpty()){action(actions,"▶  Watch now","watch",()->request("play",play,false),true);action(actions,"Resume","resume",()->request("resume",play,false),false);action(actions,"Save locally","bookmark",()->request("bookmark",play,false),false);}
        else if(items.containsKey(selected)&&"show".equals(items.get(selected).optString("kind")))action(actions,"Save locally","bookmark",()->request("bookmark",selected,false),false);
        if(actions.getChildCount()>0){body.addView(actions);nextFocus=actions.getChildAt(0).getId();space(body,20);}
        if(data.optBoolean("local_only")){body.addView(text("Saved on this device for the current account profile.",12,MUTED));space(body,15);}
        JSONArray rows=data.optJSONArray("items");if(rows!=null&&rows.length()>0)grid(body,rows);else if(play.isEmpty())empty(body,screen.equals("history")?"Nothing to resume yet":screen.equals("library")?"Make it your list":"No titles returned",screen.equals("history")?"Your history grows from actual playback in this app.":screen.equals("library")?"Save a show or movie to keep it here.":"Try another collection or search.");
        String next=data.optString("next");if(!next.isEmpty()){space(body,18);body.addView(button("More titles","more",()->request("open",next,true),false),new LinearLayout.LayoutParams(-2,dp(44)));}
    }
    private void empty(LinearLayout body,String heading,String detail){space(body,22);TextView h=text(heading,22,TEXT);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);body.addView(h);space(body,8);body.addView(text(detail,14,MUTED));}
    private void grid(LinearLayout body,JSONArray rows){if(rows==null||rows.length()==0){empty(body,"No results","Try another title or collection.");return;}GridLayout grid=new GridLayout(context);grid.setColumnCount(4);grid.setUseDefaultMargins(false);body.addView(grid,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item==null)continue;String ref=item.optString("id"),name=item.optString("title","Programme");items.put(ref,item);LinearLayout tile=column();tile.setId(View.generateViewId());tile.setTag(ref);tile.setContentDescription(name);tile.setFocusable(true);tile.setClickable(true);tile.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);tile.setPadding(dp(8),dp(8),dp(8),dp(10));tile.setBackground(fill(PANEL,0));
            FrameLayout art=new FrameLayout(context);art.setBackground(fill(0xff18375e,0));tile.addView(art,new LinearLayout.LayoutParams(-1,dp(86)));ImageView image=new ImageView(context);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setTag(ref);art.addView(image,new FrameLayout.LayoutParams(-1,-1));String kind=item.optString("kind"),label=kind.equals("show")?"SERIES":kind.equals("season")?"SEASON":kind.equals("video")?item.optString("type","PROGRAMME").toUpperCase(Locale.ROOT):kind.equals("live")?"LIVE TV":"COLLECTION";
            TextView symbol=text(kind.equals("season")?"≡":kind.equals("live")?"◉":"＋",34,0xff759fdd);symbol.setGravity(Gravity.CENTER);art.addView(symbol,new FrameLayout.LayoutParams(-1,-1));if(!item.optString("image").isEmpty()){symbol.setVisibility(View.GONE);listener.artwork(ref,image);}
            TextView badge=text(label,9,0xffd4e6ff);badge.setPadding(dp(5),dp(3),dp(5),dp(3));badge.setBackgroundColor(0xdd0b1c33);FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);bp.setMargins(dp(5),dp(5),0,0);art.addView(badge,bp);
            TextView caption=text(name,14,TEXT);caption.setTypeface(Typeface.DEFAULT,Typeface.BOLD);caption.setMaxLines(2);caption.setEllipsize(android.text.TextUtils.TruncateAt.END);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(40));cp.topMargin=dp(7);tile.addView(caption,cp);
            String sub=item.optInt("episode")>0?"S"+item.optInt("season")+" E"+item.optInt("episode"):item.optInt("count")>0?item.optInt("count")+" episodes":item.optLong("position_ms")>0?"Continue from "+item.optLong("position_ms")/60000+" min":"";if(!sub.isEmpty())tile.addView(text(sub,11,MUTED));
            int col=i%4;GridLayout.LayoutParams gp=new GridLayout.LayoutParams(GridLayout.spec(i/4),GridLayout.spec(col,1f));gp.width=0;gp.height=dp(163);gp.setMargins(dp(4),dp(4),dp(7),dp(9));grid.addView(tile,gp);tiles.add(tile);if(nextFocus==View.NO_ID)nextFocus=tile.getId();tile.setOnClickListener(v->request("open",ref,true));tile.setOnFocusChangeListener((v,focused)->{v.setBackground(fill(focused?0xff1a427c:PANEL,focused?Color.WHITE:0));v.setScaleX(focused?1.025f:1);v.setScaleY(focused?1.025f:1);});tile.setOnKeyListener((v,key,e)->{if(col==0&&key==KeyEvent.KEYCODE_DPAD_LEFT&&e.getAction()==KeyEvent.ACTION_DOWN){Button menu=menus.get(screen);if(menu==null)menu=menus.get("home");if(menu!=null){menu.requestFocus();return true;}}return false;});
        }
        for(int i=0;i<tiles.size();i++){View tile=tiles.get(i);if(i>=4)tile.setNextFocusUpId(tiles.get(i-4).getId());if(i+4<tiles.size())tile.setNextFocusDownId(tiles.get(i+4).getId());if(i%4>0)tile.setNextFocusLeftId(tiles.get(i-1).getId());if(i%4<3&&i+1<tiles.size())tile.setNextFocusRightId(tiles.get(i+1).getId());}
    }
    private void restoreFocus(String key){view.post(()->{View target=key==null?null:view.findViewWithTag(key);if(target==null&&nextFocus!=View.NO_ID)target=view.findViewById(nextFocus);if(target==null)target=menus.get(screen);if(target==null)target=menus.get("home");if(target!=null)target.requestFocus();});}
    private void profilePicker(){String[] names=new String[profiles.length()];for(int i=0;i<names.length;i++)names[i]=profiles.optJSONObject(i).optString("name","Profile")+(profiles.optJSONObject(i).optBoolean("active")?" · Current":"");new AlertDialog.Builder(context).setTitle("Who’s watching?").setItems(names,(d,index)->{history.clear();request("profile",profiles.optJSONObject(index).optString("id"),false);}).setNegativeButton("Cancel",null).show();}
    private void signOut(){new AlertDialog.Builder(context).setTitle("Sign out?").setMessage("This removes this app’s encrypted session, local saved list and local viewing history.").setPositiveButton("Sign out",(d,w)->request("logout","",false)).setNegativeButton("Cancel",null).show();}
    private void settings(){new AlertDialog.Builder(context).setTitle("Settings").setItems(new String[]{"Audio & subtitles","Account & subscription","Diagnostic report","Help"},(d,index)->{if(index==0)new AlertDialog.Builder(context).setTitle("Audio & subtitles").setMessage("During playback, open the native player’s settings to choose the available audio and subtitle tracks.").setPositiveButton("Done",null).show();else if(index==1)new AlertDialog.Builder(context).setTitle("Account & subscription").setMessage("Your current Paramount+ account supplies profiles and viewing rights. Billing, account recovery and device administration are available at paramountplus.com on your phone or computer.").setPositiveButton("Done",null).show();else if(index==2)listener.report();else help();}).setNegativeButton("Close",null).show();}
    private void help(){new AlertDialog.Builder(context).setTitle("Help & diagnostics").setMessage("Sign in on this TV with a real activation code or the native email/password form. Recovery and billing are managed with Paramount+ on your phone or computer.\n\nFor any failure, save the complete diagnostic report. It excludes credentials, codes and token values.\n\nSmooth Paramount "+BuildConfig.VERSION_NAME+" · Native Android TV interface.").setPositiveButton("Diagnostic report",(d,w)->listener.report()).setNeutralButton("Sign in",(d,w)->listener.signIn()).setNegativeButton("Close",null).show();}
}

package com.voxelforge.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.SeekBar;
import android.widget.Switch;
import java.util.ArrayList;
import java.util.List;
import android.util.Log;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Native Android launcher and multi-touch HUD. No HTML engine or WebView. */
public final class MainActivity extends Activity implements NativeRenderer.Listener {
    private static final String TAG="VoxelForge";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private FrameLayout root,menu,hud;private GLSurfaceView surface;private NativeRenderer renderer;private VoxelWorld world;
    private TextView status,selectedLabel;private Button playButton;private LinearLayout hotbar;private Button[] slots=new Button[9];private int selected=1;
    private boolean playing=false,ready=false,qaMode=false,destroyed=false,resetting=false;
    private SharedPreferences prefs;private ProceduralAudio audio;
    private Joystick stickView;private LinearLayout actionCluster;private Button jumpButton;
    private final List<Button> hudButtons=new ArrayList<>();
    private final Map<Integer,Button> pressedButtons=new HashMap<>();
    private final PocketInput pocket=new PocketInput(new PocketInput.Sink(){
        public void movement(float x,float y){if(stickView!=null)stickView.display(x,y);if(surface!=null&&renderer!=null)surface.queueEvent(()->renderer.move(x,y));}
        public void look(float dx,float dy){if(surface!=null&&renderer!=null)surface.queueEvent(()->renderer.look(dx,dy));}
        public void jump(boolean down){if(surface!=null&&renderer!=null)surface.queueEvent(()->renderer.jump=down);}
    });
    private final Runnable autosave=new Runnable(){@Override public void run(){if(!destroyed){if(playing)save();ui.postDelayed(this,12000);}}};
    @Override public void onCreate(Bundle savedInstanceState){super.onCreate(savedInstanceState);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);qaMode=getIntent().getBooleanExtra("qa",false);prefs=getSharedPreferences(qaMode?"voxelforge.native.qa":"voxelforge.native.v1",MODE_PRIVATE);root=new GameRoot(this);root.setBackgroundColor(Color.rgb(21,39,36));setContentView(root);root.post(this::immersive);audio=new ProceduralAudio(this);startEngine();ui.postDelayed(autosave,12000);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void immersive(){
        // WindowInsetsController is unavailable until the decor view has been created.
        View decor=getWindow().getDecorView();
        if(android.os.Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=decor.getWindowInsetsController();
            if(c!=null){
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }else decor.setSystemUiVisibility(5894);
    }
    @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)immersive();else resetPocket();}
    private GradientDrawable bg(int color,int border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setStroke(dp(2),border);return d;}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(0xfff2eed7);t.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setShadowLayer(1,1,2,Color.BLACK);return t;}
    private Button button(String label,Runnable action){Button b=new Button(this);b.setText(label);b.setTextColor(0xfff4efdb);b.setTextSize(12);b.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);b.setAllCaps(false);b.setPadding(dp(6),dp(2),dp(6),dp(2));b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setBackground(bg(0xdd3c4938,0xff9da98b));b.setOnClickListener(v->{if(audio!=null)audio.play("ui");action.run();});return b;}
    private FrameLayout.LayoutParams pos(int w,int h,int gravity,int left,int top,int right,int bottom){FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),gravity);lp.setMargins(dp(left),dp(top),dp(right),dp(bottom));return lp;}
    private void startEngine(){int seed=prefs.getInt("seed",261901);world=new VoxelWorld(seed);Map<String,Integer> edits=new HashMap<>();try{JSONObject j=new JSONObject(prefs.getString("edits","{}"));Iterator<String> keys=j.keys();while(keys.hasNext()){String k=keys.next();int id=j.getInt(k);if(id>=0&&id<VoxelWorld.NAMES.length)edits.put(k,id);}}catch(Exception e){Log.w(TAG,"Could not read old edits",e);}world.restore(edits);float sx=prefs.getFloat("x",8.5f),sz=prefs.getFloat("z",8.5f),sy=prefs.getFloat("y",world.height((int)sx,(int)sz)+2.05f);selected=Math.max(1,Math.min(9,prefs.getInt("selected",1)));NativeRenderer.State s=new NativeRenderer.State(sx,sy,sz,prefs.getFloat("yaw",.2f),prefs.getFloat("pitch",-.12f),selected);renderer=new NativeRenderer(world,s,this);surface=new GLSurfaceView(this);surface.setEGLContextClientVersion(3);surface.setEGLConfigChooser(8,8,8,0,16,0);surface.setPreserveEGLContextOnPause(true);surface.setRenderer(renderer);surface.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);root.addView(surface,new FrameLayout.LayoutParams(-1,-1));buildHud();applyPocketPrefs();showMenu(false);}
    private void buildHud(){hudButtons.clear();hud=new FrameLayout(this);hud.setVisibility(View.GONE);root.addView(hud,new FrameLayout.LayoutParams(-1,-1));TextView brand=text("VOXELFORGE",11);hud.addView(brand,pos(-2,28,Gravity.TOP|Gravity.LEFT,12,8,0,0));status=text("Generating…",10);hud.addView(status,pos(-2,26,Gravity.TOP|Gravity.LEFT,12,33,0,0));Button pause=button("II",()->showMenu(true));pause.setContentDescription("Pause");hudButtons.add(pause);hud.addView(pause,pos(44,40,Gravity.TOP|Gravity.RIGHT,0,9,14,0));View cross=new View(this){Paint p=new Paint();@Override protected void onDraw(Canvas c){p.setColor(0x99000000);p.setStrokeWidth(dp(3));c.drawLine(getWidth()/2f,dp(2),getWidth()/2f,getHeight()-dp(2),p);c.drawLine(dp(2),getHeight()/2f,getWidth()-dp(2),getHeight()/2f,p);p.setColor(0xffeeeecc);p.setStrokeWidth(dp(1));c.drawLine(getWidth()/2f,dp(2),getWidth()/2f,getHeight()-dp(2),p);c.drawLine(dp(2),getHeight()/2f,getWidth()-dp(2),getHeight()/2f,p);}};hud.addView(cross,pos(20,20,Gravity.CENTER,0,0,0,0));Joystick stick=new Joystick(this);stickView=stick;hud.addView(stick,pos(108,108,Gravity.LEFT|Gravity.BOTTOM,18,0,0,61));LinearLayout actions=new LinearLayout(this);actionCluster=actions;actions.setOrientation(LinearLayout.VERTICAL);Button jump=button("JUMP",()->{});jumpButton=jump;jump.setContentDescription("Jump");for(Button b:new Button[]{jump,button("MINE",()->{audio.play("mine");surface.queueEvent(()->renderer.edit(false));}),button("PLACE",()->{audio.play("place");surface.queueEvent(()->renderer.edit(true));}),button("FLY",()->{audio.play("fly");surface.queueEvent(renderer::toggleFly);})}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(76),dp(38));lp.bottomMargin=dp(4);actions.addView(b,lp);hudButtons.add(b);}hud.addView(actions,pos(-2,-2,Gravity.RIGHT|Gravity.BOTTOM,0,0,15,65));hotbar=new LinearLayout(this);hotbar.setOrientation(LinearLayout.HORIZONTAL);hotbar.setGravity(Gravity.CENTER);int[] colors={0xff769e47,0xff9a7147,0xff8f9290,0xffd7c18c,0xff8d6240,0xff578742,0xffb88c52,0xff3687a8,0xffe7b145};for(int i=0;i<9;i++){final int id=i+1;Button b=button(""+id,()->select(id));b.setContentDescription(VoxelWorld.NAMES[id]);slots[i]=b;hudButtons.add(b);b.setBackground(bg(colors[i],0xff292d25));int w=Math.min(42,Math.max(29,(Math.round(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density)-24)/9));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(w),dp(37));lp.setMargins(dp(1),0,dp(1),0);hotbar.addView(b,lp);}hud.addView(hotbar,pos(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,0,0,0,10));selectedLabel=text(VoxelWorld.NAMES[selected],12);hud.addView(selectedLabel,pos(-2,24,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,0,0,0,48));select(selected);}
    private void select(int id){selected=id;selectedLabel.setText(VoxelWorld.NAMES[id]);for(int i=0;i<slots.length;i++)if(slots[i]!=null){slots[i].setAlpha(i+1==id?1:.66f);slots[i].setText(i+1==id?"▣":""+(i+1));}if(surface!=null)surface.queueEvent(()->renderer.selected=id);}
    private void showMenu(boolean pause){resetPocket();playing=false;renderer.setPaused(true);surface.queueEvent(()->{renderer.move(0,0);renderer.jump=false;});hud.setVisibility(View.GONE);if(menu!=null)root.removeView(menu);menu=new FrameLayout(this);menu.setBackgroundColor(0xb0152118);root.addView(menu,new FrameLayout.LayoutParams(-1,-1));LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setGravity(Gravity.CENTER);ImageView icon=new ImageView(this);icon.setImageResource(com.voxelforge.game.R.drawable.forge_icon);column.addView(icon,new LinearLayout.LayoutParams(dp(78),dp(78)));column.addView(text(pause?"PAUSED":"VOXELFORGE",30));TextView edition=text("WILDLIGHT / NATIVE PREVIEW",10);column.addView(edition);Button play=button(pause?"Resume":"Play world",this::play);play.setEnabled(ready);playButton=play;column.addView(play,new LinearLayout.LayoutParams(dp(215),dp(42)));Button save=button("Save & title",()->{save();showMenu(false);});if(pause)column.addView(save,new LinearLayout.LayoutParams(dp(215),dp(40)));else{Button reset=button("New world",()->new AlertDialog.Builder(this).setTitle("Replace local world?").setMessage("This native preview stores one world. This erases that world's edits.").setNegativeButton("Cancel",null).setPositiveButton("Replace",(a,b)->{resetting=true;playing=false;prefs.edit().clear().putInt("seed",(int)System.currentTimeMillis()).commit();recreate();}).show());column.addView(reset,new LinearLayout.LayoutParams(dp(215),dp(40)));}Button settingsButton=button("Pocket controls",this::showPocketSettings);column.addView(settingsButton,new LinearLayout.LayoutParams(dp(215),dp(40)));Button help=button("Controls",()->new AlertDialog.Builder(this).setTitle("Controls").setMessage("Left joystick: move. Drag the world: look. Jump / Fly: movement. Mine / Place: edit the target. Tap a hotbar slot to choose a block. The preview is Creative-only.").setPositiveButton("Close",null).show());column.addView(help,new LinearLayout.LayoutParams(dp(215),dp(40)));menu.addView(column,pos(-2,-2,Gravity.CENTER,0,0,0,0));}
    private void play(){if(!ready)return;playing=true;renderer.setPaused(false);if(menu!=null){root.removeView(menu);menu=null;}hud.setVisibility(View.VISIBLE);immersive();}
    private void save(){if(resetting||renderer==null||world==null)return;NativeRenderer.State s=renderer.state();JSONObject edits=new JSONObject(world.edits());prefs.edit().putInt("seed",world.seed).putFloat("x",s.x).putFloat("y",s.y).putFloat("z",s.z).putFloat("yaw",s.yaw).putFloat("pitch",s.pitch).putInt("selected",selected).putString("edits",edits.toString()).apply();}
    @Override public void status(String s){ui.post(()->{if(!destroyed&&status!=null)status.setText(s);});}
    @Override public void ready(){ui.post(()->{if(destroyed)return;ready=true;if(menu!=null){if(playButton!=null)playButton.setEnabled(true);}if(qaMode)play();});}
    @Override public void failure(String s){ui.post(()->{if(!destroyed){playing=false;new AlertDialog.Builder(this).setTitle("Rendering unavailable").setMessage(s).setPositiveButton("Close",(d,w)->finish()).setCancelable(false).show();}});}
    @Override protected void onPause(){resetPocket();if(renderer!=null){renderer.setPaused(true);surface.queueEvent(()->{renderer.move(0,0);renderer.jump=false;});save();surface.onPause();}super.onPause();}
    @Override protected void onResume(){super.onResume();if(surface!=null){surface.onResume();renderer.setPaused(!playing);}immersive();}
    @Override protected void onDestroy(){destroyed=true;ui.removeCallbacksAndMessages(null);if(renderer!=null)renderer.close();if(audio!=null)audio.close();super.onDestroy();}
    @Override public void onBackPressed(){if(playing)showMenu(true);else super.onBackPressed();}

    private void resetPocket(){
        pocket.cancel();
        for(Button b:pressedButtons.values())b.setPressed(false);
        pressedButtons.clear();
    }
    private boolean contains(View v,float screenX,float screenY){
        if(v==null||!v.isShown())return false;
        int[] xy=new int[2];v.getLocationOnScreen(xy);
        return screenX>=xy[0]&&screenX<xy[0]+v.getWidth()&&screenY>=xy[1]&&screenY<xy[1]+v.getHeight();
    }
    /** Own the entire game gesture at the root instead of splitting it between sibling views. */
    private final class GameRoot extends FrameLayout{
        private boolean gameGesture;
        GameRoot(Context c){super(c);setMotionEventSplittingEnabled(false);}
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            final int action=e.getActionMasked(),i=e.getActionIndex();
            if(action==MotionEvent.ACTION_DOWN)gameGesture=playing;
            if(!gameGesture)return super.dispatchTouchEvent(e);
            if(!playing){resetPocket();if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)gameGesture=false;return true;}
            int[] origin=new int[2];getLocationOnScreen(origin);
            if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
                final int id=e.getPointerId(i);float x=origin[0]+e.getX(i),y=origin[1]+e.getY(i);
                Button hit=null;for(Button b:hudButtons)if(contains(b,x,y)){hit=b;break;}
                if(hit!=null){
                    if(!pressedButtons.containsValue(hit)&&pocket.begin(id,hit==jumpButton?PocketInput.Role.JUMP:PocketInput.Role.BUTTON,x,y,0,0,1)){pressedButtons.put(id,hit);hit.setPressed(true);}
                }else if(contains(stickView,x,y)){
                    int[] pos=new int[2];stickView.getLocationOnScreen(pos);
                    pocket.begin(id,PocketInput.Role.MOVE,x,y,pos[0]+stickView.getWidth()/2f,pos[1]+stickView.getHeight()/2f,Math.max(1,Math.min(stickView.getWidth(),stickView.getHeight())*.43f));
                }else pocket.begin(id,PocketInput.Role.LOOK,x,y,0,0,1);
            }else if(action==MotionEvent.ACTION_MOVE){
                for(int n=0;n<e.getPointerCount();n++)pocket.move(e.getPointerId(n),origin[0]+e.getX(n),origin[1]+e.getY(n));
            }else if(action==MotionEvent.ACTION_POINTER_UP||action==MotionEvent.ACTION_UP){
                int id=e.getPointerId(i);Button b=pressedButtons.remove(id);
                pocket.end(id);
                if(b!=null){b.setPressed(false);if(b!=jumpButton&&contains(b,origin[0]+e.getX(i),origin[1]+e.getY(i)))b.performClick();}
                if(action==MotionEvent.ACTION_UP){gameGesture=false;resetPocket();}
            }else if(action==MotionEvent.ACTION_CANCEL){resetPocket();gameGesture=false;}
            return true;
        }
    }
    private void applyPocketPrefs(){
        if(prefs==null||stickView==null||actionCluster==null)return;
        float scale=Math.max(.75f,Math.min(1.3f,prefs.getInt("pocket_size",100)/100f));
        float opacity=Math.max(.35f,Math.min(1f,prefs.getInt("pocket_opacity",78)/100f));
        boolean mirror=prefs.getBoolean("pocket_mirror",false);
        int inset=prefs.getInt("pocket_inset",14),lift=prefs.getInt("pocket_lift",68);
        pocket.configure(.006f*prefs.getInt("pocket_sensitivity",100)/100f/getResources().getDisplayMetrics().density,prefs.getBoolean("pocket_invert",false));
        stickView.setAlpha(opacity);actionCluster.setAlpha(opacity);
        stickView.setLayoutParams(pos(Math.round(108*scale),Math.round(108*scale),(mirror?Gravity.RIGHT:Gravity.LEFT)|Gravity.BOTTOM,mirror?0:inset,0,mirror?inset:0,lift));
        actionCluster.setLayoutParams(pos(-2,-2,(mirror?Gravity.LEFT:Gravity.RIGHT)|Gravity.BOTTOM,mirror?inset:0,0,mirror?0:inset,lift));
        for(int n=0;n<actionCluster.getChildCount();n++){View child=actionCluster.getChildAt(n);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(Math.round(76*scale)),dp(Math.round(38*scale)));lp.bottomMargin=dp(4);child.setLayoutParams(lp);}
    }
    private void slider(LinearLayout column,String label,String key,int low,int high,int def){
        TextView value=text(label+"  "+prefs.getInt(key,def),13);value.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);column.addView(value,new LinearLayout.LayoutParams(-1,dp(29)));
        SeekBar bar=new SeekBar(this);bar.setContentDescription(label);bar.setMax(high-low);bar.setProgress(Math.max(0,Math.min(high-low,prefs.getInt(key,def)-low)));column.addView(bar,new LinearLayout.LayoutParams(-1,dp(40)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){if(user){int v=n+low;value.setText(label+"  "+v);prefs.edit().putInt(key,v).apply();applyPocketPrefs();}}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
    }
    private void toggle(LinearLayout column,String label,String key){
        Switch v=new Switch(this);v.setText(label);v.setTextColor(0xffe9eaf0);v.setChecked(prefs.getBoolean(key,false));column.addView(v,new LinearLayout.LayoutParams(-1,dp(42)));v.setOnCheckedChangeListener((b,on)->{prefs.edit().putBoolean(key,on).apply();applyPocketPrefs();});
    }
    private void showPocketSettings(){
        LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setPadding(dp(20),dp(10),dp(20),dp(10));column.setBackgroundColor(0xff191b20);
        slider(column,"Look sensitivity","pocket_sensitivity",25,250,100);
        slider(column,"Control size","pocket_size",75,130,100);
        slider(column,"Opacity","pocket_opacity",35,100,78);
        slider(column,"Side inset","pocket_inset",6,40,14);
        slider(column,"Control height","pocket_lift",52,120,68);
        toggle(column,"Left-handed layout","pocket_mirror");toggle(column,"Invert vertical look","pocket_invert");
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(column);
        new AlertDialog.Builder(this).setTitle("Pocket controls").setView(scroll).setNeutralButton("Reset",(d,w)->{prefs.edit().remove("pocket_sensitivity").remove("pocket_size").remove("pocket_opacity").remove("pocket_inset").remove("pocket_lift").remove("pocket_mirror").remove("pocket_invert").apply();applyPocketPrefs();}).setPositiveButton("Done",null).show();
    }
    private final class Joystick extends View {private final Paint paint=new Paint();private float x,y;private int pointer=-1;Joystick(Context c){super(c);setContentDescription("Movement joystick");}void display(float a,float b){x=a;y=b;invalidate();}protected void onDraw(Canvas c){float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-dp(3);paint.setColor(0x66343e31);c.drawCircle(cx,cy,r,paint);paint.setStyle(Paint.Style.STROKE);paint.setColor(0xb5c3c8aa);paint.setStrokeWidth(dp(2));c.drawCircle(cx,cy,r,paint);paint.setStyle(Paint.Style.FILL);paint.setColor(0xccd9e1c5);c.drawRect(cx+x*r*.7f-dp(16),cy+y*r*.7f-dp(16),cx+x*r*.7f+dp(16),cy+y*r*.7f+dp(16),paint);}public boolean onTouchEvent(MotionEvent e){int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){pointer=e.getPointerId(0);}int i=e.findPointerIndex(pointer);if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||(action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.getActionIndex())==pointer)){x=y=0;pointer=-1;}else if(i>=0){x=(e.getX(i)-getWidth()/2f)/(getWidth()*.38f);y=(e.getY(i)-getHeight()/2f)/(getHeight()*.38f);float len=(float)Math.max(1,Math.hypot(x,y));x/=len;y/=len;}float a=x,b=y;surface.queueEvent(()->renderer.move(a,b));invalidate();return true;}}
}

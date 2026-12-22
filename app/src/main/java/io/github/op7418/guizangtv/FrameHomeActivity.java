package io.github.op7418.guizangtv;

import android.app.*;
import android.content.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.text.*;
import java.util.*;

/** Native TV home and one grouped Settings entry. */
public final class FrameHomeActivity extends Activity implements HomeSurface.Actions {
    static final String EXTRA_RETURN_TO_ROOT = "io.github.op7418.guizangtv.extra.RETURN_TO_ROOT";
    final Handler handler = new Handler(Looper.getMainLooper());
    HomeAppearance appearance;
    HomeItems items;
    FrameWallpapers wallpapers;
    HomeSettings settings;
    HomeWeather weather;
    HomeAssistant assistant;
    AppLibrary library;
    HomeSurface surface;
    private FrameLayout root;
    private ImageView photo, transition;
    private boolean resumed;
    private int selected;
    private final Runnable tick = new Runnable(){public void run(){
        String time=new SimpleDateFormat("HH:mm",Locale.CHINA).format(new Date());
        if(surface!=null)surface.clock.setText(time);
        if(settings!=null)settings.time(time);
        handler.postDelayed(this,60000-System.currentTimeMillis()%60000);
    }};
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        appearance=new HomeAppearance(this);items=new HomeItems(this);
        selected=getSharedPreferences("frame-home",0).getInt("selected",0);
        root=new FrameLayout(this);photo=new ImageView(this);transition=new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);transition.setScaleType(ImageView.ScaleType.CENTER_CROP);transition.setAlpha(0);
        root.addView(photo,new FrameLayout.LayoutParams(-1,-1));root.addView(transition,new FrameLayout.LayoutParams(-1,-1));
        wallpapers=new FrameWallpapers(this,photo,transition);
        weather=new HomeWeather(this,this::weatherChanged);
        settings=new HomeSettings(this);
        assistant=new HomeAssistant(this);
        library=new AppLibrary(this);
        if(Build.VERSION.SDK_INT>=33){
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::onBackPressed);
        }
        wallpapers.changed=()->{if(surface!=null)surface.wallpaper(wallpaperDrawable());};
        setContentView(root);refreshHome();surface.focusApp();
    }
    void refreshHome(){
        int restore=Math.max(0,Math.min(items.order.size()-1,selected));
        selected=restore;
        if(surface!=null)root.removeView(surface);
        root.setBackgroundColor(appearance.light()?0xFFF0EFE9:0xFF11151B);
        photo.setVisibility(appearance.get("background")==0?View.VISIBLE:View.INVISIBLE);
        transition.setVisibility(photo.getVisibility());
        surface=new HomeSurface(this,appearance,items,wallpaperDrawable(),restore,false,this);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        surface.apps.get(restore).requestFocus();
        selected=restore;
        handler.removeCallbacks(tick);tick.run();weatherChanged();updateRotation();
    }
    HomeSurface preview(){HomeSurface view=new HomeSurface(this,appearance,items,wallpaperDrawable(),selected,true,this);view.weather(weather.current());return view;}
    void weatherChanged(){if(surface!=null)surface.weather(weather.current());if(settings!=null)settings.weatherChanged();}
    Drawable wallpaperDrawable(){return photo.getDrawable();}
    void updateRotation(){if(weather!=null)weather.active(resumed&&!settings.showing()&&(assistant==null||!assistant.showing())&&(library==null||!library.showing()));if(resumed&&appearance.get("background")==0&&!settings.showing()&&(assistant==null||!assistant.showing())&&(library==null||!library.showing()))wallpapers.resume();else wallpapers.pause();}
    @Override public void selected(int index){selected=index;getSharedPreferences("frame-home",0).edit().putInt("selected",index).apply();}
    @Override public void open(String id){
        if(id.startsWith("hdmi:")){if(!XiaomiControls.openHdmi(this,Integer.parseInt(id.substring(5))))message("暂时无法切换信号源");return;}
        if("com.mitv.tvhome".equals(id)){stockHome();return;}
        launch(resolveLaunchIntent(id),"应用暂时不可用");
    }
    @Override public void control(int index){
        if(index==0)showLibrary();
        else if(index==1){
            if(XiaomiControls.showInputs(this))HomeGuardService.markInputsPopupOpened(this);
            else message("暂时无法打开信号源");
        }
        else if(index==2)settings.show();
        else if(index==3&&HomeAssistant.enabled(this))assistant.show();
    }
    void stockHome(){
        HomeGuardService.allowStockHome(this);
        if(!XiaomiControls.startStockHome(this,new ComponentName("com.mitv.tvhome","com.mitv.tvhome.MainActivity"))){
            HomeGuardService.clearStockHomeAllowance(this);
            message("暂时无法打开小米原桌面");
        }
    }
    void systemSettings(){Intent i=XiaomiControls.settings(this,Settings.ACTION_SETTINGS);if(i==null)i=new Intent(Settings.ACTION_SETTINGS);launch(i,"暂时无法打开设置");}
    Intent resolveLaunchIntent(String id){
        Intent intent=getPackageManager().getLeanbackLaunchIntentForPackage(id);
        if(intent==null)intent=getPackageManager().getLaunchIntentForPackage(id);
        if(intent!=null)return intent;
        ComponentName component=explicitComponent(id);
        if(component==null)return null;
        try{
            android.content.pm.ActivityInfo info=getPackageManager().getActivityInfo(component,0);
            if(!info.enabled||!info.exported)return null;
            if(info.permission!=null&&checkSelfPermission(info.permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return null;
            return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_DEFAULT)
                    .setComponent(component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        }catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException unavailable){
            android.util.Log.w("TvHome.Launch","Explicit launch entry unavailable for "+id,unavailable);
            return null;
        }
    }
    static ComponentName explicitComponent(String id){
        switch(id){
            case "com.visionmpv.tv":return new ComponentName("com.visionmpv.tv","com.visionmpv.tv.MainActivity");
            case "dev.frost819.newbv":return new ComponentName("dev.frost819.newbv","dev.frost819.newbv.app.MainActivity");
            case "com.github.mytv.dv":return new ComponentName("com.github.mytv.dv","com.github.mytv.dv.MainActivity");
            case "com.gitv.dvb.live":return new ComponentName("com.gitv.dvb.live","com.gitv.dvb.live.activity.PlayActivity");
            case "com.github.metacubex.clash.meta":return new ComponentName("com.github.metacubex.clash.meta","com.github.kr328.clash.MainActivityAlias");
            default:return null;
        }
    }
    private void launch(Intent i,String error){if(i==null){message(error);return;}try{startActivity(i);}catch(RuntimeException unavailable){message(error);}}
    private void showLibrary(){
        library.show();
    }
    @Override protected void onResume(){super.onResume();resumed=true;HomeGuardService.clearStockHomeAllowance(this);SystemSetupHelper.healIfNeeded(this);assistant.active(true);BootStart.confirm(this);handler.removeCallbacks(tick);tick.run();updateRotation();}
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i);setIntent(i);
        if(i!=null&&i.getBooleanExtra(EXTRA_RETURN_TO_ROOT,false)){
            i.removeExtra(EXTRA_RETURN_TO_ROOT);
            returnToRoot();
        }
    }
    void returnToRoot(){
        HomeGuardService.clearInputsPopup(this);
        if(settings!=null&&settings.showing())settings.close();
        if(library!=null&&library.showing())library.close();
        if(assistant!=null&&assistant.showing())assistant.close();
        if(surface!=null)surface.focusApp();
        updateRotation();
    }
    @Override protected void onPause(){resumed=false;assistant.active(false);weather.active(false);handler.removeCallbacks(tick);wallpapers.pause();if(library!=null)library.close();super.onPause();}
    @Override protected void onDestroy(){assistant.destroy();settings.close();if(library!=null)library.close();weather.destroy();wallpapers.destroy();handler.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override public void onBackPressed(){
        if(library!=null&&library.showing()){library.close();return;}
        if(settings!=null&&settings.showing()){settings.close();return;}
        if(surface!=null&&surface.controls.contains(getCurrentFocus())){surface.focusApp();}
        // Consume Back on GuiZang TV root without exiting to stock home or finishing.
    }
    @Override public void dump(String prefix,java.io.FileDescriptor fd,java.io.PrintWriter out,String[] args){
        super.dump(prefix,fd,out,args);wallpapers.dump(out);BootStart.dump(this,out);HomeGuardService.dump(this,out);weather.dump(out);
        out.println("HomeAppearance: "+appearance.prefs.getAll()+" items="+items.order+" settings="+settings.page());
    }
    void message(String value){Toast.makeText(this,value,Toast.LENGTH_LONG).show();}
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
}

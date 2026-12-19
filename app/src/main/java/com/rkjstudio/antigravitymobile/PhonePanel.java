package com.rkjstudio.antigravitymobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.Executor;

// Local views. Neither the launcher's results nor dashboard readings enter an ACP prompt.
final class PhonePanel {
    private final Activity activity;
    private final Executor worker;
    private final DeviceInfoProvider device;
    private int request;

    PhonePanel(Activity activity,Executor worker) {
        this.activity=activity;
        this.worker=worker;
        device=new DeviceInfoProvider(activity.getApplicationContext());
    }

    void update(TextView battery,TextView connection,TextView space) {
        int id=++request;
        worker.execute(()->{
            String charge="—",net="—",free="—";
            try {
                JSONObject data=device.battery();
                if(data.optInt("percent",-1)>=0)charge=data.optInt("percent")+"%"+(data.optBoolean("charging")?" +":"");
            }catch(RuntimeException ignored){}
            try {
                JSONObject data=device.network();
                String transport=data.optString("transport");
                net=transport.equals("wifi")?"Wi-Fi":transport.equals("vpn")?"VPN":
                    Character.toUpperCase(transport.charAt(0))+transport.substring(1);
                if(!data.optBoolean("validated")&&!transport.equals("offline"))net+=" ?";
            }catch(RuntimeException ignored){}
            try{free=Formatter.formatShortFileSize(activity,activity.getFilesDir().getUsableSpace());}
            catch(RuntimeException ignored){}
            String[] values={charge,net,free};
            activity.runOnUiThread(()->{
                if(activity.isDestroyed()||id!=request)return;
                battery.setText(values[0]);connection.setText(values[1]);space.setText(values[2]);
            });
        });
    }

    void details(){
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("This phone").setMessage("Reading device status…")
            .setPositiveButton("Done",null).show();
        worker.execute(()->{
            StringBuilder text=new StringBuilder(android.os.Build.MODEL+"  ·  Android "+android.os.Build.VERSION.RELEASE);
            try{
                JSONObject b=device.battery();
                text.append("\n\nBattery   ").append(b.optInt("percent")).append("%   ·   ").append(b.optString("status").replace('_',' '));
                if(!b.isNull("temperature_c"))text.append("   ·   ").append(b.optString("temperature_c")).append(" °C");
            }catch(RuntimeException ignored){}
            try{
                JSONObject n=device.network();
                text.append("\n\nNetwork   ").append(n.optString("transport")).append("\n")
                    .append(n.optBoolean("validated")?"Internet verified":n.optBoolean("captive_portal")?"Sign-in needed":"Internet unverified");
                if(n.optBoolean("metered"))text.append("   ·   Metered");
            }catch(RuntimeException ignored){}
            try{
                JSONObject a=device.audio();
                text.append("\n\nMedia   ").append(a.optInt("media_volume")).append("/").append(a.optInt("media_max"))
                    .append("   ·   Ringer ").append(a.optString("ringer"));
            }catch(RuntimeException ignored){}
            try{
                JSONObject d=device.display();
                text.append("\n\nApp area   ").append(d.optInt("app_width_px")).append(" × ").append(d.optInt("app_height_px"))
                    .append("   ·   ").append(d.optInt("density_dpi")).append(" dpi")
                    .append("\nBattery saver   ").append(d.optBoolean("power_saver")?"On":"Off");
                ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
                activity.getSystemService(ActivityManager.class).getMemoryInfo(info);
                text.append("\n\nAvailable RAM   ").append(Formatter.formatShortFileSize(activity,info.availMem))
                    .append("\nFree storage   ").append(Formatter.formatShortFileSize(activity,activity.getFilesDir().getUsableSpace()));
            }catch(RuntimeException ignored){}
            activity.runOnUiThread(()->{if(!activity.isDestroyed()&&dialog.isShowing())dialog.setMessage(text.toString());});
        });
    }

    private static final class App {
        final String label,pkg,component;
        App(String label,ResolveInfo info){
            this.label=label;
            pkg=info.activityInfo.packageName;
            component=info.activityInfo.name;
        }
        @Override public String toString(){return label+"\n"+pkg;}
    }

    void apps(EditText search){
        LinearLayout layout=new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(16*activity.getResources().getDisplayMetrics().density);
        layout.setPadding(pad,pad,pad,0);
        layout.addView(search);
        TextView hint=new TextView(activity);hint.setText("Finding apps…");layout.addView(hint);
        ListView list=new ListView(activity);
        layout.addView(list,new LinearLayout.LayoutParams(-1,Math.min(pad*22,activity.getResources().getDisplayMetrics().heightPixels/2)));
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Open an app").setView(layout).setNegativeButton("Close",null).show();
        ArrayAdapter<App> adapter=new ArrayAdapter<>(activity,android.R.layout.simple_list_item_1);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,view,index,id)->{
            App app=adapter.getItem(index);
            if(app==null)return;
            try{
                activity.startActivity(Intent.makeMainActivity(new android.content.ComponentName(app.pkg,app.component)));
                dialog.dismiss();
            }catch(RuntimeException e){Toast.makeText(activity,"Could not open this app",Toast.LENGTH_SHORT).show();}
        });
        worker.execute(()->{
            ArrayList<App> apps=new ArrayList<>();
            try{
                Intent main=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                android.content.pm.PackageManager pm=activity.getPackageManager();
                for(ResolveInfo result:pm.queryIntentActivities(main,0)){
                    if(result.activityInfo.exported)apps.add(new App(result.loadLabel(pm).toString(),result));
                }
                apps.sort(Comparator.comparing(app->app.label,String.CASE_INSENSITIVE_ORDER));
            }catch(RuntimeException ignored){}
            activity.runOnUiThread(()->{
                if(activity.isDestroyed()||!dialog.isShowing())return;
                TextWatcher filter=new TextWatcher(){
                    public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                    public void onTextChanged(CharSequence s,int start,int before,int count){}
                    public void afterTextChanged(Editable value){
                        String query=value.toString().trim().toLowerCase(java.util.Locale.ROOT);
                        adapter.setNotifyOnChange(false);
                        adapter.clear();
                        for(App app:apps)if(app.toString().toLowerCase(java.util.Locale.ROOT).contains(query))adapter.add(app);
                        adapter.notifyDataSetChanged();
                        hint.setText(adapter.isEmpty()?"No matching apps":"");
                        hint.setVisibility(adapter.isEmpty()?View.VISIBLE:View.GONE);
                    }
                };
                search.addTextChangedListener(filter);filter.afterTextChanged(search.getText());
            });
        });
    }
}

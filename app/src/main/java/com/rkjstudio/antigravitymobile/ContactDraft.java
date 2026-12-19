package com.rkjstudio.antigravitymobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.Settings;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.view.WindowManager;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.concurrent.Executor;

/** Device-only search for a direct user command. Never returns phonebook data to ACP. */
final class ContactDraft {
    private final Activity app;
    private final Executor worker;
    private int generation;
    private AlertDialog picker;
    ContactDraft(Activity app, Executor worker){this.app=app;this.worker=worker;}
    void cancel(){
        generation++;
        if(picker!=null){picker.dismiss();picker=null;}
    }
    private boolean unlocked(){
        return !app.isDestroyed()&&!app.isFinishing()&&!app.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private void note(String s){Toast.makeText(app,s,Toast.LENGTH_LONG).show();}
    private String region(){
        TelephonyManager tm=app.getSystemService(TelephonyManager.class);
        String iso="";
        try{iso=tm.getSimCountryIso();}catch(RuntimeException ignored){}
        if(iso==null||iso.length()!=2)iso=Locale.getDefault().getCountry();
        return iso.toUpperCase(Locale.ROOT);
    }
    private String normalize(String raw,String iso){
        if(raw==null||!raw.matches("[+0-9 ().-]+"))return null;
        String n=PhoneNumberUtils.normalizeNumber(raw);
        if(n.matches("[+][1-9][0-9]{6,14}"))return n;
        return iso.length()==2?PhoneNumberUtils.formatNumberToE164(n,iso):null;
    }
    void find(QuickCommand cmd){
        cancel();
        final int ticket=generation;
        String query=cmd.getQuery();
        worker.execute(()->{
            LinkedHashMap<String,String> matches=new LinkedHashMap<>();
            try{
                String iso=region();
                String number=normalize(query,iso);
                if(number!=null)matches.put(number,query);
                else {
                    Uri filter=Uri.withAppendedPath(Phone.CONTENT_FILTER_URI,Uri.encode(query));
                    String[] projection={Phone.DISPLAY_NAME,Phone.NUMBER,Phone.NORMALIZED_NUMBER};
                    try(Cursor cursor=app.getContentResolver().query(filter,projection,null,null,null)){
                        while(cursor!=null&&cursor.moveToNext()){
                            String name=cursor.getString(0);
                            if(name==null||!QuickCommand.matchesName(name,query))continue;
                            String n=normalize(cursor.getString(2),iso);
                            if(n==null)n=normalize(cursor.getString(1),iso);
                            if(n!=null)matches.put(n,name);
                            if(matches.size()>30)break;
                        }
                    }
                }
            }catch(RuntimeException e){
                app.runOnUiThread(()->{if(ticket==generation&&unlocked())note("Contacts unavailable. Enable contact search in Setup or use a +country-code number.");});
                return;
            }
            app.runOnUiThread(()->{
                if(ticket!=generation||!unlocked())return;
                if(matches.isEmpty()){note("No phone number found. Try the saved name or a +country-code number.");return;}
                if(matches.size()>30){note("Too many matches. Enter more of the name.");return;}
                String[] numbers=matches.keySet().toArray(new String[0]);
                if(numbers.length==1){open(numbers[0],cmd.getBody());return;}
                String[] labels=new String[numbers.length];
                for(int i=0;i<labels.length;i++)labels[i]=matches.get(numbers[i])+"  ·  "+numbers[i];
                picker=new AlertDialog.Builder(app).setTitle("Choose WhatsApp number")
                    .setItems(labels,(dialog,i)->{if(ticket==generation)open(numbers[i],cmd.getBody());})
                    .setNegativeButton("Cancel",null).create();
                if(!app.hasWindowFocus()&&Settings.canDrawOverlays(app))
                    picker.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
                try{picker.show();picker.getListView().setFilterTouchesWhenObscured(true);}
                catch(RuntimeException e){note("Choose the full saved name in Agy.");}
            });
        });
    }
    private void open(String number,String body){
        if(!unlocked())return;
        Uri.Builder url=Uri.parse("https://wa.me/"+number.substring(1)).buildUpon();
        if(!body.isEmpty())url.appendQueryParameter("text",body);
        try{app.startActivity(new Intent(Intent.ACTION_VIEW,url.build()).setPackage("com.whatsapp")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(RuntimeException e){note("WhatsApp could not open the chat. Check that WhatsApp is installed.");}
    }
}

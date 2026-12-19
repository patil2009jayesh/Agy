package com.rkjstudio.antigravitymobile;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import java.lang.ref.WeakReference;

/** Visible process notice, explicitly started from the UI. Never starts a job itself. */
public final class RuntimeNotice extends Service {
    private static final String CHANNEL="local_early_preview";
    private static final String STOP="com.rkjstudio.antigravitymobile.STOP";
    private static WeakReference<MainActivity> owner=new WeakReference<>(null);
    static void bind(MainActivity a){owner=new WeakReference<>(a);}
    static void clear(MainActivity a){if(owner.get()==a)owner.clear();}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i!=null&&STOP.equals(i.getAction())){
            MainActivity a=owner.get();if(a!=null)a.stopFromNotice();
            stopSelf();return START_NOT_STICKY;
        }
        NotificationManager n=getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel(CHANNEL,"On-device Antigravity session",NotificationManager.IMPORTANCE_LOW));
        int p=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open=PendingIntent.getActivity(this,21,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),p);
        PendingIntent stop=PendingIntent.getService(this,22,new Intent(this,RuntimeNotice.class).setAction(STOP),p);
        Notification show=new Notification.Builder(this,CHANNEL)
            .setContentTitle("Antigravity Mobile").setContentText("On-device engine is running")
            .setSmallIcon(android.R.drawable.stat_notify_sync).setContentIntent(open).setOngoing(true)
            .addAction(new Notification.Action.Builder(null,"Stop",stop).build()).build();
        if(Build.VERSION.SDK_INT>=29)startForeground(55,show,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(55,show);
        if(owner.get()==null)stopSelf();
        return START_NOT_STICKY;
    }
    @Override public void onTimeout(int id,int type){
        MainActivity a=owner.get();if(a!=null)a.stopFromNotice();stopSelf();
    }
}

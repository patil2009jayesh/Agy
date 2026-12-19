package com.rkjstudio.antigravitymobile;

import android.content.*;
import android.os.*;
import android.widget.TextView;
import rikka.shizuku.Shizuku;

final class DebugPanel implements ServiceConnection {
    private final TextView status;
    private final Shizuku.UserServiceArgs args;
    private boolean bound;
    private final Runnable timeout=()->{if(bound)finish("Shizuku timed out");};
    DebugPanel(TextView view){
        status=view;
        args=new Shizuku.UserServiceArgs(new ComponentName(view.getContext(),DisplayDiagnostics.class))
            .daemon(false).processNameSuffix("display").version(9);
    }
    void check(){
        if(bound)return;
        try{
            if(!Shizuku.pingBinder()){status.setText("Start Shizuku in ADB mode first.");return;}
            if(Shizuku.checkSelfPermission()!=0){
                Shizuku.requestPermission(98);
                status.setText("After granting permission, tap Check again.");return;
            }
            if(Shizuku.getUid()!=2000){status.setText("Only non-root ADB mode is supported.");return;}
            bound=true;status.setText("Reading display settings…");
            status.postDelayed(timeout,12000);
            Shizuku.bindUserService(args,this);
        }catch(Exception e){finish("Shizuku permission or service unavailable");}
    }
    private void finish(String text){status.setText(text);close();}
    void close(){
        status.removeCallbacks(timeout);
        if(bound){bound=false;try{Shizuku.unbindUserService(args,this,true);}catch(Exception ignored){}}
    }
    public void onServiceDisconnected(ComponentName name){if(bound)finish("Shizuku disconnected");}
    public void onServiceConnected(ComponentName name,IBinder binder){
        if(!bound)return;
        new Thread(()->{
            Parcel in=Parcel.obtain(),out=Parcel.obtain();
            try{
                in.writeInterfaceToken(DisplayDiagnostics.ID);
                binder.transact(IBinder.FIRST_CALL_TRANSACTION,in,out,0);out.readException();
                String text=out.readString();status.post(()->{if(bound)finish(text);});
            }catch(Exception e){status.post(()->{if(bound)finish("Display query failed");});}
            finally{in.recycle();out.recycle();}
        }).start();
    }
}

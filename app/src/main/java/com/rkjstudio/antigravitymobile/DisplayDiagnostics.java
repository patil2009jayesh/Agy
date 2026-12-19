package com.rkjstudio.antigravitymobile;

import android.os.*;
import java.io.*;
import java.util.concurrent.TimeUnit;

// Non-daemon Shizuku UserService. No caller-controlled command or arguments.
public final class DisplayDiagnostics extends Binder {
    static final String ID="com.rkjstudio.display";
    public DisplayDiagnostics(){}
    @Override protected boolean onTransact(int code, Parcel in, Parcel out,int flags)throws RemoteException{
        if(code==16777114){System.exit(0);return true;}
        if(code!=FIRST_CALL_TRANSACTION)return super.onTransact(code,in,out,flags);
        in.enforceInterface(ID);
        out.writeNoException();
        out.writeString(android.os.Process.myUid()==2000 ? report("size")+"\n"+report("density") : "ADB mode required");
        return true;
    }
    private String report(String property){
        try{
            java.lang.Process p=new ProcessBuilder("/system/bin/wm",property).redirectErrorStream(true).start();
            if(!p.waitFor(4,TimeUnit.SECONDS)){p.destroy();return "Timeout";}
            try(InputStream in=p.getInputStream()){
                byte[] b=new byte[1024];int n=in.read(b);
                if(n>0)return new String(b,0,n,java.nio.charset.StandardCharsets.UTF_8).trim();
            }
        }catch(Exception ignored){}
        return "Display diagnostic unavailable";
    }
}

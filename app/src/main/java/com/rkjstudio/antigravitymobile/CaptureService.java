package com.rkjstudio.antigravitymobile;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.util.DisplayMetrics;
import java.io.*;
import java.nio.ByteBuffer;

/** One projection grant per capture. Output goes only to the chosen document. */
public final class CaptureService extends Service {
    static volatile boolean running;
    private final Handler main=new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaRecorder recorder;
    private ImageReader reader;
    private ParcelFileDescriptor descriptor;
    private boolean videoStarted,done;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null||"stop".equals(i.getAction())){finish(true);return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        boolean movie=i.getBooleanExtra("movie",false);
        running=true;
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("capture","Screen capture",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent stop=PendingIntent.getService(this,90,new Intent(this,CaptureService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        startForeground(90,new Notification.Builder(this,"capture").setContentTitle(movie?"Agy • Recording screen":"Agy • Screenshot")
            .setContentText(movie?"Stops after 30 seconds • No audio":"Saving one frame")
            .setSmallIcon(android.R.drawable.ic_menu_camera).setOngoing(true)
            .addAction(new Notification.Action.Builder(null,"Stop",stop).build()).build());
        try{
            Intent grant=i.getParcelableExtra("grant");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,grant);
            projection.registerCallback(new MediaProjection.Callback(){
                @Override public void onStop(){finish(true);}
            },main);
            DisplayMetrics m=new DisplayMetrics();
            getSystemService(android.view.WindowManager.class).getDefaultDisplay().getRealMetrics(m);
            float scale=Math.min(1f,1280f/Math.max(m.widthPixels,m.heightPixels));
            int w=(int)(m.widthPixels*scale)/16*16,h=(int)(m.heightPixels*scale)/16*16;
            Uri uri=i.getData();
            android.view.Surface surface;
            if(movie){
                descriptor=getContentResolver().openFileDescriptor(uri,"rw");
                recorder=new MediaRecorder();
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                recorder.setVideoSize(w,h);recorder.setVideoFrameRate(30);
                recorder.setVideoEncodingBitRate(4000000);
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
                recorder.setOutputFile(descriptor.getFileDescriptor());
                recorder.prepare();surface=recorder.getSurface();
            }else{
                reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
                reader.setOnImageAvailableListener(r->{
                    if(done)return;
                    try(Image img=r.acquireLatestImage()){
                        if(img==null)return;
                        r.setOnImageAvailableListener(null,null);
                        Image.Plane plane=img.getPlanes()[0];
                        int stride=plane.getRowStride();
                        ByteBuffer src=plane.getBuffer(),dst=ByteBuffer.allocateDirect(w*h*4);
                        for(int row=0;row<h;row++){
                            src.limit(row*stride+w*4);src.position(row*stride);dst.put(src);
                        }
                        dst.rewind();
                        Bitmap bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                        bmp.copyPixelsFromBuffer(dst);
                        new Thread(()->{
                            try(OutputStream out=getContentResolver().openOutputStream(uri)){
                                if(!bmp.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
                                main.post(()->finish(true));
                            }catch(Exception e){main.post(()->finish(false));}
                            finally{bmp.recycle();}
                        }).start();
                    }catch(Exception e){finish(false);}
                },main);
                surface=reader.getSurface();
            }
            display=projection.createVirtualDisplay("Agy",w,h,m.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,surface,null,main);
            if(display==null)throw new IOException();
            if(movie){recorder.start();videoStarted=true;}
            main.postDelayed(()->finish(movie),movie?30000:10000);
        }catch(Exception e){finish(false);}
        return START_NOT_STICKY;
    }
    private void finish(boolean success){
        if(done)return;
        done=true;main.removeCallbacksAndMessages(null);
        if(videoStarted)try{recorder.stop();}catch(RuntimeException e){success=false;}
        if(display!=null)display.release();
        if(recorder!=null)recorder.release();
        if(reader!=null)reader.close();
        if(projection!=null)projection.stop();
        if(descriptor!=null)try{descriptor.close();}catch(IOException ignored){}
        running=false;
        android.widget.Toast.makeText(this,success?"Capture finished":"Capture failed",1).show();
        stopForeground(true);stopSelf();
    }
    @Override public void onDestroy(){finish(false);super.onDestroy();}
}

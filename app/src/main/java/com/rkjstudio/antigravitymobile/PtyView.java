package com.rkjstudio.antigravitymobile;

import android.content.Context;
import android.graphics.Color;
import android.util.Base64;
import android.webkit.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** Local-only renderer. Output is binary data, never executable HTML. */
final class PtyView extends WebView {
    private static final String BASE="https://appassets.androidplatform.net/terminal/";
    private final ExecutorService writer=Executors.newSingleThreadExecutor();
    private final Semaphore slots=new Semaphore(12);
    private final Runnable onReady;
    private volatile int current=-1;
    private volatile Process process;
    private volatile int cols=60, rows=24;
    private volatile boolean ready,disposed;

    PtyView(Context context,Runnable callback){
        super(context);
        onReady=callback;
        setBackgroundColor(Color.rgb(8,16,23));
        setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings s=getSettings();
        s.setAllowContentAccess(false);
        s.setAllowFileAccess(false);
        s.setBlockNetworkLoads(true);
        s.setJavaScriptEnabled(true);
        s.setTextZoom(100);
        setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
                String url=request.getUrl().toString();
                if(url.startsWith(BASE)){
                    String file=url.substring(BASE.length());
                    if(file.matches("index[.]html|(?:terminal|xterm)[.](?:js|css)|addon-fit[.]js")){
                        String type=file.endsWith(".js")?"application/javascript":file.endsWith(".css")?"text/css":"text/html";
                        try{return new WebResourceResponse(type,"UTF-8",context.getAssets().open("terminal/"+file));}
                        catch(IOException ignored){}
                    }
                }
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
        });
        addJavascriptInterface(new Keys(),"AndroidTerminal");
        loadUrl(BASE+"index.html");
    }

    final class Keys {
        @JavascriptInterface public void size(int columns,int lines){
            if(disposed||columns<2||columns>1000||lines<2||lines>1000)return;
            cols=columns;rows=lines;
            if(!ready){ready=true;post(()->{if(!disposed)onReady.run();});}
            send(current,null,columns,lines);
        }
        @JavascriptInterface public void input(int id,String value){
            if(value!=null&&!value.isEmpty()&&value.length()<=250000)
                send(id,value.getBytes(StandardCharsets.UTF_8),0,0);
        }
    }
    private void send(int id,byte[] bytes,int columns,int lines){
        Process p=process;
        if(disposed||id<0||current!=id||p==null)return;
        try{writer.execute(()->{
            if(process!=p||current!=id)return;
            try{
                DataOutputStream out=new DataOutputStream(p.getOutputStream());
                if(bytes==null){out.writeInt(0);out.writeShort(columns);out.writeShort(lines);}
                else{out.writeInt(bytes.length);out.write(bytes);}
                out.flush();
            }catch(IOException ignored){/* Child exited. */}
        });}catch(RejectedExecutionException ignored){}
    }

    boolean loaded(){return ready;}
    int columns(){return cols;}
    int lines(){return rows;}
    void begin(int id,Process p){
        process=p;current=id;
        evaluateJavascript("window.startSession("+id+")",null);
        send(id,null,cols,rows);
    }
    // Called on a worker. Bound the number of outstanding WebView calls.
    void pump(int id,Process p)throws IOException,InterruptedException{
        byte[] block=new byte[16384];
        try(InputStream in=p.getInputStream()){
            int n;
            while(!disposed&&(n=in.read(block))!=-1){
                String encoded=Base64.encodeToString(block,0,n,Base64.NO_WRAP);
                while(!slots.tryAcquire(500,TimeUnit.MILLISECONDS)){
                    if(disposed||!p.isAlive()&&id!=current)return;
                }
                post(()->{
                    if(disposed||id!=current){slots.release();return;}
                    evaluateJavascript("window.receive("+id+",'"+encoded+"')",v->slots.release());
                });
            }
        }
    }
    void end(){
        int id=current;current=-1;process=null;
        if(id>=0&&!disposed)evaluateJavascript("window.endSession("+id+")",null);
    }
    void dispose(){
        disposed=true;writer.shutdownNow();
        removeJavascriptInterface("AndroidTerminal");
        destroy();
    }
}

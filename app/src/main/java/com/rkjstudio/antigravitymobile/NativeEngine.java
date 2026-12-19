package com.rkjstudio.antigravitymobile;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;

/** Install only Google's own fixed Android release, into this app's private directory. */
final class NativeEngine {
    static final String VERSION="1.6.1";
    static final long SIZE=281516496L;
    static final String URL="https://storage.googleapis.com/antigravity-public/antigravity-cli/1.6.1-5833254750781440/android-arm/cli_android_arm64.tar.gz";
    static final String ARCHIVE_HASH="316fe3b2fea6c62c124439e29a1d789f4614c8aeedbb69b2ef06c007cc0ef3ba3bef9e29ffd39cdf8758426709bad707f70fcdd567a19f2d821be4760843d869";
    static final String ENGINE_HASH="4c28d2e559f92ef380ff5de411cfda87e7538dc3ad554a7f6c3f4f280f25f11a078bd84e5a8ae9527b03e3ee2a910964127e3952234058cb3b5dd9e7a10a1e1f";
    private static final long MAX_ARCHIVE=110L*1024*1024;
    private final File root,bin,home,workspace,engine;
    interface Status { void set(String message); }
    private final boolean bundled;
    NativeEngine(File dir,File packageBinary) throws IOException {
        bundled=packageBinary!=null && packageBinary.isFile();
        root=new File(dir,"native-engine");bin=new File(root,"bin");
        home=new File(root,"home");workspace=new File(root,"workspace");
        engine=bundled?packageBinary:new File(bin,"agy");
        for(File d:new File[]{root,bin,home,workspace,new File(root,"tmp")})
            if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Cannot create app-private folders.");
    }
    boolean bundled(){return bundled;}
    boolean installed(){return engine.isFile()&&engine.length()==SIZE&&engine.canExecute();}

    synchronized void install(Status status) throws Exception {
        if(bundled)throw new IOException("Update the APK to replace the packaged runtime.");
        if(root.getUsableSpace()<460_000_000L)throw new IOException("Free at least 500 MB for the Android engine and download.");
        File archive=File.createTempFile("engine-",".download",root);
        File payload=File.createTempFile("agy-",".extract",bin);
        HttpsURLConnection c=null;
        try {
            c=(HttpsURLConnection)new URL(URL).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(16000);c.setReadTimeout(45000);
            if(c.getResponseCode()!=200)throw new IOException("The official engine download did not return HTTP 200.");
            try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(archive))){
                copy(in,out,MAX_ARCHIVE, status);
            }
            status.set("Verifying Google's release…");
            assertHash(archive,ARCHIVE_HASH);
            status.set("Installing the verified engine in app storage…");
            unpack(archive,payload);
            assertHash(payload,ENGINE_HASH);
            if(!payload.setReadable(true,true)||!payload.setExecutable(true,true)||!payload.setWritable(false,false))
                throw new IOException("Android did not permit preparing the executable.");
            Files.move(payload.toPath(),engine.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            status.set("Engine ready · "+VERSION);
        } finally {
            if(c!=null)c.disconnect();
            archive.delete();payload.delete();
        }
    }

    static void assertHash(File f,String expected) throws Exception {
        MessageDigest d=MessageDigest.getInstance("SHA-512");
        try(InputStream in=new BufferedInputStream(new FileInputStream(f))){
            byte[] block=new byte[65536];int n;
            while((n=in.read(block))>=0)d.update(block,0,n);
        }
        byte[] target=new byte[64];
        for(int i=0;i<target.length;i++)target[i]=(byte)Integer.parseInt(expected.substring(i*2,i*2+2),16);
        if(!MessageDigest.isEqual(d.digest(),target))throw new IOException("Engine checksum did not match. Nothing unverified was started.");
    }

    static void unpack(File archive,File dest) throws IOException {
        try(InputStream gz=new GZIPInputStream(new BufferedInputStream(new FileInputStream(archive)));
            OutputStream out=new BufferedOutputStream(new FileOutputStream(dest))){
            byte[] h=new byte[512];readFully(gz,h,0,h.length);
            String name=field(h,0,100);
            String size=field(h,124,12).trim();
            if(!"antigravity".equals(name)||(h[156]!=0&&h[156]!='0')||!size.matches("[0-7]{1,11}")
               ||Long.parseLong(size,8)!=SIZE)
                throw new IOException("Unexpected content in the official Android release archive.");
            byte[] block=new byte[65536];
            long left=SIZE;
            while(left>0){int n=(int)Math.min(left,block.length);readFully(gz,block,0,n);out.write(block,0,n);left-=n;}
        }
    }
    private static String field(byte[] b,int i,int length){
        int end=i;
        while(end<i+length&&b[end]!=0)end++;
        return new String(b,i,end-i,StandardCharsets.US_ASCII);
    }
    private static void readFully(InputStream in,byte[] b,int off,int n) throws IOException {
        while(n>0){int r=in.read(b,off,n);if(r<0)throw new EOFException("The engine download ended early.");off+=r;n-=r;}
    }
    private static void copy(InputStream in,OutputStream out,long max,Status status) throws IOException {
        byte[] b=new byte[65536];long total=0,announced=0;int n;
        while((n=in.read(b))>=0){
            total+=n;
            if(total>max)throw new IOException("The engine download is larger than expected.");
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            out.write(b,0,n);
            if(total>=announced+4_194_304L){announced=total;status.set("Downloading official runtime · "+(total/1048576)+" MB");}
        }
    }

    String workspace() { return workspace.getAbsolutePath(); }

    Process open(boolean login) throws Exception {
        if(!installed())throw new IOException("Install the Android engine first.");
        assertHash(engine,ENGINE_HASH);
        ProcessBuilder b=new ProcessBuilder(engine.getAbsolutePath(),"acp",login?"--login":"--sandbox");
        env(b);
        b.redirectErrorStream(login);
        return b.start();
    }

    Process shell() throws IOException {
        // This manual, non-PTY console is not advertised or reachable as an ACP tool.
        ProcessBuilder b=new ProcessBuilder("/system/bin/sh");
        env(b);
        b.redirectErrorStream(true);
        return b.start();
    }
    private void env(ProcessBuilder b) {
        b.directory(workspace);
        Map<String,String> e=b.environment();
        e.remove("LD_PRELOAD"); e.remove("LD_LIBRARY_PATH"); e.remove("GEMINI_API_KEY");
        e.put("HOME",home.getAbsolutePath());e.put("XDG_CONFIG_HOME",new File(home,".config").getAbsolutePath());
        e.put("XDG_CACHE_HOME",new File(home,".cache").getAbsolutePath());
        e.put("TMPDIR",new File(root,"tmp").getAbsolutePath());
        e.put("SHELL","/system/bin/sh");e.put("PATH",bin.getAbsolutePath()+":/system/bin");
        e.put("TERM","dumb");
    }
}

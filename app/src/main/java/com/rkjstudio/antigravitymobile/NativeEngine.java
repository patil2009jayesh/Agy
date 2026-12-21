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
    private final File root,bin,home,workspace,engine,helper;
    private volatile File focused;
    AndroidCommands commands;
    WorkLinks links;
    boolean nativeTools(){return toolsReady;}
    private volatile boolean toolsReady;
    interface Status { void set(String message); }
    private final boolean bundled;
    NativeEngine(File dir,File packageBinary) throws IOException {
        helper=packageBinary==null?null:new File(packageBinary.getParentFile(),"libdevicemcp.so");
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

    File defaultRoot(){return workspace;}
    File currentRoot(){File f=focused;return f==null?workspace:f;}
    File commandRoot()throws IOException{
        if(links!=null && links.target()==StorageTarget.PHONE){
            if(focused())throw new IOException("Storage mode changed. Restart the session.");
            return links.phoneRoot();
        }
        return currentRoot();
    }
    boolean focused(){return focused!=null;}
    void focus(File dir){focused=dir;}
    String workspace() { return currentRoot().getAbsolutePath(); }

    // agy invokes "bash -c" by name even when SHELL is set. Provide the system
    // shell for basic commands, without changing the agent's sandbox settings.
    static void prepareShell(Path bin,Path systemShell)throws IOException{
        Path alias=bin.resolve("bash");
        if(!Files.exists(alias,LinkOption.NOFOLLOW_LINKS))Files.createSymbolicLink(alias,systemShell);
        if(!Files.isSymbolicLink(alias)||!Files.readSymbolicLink(alias).equals(systemShell)||!Files.isExecutable(alias))
            throw new IOException("Unexpected shell alias");
    }

    String checkWorkspace(){
        String files="unavailable",shell="unavailable";
        try{
            Path probe=Files.createTempFile(commandRoot().toPath(),".agy-check-",".tmp");
            try{
                Files.write(probe,new byte[]{42});
                if(Arrays.equals(Files.readAllBytes(probe),new byte[]{42}))files="read/write OK";
            }finally{Files.deleteIfExists(probe);}
        }catch(IOException e){files="check failed";}
        try{
            prepareShell(bin.toPath(),Paths.get("/system/bin/sh"));
            ProcessBuilder check=new ProcessBuilder(new File(bin,"bash").getAbsolutePath(),"-c","pwd >/dev/null && ls -a . >/dev/null");
            env(check);
            if(toolsReady)check.command().set(0,commands.bash());
            Process proc=check.start();
            if(proc.waitFor(3,java.util.concurrent.TimeUnit.SECONDS)&&proc.exitValue()==0)shell=toolsReady?"Bash • Git • gh":"Android sh OK";
            else proc.destroy();
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(IOException|RuntimeException ignored){}
        return (links==null?currentRoot().getName():links.label())+" • "+files+" • "+shell;
    }

    static void alias(Path bin,String command,Path executable)throws IOException{
        Path link=bin.resolve(command);
        if(Files.isSymbolicLink(link)){
            if(Files.readSymbolicLink(link).equals(executable))return;
            Files.delete(link);
        }
        Files.createSymbolicLink(link,executable);
    }
    private synchronized void workCommands(ProcessBuilder pb,boolean enabled)throws IOException{
        if(!enabled||helper==null||!helper.canExecute())return;
        if(!toolsReady)for(String command:new String[]{"gh","project"})alias(bin.toPath(),command,helper.toPath());
        pb.environment().put("AGY_WORKSPACE_KEY",ToolBridgeService.getWorkspaceKey());
        if(links!=null&&links.linked())pb.environment().put("AGY_LINKED_REPO","1");
    }

    Process open(boolean login,boolean withTools) throws Exception {
        if(!installed())throw new IOException("Install the Android engine first.");
        assertHash(engine,ENGINE_HASH);
        ProcessBuilder b=new ProcessBuilder(engine.getAbsolutePath(),"acp",login?"--login":"--sandbox");
        env(b,login);
        workCommands(b,withTools&&!login);
        b.redirectErrorStream(login);
        return b.start();
    }

    Process interactive(File relay,boolean cli,int cols,int rows,boolean withTools)throws Exception{
        if(!relay.canExecute())throw new IOException("ARM64 terminal helper unavailable.");
        if(cli&&!installed())throw new IOException("Install the engine first.");
        if(installed())assertHash(engine,ENGINE_HASH);
        ProcessBuilder b=new ProcessBuilder(relay.getAbsolutePath(),Integer.toString(cols),
            Integer.toString(rows),cli?engine.getAbsolutePath():"/system/bin/sh",cli?"--sandbox":"-i");
        env(b);
        workCommands(b,withTools);
        if(!cli&&toolsReady){
            b.command().set(3,commands.bash());
            b.command().add(4,"--norc");
            b.command().add(4,"--noprofile");
            b.environment().put("PS1","\\[\\e[36m\\]\\W\\[\\e[0m\\] $ ");
        }
        Map<String,String> vars=b.environment();
        vars.put("TERM","xterm-256color");
        vars.put("COLORTERM","truecolor");
        vars.put("LANG","en_US.UTF-8");
        if(cli){
            try{prepareShell(bin.toPath(),Paths.get("/system/bin/sh"));}
            catch(IOException ignored){/* Basic CLI conversation still works without bash. */}
        }else if(bundled){
            // Keep 'agy' available by name even when Android changes nativeLibraryDir on update.
            Path tools=Files.createDirectories(root.toPath().resolve("terminal-bin"));
            Path alias=tools.resolve("agy");
            if(Files.isSymbolicLink(alias))Files.delete(alias);
            Files.createSymbolicLink(alias,engine.toPath());
            vars.put("PATH",tools+":"+vars.get("PATH"));
        }
        b.redirectErrorStream(true);
        return b.start();
    }

    private void env(ProcessBuilder b) throws IOException {env(b,false);}
    private void env(ProcessBuilder b,boolean login) throws IOException {
        File dir=currentRoot();
        if(!dir.isDirectory()||!dir.getCanonicalFile().toPath().startsWith(workspace.getCanonicalFile().toPath())||Files.isSymbolicLink(dir.toPath()))
            throw new IOException("Project folder unavailable. Reopen it from Files.");
        if(links!=null&&focused()&&!links.disk().dir.equals(dir.toPath()))
            throw new IOException("Project changed. Reopen the session.");
        if(!login)dir=commandRoot();
        b.directory(dir);
        Map<String,String> e=b.environment();
        e.remove("LD_PRELOAD"); e.remove("LD_LIBRARY_PATH"); e.remove("GEMINI_API_KEY");
        e.put("PWD",dir.getAbsolutePath());
        e.put("HOME",home.getAbsolutePath());e.put("XDG_CONFIG_HOME",new File(home,".config").getAbsolutePath());
        e.put("XDG_CACHE_HOME",new File(home,".cache").getAbsolutePath());
        e.put("TMPDIR",new File(root,"tmp").getAbsolutePath());
        e.put("SHELL","/system/bin/sh");e.put("PATH",bin.getAbsolutePath()+":/system/bin");
        e.put("TERM","dumb");
        if(commands!=null){
            try{commands.configure(b);toolsReady=true;}
            catch(IOException ex){toolsReady=false;}
        }
        e.put("AGY_PROJECT_ROOT",dir.getAbsolutePath());
        if(links!=null){
            e.put("AGY_STORAGE_MODE",links.target().name());
            if(links.target()==StorageTarget.PHONE&&links.phoneGranted())e.put("AGY_PHONE_ROOT",links.primary());
        }
        if(focused())e.put("GIT_CEILING_DIRECTORIES",dir.getParent());
    }
}

package com.rkjstudio.antigravitymobile;

import android.content.res.AssetManager;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Install command names only. Android extracts all executable code from the signed APK. */
final class AndroidCommands {
    private final Path lib,bin,config,loader;
    private final AssetManager assets;
    private boolean installed;
    AndroidCommands(File dir,File files,AssetManager assets){
        this.assets=assets;
        lib=dir.toPath();config=files.toPath().resolve("native-engine/tools");
        bin=config.resolve("bin");loader=config.resolve("lib");
    }
    private void copy(String asset,String name)throws IOException{
        Path target=config.resolve(name);
        Files.createDirectories(target.getParent());
        try(InputStream in=assets.open("commands/"+asset)){
            Files.copy(in,target,StandardCopyOption.REPLACE_EXISTING);
        }
    }
    private synchronized void prepare()throws IOException{
        if(installed)return;
        Files.createDirectories(bin);Files.createDirectories(loader);
        Files.createDirectories(config.resolve("templates"));
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(assets.open("commands/map.txt"),"UTF-8"))){
            String row;
            while((row=reader.readLine())!=null){
                String[] pair=row.split(" ");
                Path source=lib.resolve(pair[2]);
                if(!Files.isRegularFile(source))throw new IOException("Missing native command dependency: "+pair[1]);
                NativeEngine.alias(pair[0].equals("bin")?bin:loader,pair[1],source);
            }
        }
        for(String protocol:new String[]{"https","ftp","ftps"})
            NativeEngine.alias(bin,"git-remote-"+protocol,bin.resolve("git-remote-http"));
        for(String command:new String[]{"gh","gh-linked","project"})
            NativeEngine.alias(bin,command,lib.resolve("libdevicemcp.so"));
        Path fallback=Files.createDirectories(config.resolve("applets"));
        String commands="ar ash awk base32 bc bunzip2 bzcat bzip2 cal cmp comm cpio cut dc diff dos2unix ed expand "+
            "factor fold grep gzip hd hexdump install lzcat lzma md5sum mktemp more nl nproc od patch paste realpath rev "+
            "sed seq sha1sum sha256sum sha512sum shuf sort split strings sum tac tar tee timeout tr truncate tsort uniq "+
            "unix2dos unxz vi wc wget which xargs xxd xz xzcat yes zcat";
        for(String command:commands.split(" "))NativeEngine.alias(fallback,command,bin.resolve("busybox"));
        copy("cert.pem","cert.pem");
        copy("xterm-256color","terminfo/x/xterm-256color");
        copy("NOTICES.txt","NOTICES.txt");
        installed=true;
    }
    String bash(){return bin.resolve("bash").toString();}
    void configure(ProcessBuilder pb)throws IOException{
        prepare();
        Map<String,String> env=pb.environment();
        env.put("LD_LIBRARY_PATH",loader.toString());
        env.put("PATH",bin+":"+env.get("PATH")+":"+config.resolve("applets"));
        env.put("SHELL",bash());
        env.put("TERMINFO",config.resolve("terminfo").toString());
        env.put("GIT_EXEC_PATH",bin.toString());
        env.put("GIT_CONFIG_NOSYSTEM","1");
        env.put("GIT_ATTR_NOSYSTEM","1");
        env.put("GIT_TEMPLATE_DIR",config.resolve("templates").toString());
        env.put("GIT_PAGER","cat");
        env.put("GH_PAGER","cat");
        env.put("GH_NO_UPDATE_NOTIFIER","1");
        env.put("GH_CONFIG_DIR",env.get("HOME")+"/.config/gh");
        env.put("AGY_GH_CLI",bin.resolve("gh-full").toString());
        env.put("AGY_TOOL_HOME",config.toString());
        for(String key:new String[]{"GIT_SSL_CAINFO","CURL_CA_BUNDLE","SSL_CERT_FILE"})
            env.put(key,config.resolve("cert.pem").toString());
    }
}

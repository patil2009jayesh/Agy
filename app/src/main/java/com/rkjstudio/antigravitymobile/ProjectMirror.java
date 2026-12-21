package com.rkjstudio.antigravitymobile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.JSONObject;
import static com.rkjstudio.antigravitymobile.ProjectFiles.Entry;

/** Source working copies. Never delete phone files, follow links, or silently overwrite a newer revision. */
final class ProjectMirror {
    private static final int MAX_FILES=1500, MAX_BYTES=32*1024*1024;
    final DiskProject local;
    final ProjectFiles.Tree phone;
    final JSONObject state;
    final Path journal;
    int skipped,entries;
    long bytes;
    private static final Set<String> EXCLUDE=new HashSet<>(Arrays.asList(".git",".gradle","node_modules",".venv","__pycache__",".idea","build","dist",".ssh"));
    static boolean excluded(String name){
        String lower=name.toLowerCase(Locale.ROOT);
        return EXCLUDE.contains(lower)||lower.equals(".env")||lower.startsWith(".env.")||lower.startsWith(".agy-save-")||
            lower.matches(".*[.](p12|jks|pem|key|apk|keystore|aab)");
    }
    ProjectMirror(DiskProject disk,ProjectFiles.Tree phone,Path journal)throws Exception{
        this.local=disk;this.phone=phone;this.journal=journal;
        state=Files.exists(journal)?new JSONObject(new String(Files.readAllBytes(journal),StandardCharsets.UTF_8)):new JSONObject();
    }
    private void save()throws IOException{
        Files.createDirectories(journal.getParent());
        Path tmp=Files.createTempFile(journal.getParent(),"revisions-", ".json");
        try{
            Files.write(tmp,state.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(tmp,journal,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
    void open()throws Exception{
        if(!local.list("").isEmpty()||Files.exists(journal))throw new IOException("Choose a new working directory.");
        transfer(phone.root(),local.root(),"");
        save();
    }
    private boolean skip(String name,String path)throws IOException{
        if(++entries>MAX_FILES)throw new IOException("Select a smaller subfolder (1,500 entries max).");
        try{if(!excluded(name)&&ProjectFiles.parts(name).length==1&&ProjectFiles.parts(path).length>0)return false;}
        catch(IOException ignored){}
        skipped++;return true;
    }
    private void budget(int length)throws IOException{
        bytes+=length;
        if(bytes>MAX_BYTES)throw new IOException("Select a smaller project (32 MiB max).");
    }
    private void transfer(Entry src,Entry dst,String prefix)throws Exception{
        for(Entry child:phone.children(src)){
            String path=prefix+child.name;
            if(skip(child.name,path))continue;
            if(child.directory){
                transfer(child,local.create(dst,child.name,true),path+"/");
                state.put(path+"/","directory");
            }else{
                byte[] data;
                try{data=phone.read(child);}
                catch(IOException e){skipped++;continue;}
                budget(data.length);
                Entry copy=local.create(dst,child.name,false);
                local.write(copy,data);
                state.put(path,ProjectFiles.digest(data));
            }
        }
    }
    Map<String,String> changes()throws Exception{
        skipped=entries=0;bytes=0;
        Map<String,String> plan=new LinkedHashMap<>();
        compare(local.root(),plan);
        return plan;
    }
    private void compare(Entry dir,Map<String,String> plan)throws Exception{
        List<Entry> children=local.children(dir);
        if(!dir.id.isEmpty()&&children.isEmpty()&&!state.has(dir.id+"/"))
            plan.put(dir.id+"/","directory");
        for(Entry file:children){
            if(skip(file.name,file.id))continue;
            if(file.directory){compare(file,plan);continue;}
            byte[] data;
            try{data=local.read(file);}
            catch(IOException e){skipped++;continue;}
            budget(data.length);
            String hash=ProjectFiles.digest(data);
            if(!hash.equals(state.optString(file.id)))plan.put(file.id,hash);
        }
    }
    String publish(Map<String,String> selected)throws Exception{
        int count=0;
        StringBuilder failures=new StringBuilder();
        for(Map.Entry<String,String> pair:selected.entrySet()){
            String path=pair.getKey();
            try{
                if(path.endsWith("/")&&"directory".equals(pair.getValue())){
                    String folder=path.substring(0,path.length()-1);
                    if(!local.list(folder).isEmpty())throw new IOException("Folder changed after review");
                    for(String part:ProjectFiles.parts(folder))if(excluded(part))throw new IOException("Excluded folder");
                    new ProjectFiles(phone).run("project_mkdir",new JSONObject().put("path",folder));
                    state.put(path,"directory");
                    count++;
                    continue;
                }
                byte[] data=local.read(path);
                String revision=ProjectFiles.digest(data);
                if(!revision.equals(pair.getValue()))throw new IOException("Local copy changed after review");
                put(path,data,revision);
                state.put(path,revision);
                count++;
            }catch(Exception ex){
                if(failures.length()<1200)failures.append("\n").append(path).append(" • ").append(ex instanceof IOException?ex.getMessage():"Provider unavailable");
            }
        }
        save();
        return "Saved "+count+" of "+selected.size()+" files"+failures;
    }
    private void put(String path,byte[] bytes,String revision)throws Exception{
        Entry here=phone.root();
        String[] names=ProjectFiles.parts(path);
        for(int i=0;i<names.length;i++){
            boolean dir=i+1<names.length;
            String name=names[i];
            if(excluded(name))throw new IOException("Excluded file");
            Entry hit=null;
            for(Entry child:phone.children(here))if(child.name.equals(name)){
                if(hit!=null)throw new IOException("Duplicate file names");
                hit=child;
            }
            if(hit==null){
                if(state.has(path))throw new IOException("Original was moved or deleted");
                hit=phone.create(here,name,dir);
                if(hit==null||!hit.name.equals(name))throw new IOException("Provider renamed the file");
            }else if(!dir&&!hit.directory){
                byte[] old=phone.read(hit);
                String hash=ProjectFiles.digest(old);
                if(hash.equals(revision))return;
                if(!hash.equals(state.optString(path)))throw new IOException("Conflict with phone copy");
                phone.backup(old,hash);
                if(!Arrays.equals(old,phone.read(hit)))throw new IOException("Phone copy changed");
            }
            if(hit.directory!=dir)throw new IOException("File/folder collision");
            here=hit;
        }
        phone.write(here,bytes);
        if(!Arrays.equals(phone.read(here),bytes))throw new IOException("Write verification failed");
    }
}

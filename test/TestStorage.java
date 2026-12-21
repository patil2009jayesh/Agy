package com.rkjstudio.antigravitymobile;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.json.JSONObject;
import static com.rkjstudio.antigravitymobile.StorageTarget.*;

public class TestStorage {
    static final String ROOT="/storage/emulated/0";
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void denied(StorageTarget mode,String parent,String path)throws Exception{
        try{mode.relative(parent,path,"Download/agy/projects",ROOT);throw new AssertionError("Allowed "+path+" in "+mode);}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        check(restore("","","")==WORKSPACE);
        check(restore("","","saved-tree")==LINKED);
        check(restore("","Demo","saved-tree")==PROJECT);
        check(restore("WORKSPACE","","saved-tree")==WORKSPACE);
        check(restore("PHONE","","saved-tree")==PHONE);
        check(restore("LINKED","","saved-tree")==LINKED);
        check(restore("LINKED","","")==WORKSPACE);
        for(String src:new String[]{"Download","Downloads","downloads","/sdcard/Download","/storage/emulated/0/Download","/storage/self/primary/Download"})
            check(PHONE.relative(src,"agy/projects/gta","",ROOT).equals("Download/agy/projects/gta"));
        check(PHONE.relative("","/sdcard/","",ROOT).isEmpty());
        check(PHONE.relative("documents","hello.txt","",ROOT).equals("Documents/hello.txt"));
        check(LINKED.relative("Downloads/agy/projects","gta","Download/agy/projects",ROOT).equals("gta"));
        check(LINKED.relative("","/sdcard/Download/agy/projects/gta","Download/agy",ROOT).equals("projects/gta"));
        for(String path:new String[]{"/sdcardx/file","/storage/emulated/1/Download","/data/user/0/secret","../other","/sdcard/../other","Download//gta","content://provider/file"})
            denied(PHONE,"",path);
        for(StorageTarget t:new StorageTarget[]{PROJECT,WORKSPACE,LINKED}){
            denied(t,"","/sdcard/Download/other/file");
            denied(t,"Downloads/agy/projects-old","gta");
        }
        var root=Files.createTempDirectory("shared");
        try{
            var phone=Files.createDirectories(root.resolve("phone"));
            var privateDir=Files.createDirectories(root.resolve("private"));
            var disk=new DiskProject(phone.toFile(),"",privateDir.resolve("backups").toFile());
            var shared=new ProjectFiles(disk);
            var cmd=QuickCommand.parse("create folder named gta in Downloads/agy/projects");
            String path=PHONE.relative(cmd.getBody(),cmd.getQuery(),"",ROOT);
            check(shared.run(cmd.getKind(),new JSONObject().put("path",path)).getBoolean("created"));
            check(!shared.run("project_mkdir",new JSONObject().put("path",path)).getBoolean("created"));
            check(Files.isDirectory(phone.resolve("Download/agy/projects/gta")));
            check(shared.list("Download/agy/projects").get(0).id.equals("Download/agy/projects/gta"));
            check(!Files.exists(privateDir.resolve("Download")));
            var save=new JSONObject().put("path",path+"/test.txt").put("content","demo");
            String version=shared.run("project_write",save).getString("revision");
            shared.run("project_write",save.put("content","saved").put("revision",version));
            check(new String(shared.read(path+"/test.txt")).equals("saved"));
            check(Files.exists(privateDir.resolve("backups/"+version+".txt")));
            var target=new JSONObject().put("path",path+"/notes.txt");
            String initial="demo\r\nTODO 👋\r\ndemo\r\n"+"x".repeat(24000);
            String rev=shared.run("project_write",target.put("content",initial)).getString("revision");
            var stat=shared.run("project_stat",target);
            check(stat.getInt("lines")==4&&stat.getString("revision").equals(rev));
            check(shared.run("project_stat",new JSONObject().put("path",path)).getInt("entries")==2);
            check(shared.run("project_grep",new JSONObject().put("path",path).put("query","todo")).getString("text").contains("notes.txt:2: TODO 👋"));
            target.put("revision",rev).put("content","Done");
            for(String invalid:List.of("demo","missing","")){
                try{shared.run("project_patch",target.put("match",invalid));throw new AssertionError();}
                catch(IOException expected){}
            }
            String changed=shared.run("project_patch",target.put("match","TODO")).getString("revision");
            try{shared.run("project_append",target);throw new AssertionError();}
            catch(IOException expected){}
            shared.run("project_append",target.put("revision",changed).put("content","\nEnd"));
            check(new String(shared.read(path+"/notes.txt")).equals(initial.replace("TODO","Done")+"\nEnd"));
            Files.writeString(phone.resolve(path+"/notes.txt"),"ghp_12345678901234567890");
            check(!shared.run("project_grep",target.put("query","ghp_")).getString("text").contains("123456"));
            Files.delete(phone.resolve(path+"/notes.txt"));
            var query=new JSONObject().put("path","Download").put("query","GTA");
            check(shared.run("project_find",query).getString("text").contains(path));
            var copyArgs=new JSONObject().put("path",path+"/test.txt").put("name","नई file.txt");
            shared.run("project_copy",copyArgs);
            check(new String(shared.read(path+"/नई file.txt")).equals("saved"));
            for(String name:List.of("नई file.txt","../escape","/outside","test.txt","nested/file",".git")){
                try{shared.run("project_rename",copyArgs.put("name",name));throw new AssertionError();}
                catch(IOException expected){}
            }
            var folder=new JSONObject().put("path",path);
            try{shared.run("project_rmdir",folder);throw new AssertionError();}
            catch(IOException expected){}
            Files.createDirectory(phone.resolve(path+"/empty"));
            folder.put("path",path+"/empty").put("name","old folder");
            shared.run("project_rename",folder);
            shared.run("project_rmdir",new JSONObject().put("path",path+"/old folder"));
            check(!Files.exists(phone.resolve(path+"/old folder")));
            Files.delete(phone.resolve(path+"/नई file.txt"));
            // Shell and the editor see the same live tree, even for operations without an MCP tool.
            Files.createDirectories(phone.resolve("Download/agy/project/gta"));
            var shell=new ProcessBuilder("/bin/bash","-ec",
                "cd Download/agy && mv project/gta 'project/old gta' && rmdir 'project/old gta' project && "+
                "if rmdir projects/gta 2>/dev/null; then exit 1; fi; mv projects/gta/test.txt 'projects/gta/new name.txt'")
                .directory(disk.dir.toFile()).inheritIO().start();
            check(shell.waitFor()==0);
            check(!Files.exists(phone.resolve("Download/agy/project")));
            check(new String(shared.read(path+"/new name.txt")).equals("saved"));
            Files.move(phone.resolve(path+"/new name.txt"),phone.resolve(path+"/test.txt"));
            Path copy=Files.createDirectory(root.resolve("copy"));
            var mirror=new ProjectMirror(new DiskProject(copy.toFile(),""),disk,root.resolve("journal/index.json"));
            mirror.open();
            check(mirror.changes().isEmpty());
            Files.createDirectories(copy.resolve("Demo/gta"));
            var plan=mirror.changes();
            check(plan.size()==1&&plan.containsKey("Demo/gta/"));
            check(mirror.publish(plan).startsWith("Saved 1 of 1")&&Files.isDirectory(phone.resolve("Demo/gta")));
            check(mirror.changes().isEmpty());
            Files.createDirectory(copy.resolve("Pending"));
            plan=mirror.changes();
            Files.writeString(copy.resolve("Pending/surprise.txt"),"changed");
            check(mirror.publish(plan).startsWith("Saved 0 of 1")&&!Files.exists(phone.resolve("Pending")));
            System.out.println("PASS: mode migration, primary-storage aliases, path boundaries, GTA creation, private backup and empty-folder sync");
        }finally{
            try(var files=Files.walk(root)){files.sorted(Comparator.reverseOrder()).forEach(f->f.toFile().delete());}
        }
    }
}

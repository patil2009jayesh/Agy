package com.rkjstudio.antigravitymobile;

import java.util.*;
import java.io.IOException;
import org.json.JSONObject;
import static com.rkjstudio.antigravitymobile.ProjectFiles.Entry;

public class TestProjectFiles {
    static final class Tree implements ProjectFiles.Tree {
        Map<String,List<Entry>> dirs=new HashMap<>();
        Map<String,byte[]> contents=new HashMap<>();
        int backups;
        Entry root=new Entry("project","root",true);
        public Entry root(){return root;}
        public List<Entry> children(Entry dir){return dirs.computeIfAbsent(dir.id,id->new ArrayList<>());}
        public Entry create(Entry dir,String name,boolean folder){
            Entry e=new Entry(name,dir.id+"/"+name,folder);children(dir).add(e);return e;
        }
        public byte[] read(Entry file){return contents.get(file.id);}
        public void write(Entry file,byte[] bytes){contents.put(file.id,bytes);}
        public void backup(byte[] content,String revision){backups++;}
    }
    static void reject(ProjectFiles files,String name,JSONObject args)throws Exception{
        try{files.run(name,args);throw new AssertionError("Accepted "+name+" "+args);}catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        if(!"project/GTA".equals(ProjectFiles.relative("Download/agy","Download/agy/project","GTA"))
            || ProjectFiles.relative("Download/a","Download/agy/project","GTA")!=null
            || ProjectFiles.relative("Music/project","Download/agy/project","GTA")!=null)throw new AssertionError();
        var tree=new Tree();
        var files=new ProjectFiles(tree);
        for(String path:new String[]{"","/sdcard","../test","a/../b","a/./b","a\\b","a//b","a\n","content://provider","foo/"})
            reject(files,"project_mkdir",new JSONObject().put("path",path));
        var dir=new JSONObject().put("path","GTA/assets");
        if(!files.run("project_mkdir",dir).getBoolean("created")||files.run("project_mkdir",dir).getBoolean("created"))throw new AssertionError();
        if(!"[dir] GTA".equals(files.run("project_list",new JSONObject()).getString("text")))throw new AssertionError();
        var file=new JSONObject().put("path","GTA/assets/file.txt");
        reject(files,"project_read",file);
        var first=files.run("project_write",file.put("content","हेलो 👋"));
        if(!"हेलो 👋".equals(files.run("project_read",file).getString("text")))throw new AssertionError();
        reject(files,"project_write",file.put("content","new"));
        reject(files,"project_write",file.put("revision","outdated"));
        files.run("project_write",file.put("revision",first.getString("revision")));
        if(tree.backups!=1||!"new".equals(files.run("project_read",file).getString("text")))throw new AssertionError();
        reject(files,"project_write",file);
        reject(files,"project_mkdir",file);
        String longText="a".repeat(15999)+"🎮hi";
        var page=ProjectFiles.page(longText,0);
        if(!ProjectFiles.page(longText,page.getInt("next_offset")).getString("text").equals("🎮hi"))throw new AssertionError();
        System.out.println("PASS: project paths, nested folders, Unicode pages, backup and stale writes");
    }
}

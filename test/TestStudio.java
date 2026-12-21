package com.rkjstudio.antigravitymobile;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.json.JSONObject;

public class TestStudio {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path temp=Files.createTempDirectory("project-mode");
        try{
            Path home=Files.createDirectories(temp.resolve("workspace"));
            Path chosen=Files.createDirectories(home.resolve("Demo"));
            Path original=Files.createDirectories(temp.resolve("phone"));
            Path monitor=temp.resolve("revisions/first.json");
            Files.writeString(original.resolve("main.kt"),"hello");
            Files.writeString(original.resolve("new.txt"),"old");
            Files.writeString(original.resolve(".env"),"excluded");
            Files.writeString(original.resolve("stay"),"keep");
            Files.createDirectories(original.resolve("src"));
            Files.writeString(original.resolve("src/game.txt"),"demo");
            var phone=new DiskProject(original.toFile(),"");
            var project=new DiskProject(home.toFile(),"Demo");
            var mirror=new ProjectMirror(project,phone,monitor);
            mirror.open();
            check(Files.readString(chosen.resolve("src/game.txt")).equals("demo"));
            check(!Files.exists(chosen.resolve(".env"))&&mirror.changes().isEmpty());
            var files=new ProjectFiles(project);
            var path=new JSONObject().put("path","main.kt");
            String rev=files.run("project_read",path).getString("revision");
            files.run("project_write",path.put("revision",rev).put("content","fun main() {}"));
            files.run("project_mkdir",new JSONObject().put("path","src/res"));
            files.run("project_write",new JSONObject().put("path","src/res/test").put("content","abc"));
            Files.writeString(chosen.resolve("new.txt"),"change");
            Files.writeString(original.resolve("new.txt"),"phone update");
            Files.delete(chosen.resolve("stay"));
            var pending=mirror.changes();
            check(pending.size()==3);
            Files.writeString(chosen.resolve("src/res/test"),"edited after review");
            String message=mirror.publish(pending);
            check(message.contains("1 of 3")&&message.contains("Conflict")&&message.contains("after review"));
            check(Files.readString(original.resolve("main.kt")).equals("fun main() {}"));
            check(Files.readString(original.resolve("new.txt")).equals("phone update"));
            check(Files.exists(original.resolve("stay")));
            var restored=new ProjectMirror(project,phone,monitor);
            var changed=restored.changes();
            check(changed.size()==2);
            changed.remove("new.txt");
            check(restored.publish(changed).contains("1 of 1"));
            check(Files.readString(original.resolve("src/res/test")).equals("edited after review"));
            Files.createSymbolicLink(chosen.resolve("outside"),original);
            var scope=new ProjectScope(chosen.toString());
            for(String name:new String[]{"../phone/main.kt",original.toString(),"outside/main.kt","~/private","content://another"}){
                check(!scope.permits(new JSONObject().put("rawInput",new JSONObject().put("file_path",name))));
                check(!scope.permits(new JSONObject().put("locations",new org.json.JSONArray().put(new JSONObject().put("path",name)))));
            }
            check(scope.permits(new JSONObject().put("rawInput",new JSONObject().put("path","src/game.txt"))));
            check(scope.permits(new JSONObject().put("rawInput",new JSONObject().put("path",chosen.resolve("new.txt").toString()))));
            for(String item:new String[]{"outside/main.kt","../main.kt","/tmp","src/../../other",".git/HEAD"}){
                try{project.read(item);throw new AssertionError("Accepted "+item);}catch(IOException expected){}
            }
            for(String item:new String[]{"../phone","Demo/outside","/tmp","Demo/../Demo"}){
                try{new DiskProject(home.toFile(),item);throw new AssertionError("Accepted "+item);}catch(IOException expected){}
            }
            check(!files.run("project_list",new JSONObject()).getString("text").contains("outside"));
            System.out.println("PASS: IDE working copy, scoped paths, hidden secrets, Unicode-safe saves, conflict detection, persistence and selective sync");
        }finally{
            try(var paths=Files.walk(temp)){paths.sorted(Comparator.reverseOrder()).forEach(f->f.toFile().delete());}
        }
    }
}

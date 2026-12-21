package com.rkjstudio.antigravitymobile;
import org.json.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicReference;

public class TestGitHubWorkspace {
    public static void main(String[] args)throws Exception{
        var branch=new AtomicReference<String>();
        var file=new JSONObject().put("path","src/a.txt").put("type","blob").put("mode","100644")
            .put("size",2).put("sha","a".repeat(40));
        var git=new GitHubWorkspace("name/project",(path,method,body)->{
            if(!path.startsWith("/repos/name/project/"))throw new AssertionError();
            if(method.equals("GET")){
                if(path.contains("/trees/"))return new JSONObject().put("tree",new JSONArray().put(file)
                    .put(new JSONObject(file.toString()).put("path","builds/test.apk"))
                    .put(new JSONObject(file.toString()).put("size",5000000).put("path","large.bin")));
                if(path.contains("/commits/"))return new JSONObject().put("sha","b".repeat(40));
                return new JSONObject().put("content","b2s=").put("size",2).put("type","file")
                    .put("encoding","base64").put("sha",file.getString("sha"));
            }
            if(method.equals("POST")){
                if(!path.endsWith("/git/refs")||!body.getString("ref").startsWith("refs/heads/mobile-"))throw new AssertionError();
                branch.set(body.getString("ref").substring(11));
            }else if(!method.equals("PUT")||!path.endsWith("/contents/src/a.txt")||
                !body.getString("branch").equals(branch.get())||!body.getString("content").equals("bmV3"))throw new AssertionError();
            return new JSONObject();
        });
        var dir=Files.createTempDirectory("snapshot");
        var copy=dir.resolve(git.checkout(dir));
        if(!Files.readString(copy.resolve("src/a.txt")).equals("ok"))throw new AssertionError();
        if(git.skipped!=2)throw new AssertionError();
        Files.delete(copy.resolve("src/a.txt"));Files.delete(copy.resolve("src"));Files.delete(copy);
        file.put("path","../outside");
        try{git.checkout(dir);throw new AssertionError();}catch(GitHubAccess.UserError expected){}
        Files.delete(dir);
        var edit=git.load("name/project","src/a.txt");
        if(!git.publish(edit,"new","Edit text").equals(branch.get()))throw new AssertionError();
        var create=new GitHubWorkspace("name/project",(path,method,body)->{
            if(path.contains("/commits/"))return new JSONObject().put("sha","b".repeat(40));
            if(method.equals("GET"))throw new GitHubAccess.Missing();
            if(method.equals("PUT")&&body.has("sha"))throw new AssertionError();
            return new JSONObject();
        });
        var blank=create.load("name/project","new.txt");
        if(!blank.sha.isEmpty()||!create.publish(blank,"hello","Add file").startsWith("mobile-"))throw new AssertionError();
        System.out.println("PASS: workspace import, path rejection and reviewed branch commit using mock API");
    }
}

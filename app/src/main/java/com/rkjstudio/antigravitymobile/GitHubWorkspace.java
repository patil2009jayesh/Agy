package com.rkjstudio.antigravitymobile;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.json.*;
import static com.rkjstudio.antigravitymobile.GitHubAccess.UserError;

/** Snapshots are local. Publishing is invoked only from a reviewed UI action. */
final class GitHubWorkspace {
    interface Api { JSONObject call(String path,String method,JSONObject body) throws Exception; }
    private final Api api;
    private final String base;

    GitHubWorkspace(String repo,Api api)throws Exception{
        GitHubAccess.pathFor(repo,"");
        base="/repos/"+repo;
        this.api=api;
    }
    static GitHubWorkspace connect(String repo,String token)throws Exception{
        return new GitHubWorkspace(repo,(path,method,body)->new JSONObject(
            GitHubAccess.exchange(path,token,method,body,4*1024*1024)));
    }
    private JSONObject get(String path)throws Exception{return api.call(base+path,"GET",null);}

    // A bounded snapshot never writes through an existing project or follows repository links.
    int skipped;
    String checkout(Path workspace)throws Exception{
        skipped=0;
        JSONObject tree=get("/git/trees/HEAD?recursive=1");
        JSONArray files=tree.getJSONArray("tree");
        if(tree.optBoolean("truncated"))throw new UserError("GitHub truncated this tree. Read individual files instead.");
        java.util.List<JSONObject> selected=new java.util.ArrayList<>();
        long total=0;
        for(int i=0;i<files.length();i++){
            JSONObject f=files.getJSONObject(i);
            if("tree".equals(f.getString("type")))continue;
            int size=f.optInt("size",-1);

            String path=f.getString("path");
            GitHubAccess.pathFor("check/path",path);
            for(String part:path.split("/"))if(".git".equalsIgnoreCase(part))throw new UserError("Invalid repository path.");
            if(!f.getString("mode").matches("100(644|755)")||size<0||size>2500000||
                    !f.getString("sha").matches("[0-9a-f]{40}")||
                    path.matches("(?i).*[.](apk|aab|idsig|keystore|p12|jks)$")){
                skipped++; continue;
            }
            total+=size;
            selected.add(f);
            if(total>12000000||selected.size()>400)throw new UserError("Snapshot exceeds 12 MB or 400 files. Read individual paths instead.");
        }
        if(selected.isEmpty())throw new UserError("No supported files in this snapshot.");
        Path temp=Files.createTempDirectory(workspace.getParent(),"checkout-");
        try{
            for(JSONObject f:selected){
                Path dest=temp.resolve(f.getString("path"));
                Files.createDirectories(dest.getParent());
                JSONObject blob=get("/git/blobs/"+f.getString("sha"));
                byte[] bytes=Base64.getMimeDecoder().decode(blob.getString("content"));
                if(bytes.length!=f.getInt("size"))throw new UserError("Incomplete file.");
                Files.write(dest,bytes,StandardOpenOption.CREATE_NEW);
            }
            String name=base.substring(base.lastIndexOf('/')+1)+"-"+UUID.randomUUID().toString().substring(0,8);
            Files.move(temp,workspace.resolve(name));
            return name;
        }finally{
            if(Files.exists(temp))try(java.util.stream.Stream<Path> paths=Files.walk(temp)){
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(p->p.toFile().delete());
            }
        }
    }

    static class Edit {
        final String head,sha,text,path;
        Edit(String head,String sha,String text,String path){
            this.head=head;this.sha=sha;this.text=text;this.path=path;
        }
    }
    Edit load(String repo,String path)throws Exception{
        if(path.isEmpty())throw new UserError("Choose an existing UTF-8 file to edit.");
        String endpoint=GitHubAccess.pathFor(repo,path);
        String head=get("/commits/HEAD").getString("sha");
        JSONObject file;
        try{file=api.call(endpoint+"?ref="+head,"GET",null);}
        catch(GitHubAccess.Missing missing){return new Edit(head,"","",endpoint);}
        if(file.optInt("size")>512000)throw new UserError("The edit limit is 500 KiB.");
        String text=GitHubAccess.decode(file);
        byte[] original=Base64.getMimeDecoder().decode(file.getString("content"));
        if(!java.util.Arrays.equals(original,text.getBytes(StandardCharsets.UTF_8))||file.has("target"))
            throw new UserError("This file cannot be edited without changing protected text.");
        return new Edit(head,file.getString("sha"),text,endpoint);
    }
    String publish(Edit edit,String text,String message)throws Exception{
        if(text.equals(edit.text)||message.trim().isEmpty()||message.length()>120||
            text.getBytes(StandardCharsets.UTF_8).length>512000||!GitHubAccess.redact(text+message).equals(text+message))
            throw new UserError("Change the file (500 KiB max) and enter a short commit message. Remove any tokens.");
        String branch="mobile-"+UUID.randomUUID().toString().substring(0,12);
        api.call(base+"/git/refs","POST",new JSONObject().put("ref","refs/heads/"+branch).put("sha",edit.head));
        JSONObject body=new JSONObject().put("message",message).put("branch",branch)
            .put("content",Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)));
        if(!edit.sha.isEmpty())body.put("sha",edit.sha);
        try {api.call(edit.path,"PUT",body);}
        catch(Exception e){throw new UserError("Branch "+branch+" created. Check GitHub to verify whether the commit completed.");}
        return branch;
    }
}

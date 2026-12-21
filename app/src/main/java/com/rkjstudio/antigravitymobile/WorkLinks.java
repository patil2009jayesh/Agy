package com.rkjstudio.antigravitymobile;

import android.content.*;
import android.net.Uri;
import java.io.IOException;
import java.io.File;
import java.nio.file.*;
import android.os.Build;
import android.os.Environment;
import android.content.pm.PackageManager;
import org.json.JSONObject;

/** The UI owns the capabilities. Neither MCP nor the terminal can change their targets. */
final class WorkLinks implements WorkspaceHandler {
    static final int GRANTS=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private final Context app;
    private final GitHubVault vault;
    private final SharedPreferences prefs;
    private final GitHubAccess github=new GitHubAccess();
    private final Object files=new Object();
    private volatile Draft pending;
    private String job="",jobAccount="",jobRepo="";
    private boolean importing;
    static final class Draft {
        final String account,repo,path,content;
        Draft(String a,String r,String p,String c){account=a;repo=r;path=p;content=c;}
    }
    private static WorkLinks current;
    static synchronized WorkLinks get(Context app,GitHubVault vault){
        if(current==null)current=new WorkLinks(app,vault);
        return current;
    }
    private WorkLinks(Context app,GitHubVault vault){
        this.app=app;this.vault=vault;
        prefs=app.getSharedPreferences("work_links",Context.MODE_PRIVATE);
    }
    boolean linked(){return !repo(vault.active()).isEmpty();}
    String repo(String account){return prefs.getString("repo."+account,"");}
    void connect(String account,String repo){
        pending=null;
        prefs.edit().putString("repo."+account,repo).apply();
    }
    Draft draft(){
        Draft d=pending;
        return d!=null&&d.account.equals(vault.active())&&d.repo.equals(repo(d.account))?d:null;
    }
    synchronized void discard(Draft draft){if(draft==pending)pending=null;}
    StorageTarget target(){
        synchronized(files){return StorageTarget.restore(prefs.getString("target",""),focus(),tree());}
    }
    static boolean supportsPhone(){return Build.VERSION.SDK_INT==28;}
    boolean phoneGranted(){
        return supportsPhone()&&app.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED&&
            app.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;
    }
    String primary(){
        return supportsPhone()?Environment.getExternalStorageDirectory().getAbsolutePath():null;
    }
    File phoneRoot()throws IOException{return shared().dir.toFile();}
    private DiskProject shared()throws IOException{
        if(!phoneGranted())throw new IOException("Storage access is off. Choose Files → Phone to grant access or Link folder for one folder.");
        if(!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState()))
            throw new IOException("Primary shared storage is not writable right now.");
        return new DiskProject(Environment.getExternalStorageDirectory(),"",new File(app.getFilesDir(),"phone-backups"));
    }
    String label(){
        switch(target()){
            case PHONE:return phoneGranted()?"Phone • Shared storage":"Phone • Permission needed";
            case LINKED:return "Live • "+folder();
            case PROJECT:return "Project • "+focus();
            default:return "Workspace";
        }
    }
    void phone()throws IOException{
        synchronized(files){
            shared();
            prefs.edit().putString("target","PHONE").remove("focus").apply();
        }
    }
    void resumeLink()throws Exception{
        synchronized(files){
            if(tree().isEmpty())throw new IOException("Choose Link folder first.");
            new AndroidTree(app,Uri.parse(tree())).root();
            prefs.edit().putString("target","LINKED").remove("focus").apply();
        }
    }
    String folder(){return prefs.getString("folder","");}
    String tree(){return prefs.getString("tree","");}
    String folderPath(){
        if(tree().isEmpty())return "";
        try{
            String id=android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(tree()));
            int colon=id.indexOf(':');
            if(colon>=0&&id.substring(colon+1).endsWith(folder()))return id.substring(colon+1);
        }catch(RuntimeException ignored){}
        return folder();
    }
    private void release(String old){
        if(!old.isEmpty())try{app.getContentResolver().releasePersistableUriPermission(Uri.parse(old),GRANTS);}
        catch(RuntimeException ignored){}
    }
    void select(Uri uri)throws Exception{
        synchronized(files){
            String old=tree();
            String name="";
            if(uri!=null){
                ProjectFiles.Entry root=new AndroidTree(app,uri).root();
                if(!root.directory||root.name.trim().isEmpty())throw new IOException("Select a project folder.");
                name=root.name;
                app.getContentResolver().takePersistableUriPermission(uri,GRANTS);
            }
            String next=uri==null?"":uri.toString();
            SharedPreferences.Editor edit=prefs.edit().putString("tree",next).putString("folder",name);
            if(uri!=null)edit.putString("target","LINKED").remove("focus");
            else if(target()==StorageTarget.LINKED)edit.putString("target","WORKSPACE");
            edit.apply();
            if(!next.equals(old)){
                boolean mirrored=false;
                for(java.util.Map.Entry<String,?> e:prefs.getAll().entrySet())
                    if(e.getKey().startsWith("source.")&&old.equals(e.getValue())){mirrored=true;break;}
                if(!mirrored||uri==null)release(old);
            }
        }
    }
    private File workspace(){return new File(app.getFilesDir(),"native-engine/workspace");}
    String focus(){return prefs.getString("focus","");}
    DiskProject disk()throws IOException{return new DiskProject(workspace(),focus());}
    DiskProject all()throws IOException{return new DiskProject(workspace(),"");}
    synchronized boolean importing(){return importing;}
    void focus(String path)throws IOException{
        synchronized(files){
            new DiskProject(workspace(),path);
            prefs.edit().putString("focus",path).putString("target",path.isEmpty()?"WORKSPACE":"PROJECT").apply();
        }
    }
    private Path journal(String key){return new File(app.getFilesDir(),"revisions/"+key+".json").toPath();}
    String openCopy(Uri uri)throws Exception{
        AndroidTree source=new AndroidTree(app,uri);
        String name=source.root().name.replaceAll("[^a-zA-Z0-9_-]","_");
        if(name.isEmpty())name="Project";
        String id=name.substring(0,Math.min(name.length(),60))+"-"+java.util.UUID.randomUUID().toString().substring(0,8);
        File dir=new File(workspace(),id);
        if(!dir.mkdir())throw new IOException("Could not prepare the working copy.");
        ProjectMirror mirror=new ProjectMirror(new DiskProject(workspace(),id),source,journal(id));
        mirror.open();
        app.getContentResolver().takePersistableUriPermission(uri,GRANTS);
        synchronized(files){
            prefs.edit().putString("source."+id,uri.toString()).putString("focus",id).putString("target","PROJECT").apply();
        }
        return "Opened "+id+" • "+mirror.state.length()+" files • "+mirror.skipped+" skipped";
    }
    private String source(){return prefs.getString("source."+focus(),"");}
    boolean canSync(){return !focus().isEmpty()&&!source().isEmpty();}
    ProjectMirror mirror()throws Exception{
        if(!canSync()||!Files.exists(journal(focus())))throw new IOException("Open the original phone project to sync it.");
        return new ProjectMirror(disk(),new AndroidTree(app,Uri.parse(source())),journal(focus()));
    }
    private ProjectFiles active()throws IOException{
        switch(target()){
            case PHONE:return new ProjectFiles(shared());
            case LINKED:return new ProjectFiles(new AndroidTree(app,Uri.parse(tree())));
            default:return new ProjectFiles(disk());
        }
    }
    java.util.List<ProjectFiles.Entry> list(String path)throws Exception{
        synchronized(files){return active().list(path);}
    }
    byte[] read(String path)throws Exception{
        synchronized(files){return active().read(path);}
    }
    JSONObject edit(String name,JSONObject args)throws Exception{
        synchronized(files){return active().run(name,args);}
    }
    String relative(String parent,String path)throws IOException{
        synchronized(files){return target().relative(parent,path,folderPath(),primary());}
    }
    private JSONObject project(String name,JSONObject args)throws Exception{
        synchronized(files){
            StorageTarget mode=target();
            String root=mode==StorageTarget.PHONE?primary():mode==StorageTarget.LINKED?folderPath():
                mode==StorageTarget.PROJECT?focus():"Workspace";
            ProjectFiles active=active();
            if("project_status".equals(name)){
                if(mode==StorageTarget.LINKED)new AndroidTree(app,Uri.parse(tree())).root();
                return new JSONObject().put("mode",mode.name()).put("root",root).put("live",mode.live())
                    .put("text",label()+" • "+root+"\n"+mode.hint());
            }
            String path=relative("",args.optString("path",""));
            args.put("path",path);
            JSONObject result=active.run(name,args).put("folder",root).put("mode",mode.name());
            if(name.equals("project_mkdir")||name.equals("project_write"))
                result.put("text",result.getString("text")+" • "+label());
            return result;
        }
    }
    private static JSONObject error(String text){try{return new JSONObject().put("error",text);}catch(Exception e){throw new AssertionError(e);}}
    private synchronized String progress(String account,String repo){
        return account.equals(jobAccount)&&repo.equals(jobRepo)?job:"";
    }
    private synchronized String start(String account,String repo,String token){
        if(importing)return "Snapshot in progress. Use gh auth status to check it.";
        importing=true;job="Importing "+repo;jobAccount=account;jobRepo=repo;
        new Thread(()->{
            String result;
            try{
                GitHubWorkspace git=new GitHubWorkspace(repo,(path,method,body)->{
                    if(!account.equals(vault.active())||!repo.equals(repo(account)))throw new GitHubAccess.UserError("Link changed. Import stopped.");
                    return new JSONObject(GitHubAccess.exchange(path,token,method,body,4*1024*1024));
                });
                String folder=git.checkout(disk().dir);
                result="Imported workspace/"+folder+" • skipped "+git.skipped+" files";
            }catch(Exception e){result=GitHubAccess.describe(e);}
            synchronized(this){job=result;importing=false;}
        },"GitHub snapshot").start();
        return job+". Check github_status or gh auth status.";
    }
    public JSONObject call(String name,JSONObject args){
        if(name.startsWith("project_")){
            try{return project(name,args);}
            catch(SecurityException e){return error("Folder access expired. Reconnect it in Files.");}
            catch(IOException e){return error(e.getMessage()==null?"Provider error. Reconnect the folder in Files.":GitHubAccess.redact(e.getMessage()));}
            catch(Exception e){return error("Folder unavailable. Reconnect it in Files.");}
        }
        try{
            String account=vault.active(),repo=repo(account);
            if(account.isEmpty()||repo.isEmpty())return error("In GitHub, verify an account, select a repository and tap Connect repo.");
            String token=vault.get(account),path=args.optString("path",""),text;
            switch(name){
                case "github_status":
                    github.verify(account,token);
                    text="Verified @"+account+" • "+repo+"\n"+progress(account,repo);
                    break;
                case "github_repo":text=github.summary(repo,token);break;
                case "github_activity":text=github.activity(repo,args.getString("kind"),token);break;
                case "github_read":return ProjectFiles.page(github.read(repo,path,token),args.optInt("offset",0)).put("repo",repo);
                case "github_import":text=start(account,repo,token);break;
                case "github_stage":
                    GitHubAccess.pathFor(repo,path);
                    String content=args.getString("content");
                    if(!GitHubAccess.redact(content).equals(content))return error("Remove tokens before staging.");
                    synchronized(this){
                        if(draft()!=null)return error("Review or discard the pending draft in GitHub first.");
                        pending=new Draft(account,repo,path,content);
                    }
                    text="Draft saved in memory. Open GitHub > Review draft to publish on a new branch. Nothing pushed.";
                    break;
                default:return error("Unknown command.");
            }
            return new JSONObject().put("text",text).put("repo",repo);
        }catch(Exception e){return error(GitHubAccess.describe(e));}
    }
}

package com.rkjstudio.antigravitymobile;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.JSONObject;

/** Only paths descended from the user's document tree. No user-provided URIs or shell paths. */
final class ProjectFiles {
    static final int LIMIT=512000;
    static final class Entry {
        final String name,id;
        final boolean directory;
        Entry(String name,String id,boolean directory){this.name=name;this.id=id;this.directory=directory;}
    }
    interface Tree {
        Entry root() throws Exception;
        List<Entry> children(Entry dir)throws Exception;
        Entry create(Entry dir,String name,boolean folder)throws Exception;
        byte[] read(Entry file)throws Exception;
        void write(Entry file,byte[] content)throws Exception;
        default void removeEmpty(Entry dir)throws IOException{throw new IOException("Live links do not support empty-only removal. Use Files on your phone.");}
        default void rename(Entry file,String name)throws IOException{throw new IOException("Provider does not support rename.");}
        void backup(byte[] content,String revision)throws Exception;
    }
    private final Tree tree;
    ProjectFiles(Tree tree){this.tree=tree;}
    static String relative(String root,String parent,String name){
        if(root.isEmpty())return null;
        if(parent.isEmpty()||root.equalsIgnoreCase(parent))return name;
        String prefix=root+"/";
        return parent.regionMatches(true,0,prefix,0,prefix.length())?parent.substring(prefix.length())+"/"+name:null;
    }
    static String[] parts(String path)throws IOException{
        if(path.isEmpty())return new String[0];
        String[] parts=path.split("/",-1);
        if(path.length()>512||parts.length>32)throw new IOException("Use a shorter relative path.");
        for(String s:parts)if(s.isEmpty()||s.equals(".")||s.equals("..")||!s.equals(s.trim())||
            s.contains("\\")||s.contains(":")||s.length()>180||s.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))
            throw new IOException("Use a relative path inside the selected folder, without dot segments.");
        return parts;
    }
    private Entry child(Entry parent,String name)throws Exception{
        Entry hit=null;
        for(Entry file:tree.children(parent))if(name.equals(file.name)){
            if(hit!=null)throw new IOException("Ambiguous file name. Rename one of the duplicates.");
            hit=file;
        }
        return hit;
    }
    private Entry find(String path)throws Exception{
        Entry here=tree.root();
        for(String name:parts(path)){
            if(!here.directory)throw new IOException("A path component is a file.");
            here=child(here,name);
            if(here==null)throw new IOException("Path missing. Refresh Explorer.");
        }
        return here;
    }
    List<Entry> list(String path)throws Exception{
        Entry dir=find(path);
        if(!dir.directory)throw new IOException("Choose a folder.");
        List<Entry> result=new ArrayList<>();
        for(Entry file:tree.children(dir)){
            // Android provider IDs are opaque and must never become user-controlled paths.
            try{if(parts(file.name).length!=1)continue;}catch(IOException invalid){continue;}
            result.add(new Entry(file.name,path.isEmpty()?file.name:path+"/"+file.name,file.directory));
        }
        result.sort(Comparator.comparing((Entry e)->!e.directory).thenComparing(e->e.name,String.CASE_INSENSITIVE_ORDER));
        return result;
    }
    byte[] read(String path)throws Exception{
        Entry file=find(path);
        if(file.directory)throw new IOException("Choose a file.");
        return tree.read(file);
    }
    static String digest(byte[] content)throws Exception{
        return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(content));
    }
    static String utf8(byte[] data)throws IOException{
        if(data.length>LIMIT)throw new IOException("Text file exceeds 500 KiB.");
        try{
            String s=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
            if(s.indexOf(0)>=0)throw new IOException("Binary file. Select UTF-8 text.");
            return s;
        }catch(java.nio.charset.CharacterCodingException e){throw new IOException("Select UTF-8 text.");}
    }
    static JSONObject page(String text,int offset)throws Exception{
        if(offset<0||offset>text.length()||(offset<text.length()&&Character.isLowSurrogate(text.charAt(offset))))
            throw new IOException("Invalid offset. Use next_offset from the previous page.");
        int end=Math.min(offset+16000,text.length());
        if(end<text.length()&&Character.isLowSurrogate(text.charAt(end)))end--;
        return new JSONObject().put("text",text.substring(offset,end)).put("next_offset",end==text.length()?JSONObject.NULL:end);
    }
    private static int grep(byte[] bytes,String path,String query,List<String> hits)throws IOException{
        String text=GitHubAccess.redact(utf8(bytes));
        int number=0;
        try(BufferedReader lines=new BufferedReader(new StringReader(text))){
            for(String line;(line=lines.readLine())!=null;){
                number++;
                int pos=line.toLowerCase(Locale.ROOT).indexOf(query);
                if(pos<0)continue;
                int start=Math.max(0,Math.min(line.length(),pos)-60);
                int end=Math.min(line.length(),start+200);
                if(start>0&&start<line.length()&&Character.isLowSurrogate(line.charAt(start)))start--;
                if(end<line.length()&&Character.isLowSurrogate(line.charAt(end)))end--;
                hits.add(path+":"+number+": "+(start>0?"…":"")+line.substring(start,end)+(end<line.length()?"…":""));
                if(hits.size()==20)break;
            }
        }
        return bytes.length;
    }

    private JSONObject search(String path,String needle,boolean contents)throws Exception{
        String query=(contents?needle:needle.trim()).toLowerCase(Locale.ROOT);
        if(query.isEmpty())throw new IOException("Enter a file or folder name.");
        Entry start=find(path);
        List<String> hits=new ArrayList<>();
        int files=0,bytes=0;
        if(contents&&!start.directory){
            grep(tree.read(start),path,query,hits);
            return new JSONObject().put("text",hits.isEmpty()?"No matches.":String.join("\n",hits)).put("truncated",hits.size()==20);
        }
        if(!start.directory)throw new IOException("Search inside a folder.");
        Deque<Entry> queue=new ArrayDeque<>();
        queue.add(start);
        Set<String> seen=new HashSet<>();
        Map<String,String> paths=new HashMap<>();
        paths.put(start.id,path);
        int count=0,skipped=0;
        boolean truncated=false;
        scan:while(!queue.isEmpty()){
            if(seen.size()>=64){truncated=true;break;}
            Entry dir=queue.remove();
            if(!seen.add(dir.id))continue;
            List<Entry> rows;
            try{rows=tree.children(dir);}
            catch(IOException|SecurityException e){if(dir==start)throw e;skipped++;continue;}
            String prefix=paths.get(dir.id);
            for(Entry e:rows){
                if(++count>4000){truncated=true;break scan;}
                String item=prefix.isEmpty()?e.name:prefix+"/"+e.name;
                try{if(parts(e.name).length!=1)continue;parts(item);}
                catch(IOException invalid){skipped++;continue;}
                if(contents&&!e.directory){
                    if(files++>=100||bytes>=4*1024*1024){truncated=true;break scan;}
                    try{bytes+=grep(tree.read(e),item,query,hits);}
                    catch(IOException|SecurityException ex){skipped++;continue;}
                    if(hits.size()>=20){truncated=true;break scan;}
                }else if(!contents&&e.name.toLowerCase(Locale.ROOT).contains(query)){
                    hits.add((e.directory?"[dir] ":"[file] ")+item);
                    if(hits.size()==30){truncated=true;break scan;}
                }
                if(e.directory&&!paths.containsKey(e.id)){paths.put(e.id,item);queue.add(e);}
            }
        }
        String text=hits.isEmpty()?"No matches in scanned folders.":String.join("\n",hits);
        if(truncated||skipped>0)text+="\nPartial search. Try a narrower path.";
        return new JSONObject().put("text",text).put("truncated",truncated).put("skipped",skipped);
    }

    private JSONObject change(String op,String path,JSONObject args)throws Exception{
        Entry source=find(path);
        String prefix=path.substring(0,path.lastIndexOf('/')+1);
        Entry parent=find(prefix.isEmpty()?"":prefix.substring(0,prefix.length()-1));
        if(op.equals("project_rmdir")){
            if(!source.directory||!tree.children(source).isEmpty())throw new IOException("Choose an empty folder.");
            tree.removeEmpty(source);
            return new JSONObject().put("text","Removed empty folder "+path);
        }
        String name=args.getString("name");
        if(parts(name).length!=1||name.equalsIgnoreCase(".git"))throw new IOException("Supply a single new name.");
        String target=prefix+name;
        parts(target);
        for(Entry e:tree.children(parent))if(e.name.equalsIgnoreCase(name))throw new IOException("Destination already exists.");
        boolean copy=op.equals("project_copy");
        if(copy){
            if(source.directory)throw new IOException("Choose one file to copy.");
            byte[] data=tree.read(source);
            Entry out=tree.create(parent,name,false);
            if(out==null||out.directory||!name.equals(out.name)||source.id.equals(out.id))
                throw new IOException("Provider changed the destination. Refresh the folder.");
            tree.write(out,data);
            if(!Arrays.equals(data,tree.read(out)))throw new IOException("Copy verification failed. Inspect the destination.");
        }else tree.rename(source,name);
        if(find(target).directory!=source.directory)throw new IOException("Check the destination type.");
        return new JSONObject().put("path",target).put("text",(copy?"Copied ":"Renamed ")+path+" to "+target);
    }

    JSONObject run(String op,JSONObject args)throws Exception{
        String path=args.optString("path","");
        String[] parts=parts(path);
        if(op.equals("project_find")||op.equals("project_grep"))
            return search(path,args.getString("query"),op.equals("project_grep"));
        boolean mkdir=op.equals("project_mkdir"),write=op.equals("project_write");
        if(parts.length==0&&!op.equals("project_list"))throw new IOException("Specify a relative path.");
        if(op.equals("project_stat")){
            Entry entry=find(path);
            JSONObject info=new JSONObject().put("path",path).put("directory",entry.directory);
            if(entry.directory){
                int count=tree.children(entry).size();
                return info.put("entries",count).put("text",path+" • "+count+" entries");
            }
            byte[] raw=tree.read(entry);
            info.put("bytes",raw.length).put("revision",digest(raw));
            String label=path+" • "+raw.length+" bytes";
            try(BufferedReader lines=new BufferedReader(new StringReader(utf8(raw)))){
                int n=0;
                while(lines.readLine()!=null)n++;
                info.put("lines",n);
                label+=" • "+n+" lines";
            }catch(IOException binary){label+=" • binary";}
            return info.put("text",label);
        }
        if(op.equals("project_patch")||op.equals("project_append")){
            byte[] raw=read(path);
            if(!digest(raw).equals(args.getString("revision")))throw new IOException("File changed. Read it again.");
            String before=utf8(raw),content=args.getString("content");
            if(op.equals("project_patch")){
                String match=args.getString("match");
                int index=before.indexOf(match);
                if(match.isEmpty()||index<0||before.indexOf(match,index+1)>=0)
                    throw new IOException("Match must occur exactly once. Include surrounding text.");
                content=before.substring(0,index)+content+before.substring(index+match.length());
            }else content=before+content;
            return run("project_write",new JSONObject().put("path",path).put("revision",digest(raw)).put("content",content));
        }
        if(op.equals("project_rename")||op.equals("project_copy")||op.equals("project_rmdir"))return change(op,path,args);
        byte[] content=write?args.getString("content").getBytes(StandardCharsets.UTF_8):null;
        if(write)utf8(content);
        Entry here=tree.root();
        boolean created=false;
        JSONObject result=new JSONObject().put("path",path);
        for(int i=0;i<parts.length;i++){
            if(!here.directory)throw new IOException("A path component is a file.");
            String name=parts[i];
            Entry next=child(here,name);
            if(next==null){
                if(!mkdir&&(!write||i!=parts.length-1||args.has("revision")))
                    throw new IOException("Path missing or changed. List the parent or create it first.");
                next=tree.create(here,name,mkdir);
                if(next==null||!name.equals(next.name)||next.directory!=mkdir)
                    throw new IOException("Provider changed the requested name or type. Refresh the folder.");
                created=true;
            }
            here=next;
        }
        if(mkdir){
            if(!here.directory)throw new IOException("A file already has that name.");
            return result.put("text",created?"Created "+path:"Folder already exists: "+path).put("created",created);
        }
        if(op.equals("project_list")){
            if(!here.directory)throw new IOException("Choose a folder.");
            List<String> entries=new ArrayList<>();
            for(Entry e:tree.children(here))entries.add((e.directory?"[dir] ":"[file] ")+e.name);
            Collections.sort(entries);
            return page(entries.isEmpty()?"(empty folder)":String.join("\n",entries),args.optInt("offset",0));
        }
        if(here.directory)throw new IOException("Choose a file.");
        if(!write){
            byte[] bytes=tree.read(here);
            return page(GitHubAccess.redact(utf8(bytes)),args.optInt("offset",0)).put("revision",digest(bytes));
        }
        if(!created){
            byte[] before=tree.read(here);
            String rev=digest(before);
            if(!rev.equals(args.optString("revision","")))throw new IOException("File exists or changed. Read it and supply its current revision.");
            String text=utf8(before);
            if(!GitHubAccess.redact(text).equals(text))throw new IOException("Edit protected text manually.");
            tree.backup(before,rev);
            if(!Arrays.equals(before,tree.read(here)))throw new IOException("File changed while saving. Read it again.");
        }
        tree.write(here,content);
        if(!Arrays.equals(content,tree.read(here)))throw new IOException("Write verification failed. Inspect the document.");
        return result.put("text","Saved "+path).put("revision",digest(content));
    }
    static void backup(File backupDir,byte[] data,String revision)throws IOException{
        if(!backupDir.isDirectory()&&!backupDir.mkdirs())throw new IOException("Cannot create backup folder.");
        File save=new File(backupDir,revision+".txt");
        try(FileOutputStream stream=new FileOutputStream(save)){stream.write(data);}
        File[] files=backupDir.listFiles();
        if(files!=null){
            Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
            for(int i=20;i<files.length;i++)if(!files[i].equals(save))files[i].delete();
        }
    }
}

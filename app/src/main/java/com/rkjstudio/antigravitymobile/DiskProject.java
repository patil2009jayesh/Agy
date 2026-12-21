package com.rkjstudio.antigravitymobile;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static com.rkjstudio.antigravitymobile.ProjectFiles.Entry;

/** The editor and project_* tools share one checked root. Shell processes have their own cwd. */
final class DiskProject implements ProjectFiles.Tree {
    final Path dir;
    private final Path base;
    private final File backups;
    DiskProject(File workspace,String relative)throws IOException{
        this(workspace,relative,new File(workspace.getParentFile(),"editor-backups"));
    }
    DiskProject(File workspace,String relative,File backups)throws IOException{
        this.backups=backups;
        base=workspace.toPath().toAbsolutePath().normalize();
        dir=resolve(base,relative);
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("Project folder no longer exists.");
    }
    private static Path resolve(Path root,String path)throws IOException{
        Path current=root;
        if(Files.isSymbolicLink(current))throw new IOException("Linked folder unavailable.");
        for(String part:ProjectFiles.parts(path)){
            if(part.equalsIgnoreCase(".git"))throw new IOException("Use Git to work with repository metadata.");
            current=current.resolve(part);
            if(Files.isSymbolicLink(current))throw new IOException("Symbolic links cannot be opened here.");
        }
        return current;
    }
    private Path at(String path)throws IOException{
        Path checked=resolve(base,base.relativize(dir).toString());
        return resolve(checked,path);
    }
    private Entry item(Path file){
        return new Entry(file.getFileName().toString(),dir.relativize(file).toString(),Files.isDirectory(file,LinkOption.NOFOLLOW_LINKS));
    }
    public Entry root()throws IOException{return item(at(""));}
    public List<Entry> children(Entry parent)throws IOException{
        List<Entry> rows=new ArrayList<>();
        try(DirectoryStream<Path> stream=Files.newDirectoryStream(at(parent.id))){
            for(Path f:stream){
                if(f.getFileName().toString().equalsIgnoreCase(".git")||Files.isSymbolicLink(f))continue;
                if(!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)&&!Files.isDirectory(f,LinkOption.NOFOLLOW_LINKS))continue;
                if(rows.size()>=5000)throw new IOException("Choose a smaller folder.");
                rows.add(item(f));
            }
        }
        rows.sort(Comparator.comparing((Entry e)->!e.directory).thenComparing(e->e.name,String.CASE_INSENSITIVE_ORDER));
        return rows;
    }
    public Entry create(Entry parent,String name,boolean folder)throws IOException{
        String path=parent.id.isEmpty()?name:parent.id+"/"+name;
        if(ProjectFiles.parts(name).length!=1)throw new IOException("Choose a single file name.");
        Path file=at(path);
        return item(folder?Files.createDirectory(file):Files.createFile(file));
    }
    public byte[] read(Entry file)throws IOException{
        Path path=at(file.id);
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>ProjectFiles.LIMIT)
            throw new IOException("Select a file up to 500 KiB.");
        try(InputStream in=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] block=new byte[8192];int n;
            while((n=in.read(block))!=-1){
                if(out.size()+n>ProjectFiles.LIMIT)throw new IOException("File grew during read.");
                out.write(block,0,n);
            }
            return out.toByteArray();
        }
    }
    public void write(Entry file,byte[] data)throws IOException{
        Path target=at(file.id);
        Path tmp=Files.createTempFile(target.getParent(),".agy-save-",".tmp");
        try{
            Files.write(tmp,data,StandardOpenOption.TRUNCATE_EXISTING,LinkOption.NOFOLLOW_LINKS);
            if(Files.isExecutable(target))tmp.toFile().setExecutable(true,true);
            Files.move(tmp,at(file.id),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
    public void rename(Entry file,String name)throws IOException{
        Path from=at(file.id);
        Path to=at(dir.relativize(from.resolveSibling(name)).toString());
        Files.move(from,to);
    }
    public void removeEmpty(Entry folder)throws IOException{
        Path path=at(folder.id);
        if(path.equals(dir)||!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))throw new IOException("Choose an empty subfolder.");
        try{Files.delete(path);}
        catch(DirectoryNotEmptyException e){throw new IOException("Folder is not empty.");}
    }
    public void backup(byte[] data,String revision)throws IOException{
        ProjectFiles.backup(backups,data,revision);
    }
    List<Entry> list(String path)throws IOException{return children(item(at(path)));}
    byte[] read(String path)throws IOException{return read(item(at(path)));}
}

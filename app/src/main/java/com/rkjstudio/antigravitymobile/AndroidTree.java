package com.rkjstudio.antigravitymobile;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.*;
import static com.rkjstudio.antigravitymobile.ProjectFiles.Entry;

final class AndroidTree implements ProjectFiles.Tree {
    private final ContentResolver resolver;
    private final Uri tree;
    private final File backupDir;
    private static final String[] COLUMNS={Document.COLUMN_DISPLAY_NAME,Document.COLUMN_DOCUMENT_ID,Document.COLUMN_MIME_TYPE};
    AndroidTree(Context context,Uri uri){
        resolver=context.getContentResolver();tree=uri;
        backupDir=new File(context.getFilesDir(),"project-backups");
    }
    private Uri doc(String id){return DocumentsContract.buildDocumentUriUsingTree(tree,id);}
    private Entry entry(Cursor c)throws IOException{
        if(c.isNull(0)||c.isNull(1)||c.isNull(2))throw new IOException("Document provider returned incomplete metadata.");
        return new Entry(c.getString(0),c.getString(1),Document.MIME_TYPE_DIR.equals(c.getString(2)));
    }
    private Entry lookup(Uri file)throws IOException{
        try(Cursor c=resolver.query(file,COLUMNS,null,null,null)){
            if(c==null||!c.moveToFirst())throw new IOException("Folder unavailable. Reconnect it in Files.");
            return entry(c);
        }
    }
    public Entry root()throws IOException{return lookup(doc(DocumentsContract.getTreeDocumentId(tree)));}
    public List<Entry> children(Entry dir)throws IOException{
        List<Entry> out=new ArrayList<>();
        Uri list=DocumentsContract.buildChildDocumentsUriUsingTree(tree,dir.id);
        try(Cursor c=resolver.query(list,COLUMNS,null,null,null)){
            if(c==null)throw new IOException("Cannot list this folder.");
            while(c.moveToNext()){
                if(out.size()>=5000)throw new IOException("Select a folder with fewer entries.");
                out.add(entry(c));
            }
            if(c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING,false))throw new IOException("Provider loading. Try again.");
        }
        return out;
    }
    public Entry create(Entry dir,String name,boolean folder)throws IOException{
        int dot=name.lastIndexOf('.');
        String mime=dot<0?null:MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot+1).toLowerCase(Locale.ROOT));
        Uri file=DocumentsContract.createDocument(resolver,doc(dir.id),folder?Document.MIME_TYPE_DIR:mime==null?"application/octet-stream":mime,name);
        if(file==null)throw new IOException("This provider could not create the document.");
        return lookup(file);
    }
    public byte[] read(Entry file)throws IOException{
        try(InputStream in=resolver.openInputStream(doc(file.id));ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("Could not open document.");
            byte[] block=new byte[8192];int n;
            while((n=in.read(block))!=-1){
                if(out.size()+n>ProjectFiles.LIMIT)throw new IOException("Text file exceeds 500 KiB.");
                out.write(block,0,n);
            }
            return out.toByteArray();
        }
    }
    public void write(Entry file,byte[] content)throws IOException{
        try(OutputStream out=resolver.openOutputStream(doc(file.id),"wt")){
            if(out==null)throw new IOException("Provider denied write access.");
            out.write(content);
        }
    }
    public void backup(byte[] data,String revision)throws IOException{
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

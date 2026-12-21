package com.rkjstudio.antigravitymobile;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import org.json.*;

/** Constrain file targets declared by ACP. A shell command is not a structured file target. */
final class ProjectScope {
    private static final String[] PATHS={"path","file_path","filePath","file","directory","cwd","working_directory",
        "workingDirectory","AbsolutePath","TargetFile","DirectoryPath","SearchPath","Cwd","source_path","destination_path"};
    private final Path root;
    ProjectScope(String cwd)throws IOException{root=new File(cwd).getCanonicalFile().toPath();}
    private boolean inside(String path){
        if(path.isEmpty())return true;
        if(path.startsWith("~")||path.contains("://"))return false;
        try{
            Path original=root.resolve(path);
            Path target=original.normalize();
            if(!target.startsWith(root)&&!original.toFile().getCanonicalFile().toPath().startsWith(root))return false;
            for(Path part:original)if(part.toString().equals(".."))return false;
            return original.toFile().getCanonicalFile().toPath().startsWith(root);
        }catch(IOException|RuntimeException e){return false;}
    }
    boolean permits(JSONObject call){
        if(call==null)return false;
        JSONArray locations=call.optJSONArray("locations");
        if(locations!=null)for(int i=0;i<locations.length();i++){
            JSONObject obj=locations.optJSONObject(i);
            if(obj==null||!inside(obj.optString("path","")))return false;
        }
        JSONArray content=call.optJSONArray("content");
        if(content!=null)for(int i=0;i<content.length();i++){
            JSONObject part=content.optJSONObject(i);
            if(part!=null&&"diff".equals(part.optString("type"))&&!inside(part.optString("path","")))return false;
        }
        JSONObject input=call.optJSONObject("rawInput");
        if(input==null&&call.opt("rawInput") instanceof String){
            try{input=new JSONObject(call.optString("rawInput"));}
            catch(JSONException ignored){return false;}
        }
        if(input!=null)for(String field:PATHS){
            Object value=input.opt(field);
            if(value instanceof String&&!inside((String)value))return false;
        }
        return true;
    }
}

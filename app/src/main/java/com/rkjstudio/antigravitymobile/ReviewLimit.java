package com.rkjstudio.antigravitymobile;

import java.util.HashMap;
import org.json.JSONObject;

/** A retry can be refused, never granted, based on an ACP display title. Reset on the next user prompt. */
final class ReviewLimit {
    private final HashMap<String,Integer> counts=new HashMap<>();
    boolean notified;
    void reset(){counts.clear();notified=false;}
    boolean repeated(JSONObject tool){
        if(tool==null)return false;
        String title=tool.optString("title","");
        if(!title.startsWith("Run mcp_android_device_"))return false;
        if(notified)return true;
        JSONObject args=tool.optJSONObject("rawInput");
        if(args==null){
            try{args=new JSONObject(tool.optString("rawInput",""));}
            catch(Exception invalid){return false;}
        }
        String key=title+"\n"+args.optString("package_name")+"\n"+args.optString("query")+"\n"+
            args.optString("label")+"\n"+args.optString("direction")+"\n"+args.optString("text");
        int n=counts.getOrDefault(key,0)+1;
        counts.put(key,n);
        if(title.endsWith("_open_app")||title.endsWith("_search_youtube"))return n>1;
        return (title.endsWith("_click_node")||title.endsWith("_type_text")||
                title.endsWith("_swipe")||title.endsWith("_read_screen"))&&n>3;
    }
}

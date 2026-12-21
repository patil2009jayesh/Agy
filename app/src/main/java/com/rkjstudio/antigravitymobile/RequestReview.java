package com.rkjstudio.antigravitymobile;

import java.util.HashSet;
import org.json.JSONArray;
import org.json.JSONObject;

/** The engine supplies the choices. Preview availability only changes what we display. */
final class RequestReview {
    static final int LIMIT=32768;
    final String allow,deny,message;
    final boolean complete;

    private static String once(JSONArray options){
        if(options==null)return null;
        HashSet<String> ids=new HashSet<>();
        String once=null;
        for(int i=0;i<options.length();i++){
            JSONObject option=options.optJSONObject(i);
            if(option==null||!(option.opt("optionId") instanceof String))return null;
            String id=option.optString("optionId");
            if(id.trim().isEmpty()||!ids.add(id))return null;
            if("allow_once".equals(option.optString("kind"))){
                if(once!=null)return null;
                once=id;
            }
        }
        return once;
    }

    RequestReview(JSONObject tool,JSONArray options){
        deny=PromptSettings.decline(options);
        allow=tool==null?null:once(options);
        String title=tool==null?"":tool.optString("title","").trim();
        String raw=tool==null?"":tool.optString("rawInput","").trim();
        if(raw.equals("null")||raw.equals("{}")||raw.equals("[]"))raw="";
        complete=!raw.isEmpty()&&raw.length()<=LIMIT;
        StringBuilder text=new StringBuilder();
        if(allow==null)text.append("No unambiguous one-time approval was offered. Deny and ask the agent to retry with a single request.\n\n");
        if(!complete)text.append(raw.isEmpty()?"Full input unavailable. ":"Input shortened. ")
            .append("Some details may be missing. Only approve a request you recognize.\n\n");
        text.append(title.isEmpty()?"Tool request":clip(title,1024));
        if(tool!=null){
            JSONArray locations=tool.optJSONArray("locations");
            if(locations!=null&&locations.length()>0)text.append("\n\nLocations\n").append(clip(locations.toString(),2048));
            if(!raw.isEmpty())text.append("\n\n").append(clip(raw,LIMIT));
            else{
                JSONArray content=tool.optJSONArray("content");
                if(content!=null&&content.length()>0)text.append("\n\nAvailable details\n").append(clip(content.toString(),LIMIT));
                else if(!tool.optString("kind","").isEmpty())text.append("\n\nAction • ").append(clip(tool.optString("kind"),80));
            }
        }
        message=GitHubAccess.redact(text.toString());
    }

    private static String clip(String text,int limit){
        if(text.length()<=limit)return text;
        if(Character.isHighSurrogate(text.charAt(limit-1)))limit--;
        return text.substring(0,limit)+"… [shortened]";
    }
}

package com.rkjstudio.antigravitymobile;

import org.json.JSONObject;

public final class TestQuickCommand {
    static void check(String input,String kind,String query,String body){
        var c=QuickCommand.parse(input);
        if(c==null||!kind.equals(c.getKind())||!query.equals(c.getQuery())||!body.equals(c.getBody()))
            throw new AssertionError(input+" produced "+c);
    }
    public static void main(String[] args)throws Exception{
        check("open whatsapp and msg shubham hi","whatsapp","shubham","hi");
        check("WhatsApp Shubham Roy: Hi there!","whatsapp","Shubham Roy","Hi there!");
        check("WhatsApp pe Shubham ko hi bhej","whatsapp","Shubham","hi");
        check("wa +12025550123 hello","whatsapp","+12025550123","hello");
        check("WhatsApp search Shubham","whatsapp","Shubham","");
        check("yt pe senpai spider search kar","youtube","senpai spider","");
        check("open youtube and search senpai spider","youtube","senpai spider","");
        check("search for A & B on YouTube","youtube","A & B","");
        check("yt music 2025","youtube","music 2025","");
        for(String s:new String[]{"WhatsApp kholo","Open YouTube","Explain WhatsApp","WhatsApp open kar","yt search","yt bad\nquery"})
            if(QuickCommand.parse(s)!=null)throw new AssertionError(s);
        if(!QuickCommand.matchesName("Shubham 123 XYZ","shubham")||QuickCommand.matchesName("Anshubham","shubham"))
            throw new AssertionError();
        if(!DeviceActions.INSTANCE.isSearch("com.whatsapp","Ask Meta AI or Search")||
            DeviceActions.INSTANCE.isSearch("com.whatsapp","Payments on WhatsApp"))throw new AssertionError();
        ReviewLimit guard=new ReviewLimit();
        var raw=new JSONObject().put("package_name","com.google.android.youtube").put("toolSummary","Open YouTube");
        var request=new JSONObject().put("title","Run mcp_android_device_open_app").put("rawInput",raw);
        if(guard.repeated(request))throw new AssertionError();
        raw.put("toolSummary","retry");
        if(!guard.repeated(request))throw new AssertionError();
        guard.reset();
        if(guard.repeated(request))throw new AssertionError();
        System.out.println("PASS: WhatsApp names and numbers, YouTube English and Hinglish, search labels and ACP retry limit");
    }
}

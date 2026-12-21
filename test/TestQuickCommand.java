package com.rkjstudio.antigravitymobile;

import org.json.JSONObject;

public final class TestQuickCommand {
    static void check(String input,String kind,String query,String body){
        var c=QuickCommand.parse(input);
        if(c==null||!kind.equals(c.getKind())||!query.equals(c.getQuery())||!body.equals(c.getBody()))
            throw new AssertionError(input+" produced "+c);
    }
    public static void main(String[] args)throws Exception{
        check("in downloads in agy in project create new folder named GTA where wew will build smtg crazy now","project_mkdir","GTA","Download/agy/project");
        check("in documents in demo make a folder called assets","project_mkdir","assets","documents/demo");
        check("gh cat README.md","github_read","README.md","");
        check("create a folder named gta in Downloads/agy/projects","project_mkdir","gta","Downloads/agy/projects");
        check("downloads me gta folder bana do","project_mkdir","gta","downloads");
        check("Make folder GTA inside /sdcard/Download","project_mkdir","GTA","/sdcard/Download");
        check("project status","project_status","","");
        check("project mkdir GTA/assets","project_mkdir","GTA/assets","");
        check("gh repo view","github_repo","","");
        check("gh pr list","github_activity","pulls","");
        check("msg hi to shubham on WhatsApp","whatsapp","shubham","hi");
        check("Send message see you soon to Shubham Roy via WhatsApp","whatsapp","Shubham Roy","see you soon");
        check("go to his channel and list all latest videos","uploads","","");
        check("latest videos @Example","uploads","@Example","");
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
        check("get_wifi","status","wifi","");
        check("Check my battery status","status","battery","");
        check("Wi-Fi batao","status","wifi","");
        if(QuickCommand.parse("get_wifi and send the results")!=null)throw new AssertionError();
        var choices=new org.json.JSONArray();
        choices.put(new JSONObject().put("kind","allow_once").put("optionId","yes"));
        if(PromptSettings.decline(choices)!=null)throw new AssertionError("No reject option");
        choices.put(new JSONObject().put("kind","reject_once").put("optionId","no"));
        if(!"no".equals(PromptSettings.decline(choices)))throw new AssertionError("Wrong quiet response");
        choices.put(new JSONObject().put("kind","allow_always").put("optionId","no"));
        if(PromptSettings.decline(choices)!=null)throw new AssertionError("Ambiguous option");
        System.out.println("PASS: direct status commands, explicit rejection and ambiguous ACP options");
        var option=new JSONObject().put("kind","allow_always").put("optionId","store").put("name","Remember this read");
        var read=new JSONObject().put("kind","read");
        if(PromptSettings.rememberRead(read,choices)!=null)throw new AssertionError();
        choices.put(2,option);
        if(PromptSettings.rememberRead(read,choices)!=option||PromptSettings.rememberRead(new JSONObject().put("kind","execute"),choices)!=null)
            throw new AssertionError("Remember only explicit engine read options");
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

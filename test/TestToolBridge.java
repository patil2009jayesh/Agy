package com.rkjstudio.antigravitymobile;

import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public final class TestToolBridge {
    private static final String KEY="test-only";
    static JSONObject request(String path, String key, String body, int expected) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL("http://127.0.0.1:8765"+path).openConnection(Proxy.NO_PROXY);
        c.setReadTimeout(4000);
        c.setRequestProperty("X-Agy-Token",key);
        if(body!=null){
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");
            try(var out=c.getOutputStream()){out.write(body.getBytes(StandardCharsets.UTF_8));}
        }
        try {
            int code=c.getResponseCode();
            if(code!=expected)throw new AssertionError(path+" returned "+code+" expected "+expected);
            if(code==202)return new JSONObject();
            try(var in=code>=400?c.getErrorStream():c.getInputStream()){
                return new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    static JSONObject rpc(String method,String name)throws Exception {
        return request("/mcp",KEY,new JSONObject().put("jsonrpc","2.0").put("id",1)
            .put("method",method).put("params",new JSONObject().put("name",name)).toString(),200);
    }
    public static void main(String[] args)throws Exception{
        LocalToolServer server=new LocalToolServer(KEY, name->name.equals("screen")?
            new JSONObject().put("error","accessibility_service_disabled"):new JSONObject().put("name",name));
        server.setWorkspaceKey("shell-only");
        server.setWorkspace((name,params)->new JSONObject().put("text",name+" "+params.optString("path","")+params.optString("kind","")+params.optString("name","")+params.optString("query","")));
        server.start(5000,true);
        try {
            request("/api/screen","shell-only",null,403);
            var requestFrame=new JSONObject().put("id",8).put("jsonrpc","2.0").put("method","tools/call");
            var paramsForShell=new JSONObject().put("name","read_screen");
            requestFrame.put("params",paramsForShell);
            request("/mcp","shell-only",requestFrame.toString(),403);
            paramsForShell.put("name","github_read").put("arguments",new JSONObject().put("repo","another/repo"));
            request("/mcp","shell-only",requestFrame.toString(),200).getJSONObject("error");
            for(var bad:new JSONObject[]{new JSONObject(),new JSONObject().put("path",42),new JSONObject().put("path","x").put("content","a".repeat(20001))}){
                paramsForShell.put("name","project_write").put("arguments",bad);
                request("/mcp","shell-only",requestFrame.toString(),200).getJSONObject("error");
            }
            for(String name:new String[]{"github_status","github_repo","github_read","github_import","project_list","project_status"}){
                if(!rpc("tools/call",name).toString().contains(name))throw new AssertionError();
            }
            var base=java.nio.file.Path.of(".build/tests").toAbsolutePath();
            for(String name:new String[]{"gh","project"})NativeEngine.alias(base,name,base.resolve("device-mcp"));
            for(String test:new String[]{"gh auth status:github_status","gh repo view:github_repo","gh ls:github_read",
                "gh cat README.md:github_read README.md","gh issue list:github_activity issues","gh pr list:github_activity pulls",
                "gh log:github_activity commits","gh stage test:github_stage test","gh repo clone:github_import",
                "project status:project_status","project mkdir GTA:project_mkdir GTA","project ls:project_list","project cat demo:project_read demo",
                "project stat demo:project_stat demo","project grep TODO src:project_grep srcTODO",
                "project patch demo rev old:project_patch demo","project append demo rev:project_append demo",
                "project find read src:project_find srcread","project copy demo dup:project_copy demodup",
                "project rename src lib:project_rename srclib","project rmdir empty:project_rmdir empty",
                "project write demo:project_write demo"}){
                var parts=test.split(":");
                var words=parts[0].split(" ");
                words[0]=base.resolve(words[0]).toString();
                var cli=new ProcessBuilder(words).redirectErrorStream(true);
                cli.environment().put("AGY_WORKSPACE_KEY","shell-only");
                var child=cli.start();
                try(var input=child.outputWriter()){if(words[1].equals("stage")||words[1].equals("write")||words[1].equals("patch")||words[1].equals("append"))input.write("hello");}
                String text=new String(child.getInputStream().readAllBytes()).trim();
                if(child.waitFor()!=0||!text.equals(parts[1]))throw new AssertionError(test+" got "+text);
            }
            System.out.println("PASS: gh and project shell dispatch, scoped key, schema validation");
            var pb=new ProcessBuilder(".build/tests/device-mcp");
            pb.environment().put("AGY_DEVICE_TOKEN",KEY);
            var process=pb.start();
            try(var input=process.outputWriter();var output=process.inputReader()){
                int id=0;
                for(String method:new String[]{"initialize","notifications/initialized","tools/list","tools/call","tools/call","tools/call"}){
                    var params=new JSONObject();
                    if(method.equals("tools/call"))params.put("name",new String[]{"get_battery","get_wifi","read_screen"}[id-2]);
                    var message=new JSONObject().put("method",method).put("jsonrpc","2.0").put("params",params);
                    boolean notification=method.startsWith("notifications/");
                    if(!notification)message.put("id",++id);
                    input.write(message+"\n");input.flush();
                    if(notification)continue;
                    var reply=new JSONObject(output.readLine());
                    if(reply.getInt("id")!=id)throw new AssertionError();
                    var result=reply.getJSONObject("result");
                    if(method.equals("tools/list")&&(result.getJSONArray("tools").length()!=36||
                        !server.getDiscovery().contains("36 tools listed")))throw new AssertionError();
                    if(method.equals("tools/call")){
                        var data=new JSONObject(result.getJSONArray("content").getJSONObject(0).getString("text"));
                        if(id==5?!data.getString("error").equals("accessibility_service_disabled"):
                            !params.getString("name").equals("get_"+data.getString("name")))throw new AssertionError();
                    }
                }
            }finally{process.destroy();}
            System.out.println("PASS: stdio adapter → loopback MCP → GET for all three device routes");
            request("/api/battery","wrong",null,403);
            request("/mcp","wrong","{}",403);
            request("/api/screen",KEY,null,503);
            request("/api/unknown",KEY,null,404);
            request("/mcp",KEY,null,405);
            request("/mcp",KEY,"{bad",400);
            rpc("initialize","").getJSONObject("result").getJSONObject("capabilities").getJSONObject("tools");
            request("/mcp",KEY,"{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}",202);
            if(rpc("tools/list","").getJSONObject("result").getJSONArray("tools").length()!=36)throw new AssertionError();
            for(String name:new String[]{"get_battery","get_wifi","read_screen","get_network","get_audio","get_display","get_time"}){
                var result=rpc("tools/call",name).getJSONObject("result");
                var data=new JSONObject(result.getJSONArray("content").getJSONObject(0).getString("text"));
                if(name.equals("read_screen")){
                    if(!result.getBoolean("isError")||!data.getString("error").equals("accessibility_service_disabled"))
                        throw new AssertionError();
                }else if(!name.equals("get_"+data.getString("name")))throw new AssertionError();
            }
            var live=new ScreenTurn("notes",42,1000);
            if(live.seconds(1000)!=60||!live.permits("notes",42,60999,true)
                ||live.permits("notes",42,61000,true))throw new AssertionError("turn deadline");
            for(int condition=0;condition<4;condition++){
                var turn=new ScreenTurn("notes",42,1000);
                if(condition==3)turn.stop();
                if(turn.permits(condition==0?"other":"notes",condition==1?43:42,1200,condition!=2)
                    ||turn.permits("notes",42,1300,true))throw new AssertionError("revocation "+condition);
            }
            server.setLiveRead(()->new JSONObject().put("screen_text","shared fixture"));
            if(!rpc("tools/call","read_screen").getJSONObject("result").toString().contains("shared fixture"))
                throw new AssertionError("missing live snapshot");
            request("/api/screen",KEY,null,503);
            request("/mcp","wrong","{}",403);
            server.setLiveRead(()->null);
            if(!rpc("tools/call","read_screen").getJSONObject("result").getBoolean("isError"))
                throw new AssertionError("ended live share reused");
            System.out.println("PASS: share deadline, stop, window/package/visibility revocation and MCP-only live routing");
            server.setAction((name,arguments)->new JSONObject().put("mock",name));
            var args1=new JSONObject().put("package_name","com.google.android.calculator").put("label","7");
            var command=new JSONObject().put("name","click_node").put("arguments",args1);
            var call=new JSONObject().put("jsonrpc","2.0").put("id",1).put("method","tools/call").put("params",command);
            var result=request("/mcp",KEY,call.toString(),200).getJSONObject("result");
            if(!result.toString().contains("click_node"))throw new AssertionError();
            args1.put("package_name","com.android.settings");
            request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            args1.put("package_name","com.google.android.calculator").put("label","bad\nlabel");
            request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            if(!"WhatsApp".equals(AppIntents.requestedApp("WhatsApp kholo"))||
               !"Gmail".equals(AppIntents.requestedApp("Open Gmail"))||
               AppIntents.requestedApp("describe WhatsApp")!=null)throw new AssertionError();
            var search=new JSONObject().put("query","A & B").put("toolSummary","Search YouTube");
            command.put("name","search_youtube").put("arguments",search);
            if(!request("/mcp",KEY,call.toString(),200).getJSONObject("result").toString().contains("search_youtube"))throw new AssertionError();
            search.put("extra",true);
            request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            search.remove("extra");search.put("query"," ");
            request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            command.put("name","open_app").put("arguments",new JSONObject().put("package_name","com.whatsapp"));
            request("/mcp",KEY,call.toString(),200).getJSONObject("result");
            command.put("name","swipe").put("arguments",new JSONObject().put("package_name","com.whatsapp").put("direction","left"));
            request("/mcp",KEY,call.toString(),200).getJSONObject("result");
            var draft=new JSONObject().put("channel","whatsapp").put("recipient","+12025550123").put("body","Test & review");
            command.put("name","compose_message").put("arguments",draft);
            request("/mcp",KEY,call.toString(),200).getJSONObject("result");
            draft.put("recipient","A friend");
            request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            draft.put("channel","email").put("recipient","demo@example.org");
            request("/mcp",KEY,call.toString(),200).getJSONObject("result");
            draft.put("recipient","demo@example.org?bcc=other@example.org");
            request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            System.out.println("PASS: local launch phrases, WhatsApp, horizontal scroll and draft validation");
            var event=new JSONObject().put("title","Sync").put("start","2027-01-21T12:30:00+05:30")
                .put("end","2027-01-21T13:00:00+05:30");
            command.put("name","draft_event").put("arguments",event);
            if(!request("/mcp",KEY,call.toString(),200).getJSONObject("result").toString().contains("draft_event"))throw new AssertionError();
            for(String invalid:new String[]{"2027-01-21T12:30:00+05:30","2027-01-21T13:00:00","bad","2027-03-30T13:00:00Z"}){
                event.put("end",invalid);
                request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            }
            for(String route:new String[]{"network","audio","time","display"}){
                request("/api/"+route,"bad-key",null,403);
                command.put("name","get_"+route);
                request("/mcp",KEY,call.toString(),200).getJSONObject("error");
            }
            System.out.println("PASS: phone status routes, authorization, calendar offsets and date validation");
            request("/api/click_node",KEY,null,404);
            System.out.println("PASS: mock action dispatch, package guard, invalid label and HTTP isolation");
            rpc("tools/call","other").getJSONObject("error");
            System.out.println("PASS: authenticated HTTP, MCP discovery, all routes and disabled screen");
        }finally{server.stop();}
    }
}

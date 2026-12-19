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
        server.start(5000,true);
        try {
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
                    if(method.equals("tools/list")&&(result.getJSONArray("tools").length()!=17||
                        !server.getDiscovery().contains("17 tools listed")))throw new AssertionError();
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
            if(rpc("tools/list","").getJSONObject("result").getJSONArray("tools").length()!=17)throw new AssertionError();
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

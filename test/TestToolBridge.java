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
                    if(method.equals("tools/list")&&(result.getJSONArray("tools").length()!=10||
                        !server.getDiscovery().contains("10 tools listed")))throw new AssertionError();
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
            if(rpc("tools/list","").getJSONObject("result").getJSONArray("tools").length()!=10)throw new AssertionError();
            for(String name:new String[]{"get_battery","get_wifi","read_screen"}){
                var result=rpc("tools/call",name).getJSONObject("result");
                var data=new JSONObject(result.getJSONArray("content").getJSONObject(0).getString("text"));
                if(name.equals("read_screen")){
                    if(!result.getBoolean("isError")||!data.getString("error").equals("accessibility_service_disabled"))
                        throw new AssertionError();
                }else if(!name.equals("get_"+data.getString("name")))throw new AssertionError();
            }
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
            request("/api/click_node",KEY,null,404);
            System.out.println("PASS: mock action dispatch, package guard, invalid label and HTTP isolation");
            rpc("tools/call","other").getJSONObject("error");
            System.out.println("PASS: authenticated HTTP, MCP discovery, all routes and disabled screen");
        }finally{server.stop();}
    }
}

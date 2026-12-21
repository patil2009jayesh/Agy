package com.rkjstudio.antigravitymobile;

import java.io.*;
import org.json.JSONObject;
import java.util.concurrent.*;

public class TestAcpTools {
    public static void main(String[] args)throws Exception{
        var field=ToolBridgeService.class.getDeclaredField("secret");
        field.setAccessible(true);
        if(ToolBridgeService.servers().length()!=0)throw new AssertionError();
        field.set(null,"test-only");
        var http=ToolBridgeService.servers().getJSONObject(0);
        if(!"http".equals(http.getString("type"))||!"test-only".equals(http.getJSONArray("headers").getJSONObject(0).getString("value")))throw new AssertionError();
        var response=new PipedOutputStream();
        var input=new PipedInputStream(response);
        var output=new PipedOutputStream();
        var reader=new BufferedReader(new InputStreamReader(new PipedInputStream(output,8192)));
        try(var client=new AcpClient(input,output,new AcpClient.Events(){
            public void update(JSONObject update){}
            public void permission(JSONObject details,AcpClient.Permission answer){
                var tool=details.getJSONObject("toolCall");
                if("edit".equals(tool.optString("kind"))){
                    var review=new RequestReview(tool,details.getJSONArray("options"));
                    answer.resolve(review.allow);
                    answer.resolve(review.deny);
                }else answer.resolve("save");
            }
            public void disconnected(String detail){}
        })){
            var ready=CompletableFuture.runAsync(()->{
                try{client.start("/storage/emulated/0","/lib/libdevicemcp.so",true,StorageTarget.PHONE);}catch(Exception e){throw new CompletionException(e);}
            });
            for(int i=0;i<2;i++){
                var frame=new JSONObject(reader.readLine());
                var params=frame.getJSONObject("params");
                if(i==1){
                    if(!params.getString("cwd").equals("/storage/emulated/0"))throw new AssertionError();
                    if(!frame.getString("method").equals("session/new"))throw new AssertionError();
                    var server=params.getJSONArray("mcpServers").getJSONObject(0);
                    var env=server.getJSONArray("env").getJSONObject(0);
                    if(!server.getString("command").equals("/lib/libdevicemcp.so")||
                        server.has("type")||server.getJSONArray("args").length()!=0||
                        !env.getString("name").equals("AGY_DEVICE_TOKEN")||!env.getString("value").equals("test-only")||
                        !params.getJSONObject("_meta").getJSONObject("antigravity").getBoolean("forceAllToolsEager")||
                        !params.getJSONObject("_meta").getJSONObject("antigravity").getJSONArray("eagerMcpServers")
                            .getString(0).equals(server.getString("name")))throw new AssertionError();
                }
                var result=i==0?new JSONObject().put("protocolVersion",1):new JSONObject().put("sessionId","sample");
                if(i==1)result.put("configOptions",new org.json.JSONArray().put(new JSONObject()
                    .put("id","model").put("options",new org.json.JSONArray().put(new JSONObject()
                        .put("value","sample-id").put("name","Sample")))));
                response.write((new JSONObject().put("id",frame.getInt("id")).put("result",result)+"\n").getBytes());
                response.flush();
            }
            ready.get(3,TimeUnit.SECONDS);
            if(!"Sample".equals(client.models().get("sample-id")))throw new AssertionError();
            var select=client.selectModel("sample-id");
            var change=new JSONObject(reader.readLine());
            if(!"session/set_config_option".equals(change.getString("method"))||
                !"sample-id".equals(change.getJSONObject("params").getString("value")))throw new AssertionError();
            response.write((new JSONObject().put("id",change.getInt("id")).put("result",new JSONObject())+"\n").getBytes());
            response.flush();select.get(3,TimeUnit.SECONDS);
            for(int turn=0;turn<2;turn++){
                var result=client.prompt("List linked files");
                var frame=new JSONObject(reader.readLine());
                var blocks=frame.getJSONObject("params").getJSONArray("prompt");
                if(blocks.length()!=2-turn||!blocks.getJSONObject(1-turn).getString("text").equals("List linked files")
                    ||(turn==0&&(!blocks.toString().contains("project_list")||!blocks.toString().contains("project_status")||!blocks.toString().contains("Phone mode")||!blocks.toString().contains("run_command")
                    ||!blocks.toString().contains("rmdir")||blocks.toString().contains("Shell cwd remains private")||blocks.toString().contains("Avoid probing")))||blocks.toString().contains("test-only"))
                    throw new AssertionError("Workspace hint or credential leak");
                var options=new org.json.JSONArray()
                    .put(new JSONObject().put("kind","allow_always").put("name","Remember read").put("optionId","save"))
                    .put(new JSONObject().put("kind","reject_once").put("optionId","no"));
                var req=new JSONObject().put("sessionId","sample").put("options",options)
                    .put("toolCall",new JSONObject().put("kind",turn==0?"read":"execute"));
                response.write((new JSONObject().put("id","req").put("method","session/request_permission").put("params",req)+"\n").getBytes());
                response.flush();
                var outcome=new JSONObject(reader.readLine()).getJSONObject("result").getJSONObject("outcome");
                if(!outcome.getString("outcome").equals(turn==0?"selected":"cancelled"))throw new AssertionError();
                response.write((new JSONObject().put("id",frame.getInt("id")).put("result",new JSONObject())+"\n").getBytes());
                response.flush();result.get(3,TimeUnit.SECONDS);
            }
            String path="Download/agy/projects/gta/index.html";
            var edit=new JSONObject().put("kind","edit").put("title","File "+path);
            var options=new org.json.JSONArray()
                .put(new JSONObject().put("kind","allow_once").put("optionId","accept-file"))
                .put(new JSONObject().put("kind","reject_once").put("optionId","reject-file"));
            var review=new RequestReview(edit,options);
            if(review.complete||!review.message.contains(path)||!"accept-file".equals(review.allow)||
                !"reject-file".equals(review.deny))throw new AssertionError("Missing preview blocked one-time review");
            var request=new JSONObject().put("sessionId","sample").put("options",options).put("toolCall",edit);
            response.write((new JSONObject().put("id","file").put("method","session/request_permission")
                .put("params",request)+"\n").getBytes());
            response.flush();
            var selected=new JSONObject(reader.readLine()).getJSONObject("result").getJSONObject("outcome");
            if(!selected.getString("outcome").equals("selected")||!"accept-file".equals(selected.getString("optionId")))
                throw new AssertionError("Wrong file permission response");
            var diff=new JSONObject().put("type","diff").put("path","../outside").put("newText","hello");
            edit.put("content",new org.json.JSONArray().put(diff));
            if(!new RequestReview(edit,options).message.contains("hello")||new ProjectScope(".").permits(edit))
                throw new AssertionError("Diff or scope check");
            edit.put("rawInput","a".repeat(33000));
            review=new RequestReview(edit,options);
            if(review.complete||!review.message.contains("shortened")||!"accept-file".equals(review.allow))
                throw new AssertionError("Oversize input");
            edit.put("rawInput",new JSONObject().put("path",path));
            if(!new RequestReview(edit,options).complete)throw new AssertionError();
            if(new RequestReview(edit,new org.json.JSONArray().put(options.get(1))).allow!=null)
                throw new AssertionError("Invented approval");
            options.put(new JSONObject().put("kind","allow_always").put("optionId","accept-file"));
            if(new RequestReview(edit,options).allow!=null)throw new AssertionError("Ambiguous approval");
            System.out.println("PASS: title-only file, ACP allow_once, diff scope, oversized and ambiguous reviews");
            response.close();
            System.out.println("PASS: ACP session/new attaches authenticated stdio MCP, HTTP fallback available");
        }
    }
}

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
        var response=new PipedOutputStream();
        var input=new PipedInputStream(response);
        var output=new PipedOutputStream();
        var reader=new BufferedReader(new InputStreamReader(new PipedInputStream(output)));
        try(var client=new AcpClient(input,output,new AcpClient.Events(){
            public void update(JSONObject update){}
            public void permission(JSONObject details,AcpClient.Permission answer){answer.resolve(null);}
            public void disconnected(String detail){}
        })){
            var ready=CompletableFuture.runAsync(()->{
                try{client.start("/workspace");}catch(Exception e){throw new CompletionException(e);}
            });
            for(int i=0;i<2;i++){
                var frame=new JSONObject(reader.readLine());
                var params=frame.getJSONObject("params");
                if(i==1){
                    if(!frame.getString("method").equals("session/new"))throw new AssertionError();
                    var server=params.getJSONArray("mcpServers").getJSONObject(0);
                    var header=server.getJSONArray("headers").getJSONObject(0);
                    if(!server.getString("url").equals("http://127.0.0.1:8765/mcp")||
                        !server.getString("type").equals("http")||!header.getString("name").equals("X-Agy-Token")||
                        !header.getString("value").equals("test-only")||
                        !params.getJSONObject("_meta").getJSONObject("antigravity").getJSONArray("eagerMcpServers")
                            .getString(0).equals(server.getString("name")))throw new AssertionError();
                }
                var result=i==0?new JSONObject().put("protocolVersion",1):new JSONObject().put("sessionId","sample");
                response.write((new JSONObject().put("id",frame.getInt("id")).put("result",result)+"\n").getBytes());
                response.flush();
            }
            ready.get(3,TimeUnit.SECONDS);
            response.close();
            System.out.println("PASS: ACP session/new attaches authenticated HTTP MCP only when enabled");
        }
    }
}

package com.rkjstudio.antigravitymobile;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class GitHubAccess {
    private static final int LIMIT=24000;
    private static final String ORIGIN="https://api.github.com";
    interface Transport{String get(String path,String token) throws Exception;}
    private final Transport wire;
    GitHubAccess(){this(GitHubAccess::request);}
    GitHubAccess(Transport t){wire=t;}
    static boolean validLogin(String n){return n!=null&&n.matches("[a-z0-9](?:[a-z0-9-]{0,37}[a-z0-9])?");}
    static boolean validToken(String s){return s!=null&&s.matches("github_pat_[A-Za-z0-9_]{20,240}");}
    static String redact(String s){
        return s.replaceAll("(?i)(github_pat_[A-Za-z0-9_]{12,}|gh[pousr]_[A-Za-z0-9_]{12,})","[GitHub token removed]");
    }
    static final class UserError extends Exception {
        UserError(String msg){super(msg);}
    }
    String verify(String login,String token) throws Exception{
        if(!validLogin(login)||!validToken(token))throw new UserError("Use a GitHub username and a fine-grained personal access token.");
        String actual=new JSONObject(wire.get("/user",token)).optString("login","");
        if(!login.equalsIgnoreCase(actual))throw new UserError("That token belongs to a different GitHub username.");
        return actual;
    }
    static String pathFor(String repository,String file) throws Exception {
        String[] parts=repository.split("/",-1);
        if(parts.length!=2||!validLogin(parts[0].toLowerCase(java.util.Locale.ROOT))
            ||!parts[1].matches("[A-Za-z0-9_.-]{1,100}")||".".equals(parts[1])||"..".equals(parts[1]))
            throw new UserError("Enter a repository as owner/repo.");
        if(file.length()>350)throw new UserError("Path is too long.");
        StringBuilder p=new StringBuilder("/repos/").append(parts[0]).append('/').append(parts[1]).append("/contents");
        if(!file.isEmpty())for(String item:file.split("/",-1)){
            if(item.isEmpty()||".".equals(item)||"..".equals(item))throw new UserError("Enter a repository-relative path without leading slash or dot segments.");
            for(int i=0;i<item.length();i++)if(item.charAt(i)==92||Character.isISOControl(item.charAt(i)))
                throw new UserError("Invalid character in repository path.");
            p.append('/').append(URLEncoder.encode(item,"UTF-8").replace("+","%20"));
        }
        return p.toString();
    }
    String read(String repo,String path,String token) throws Exception {
        if(!validToken(token))throw new UserError("Select a saved account first.");
        String raw=wire.get(pathFor(repo,path),token);
        Object answer=new JSONTokener(raw).nextValue();
        if(answer instanceof JSONArray){
            JSONArray list=(JSONArray)answer;StringBuilder body=new StringBuilder();
            int limit=Math.min(list.length(),120);
            for(int i=0;i<limit;i++){
                JSONObject file=list.optJSONObject(i);
                if(file==null)continue;
                String name=clean(file.optString("name",""));if(name.length()>160)name=name.substring(0,160);
                body.append("dir".equals(file.optString("type"))?"[dir] ":"[file] ").append(name).append('\n');
            }
            if(list.length()>limit)body.append("… more entries. Open a subdirectory to narrow the view.\n");
            return body.length()==0?"(empty directory)":clean(body.toString());
        }
        if(!(answer instanceof JSONObject))throw new UserError("GitHub returned an unsupported response.");
        return decode((JSONObject)answer).replace(token,"[GitHub token removed]");
    }
    static String decode(JSONObject obj)throws Exception{
        int size=obj.optInt("size",-1);
        if(!"file".equals(obj.optString("type"))||!"base64".equals(obj.optString("encoding"))||size<0||size>LIMIT)
            throw new UserError("Choose a UTF-8 text file under 24 KB.");
        try{
            byte[] bytes=Base64.getDecoder().decode(obj.getString("content").replace("\n","").replace("\r",""));
            if(bytes.length!=size||bytes.length>LIMIT)throw new UserError("This file can’t be previewed.");
            String file=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            for(int i=0;i<file.length();i++)if(file.charAt(i)<32&&"\n\r\t".indexOf(file.charAt(i))<0)
                throw new UserError("Binary files can’t be previewed.");
            return clean(file);
        }catch(java.nio.charset.CharacterCodingException|IllegalArgumentException ex){
            throw new UserError("Choose a UTF-8 text file.");
        }
    }
    private static String clean(String s){
        return redact(s.replaceAll("[\\p{Cntrl}&&[^\\n\\r\\t]]|[\\u202A-\\u202E\\u2066-\\u2069]",""));
    }
    private static String request(String path,String token) throws Exception{
        return exchange(path,token,"GET",null,196608);
    }

    static String exchange(String path,String token,String method,JSONObject payload,int limit) throws Exception{
        URL url=new URL(ORIGIN+path);
        if(!"https".equals(url.getProtocol())||!"api.github.com".equals(url.getHost())||url.getPort()!=-1||url.getUserInfo()!=null
            ||(!"/user".equals(path)&&!path.startsWith("/repos/")))throw new UserError("Invalid GitHub request.");
        HttpsURLConnection conn=(HttpsURLConnection)url.openConnection(Proxy.NO_PROXY);
        conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
        conn.setConnectTimeout(12000);conn.setReadTimeout(12000);
        conn.setRequestProperty("Accept","application/vnd.github+json");
        conn.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
        conn.setRequestProperty("Authorization","Bearer "+token);
        try{
            if(payload!=null){
                conn.setRequestMethod(method);
                conn.setRequestProperty("Content-Type","application/json");
                conn.setDoOutput(true);
                byte[] data=payload.toString().getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(data.length);
                try(OutputStream out=conn.getOutputStream()){out.write(data);}
            }
            int status=conn.getResponseCode();
            if(status==401)throw new UserError("GitHub rejected the token. It may have expired.");
            if(status==403||status==429)throw new UserError("GitHub refused access. Check token permissions, org approval, or rate limits.");
            if(status==404)throw new UserError("Repository or path not found, or this account doesn’t have access.");
            if(status==409||status==422)throw new UserError("Branch or file changed. Refresh the preview before retrying.");
            if(status!=200&&status!=201)throw new UserError("GitHub returned HTTP "+status+". Redirects are not followed.");
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){
                    if(bytes.size()+n>limit)throw new UserError("GitHub response too large. Try a smaller file or subdirectory.");
                    bytes.write(buffer,0,n);
                }
                return new String(bytes.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{conn.disconnect();}
    }
}

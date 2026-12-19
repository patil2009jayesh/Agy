package com.rkjstudio.antigravitymobile;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Public YouTube metadata only. No sign-in, account tokens or screen content. */
final class ChannelFeed {
    private static final String ID="UC[A-Za-z0-9_-]{22}";
    private static final Pattern CHANNEL=Pattern.compile("(?:feeds/videos[.]xml[?]channel_id=|<link[^>]+rel=\"canonical\"[^>]+/channel/|<meta[^>]+itemprop=\"channelId\"[^>]+content=\")("+ID+")(?![A-Za-z0-9_-])");
    static String channelId(String page)throws IOException{
        Matcher m=CHANNEL.matcher(page);
        if(!m.find())throw new IOException("Channel unavailable");
        return m.group(1);
    }
    static String latest(String handle)throws Exception{
        if(!handle.matches("@[a-zA-Z0-9_.-]{1,50}|"+ID))throw new IOException("Expected a public channel handle or ID");
        String id=handle.startsWith("@")?channelId(fetch("/"+handle,3_000_000)):handle;
        String xml=fetch("/feeds/videos.xml?channel_id="+id,750_000);
        return parse(xml,id);
    }
    private static String fetch(String path,int max)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL("https://www.youtube.com"+path).openConnection();
        c.setConnectTimeout(6000);c.setReadTimeout(8000);c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept-Language","en");
        try{
            if(c.getResponseCode()!=200)throw new IOException("YouTube unavailable");
            try(InputStream stream=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;
                while((n=stream.read(buf))!=-1){
                    if(out.size()+n>max)throw new IOException("Response too large");
                    out.write(buf,0,n);
                }
                return out.toString("UTF-8");
            }
        }finally{c.disconnect();}
    }
    static String parse(String xml,String expected)throws Exception{
        if(xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY"))throw new IOException("Invalid feed");
        class Feed extends DefaultHandler{
            String channel="",id="",video="",title="",date="";
            boolean entry;
            final StringBuilder text=new StringBuilder();
            final List<String> posts=new ArrayList<>();
            public InputSource resolveEntity(String pub,String sys)throws SAXException{throw new SAXException("External entity");}
            public void startElement(String uri,String local,String tag,Attributes attrs){
                text.setLength(0);
                if(tag.equals("entry")){entry=true;video=title=date="";}
            }
            public void characters(char[] c,int start,int count){text.append(c,start,count);}
            public void endElement(String uri,String local,String tag){
                String value=text.toString().trim();
                if(!entry){
                    if(tag.equals("yt:channelId"))id=value;
                    if(tag.equals("title"))channel=value;
                    return;
                }
                if(tag.equals("yt:videoId"))video=value;
                if(tag.equals("title"))title=value;
                if(tag.equals("published")&&value.length()>=10)date=value.substring(0,10);
                if(tag.equals("entry")){
                    entry=false;
                    if(posts.size()<15&&!title.isEmpty()&&video.matches("[a-zA-Z0-9_-]{11}"))
                        posts.add((posts.size()+1)+". "+title+"\n"+date+"  ·  https://youtu.be/"+video);
                }
            }
        }
        Feed feed=new Feed();
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.newSAXParser().parse(new InputSource(new StringReader(xml)),feed);
        if(!expected.equals(feed.id)||feed.posts.isEmpty())throw new IOException("No public uploads found");
        return feed.channel+"  ·  Recent public uploads\n\n"+String.join("\n\n",feed.posts);
    }
}

package com.rkjstudio.antigravitymobile;

import java.io.IOException;

public final class TestChannelFeed {
    public static void main(String[] args)throws Exception {
        String id="UCabcdefghij1234567890ab";
        String html="<link rel=\"alternate\" href=\"https://www.youtube.com/feeds/videos.xml?channel_id="+id+"\">";
        if(!id.equals(ChannelFeed.channelId(html)))throw new AssertionError("Channel link");
        String entry="<entry><yt:videoId>a1234567890</yt:videoId><title>Test &amp; learn</title>"+
            "<published>2026-01-10T00:00:00Z</published></entry>";
        String feed="<feed xmlns:yt='http://www.youtube.com/xml/schemas/2015'><yt:channelId>"+id+
            "</yt:channelId><title>Example</title>"+entry.repeat(17)+"</feed>";
        String list=ChannelFeed.parse(feed,id);
        if(!list.contains("15. Test & learn")||list.contains("16. Test")||
            !list.contains("https://youtu.be/a1234567890")||!list.contains("2026-01-10"))throw new AssertionError(list);
        try{ChannelFeed.parse(feed,"other");throw new AssertionError("Unexpected channel");}catch(IOException expected){}
        try{ChannelFeed.parse("<!DOCTYPE feed>"+feed,id);throw new AssertionError("DTD");}catch(IOException expected){}
        System.out.println("PASS: public feed parsing, expected channel, bounded titles and XML rejection");
    }
}

package com.rkjstudio.antigravitymobile;

import java.util.ArrayList;
import java.util.regex.*;

/** Small, non-HTML formatter. Never resolves links or loads remote content. */
final class ChatMarkup {
    enum Kind { HEADING, STRONG, CODE, BLOCK }
    static final class Range {
        final int start,end;
        final Kind kind;
        Range(int start,int end,Kind kind){this.start=start;this.end=end;this.kind=kind;}
    }
    final ArrayList<Range> ranges=new ArrayList<>();
    final StringBuilder text=new StringBuilder();
    private static final Pattern INLINE=Pattern.compile("\\*\\*([^*\\n]+)\\*\\*|`([^`\\n]+)`");
    private static final Pattern TITLE=Pattern.compile("^#{1,6} +");
    private void style(int start,Kind kind){
        if(text.length()>start)ranges.add(new Range(start,text.length(),kind));
    }
    ChatMarkup(String source){
        boolean code=false,first=true;
        for(String line:source.replace("\r\n","\n").split("\n",-1)){
            if(line.startsWith("```")&&line.indexOf('`',3)<0){code=!code;continue;}
            if(!first)text.append('\n');
            first=false;
            int start=text.length();
            if(code){text.append(line);style(start,Kind.BLOCK);continue;}
            Matcher title=TITLE.matcher(line);
            boolean heading=title.find();
            if(heading)line=line.substring(title.end());
            if(line.startsWith("- ")||line.startsWith("* "))line="•  "+line.substring(2);
            Matcher m=INLINE.matcher(line);
            int cursor=0;
            while(m.find()){
                text.append(line,cursor,m.start());
                int begin=text.length();
                boolean strong=m.group(1)!=null;
                text.append(m.group(strong?1:2));
                style(begin,strong?Kind.STRONG:Kind.CODE);
                cursor=m.end();
            }
            text.append(line,cursor,line.length());
            if(heading)style(start,Kind.HEADING);
        }
    }
}

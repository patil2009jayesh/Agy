package com.rkjstudio.antigravitymobile;

import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.*;

final class ChatStyle {
    static CharSequence render(String raw){
        if(raw.length()>64000)return raw;
        ChatMarkup parsed=new ChatMarkup(raw);
        if(parsed.ranges.size()>1500)return raw;
        SpannableString text=new SpannableString(parsed.text);
        for(ChatMarkup.Range r:parsed.ranges){
            int flags=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
            if(r.kind==ChatMarkup.Kind.CODE||r.kind==ChatMarkup.Kind.BLOCK){
                text.setSpan(new TypefaceSpan("monospace"),r.start,r.end,flags);
                text.setSpan(new RelativeSizeSpan(.91f),r.start,r.end,flags);
                text.setSpan(new ForegroundColorSpan(0xffc7caff),r.start,r.end,flags);
                text.setSpan(new BackgroundColorSpan(0xff252534),r.start,r.end,flags);
            }else{
                text.setSpan(new StyleSpan(Typeface.BOLD),r.start,r.end,flags);
                if(r.kind==ChatMarkup.Kind.HEADING)text.setSpan(new RelativeSizeSpan(1.14f),r.start,r.end,flags);
            }
        }
        return text;
    }
}

package com.rkjstudio.antigravitymobile;

public final class TestChatMarkup {
    static void expect(String input,String expected,ChatMarkup.Kind... kinds){
        ChatMarkup parsed=new ChatMarkup(input);
        if(!parsed.text.toString().equals(expected)||parsed.ranges.size()!=kinds.length)
            throw new AssertionError(parsed.text.toString());
        for(int i=0;i<kinds.length;i++){
            ChatMarkup.Range r=parsed.ranges.get(i);
            if(r.kind!=kinds[i]||r.start<0||r.start>=r.end||r.end>parsed.text.length())
                throw new AssertionError("Invalid range");
        }
    }
    public static void main(String[] args){
        expect("## Notes\r\n- **Hello** 👋\n* `pwd`","Notes\n•  Hello 👋\n•  pwd",
            ChatMarkup.Kind.HEADING,ChatMarkup.Kind.STRONG,ChatMarkup.Kind.CODE);
        expect("```sh\n# comment\n  echo '**text**'\n```\nDone","# comment\n  echo '**text**'\nDone",
            ChatMarkup.Kind.BLOCK,ChatMarkup.Kind.BLOCK);
        expect("**unfinished\n\n<test>","**unfinished\n\n<test>");
        expect("`**literal**`","**literal**",ChatMarkup.Kind.CODE);
        expect("file_name.js\n","file_name.js\n");
        System.out.println("PASS: headings, Unicode, lists, inline and fenced code, partial replies");
    }
}

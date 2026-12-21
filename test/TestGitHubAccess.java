package com.rkjstudio.antigravitymobile;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.json.JSONObject;

public final class TestGitHubAccess {
    private static final String FAKE="github_pat_TEST_FIXTURE_234567890abcdefghijkl";
    private static int count;
    public static void main(String[] args) throws Exception {
        GitHubAccess api=new GitHubAccess((p,t)->{
            check(t.equals(FAKE),"broker fixture header");
            if(p.equals("/user/repos?sort=updated&per_page=50&page=2"))return "[{\"full_name\":\"jaytest/example\"}]";
            if(p.equals("/repos/jaytest/example"))return "{\"full_name\":\"jaytest/example\",\"default_branch\":\"main\"}";
            if(p.equals("/repos/jaytest/example/issues?per_page=20"))return "[{\"number\":3,\"title\":\"test\"}]";
            if(p.equals("/user"))return "{\"login\":\"JayTest\"}";
            if(p.equals("/repos/jaytest/example/contents"))return "[{\"name\":\"docs\",\"type\":\"dir\"}]";
            if(p.equals("/repos/jaytest/example/contents/a%20b.txt"))return file("hello "+FAKE+"\n");
            if(p.equals("/repos/jaytest/example/contents/bytes"))return file("data\u0000binary");
            throw new AssertionError("Unexpected request");
        });
        check(api.verify("jaytest",FAKE).equals("JayTest"),"account verification");
        check(api.verify("",FAKE).equals("JayTest"),"automatic username");
        check(GitHubAccess.validToken("ghp_"+"z".repeat(36)),"classic token");
        check(GitHubAccess.repository("https://github.com/jaytest/example.git/").equals("jaytest/example"),"URL normalization");
        check(api.repositories(FAKE,2)[0].equals("jaytest/example"),"repo pagination");
        check(api.summary("jaytest/example",FAKE).contains("main"),"summary");
        check(api.activity("jaytest/example","issues",FAKE).contains("#3  test"),"issues");
        denied(()->api.activity("jaytest/example","../..",FAKE));
        denied(()->api.verify("someone-else",FAKE));
        denied(()->api.verify("jaytest","bad-token"));
        check(api.read("jaytest/example","",FAKE).equals("[dir] docs\n"),"root list");
        check(api.read("jaytest/example","a b.txt",FAKE).equals("hello [GitHub token removed]\n"),"file read, encoding, secret redaction");
        denied(()->api.read("jaytest/example","bytes",FAKE));
        denied(()->GitHubAccess.pathFor("evil.example/my/repo","file"));
        denied(()->GitHubAccess.pathFor("jaytest/example","../../other"));
        denied(()->GitHubAccess.pathFor("jaytest/example","some\\path"));
        denied(()->GitHubAccess.pathFor("jaytest/example","some\npath"));
        check(GitHubAccess.pathFor("jaytest/example","?example#example").endsWith("/%3Fexample%23example"),"query and fragment are data");
        check(GitHubAccess.redact("before ghp_yyyyyyyyyyyyyyyyyyyyyyyyyy after").equals("before [GitHub token removed] after"),"classic token leak filter");
        System.out.println("GitHub broker checks passed: "+count);
    }
    interface Task{void run() throws Exception;}
    private static void denied(Task t) throws Exception {
        try{t.run();throw new AssertionError("Unsafe input was accepted");}
        catch(GitHubAccess.UserError expected){count++;}
    }
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);count++;}
    private static String file(String s){
        byte[] bytes=s.getBytes(StandardCharsets.UTF_8);
        return new JSONObject().put("type","file").put("encoding","base64").put("size",bytes.length)
            .put("content",Base64.getEncoder().encodeToString(bytes)).toString();
    }
}

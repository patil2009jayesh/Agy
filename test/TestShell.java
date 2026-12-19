package com.rkjstudio.antigravitymobile;
import java.nio.file.*;

public class TestShell {
    public static void main(String[] args)throws Exception{
        Path bin=Files.createTempDirectory("shelltest");
        Path alias=bin.resolve("bash");
        try{
            NativeEngine.prepareShell(bin,Path.of("/bin/sh"));
            NativeEngine.prepareShell(bin,Path.of("/bin/sh"));
            Process p=new ProcessBuilder(alias.toString(),"-c","pwd && ls -a .").directory(bin.toFile()).start();
            if(p.waitFor()!=0||!new String(p.getInputStream().readAllBytes()).contains("bash"))throw new AssertionError();
            Files.delete(alias);
            Files.createFile(alias);
            try{NativeEngine.prepareShell(bin,Path.of("/bin/sh"));throw new AssertionError();}
            catch(java.io.IOException expected){}
            System.out.println("PASS: basic shell commands and refusal to reuse an unexpected alias");
        }finally{Files.deleteIfExists(alias);Files.delete(bin);}
    }
}

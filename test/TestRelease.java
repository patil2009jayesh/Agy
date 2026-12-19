package com.rkjstudio.antigravitymobile;
import java.io.*;
import java.nio.file.*;

public final class TestRelease {
    public static void main(String[] args) throws Exception {
        File original=new File(args[0]);
        NativeEngine.assertHash(original,NativeEngine.ARCHIVE_HASH);
        File out=Files.createTempFile("checked-android-",".elf").toFile();
        try {
            NativeEngine.unpack(original,out);
            NativeEngine.assertHash(out, NativeEngine.ENGINE_HASH);
            try(DataInputStream d=new DataInputStream(new FileInputStream(out))){
                byte[] h=new byte[20];d.readFully(h);
                if(h[0]!=127||h[1]!=69||h[2]!=76||h[3]!=70||h[4]!=2||h[18]!=(byte)183||h[19]!=0)
                    throw new AssertionError("expect a 64-bit AArch64 ELF");
            }
            try {
                NativeEngine.assertHash(out,NativeEngine.ARCHIVE_HASH);
                throw new AssertionError("wrong digest accepted");
            } catch(IOException expected) {}
            System.out.println("PASS: verified exact Google archive and extracted executable, ARM64 ELF and wrong-digest rejection.");
        } finally {out.delete();}
    }
}

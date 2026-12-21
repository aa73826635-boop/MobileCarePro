package com.mobilecare.pro;
public class DirectTest {
    public static void main(String[] args) throws Exception{
        if(!DirectConnection.address("192.168.1.25").equals("192.168.1.25:8765"))throw new Exception("default port");
        if(!DirectConnection.address("10.0.0.1:49210").equals("10.0.0.1:49210"))throw new Exception("explicit port");
        try{DirectConnection.address("8.8.8.8:443");throw new Exception("nonlocal accepted");}catch(IllegalArgumentException expected){}
        Invitation i=DirectConnection.find("1234567",args[0],args[1]);
        if(!i.address.equals(args[0])||!i.verification().equalsIgnoreCase(args[1]))throw new Exception("certificate verification failed");
        String wrong=(args[1].startsWith("0")?"1":"0")+args[1].substring(1);
        try{DirectConnection.find("1234567",args[0],wrong);throw new Exception("wrong fingerprint accepted");}catch(javax.net.ssl.SSLHandshakeException expected){}
        System.out.println("Direct TLS verification: success, wrong fingerprint rejected; no invitation transmitted.");
    }
}

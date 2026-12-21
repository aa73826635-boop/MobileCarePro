package com.mobilecare.pro;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/** LAN discovery never sends the invitation code or user/device information.
 * Replies are unauthenticated candidates, not trusted identities. MainActivity
 * requires a visual certificate check before PinnedClient can use a candidate. */
final class Discovery {
    static final int PORT=8766;
    static List<Invitation> find(String code,String manualIp) throws Exception {
        byte[] nonceBytes=new byte[16];new SecureRandom().nextBytes(nonceBytes);
        StringBuilder nonceBuilder=new StringBuilder();for(byte b:nonceBytes)nonceBuilder.append(String.format(Locale.ROOT,"%02x",b&255));
        String nonce=nonceBuilder.toString();byte[] probe=("MC2?|"+nonce).getBytes(StandardCharsets.US_ASCII);
        Set<InetAddress> targets=new LinkedHashSet<>();
        if(manualIp!=null){if(!Invitation.localAddress(manualIp))throw new IllegalArgumentException("عنوان محلي غير صالح"); targets.add(InetAddress.getByName(manualIp));}
        else {
            targets.add(InetAddress.getByName("255.255.255.255"));
            Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
            while(interfaces!=null&&interfaces.hasMoreElements()){
                NetworkInterface n=interfaces.nextElement();
                try{if(!n.isUp()||n.isLoopback())continue;for(InterfaceAddress a:n.getInterfaceAddresses())if(a.getBroadcast()!=null)targets.add(a.getBroadcast());}catch(SocketException ignored){}
            }
        }
        Map<String,Invitation> found=new LinkedHashMap<>();
        try(DatagramSocket socket=new DatagramSocket()){
            socket.setBroadcast(true);socket.setSoTimeout(220);
            long deadline=System.nanoTime()+3_000_000_000L,nextSend=0;
            while(System.nanoTime()<deadline){
                long now=System.nanoTime();
                if(now>=nextSend){for(InetAddress target:targets)try{socket.send(new DatagramPacket(probe,probe.length,target,PORT));}catch(Exception ignored){}nextSend=now+900_000_000L;}
                byte[] raw=new byte[256];DatagramPacket packet=new DatagramPacket(raw,raw.length);
                try{socket.receive(packet);}catch(SocketTimeoutException e){continue;}
                try {
                    String[] p=new String(raw,0,packet.getLength(),StandardCharsets.US_ASCII).split("\\|",-1);
                    if(p.length!=4||!p[0].equals("MC2!")||!nonce.equals(p[1])||packet.getPort()!=PORT)continue;
                    Invitation invite=Invitation.parse("MC2|"+p[2]+"|"+p[3]+"|"+code);
                    if(!invite.address.substring(0,invite.address.indexOf(':')).equals(packet.getAddress().getHostAddress()))continue;
                    if(manualIp!=null&&!manualIp.equals(packet.getAddress().getHostAddress()))continue;
                    if(found.size()<12)found.put(invite.address+"|"+invite.fingerprint,invite);
                } catch(Exception ignored){}
            }
        }
        return new ArrayList<>(found.values());
    }
}

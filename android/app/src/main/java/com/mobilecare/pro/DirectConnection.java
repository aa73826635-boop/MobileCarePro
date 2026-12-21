package com.mobilecare.pro;

import java.net.*;
import java.security.MessageDigest;
import java.security.cert.*;
import java.util.Locale;
import javax.net.ssl.*;

/** Manual connection does not use broadcast. The owner copies the displayed
 * address and verification label from their own computer. Only a matching
 * valid certificate can complete the TLS probe; no invitation is sent here.
 * PinnedClient subsequently validates the entire certificate and hostname. */
final class DirectConnection {
    static String address(String raw){
        String s=raw.trim();
        if(!s.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}(:[0-9]{1,5})?"))throw new IllegalArgumentException("عنوان IP:PORT غير صالح");
        String[] parts=s.split(":");
        if(!Invitation.localAddress(parts[0]))throw new IllegalArgumentException("عنوان شبكة محلية فقط");
        int port=parts.length==2?Integer.parseInt(parts[1]):8765;
        if(port<1||port>65535)throw new IllegalArgumentException("المنفذ غير صالح");
        return parts[0]+":"+port;
    }
    static String label(String raw){
        String s=raw.trim().replace("-","").replace(" ","").toLowerCase(Locale.ROOT);
        if(!s.matches("[0-9a-f]{16}"))throw new IllegalArgumentException("بصمة من 16 خانة");
        return s;
    }
    static Invitation find(String code,String rawAddress,String rawLabel)throws Exception{
        String endpoint=address(rawAddress), expected=label(rawLabel);
        String[] parts=endpoint.split(":"); String host=parts[0]; int port=Integer.parseInt(parts[1]);
        final String[] full={null};
        X509TrustManager trust=new X509TrustManager(){
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] c,String auth)throws CertificateException{throw new CertificateException("No client certificates");}
            public void checkServerTrusted(X509Certificate[] c,String auth)throws CertificateException{
                try{
                    if(c==null||c.length==0)throw new CertificateException("No identity");
                    X509Certificate cert=c[0];cert.checkValidity();
                    StringBuilder f=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()))f.append(String.format(Locale.ROOT,"%02x",b&255));
                    if(!MessageDigest.isEqual(f.substring(0,16).getBytes("US-ASCII"),expected.getBytes("US-ASCII")))throw new CertificateException("Verification label mismatch");
                    boolean san=false;java.util.Collection<java.util.List<?>> names=cert.getSubjectAlternativeNames();
                    if(names!=null)for(java.util.List<?> n:names)if(n.size()>=2&&Integer.valueOf(7).equals(n.get(0))&&host.equals(n.get(1)))san=true;
                    if(!san)throw new CertificateException("Address does not match certificate");
                    full[0]=f.toString();
                }catch(CertificateException e){throw e;}catch(Exception e){throw new CertificateException(e);}
            }
        };
        SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,new TrustManager[]{trust},null);
        try(Socket tcp=new Socket()){
            tcp.connect(new InetSocketAddress(host,port),3500);
            try(SSLSocket tls=(SSLSocket)ctx.getSocketFactory().createSocket(tcp,host,port,true)){
                tls.setSoTimeout(3500);tls.startHandshake();
                if(full[0]==null)throw new CertificateException("Missing verification");
                return Invitation.parse("MC2|"+endpoint+"|"+full[0]+"|"+Invitation.normalizeCode(code));
            }
        }
    }
}

package com.mobilecare.pro;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;

final class PinnedClient {
    final Invitation invitation;
    final SSLContext ssl;
    volatile String token="";
    PinnedClient(Invitation invite) throws Exception {
        invitation=invite;
        final byte[] expected=new byte[32];
        for(int i=0;i<32;i++) expected[i]=(byte)Integer.parseInt(invite.fingerprint.substring(i*2,i*2+2),16);
        X509TrustManager trust=new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] chain,String authType) throws CertificateException {throw new CertificateException("Client certificates not supported");}
            public void checkServerTrusted(X509Certificate[] chain,String authType) throws CertificateException {
                try {
                    if(chain==null || chain.length<1) throw new CertificateException("Missing certificate");
                    chain[0].checkValidity();
                    byte[] actual=MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded());
                    if(!MessageDigest.isEqual(actual,expected)) throw new CertificateException("Unexpected desktop fingerprint");
                } catch(CertificateException e) {throw e;} catch(Exception e){throw new CertificateException(e);}
            }
        };
        ssl=SSLContext.getInstance("TLS");
        ssl.init(null,new TrustManager[]{trust},null);
    }

    static final class SessionEnded extends Exception {}

    JSONObject post(String path,byte[] bytes,String mime,boolean authorized) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://"+invitation.address+path).openConnection(java.net.Proxy.NO_PROXY);
        c.setSSLSocketFactory(ssl.getSocketFactory()); // Default hostname validation remains enabled.
        c.setInstanceFollowRedirects(false); c.setConnectTimeout(4000); c.setReadTimeout(path.startsWith("/files/")?20000:4000);
        c.setRequestMethod("POST"); c.setDoOutput(true); c.setUseCaches(false);
        c.setRequestProperty("Content-Type",mime);c.setFixedLengthStreamingMode(bytes.length);
        if(authorized)c.setRequestProperty("Authorization","Bearer "+token);
        try {
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();
            if(status==401 || status==403)throw new SessionEnded();
            if(status!=200)throw new java.io.IOException("HTTP "+status);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] chunk=new byte[1024]; int n;
                while((n=in.read(chunk))!=-1){if(out.size()+n>(path.startsWith("/files/")?15*1024*1024:8192))throw new java.io.IOException("Large response");out.write(chunk,0,n);}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }

    JSONObject json(String path,JSONObject json,boolean authorized)throws Exception {
        return post(path,json.toString().getBytes(StandardCharsets.UTF_8),"application/json",authorized);
    }
}

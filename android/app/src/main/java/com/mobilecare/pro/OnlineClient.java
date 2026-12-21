package com.mobilecare.pro;

import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import android.util.Base64;

/** Screen-only transport. The relay never receives the decryption key. */
final class OnlineClient {
    private static final String BASE="https://mobilecare-pairing-beta.onrender.com/v2";
    final String id, token, peerKey, verification;
    private final SecretKeySpec key;
    private long seq;
    private static OnlineClient handoff;
    static synchronized boolean offer(OnlineClient c){if(handoff!=null)return false;handoff=c;return true;}
    static synchronized OnlineClient take(){OnlineClient c=handoff;handoff=null;return c;}
    static synchronized void discard(OnlineClient c){if(handoff==c)handoff=null;}
    private static byte[] utf(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static byte[] hmac(byte[] k,byte[] v)throws Exception{
        Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(k,"HmacSHA256"));return m.doFinal(v);
    }
    private static byte[] expand(byte[] prk,String label)throws Exception{
        ByteArrayOutputStream a=new ByteArrayOutputStream();a.write(utf(label));a.write(1);return hmac(prk,a.toByteArray());
    }
    private static JSONObject request(String path,String token,JSONObject body,int timeout)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(timeout);c.setReadTimeout(timeout);c.setUseCaches(false);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
        if(token!=null)c.setRequestProperty("Authorization","Bearer "+token);
        byte[] data=utf(body.toString());c.setFixedLengthStreamingMode(data.length);
        try{
            try(OutputStream os=c.getOutputStream()){os.write(data);}
            int status=c.getResponseCode();if(status<200||status>=300)throw new IOException("Session rejected");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){if(b.size()+n>4096)throw new IOException("Response too large");b.write(buf,0,n);}
                return new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    static OnlineClient join(String code)throws Exception{
        KeyPairGenerator gen=KeyPairGenerator.getInstance("EC");gen.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair=gen.generateKeyPair();
        String pub=Base64.encodeToString(pair.getPublic().getEncoded(),Base64.NO_WRAP);
        JSONObject r=request("/join",null,new JSONObject().put("code",code).put("consent",true).put("publicKey",pub),75000);
        return new OnlineClient(pair,r);
    }
    private OnlineClient(KeyPair pair,JSONObject r)throws Exception{
        id=r.getString("id");token=r.getString("token");peerKey=r.getString("peerKey");
        if(!id.matches("[0-9a-f]{64}")||!token.matches("[0-9a-f]{64}")||peerKey.length()>160)throw new IOException("Invalid pairing response");
        PublicKey p=KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.decode(peerKey,Base64.DEFAULT)));
        KeyAgreement ka=KeyAgreement.getInstance("ECDH");ka.init(pair.getPrivate());ka.doPhase(p,true);
        byte[] shared=ka.generateSecret();
        byte[] salt=MessageDigest.getInstance("SHA-256").digest(utf("MobileCare screen v1:"+id));
        byte[] prk=hmac(salt,shared);
        key=new SecretKeySpec(expand(prk,"screen-key"),"AES");
        byte[] v=expand(prk,"verify");StringBuilder label=new StringBuilder();
        for(int i=0;i<8;i++){if(i>0&&i%2==0)label.append('-');label.append(String.format(java.util.Locale.ROOT,"%02X",v[i]&255));}
        verification=label.toString();
        java.util.Arrays.fill(shared,(byte)0);java.util.Arrays.fill(prk,(byte)0);
    }
    private JSONObject call(String path,JSONObject x)throws Exception{return request(path,token,x.put("id",id),8000);}
    void approve()throws Exception{JSONObject r=call("/approve",new JSONObject().put("consent",true).put("peerKey",peerKey));checkPeer(r);}
    private void checkPeer(JSONObject r)throws IOException{if(!peerKey.equals(r.optString("peerKey")))throw new IOException("Peer changed");}
    boolean paired()throws Exception{
        JSONObject r=call("/status",new JSONObject());checkPeer(r);
        String status=r.getString("status");if(!status.equals("pending")&&!status.equals("paired"))throw new IOException("Invalid status");
        return "paired".equals(status)&&r.optBoolean("localApproved")&&r.optBoolean("peerApproved");
    }
    void send(byte[] jpeg)throws Exception{
        if(jpeg.length>200000)throw new IOException("Frame too large");
        long n=++seq;byte[] nonce=ByteBuffer.allocate(12).putInt(0).putLong(n).array();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,nonce));
        c.updateAAD(utf(id+":"+n));String data=Base64.encodeToString(c.doFinal(jpeg),Base64.NO_WRAP);
        call("/frame",new JSONObject().put("seq",n).put("data",data));
    }
    void close(){try{call("/close",new JSONObject());}catch(Exception ignored){}}
}

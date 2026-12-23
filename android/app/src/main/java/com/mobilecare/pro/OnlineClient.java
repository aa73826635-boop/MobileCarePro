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

/** Attended screen and explicit single-file exchange. Separate authenticated keys for each direction. */
final class OnlineClient {
    private static final String BASE="https://mobilecare-pairing-beta.onrender.com/v2";
    final String id, token, peerKey, verification;
    private final SecretKeySpec key,shareOut,shareIn,workKey;
    static final int MAX_SHARE=512*1024;
    private long shareSeq,receivedSeq;
    volatile boolean sharing,workshopSupported;
    static final class FileOffer {
        final long seq; final String name; final byte[] bytes;
        FileOffer(long seq,String name,byte[] bytes){this.seq=seq;this.name=name;this.bytes=bytes;}
    }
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
                while((n=in.read(buf))!=-1){if(b.size()+n>(path.equals("/share-peek")?730000:4096))throw new IOException("Response too large");b.write(buf,0,n);}
                return new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    static OnlineClient join(String code)throws Exception{
        KeyPairGenerator gen=KeyPairGenerator.getInstance("EC");gen.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair=gen.generateKeyPair();
        String pub=Base64.encodeToString(pair.getPublic().getEncoded(),Base64.NO_WRAP);
        JSONObject r=request("/join",null,new JSONObject().put("code",code).put("consent",true).put("publicKey",pub).put("share",true).put("workspace",true),75000);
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
        shareOut=new SecretKeySpec(expand(prk,"share-phone-to-pc"),"AES");
        shareIn=new SecretKeySpec(expand(prk,"share-pc-to-phone"),"AES");
        workKey=new SecretKeySpec(expand(prk,"workshop-pc-state"),"AES");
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
        sharing=r.optBoolean("shareEnabled");workshopSupported=r.optBoolean("workspaceSupported");
        return "paired".equals(status)&&r.optBoolean("localApproved")&&r.optBoolean("peerApproved");
    }
    void send(byte[] jpeg)throws Exception{
        if(jpeg.length>200000)throw new IOException("Frame too large");
        long n=++seq;byte[] nonce=ByteBuffer.allocate(12).putInt(0).putLong(n).array();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,nonce));
        c.updateAAD(utf(id+":"+n));String data=Base64.encodeToString(c.doFinal(jpeg),Base64.NO_WRAP);
        call("/frame",new JSONObject().put("seq",n).put("data",data));
    }
    private static String safeName(String name){
        if(name==null||name.isEmpty()||name.equals(".")||name.equals("..")||name.length()>128||name.indexOf('/')>=0||name.indexOf('\\')>=0)throw new IllegalArgumentException("Invalid file name");
        for(int i=0;i<name.length();i++){char c=name.charAt(i);if(Character.isISOControl(c)||Character.getType(c)==Character.FORMAT)throw new IllegalArgumentException("Invalid file name");}
        return name;
    }
    private byte[] cryptShare(int mode,SecretKeySpec sk,String direction,long n,byte[] data)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce=ByteBuffer.allocate(12).putInt(0).putLong(n).array();
        c.init(mode,sk,new GCMParameterSpec(128,nonce));c.updateAAD(utf(id+":share:"+direction+":"+n));return c.doFinal(data);
    }
    synchronized void offerFile(String name,byte[] data)throws Exception{
        if(!sharing||data.length>MAX_SHARE)throw new IOException("File sharing unavailable");
        byte[] fname=utf(safeName(name));if(fname.length>255)throw new IOException("Invalid name");
        byte[] plain=ByteBuffer.allocate(2+fname.length+data.length).putShort((short)fname.length).put(fname).put(data).array();
        long n=++shareSeq;if(n>10000)throw new IOException("Transfer limit");
        byte[] sealed=cryptShare(Cipher.ENCRYPT_MODE,shareOut,"phone-to-pc",n,plain);
        call("/share-put",new JSONObject().put("seq",n).put("data",Base64.encodeToString(sealed,Base64.NO_WRAP)));
    }
    synchronized FileOffer peekFile()throws Exception{
        if(!sharing)throw new IOException("File sharing unavailable");
        JSONObject r=call("/share-peek",new JSONObject());if(r.isNull("data"))return null;
        long n=r.getLong("seq");String enc=r.getString("data");if(n<=receivedSeq||n>10000||enc.length()>701000)throw new IOException("Invalid offer");
        byte[] plain=cryptShare(Cipher.DECRYPT_MODE,shareIn,"pc-to-phone",n,Base64.decode(enc,Base64.DEFAULT));
        if(plain.length<3||plain.length>MAX_SHARE+257)throw new IOException("Invalid file");
        ByteBuffer buffer=ByteBuffer.wrap(plain);int size=buffer.getShort()&65535;
        if(size<1||size>255||buffer.remaining()<size||buffer.remaining()-size>MAX_SHARE)throw new IOException("Invalid offer");
        byte[] name=new byte[size];buffer.get(name);byte[] bytes=new byte[buffer.remaining()];buffer.get(bytes);
        return new FileOffer(n,safeName(new String(name,StandardCharsets.UTF_8)),bytes);
    }
    synchronized void discardFile(long n)throws Exception{call("/share-discard",new JSONObject().put("seq",n));receivedSeq=Math.max(receivedSeq,n);}
    static final class WorkState {
        final long seq; final String tab,note; final int checks;
        WorkState(long seq,String tab,String note,int checks){this.seq=seq;this.tab=tab;this.note=note;this.checks=checks;}
    }
    void workEnable(String epoch)throws Exception {
        if(!workshopSupported||!epoch.matches("[0-9a-f]{32}"))throw new IOException("Workshop unavailable");
        call("/work-enable",new JSONObject().put("epoch",epoch).put("consent",true));
    }
    WorkState workPoll(String epoch,long after,long ack)throws Exception {
        JSONObject r=call("/work-poll",new JSONObject().put("epoch",epoch).put("after",after).put("ack",ack));
        if(r.isNull("data"))return null;
        long n=r.getLong("seq");String enc=r.getString("data");if(n<=after||n>10000||enc.length()>2048)throw new IOException("Invalid state");
        byte[] nonce=ByteBuffer.allocate(12).putInt(0).putLong(n).array();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,workKey,new GCMParameterSpec(128,nonce));
        cipher.updateAAD(utf(id+":workshop:"+epoch+":"+n));byte[] raw=cipher.doFinal(Base64.decode(enc,Base64.DEFAULT));
        if(raw.length>1400)throw new IOException("Invalid state");
        JSONObject s=new JSONObject(new String(raw,StandardCharsets.UTF_8));String tab=s.getString("tab"),note=s.getString("note");int checks=s.getInt("checks");
        if(s.length()!=3||!(tab.equals("checklist")||tab.equals("notes")||tab.equals("help"))||utf(note).length>600||checks<0||checks>7)throw new IOException("Invalid state");
        for(int i=0;i<note.length();i++){char ch=note.charAt(i);if((Character.isISOControl(ch)&&ch!='\n'&&ch!='\t')||Character.getType(ch)==Character.FORMAT)throw new IOException("Invalid note");}
        return new WorkState(n,tab,note,checks);
    }
    void workStop(String epoch)throws Exception {call("/work-stop",new JSONObject().put("epoch",epoch));}
    void close(){try{call("/close",new JSONObject());}catch(Exception ignored){}}
}

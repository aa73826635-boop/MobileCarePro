package com.mobilecare.pro;
import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.util.*;

final class FolderAccess {
    private static final int MAX=10*1024*1024;
    private final ContentResolver resolver;
    private final Uri tree, root;
    private final Map<String,Item> items=new HashMap<>();
    private static final class Item{
        final Uri uri; final String name;
        Item(Uri uri,String name){this.uri=uri;this.name=name;}
    }
    FolderAccess(ContentResolver c,Uri selected){
        resolver=c;tree=selected;root=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
    }
    private static boolean safeName(String n){
        return n!=null&&!n.isEmpty()&&!n.equals(".")&&!n.equals("..")&&n.length()<=180&&!n.contains("/")&&!n.contains("\\")&&!n.contains("\n")&&!n.contains("\r")&&!n.contains("\0");
    }
    private JSONArray list()throws Exception{
        items.clear(); JSONArray result=new JSONArray();
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        String[] columns={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE};
        try(Cursor c=resolver.query(children,columns,null,null,null)){
            if(c==null)throw new IOException("Folder unavailable");
            while(c.moveToNext() && result.length()<150){
                if(Document.MIME_TYPE_DIR.equals(c.getString(2)))continue;
                String name=c.getString(1);if(!safeName(name))continue;
                String id=UUID.randomUUID().toString();
                Uri uri=DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0));
                items.put(id,new Item(uri,name));
                JSONObject row=new JSONObject().put("id",id).put("name",name).put("size",Math.max(0,c.isNull(3)?0:c.getLong(3)));
                result.put(row);
            }
        }
        return result;
    }
    private boolean duplicate(String name)throws Exception{
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        try(Cursor c=resolver.query(children,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c==null)throw new IOException("Folder unavailable");
            while(c.moveToNext())if(name.equalsIgnoreCase(c.getString(0)))return true;
        }return false;
    }
    JSONObject execute(JSONObject job,TouchService.Gate gate){
        String id=job.optString("id","");
        try{
            JSONObject response=new JSONObject().put("id",id);
            if(!gate.stillAllowed())throw new SecurityException("Session ended");
            String kind=job.getString("kind");
            if("list".equals(kind))return response.put("ok",true).put("entries",list());
            if("upload".equals(kind)){
                String name=job.getString("name");
                if(!safeName(name)||duplicate(name))throw new IOException("Invalid or duplicate name");
                String encoded=job.getString("data");
                if(encoded.length()>14*1024*1024)throw new IOException("Too large");
                byte[] data=Base64.decode(encoded,Base64.NO_WRAP);
                if(data.length>MAX||!gate.stillAllowed())throw new IOException("Invalid upload");
                String mime=java.net.URLConnection.guessContentTypeFromName(name);
                Uri dest=DocumentsContract.createDocument(resolver,root,mime==null?"application/octet-stream":mime,name);
                if(dest==null)throw new IOException("Cannot create");
                try(OutputStream out=resolver.openOutputStream(dest,"w")){
                    if(out==null)throw new IOException("Cannot open");
                    for(int i=0;i<data.length;i+=65536){if(!gate.stillAllowed())throw new SecurityException("Stopped");out.write(data,i,Math.min(65536,data.length-i));}
                }catch(Exception e){try{DocumentsContract.deleteDocument(resolver,dest);}catch(Exception ignored){}throw e;}
                return response.put("ok",true).put("entries",list());
            }
            Item item=items.get(job.optString("file_id"));
            if(item==null||!gate.stillAllowed())throw new IOException("Unknown file");
            if("download".equals(kind)){
                try(InputStream in=resolver.openInputStream(item.uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    if(in==null)throw new IOException("Cannot open");
                    byte[] buffer=new byte[65536];int n;
                    while((n=in.read(buffer))!=-1){if(!gate.stillAllowed()||out.size()+n>MAX)throw new IOException("Limit or cancelled");out.write(buffer,0,n);}
                    return response.put("ok",true).put("data",Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP));
                }
            }
            if("rename".equals(kind)){
                String name=job.getString("name");
                if(!safeName(name)||duplicate(name)||!gate.stillAllowed())throw new IOException("Invalid name");
                if(DocumentsContract.renameDocument(resolver,item.uri,name)==null)throw new IOException("Rename failed");
            }else if("delete".equals(kind)){
                if(!gate.stillAllowed()||!DocumentsContract.deleteDocument(resolver,item.uri))throw new IOException("Delete failed");
            }else throw new IOException("Unsupported");
            return response.put("ok",true).put("entries",list());
        }catch(Exception e){try{return new JSONObject().put("id",id).put("ok",false);}catch(Exception impossible){return new JSONObject();}}
    }
}

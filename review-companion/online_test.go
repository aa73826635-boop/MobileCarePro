package main
import (
 "bytes"
 "crypto/ecdh"
 "crypto/rand"
 "encoding/base64"
 "encoding/binary"
 "image"
 "image/jpeg"
 "net/http/httptest"
 "strings"
 "testing"
)
func TestOnlineKeysAndFrames(t *testing.T){
 p,e:=ecdh.P256().GenerateKey(rand.Reader);if e!=nil{t.Fatal(e)}
 g,e:=ecdh.P256().GenerateKey(rand.Reader);if e!=nil{t.Fatal(e)}
 pp,e:=onlinePublic(p);if e!=nil{t.Fatal(e)}
 gp,e:=onlinePublic(g);if e!=nil{t.Fatal(e)}
 id:=strings.Repeat("a",64)
 pc,v1,e:=onlineKeys(p,gp,id);if e!=nil{t.Fatal(e)}
 phone,v2,e:=onlineKeys(g,pp,id);if e!=nil{t.Fatal(e)}
 if v1!=v2||len(v1)!=19{t.Fatal("verification differs")}
 var frame bytes.Buffer
 if e=jpeg.Encode(&frame,image.NewRGBA(image.Rect(0,0,4,4)),nil);e!=nil{t.Fatal(e)}
 nonce:=make([]byte,12);binary.BigEndian.PutUint64(nonce[4:],1)
 raw:=phone.Seal(nil,nonce,frame.Bytes(),[]byte(id+":1"))
 data:=base64.StdEncoding.EncodeToString(raw)
 out,e:=openScreen(pc,id,1,data);if e!=nil||!bytes.Equal(out,frame.Bytes()){t.Fatal("valid frame not decrypted",e)}
 if _,e=openScreen(pc,id,2,data);e==nil{t.Fatal("replay sequence accepted")}
 raw[0]^=1;if _,e=openScreen(pc,id,1,base64.StdEncoding.EncodeToString(raw));e==nil{t.Fatal("modified frame accepted")}
}
func TestOnlineAdminRequiresLocalAdmin(t *testing.T){
 s:=makeState("127.0.0.1:8765",strings.Repeat("0",64))
 r:=httptest.NewRequest("GET","http://127.0.0.1:9000/online/status",nil)
 w:=httptest.NewRecorder();adminHandler(s,"127.0.0.1:9000").ServeHTTP(w,r)
 if w.Code!=403{t.Fatal("online admin is not protected")}
 r.Header.Set("X-MC-Admin",s.admin)
 w=httptest.NewRecorder();adminHandler(s,"127.0.0.1:9000").ServeHTTP(w,r)
 if w.Code!=200{t.Fatal("online admin unavailable")}
}

package main
import("context";"crypto/ecdh";"crypto/rand";"crypto/aes";"crypto/cipher";"bytes";"testing")
func TestManualFileShareCrypto(t *testing.T){
 pc,_:=ecdh.P256().GenerateKey(rand.Reader);phone,_:=ecdh.P256().GenerateKey(rand.Reader);pp,_:=onlinePublic(pc);gp,_:=onlinePublic(phone)
 s,e:=newOnlineShare(context.Background(),pc,gp,"test-session","test-token");if e!=nil{t.Fatal(e)}
 keys,e:=onlineMaterial(phone,pp,"test-session");if e!=nil{t.Fatal(e)}
 a,_:=aes.NewCipher(keys("share-pc-to-phone"));phoneIn,_:=cipher.NewGCM(a)
 plain,e:=sharePack("report.txt",[]byte("selected file"));if e!=nil{t.Fatal(e)}
 sealed:=s.out.Seal(nil,shareNonce(1),plain,shareAAD(s.id,"pc-to-phone",1))
 got,e:=phoneIn.Open(nil,shareNonce(1),sealed,shareAAD(s.id,"pc-to-phone",1));if e!=nil||!bytes.Equal(got,plain){t.Fatal("cross-client key failed",e)}
 if _,e=phoneIn.Open(nil,shareNonce(1),sealed,shareAAD(s.id,"phone-to-pc",1));e==nil{t.Fatal("wrong role accepted")}
 if _,e=phoneIn.Open(nil,shareNonce(2),sealed,shareAAD(s.id,"pc-to-phone",2));e==nil{t.Fatal("changed sequence accepted")}
 name,b,e:=shareUnpack(got);if e!=nil||name!="report.txt"||string(b)!="selected file"{t.Fatal("file envelope mismatch")}
 for _,name:=range []string{"../x","a/b","a\\b","..","a\u202E.exe"}{if _,e:=sharePack(name,nil);e==nil{t.Fatalf("accepted unsafe name %q",name)}}
 if _,e:=sharePack("x",make([]byte,maxShare+1));e==nil{t.Fatal("oversize accepted")}
}

package main

import (
 "context"
 "crypto/aes"
 "crypto/cipher"
 "crypto/ecdh"
 "encoding/base64"
 "encoding/binary"
 "errors"
 "fmt"
 "net/http"
 "strings"
 "sync"
 "time"
 "unicode"
 "unicode/utf8"
)

const maxShare = 512 * 1024
type onlineShare struct {
 mu sync.Mutex
 ctx context.Context
 id, token string
 out,in cipher.AEAD
 tx,rx uint64
}
type offeredFile struct {seq uint64; name string; bytes []byte}
func newOnlineShare(ctx context.Context,key *ecdh.PrivateKey,peer,id,token string)(*onlineShare,error){
 expand,e:=onlineMaterial(key,peer,id);if e!=nil{return nil,e}
 a,e:=aes.NewCipher(expand("share-pc-to-phone"));if e!=nil{return nil,e};out,e:=cipher.NewGCM(a);if e!=nil{return nil,e}
 a,e=aes.NewCipher(expand("share-phone-to-pc"));if e!=nil{return nil,e};in,e:=cipher.NewGCM(a);if e!=nil{return nil,e}
 return &onlineShare{ctx:ctx,id:id,token:token,out:out,in:in},nil
}
func shareName(name string)bool{
 if name==""||name=="."||name==".."||len(name)>255||!utf8.ValidString(name)||strings.ContainsAny(name,"/\\"){return false}
 for _,c:=range name{if unicode.IsControl(c)||unicode.Is(unicode.Cf,c){return false}}
 return true
}
func sharePack(name string,b []byte)([]byte,error){
 if !shareName(name)||len(b)>maxShare{return nil,errors.New("invalid file")}
 raw:=make([]byte,2+len(name)+len(b));binary.BigEndian.PutUint16(raw,uint16(len(name)));copy(raw[2:],name);copy(raw[2+len(name):],b);return raw,nil
}
func shareUnpack(raw []byte)(string,[]byte,error){
 if len(raw)<3||len(raw)>maxShare+257{return "",nil,errors.New("invalid file")}
 n:=int(binary.BigEndian.Uint16(raw));if n<1||n>255||len(raw)<2+n||len(raw)-2-n>maxShare{return "",nil,errors.New("invalid file")}
 name:=string(raw[2:2+n]);if !shareName(name){return "",nil,errors.New("invalid file name")};return name,raw[2+n:],nil
}
func shareNonce(n uint64)[]byte{nonce:=make([]byte,12);binary.BigEndian.PutUint64(nonce[4:],n);return nonce}
func shareAAD(id,dir string,n uint64)[]byte{return []byte(fmt.Sprintf("%s:share:%s:%d",id,dir,n))}
func(s *onlineShare) put(name string,b []byte)error{
 s.mu.Lock();defer s.mu.Unlock()
 raw,e:=sharePack(name,b);if e!=nil{return e};if s.ctx.Err()!=nil{return s.ctx.Err()}
 s.tx++;if s.tx>10000{return errors.New("transfer limit")}
 enc:=base64.StdEncoding.EncodeToString(s.out.Seal(nil,shareNonce(s.tx),raw,shareAAD(s.id,"pc-to-phone",s.tx)))
 _,e=relayCall(s.ctx,"/share-put",s.token,map[string]any{"id":s.id,"seq":s.tx,"data":enc},15*time.Second);return e
}
func(s *onlineShare) peek()(*offeredFile,error){
 s.mu.Lock();defer s.mu.Unlock()
 if s.ctx.Err()!=nil{return nil,s.ctx.Err()}
 r,e:=relayCall(s.ctx,"/share-peek",s.token,map[string]any{"id":s.id},15*time.Second);if e!=nil{return nil,e}
 if r.Data==""{return nil,nil};if r.Seq<=s.rx||r.Seq>10000||len(r.Data)>701000{return nil,errors.New("invalid offer")}
 raw,e:=base64.StdEncoding.DecodeString(r.Data);if e!=nil{return nil,e}
 plain,e:=s.in.Open(nil,shareNonce(r.Seq),raw,shareAAD(s.id,"phone-to-pc",r.Seq));if e!=nil{return nil,e}
 name,b,e:=shareUnpack(plain);if e!=nil{return nil,e};return &offeredFile{r.Seq,name,b},nil
}
func(s *onlineShare) discard(n uint64)error{
 s.mu.Lock();defer s.mu.Unlock()
 if n<=s.rx||n>10000{return errors.New("invalid offer")}
 _,e:=relayCall(s.ctx,"/share-discard",s.token,map[string]any{"id":s.id,"seq":n},8*time.Second)
 if e==nil{s.rx=n};return e
}
func activeShare()*onlineShare{
 s:=onlineSnapshot();if s==nil{return nil};s.mu.Lock();defer s.mu.Unlock();if s.status!="paired"{return nil};return s.share
}
func onlineShareAdmin(w http.ResponseWriter,r *http.Request){
 s:=activeShare();if s==nil{problem(w,409,"file sharing inactive");return}
 switch{
 case r.Method=="POST"&&r.URL.Path=="/online/share/offer":
  m,ok:=jsonLimited(w,r,730000);if !ok{return};if m["consent"]!=true{problem(w,403,"confirm file offer");return}
  name,_:=m["name"].(string);enc,_:=m["data"].(string);if !shareName(name)||len(enc)>base64.StdEncoding.EncodedLen(maxShare){problem(w,400,"file too large or name invalid");return}
  b,e:=base64.StdEncoding.DecodeString(enc);if e!=nil||len(b)>maxShare{problem(w,400,"file invalid");return}
  if e=s.put(name,b);e!=nil{problem(w,409,"offer failed or previous offer pending");return};sendJSON(w,200,map[string]bool{"ok":true})
 case r.Method=="POST"&&r.URL.Path=="/online/share/peek":
  // Only a deliberate click on the local dashboard fetches a pending file; no filesystem access.
  m,ok:=jsonBody(w,r);if !ok{return};if m["consent"]!=true{problem(w,403,"confirm file review");return}
  f,e:=s.peek();if e!=nil{problem(w,409,"offer unavailable");return};if f==nil{sendJSON(w,200,map[string]bool{"available":false});return}
  sendJSON(w,200,map[string]any{"available":true,"seq":f.seq,"name":f.name,"data":base64.StdEncoding.EncodeToString(f.bytes),"bytes":len(f.bytes)})
 case r.Method=="POST"&&r.URL.Path=="/online/share/discard":
  m,ok:=jsonBody(w,r);if !ok{return};n,ok:=m["seq"].(float64);if !ok||n<1||n>10000||n!=float64(uint64(n))||m["consent"]!=true{problem(w,400,"confirm discard");return}
  if e:=s.discard(uint64(n));e!=nil{problem(w,409,"offer expired");return};sendJSON(w,200,map[string]bool{"ok":true})
 default:problem(w,404,"not found")
 }
}

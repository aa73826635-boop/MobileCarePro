package main

import (
 "context"
 "crypto/aes"
 "crypto/cipher"
 "crypto/ecdh"
 "encoding/base64"
 "encoding/json"
 "errors"
 "fmt"
 "net/http"
 "regexp"
 "sync"
 "time"
 "unicode"
 "unicode/utf8"
)

// Shared document state only; no system events, paths, commands, or device API.
type workshopState struct {
 Tab string `json:"tab"`
 Note string `json:"note"`
 Checks int `json:"checks"`
}
func (w workshopState) valid() bool {
 if w.Tab!="checklist"&&w.Tab!="notes"&&w.Tab!="help" {return false}
 if w.Checks<0||w.Checks>7||!utf8.ValidString(w.Note)||len(w.Note)>600{return false}
 for _,r:=range w.Note {if (unicode.IsControl(r)&&r!='\n'&&r!='\t')||unicode.Is(unicode.Cf,r){return false}}
 return true
}
var epochPattern=regexp.MustCompile("^[0-9a-f]{32}$")
type onlineWorkshop struct {
 mu sync.Mutex
 ctx context.Context
 id,token,epoch string
 seen time.Time
 ack,tx uint64
 key cipher.AEAD
}
func newWorkshop(ctx context.Context,k *ecdh.PrivateKey,peer,id,tok string)(*onlineWorkshop,error){
 expand,e:=onlineMaterial(k,peer,id);if e!=nil{return nil,e};b,e:=aes.NewCipher(expand("workshop-pc-state"));if e!=nil{return nil,e};a,e:=cipher.NewGCM(b);if e!=nil{return nil,e};return &onlineWorkshop{ctx:ctx,id:id,token:tok,key:a},nil
}
func(w *onlineWorkshop) observe(epoch string,ack uint64){
 w.mu.Lock();defer w.mu.Unlock()
 if !epochPattern.MatchString(epoch){w.epoch="";w.ack=0;return}
 w.epoch=epoch;w.ack=ack;w.seen=time.Now()
}
func(w *onlineWorkshop) ready()(bool,uint64){
 if w==nil{return false,0}
 w.mu.Lock();defer w.mu.Unlock()
 return w.ctx.Err()==nil&&w.epoch!=""&&time.Since(w.seen)<4*time.Second,w.ack
}
func workshopAAD(id,epoch string,n uint64)[]byte{return []byte(fmt.Sprintf("%s:workshop:%s:%d",id,epoch,n))}
func(w *onlineWorkshop) put(state workshopState)(uint64,error){
 w.mu.Lock();defer w.mu.Unlock()
 if !state.valid()||w.ctx.Err()!=nil||w.epoch==""||time.Since(w.seen)>=4*time.Second{return 0,errors.New("workshop not active")}
 b,e:=json.Marshal(state);if e!=nil||len(b)>1400{return 0,errors.New("state too large")}
 w.tx++;if w.tx>10000{return 0,errors.New("workshop limit")}
 sealed:=w.key.Seal(nil,shareNonce(w.tx),b,workshopAAD(w.id,w.epoch,w.tx))
 _,e=relayCall(w.ctx,"/work-put",w.token,map[string]any{"id":w.id,"epoch":w.epoch,"seq":w.tx,"data":base64.StdEncoding.EncodeToString(sealed)},8*time.Second)
 if e!=nil{return 0,e};return w.tx,nil
}
func workspaceAdmin(w http.ResponseWriter,r *http.Request){
 if r.Method!="POST"||r.URL.Path!="/online/workshop/update"{problem(w,404,"not found");return}
 s:=onlineSnapshot();if s==nil{problem(w,409,"no active workshop");return}
 s.mu.Lock();work:=s.workshop;paired:=s.status=="paired";s.mu.Unlock()
 if !paired||work==nil{problem(w,409,"no active workshop");return}
 m,ok:=jsonLimited(w,r,4096);if !ok{return}
 if m["consent"]!=true||len(m)!=4{problem(w,400,"invalid workspace state");return}
 tab,tok:=m["tab"].(string);note,nok:=m["note"].(string);checks,cok:=m["checks"].(float64)
 if !tok||!nok||!cok||checks<0||checks>7||checks!=float64(int(checks)){problem(w,400,"invalid workspace state");return}
 n,e:=work.put(workshopState{tab,note,int(checks)});if e!=nil{problem(w,409,"workspace stopped or invalid state");return}
 sendJSON(w,200,map[string]any{"ok":true,"seq":n})
}

package main

import (
 "bytes"
 "context"
 "crypto/aes"
 "crypto/cipher"
 "crypto/ecdh"
 "crypto/ecdsa"
 "crypto/hmac"
 "crypto/rand"
 "crypto/sha256"
 "crypto/x509"
 "encoding/base64"
 "encoding/binary"
 "encoding/hex"
 "encoding/json"
 "errors"
 "fmt"
 "image/jpeg"
 "io"
 "net/http"
 "strings"
 "sync"
 "time"
)
const relayURL="https://mobilecare-pairing-beta.onrender.com/v2"
var onlineHTTP=&http.Client{CheckRedirect:func(*http.Request,[]*http.Request)error{return http.ErrUseLastResponse}}
type relayReply struct {
 ID string `json:"id"`
 Code string `json:"code"`
 Token string `json:"token"`
 Status string `json:"status"`
 PeerKey string `json:"peerKey"`
 LocalApproved bool `json:"localApproved"`
 ShareEnabled bool `json:"shareEnabled"`
 WorkSupported bool `json:"workspaceSupported"`
 WorkEpoch string `json:"workspaceEpoch"`
 WorkAck uint64 `json:"workspaceAck"`
 ExpiresAt int64 `json:"expiresAt"`
 Seq uint64 `json:"seq"`
 Data string `json:"data"`
}
func relayCall(ctx context.Context,path,tok string,payload map[string]any,timeout time.Duration)(relayReply,error){
 var out relayReply
 ctx,cancel:=context.WithTimeout(ctx,timeout);defer cancel()
 b,e:=json.Marshal(payload);if e!=nil{return out,e}
 req,e:=http.NewRequestWithContext(ctx,"POST",relayURL+path,bytes.NewReader(b));if e!=nil{return out,e}
 req.Header.Set("Content-Type","application/json");if tok!=""{req.Header.Set("Authorization","Bearer "+tok)}
 res,e:=onlineHTTP.Do(req);if e!=nil{return out,e};defer res.Body.Close()
 if res.StatusCode<200||res.StatusCode>=300{return out,fmt.Errorf("relay status %d",res.StatusCode)}
 b,e=io.ReadAll(io.LimitReader(res.Body,730000));if e!=nil{return out,e};e=json.Unmarshal(b,&out);return out,e
}
func onlinePublic(k *ecdh.PrivateKey)(string,error){
 der,e:=x509.MarshalPKIXPublicKey(k.PublicKey());return base64.StdEncoding.EncodeToString(der),e
}
func onlineMaterial(k *ecdh.PrivateKey,peer,id string)(func(string)[]byte,error){
 b,e:=base64.StdEncoding.DecodeString(peer);if e!=nil{return nil,e}
 p,e:=x509.ParsePKIXPublicKey(b);if e!=nil{return nil,e}
 var pub *ecdh.PublicKey
 switch v:=p.(type){case *ecdsa.PublicKey:pub,e=v.ECDH();case *ecdh.PublicKey:pub=v;default:e=errors.New("invalid peer")}
 if e!=nil||pub==nil||pub.Curve()!=ecdh.P256(){return nil,errors.New("invalid P256 peer")}
 shared,e:=k.ECDH(pub);if e!=nil{return nil,e}
 salt:=sha256.Sum256([]byte("MobileCare screen v1:"+id))
 m:=hmac.New(sha256.New,salt[:]);m.Write(shared);prk:=m.Sum(nil)
 expand:=func(label string)[]byte{h:=hmac.New(sha256.New,prk);h.Write([]byte(label));h.Write([]byte{1});return h.Sum(nil)}
 return expand,nil
}
func onlineKeys(k *ecdh.PrivateKey,peer,id string)(cipher.AEAD,string,error){
 expand,e:=onlineMaterial(k,peer,id);if e!=nil{return nil,"",e}
 block,e:=aes.NewCipher(expand("screen-key"));if e!=nil{return nil,"",e}
 a,e:=cipher.NewGCM(block);v:=strings.ToUpper(hex.EncodeToString(expand("verify")[:8]));return a,v[:4]+"-"+v[4:8]+"-"+v[8:12]+"-"+v[12:],e
}
func openScreen(a cipher.AEAD,id string,seq uint64,data string)([]byte,error){
 if seq==0||seq>100000||len(data)>280000{return nil,errors.New("invalid frame")}
 b,e:=base64.StdEncoding.DecodeString(data);if e!=nil{return nil,e}
 nonce:=make([]byte,12);binary.BigEndian.PutUint64(nonce[4:],seq)
 b,e=a.Open(nil,nonce,b,[]byte(fmt.Sprintf("%s:%d",id,seq)));if e!=nil{return nil,e}
 if len(b)>200000{return nil,errors.New("large frame")}
 c,e:=jpeg.DecodeConfig(bytes.NewReader(b));if e!=nil||c.Width<1||c.Height<1||c.Width>1920||c.Height>1920{return nil,errors.New("invalid JPEG")}
 return b,nil
}
type onlineScreen struct {
 mu sync.Mutex
 closed bool
 cancel context.CancelFunc
 approve chan string
 code,verification,status,note string
 expires int64
 seq uint64
 frame []byte
 share *onlineShare
 workshop *onlineWorkshop
}
var onlineMu sync.Mutex
var currentOnline *onlineScreen
func onlineSnapshot()(s *onlineScreen){onlineMu.Lock();defer onlineMu.Unlock();return currentOnline}
// Local revocation must not wait for a network round trip. Once closed, a
// delayed relay response cannot publish another frame or revive this session.
func (s *onlineScreen) clearLocked(){
 s.code="";s.verification="";s.frame=nil;s.share=nil;s.workshop=nil;s.seq=0;s.expires=0
}
func (s *onlineScreen) finishLocal(status,note string){
 s.mu.Lock()
 if s.closed{s.mu.Unlock();return}
 s.closed=true;s.clearLocked();s.status=status;s.note=note
 cancel:=s.cancel;s.mu.Unlock()
 if cancel!=nil{cancel()}
}
func (s *onlineScreen) stopLocal(){
 s.finishLocal("ended","تم إنهاء الجلسة")
}
func (s *onlineScreen) update(status,note string){
 if status=="error"{s.finishLocal(status,note);return}
 s.mu.Lock();defer s.mu.Unlock()
 if !s.closed{s.status=status;s.note=note}
}
func (s *onlineScreen) setFrame(ctx context.Context,seq uint64,b []byte)bool{
 s.mu.Lock();defer s.mu.Unlock()
 if s.closed||ctx.Err()!=nil||s.status!="paired"{return false}
 s.seq=seq;s.frame=b;s.note="مشاركة شاشة مشفّرة • ملفات مختارة يدويًا";return true
}
func (s *onlineScreen) run(ctx context.Context){
 var id,tok string
 defer func(){
  s.finishLocal("ended","تم إنهاء الجلسة")
  if id!=""{_,_=relayCall(context.Background(),"/close",tok,map[string]any{"id":id},3*time.Second)}
 }()
 key,e:=ecdh.P256().GenerateKey(rand.Reader);if e!=nil{s.update("error","تعذر إنشاء مفاتيح التشفير");return}
 pub,e:=onlinePublic(key);if e!=nil{s.update("error","تعذر إنشاء مفاتيح التشفير");return}
 r,e:=relayCall(ctx,"/create","",map[string]any{"consent":true,"publicKey":pub,"share":true,"workspace":true},90*time.Second)
 if e!=nil{s.update("error","تعذر الوصول إلى خادم الإنترنت؛ أعد المحاولة");return}
 id,tok=r.ID,r.Token
 if len(id)!=64||len(tok)!=64||len(r.Code)!=7{s.update("error","استجابة خادم غير صالحة");return}
 s.mu.Lock();if s.closed||ctx.Err()!=nil{s.mu.Unlock();return};s.code=r.Code;s.expires=r.ExpiresAt;s.status="waiting";s.note="أدخل الرمز في تطبيق الهاتف";s.mu.Unlock()
 var peer string
 var a cipher.AEAD
 var verified bool
 var seq uint64
 ticker:=time.NewTicker(time.Second);defer ticker.Stop()
 for{
  select{
  case <-ctx.Done():return
  case label:=<-s.approve:
   s.mu.Lock();match:=s.status=="pending"&&same(label,s.verification);s.mu.Unlock()
   if !match||peer==""{continue}
   _,e=relayCall(ctx,"/approve",tok,map[string]any{"id":id,"consent":true,"peerKey":peer},8*time.Second)
   if e!=nil{s.update("error","تعذرت الموافقة؛ أنشئ دعوة جديدة");return}
   verified=true;s.update("approved","في انتظار موافقة صاحب الهاتف")
  case <-ticker.C:
   if !verified||a==nil{
    r,e=relayCall(ctx,"/status",tok,map[string]any{"id":id},8*time.Second)
    if e!=nil{s.update("error","انتهت الدعوة أو انقطع الاتصال");return}
    if r.Status=="pending"{
     if peer==""{
      peer=r.PeerKey
      var label string
      a,label,e=onlineKeys(key,peer,id);if e!=nil{s.update("error","تعذر التحقق من هوية الهاتف");return}
      s.mu.Lock();if s.closed||ctx.Err()!=nil{s.mu.Unlock();return};s.code="";s.verification=label;s.status="pending";s.note="قارن رمز التحقق مع صاحب الهاتف ثم وافق";s.mu.Unlock()
     }else if r.PeerKey!=peer{s.update("error","تغيرت الهوية؛ أُغلقت الجلسة");return}
    } else if r.Status!="waiting"{s.update("error","لم تتحقق الموافقة المحلية");return}
    continue
   }
   // After our approval, explicitly require both remote approvals before reading data.
   s.mu.Lock();paired:=s.status=="paired";s.mu.Unlock()
   if !paired{
    r,e=relayCall(ctx,"/status",tok,map[string]any{"id":id},8*time.Second)
    if e!=nil||r.PeerKey!=peer{s.update("error","انتهت الدعوة أو تغيرت الهوية");return}
    if r.Status!="paired"{continue}
    var sharing *onlineShare
    if r.ShareEnabled{sharing,e=newOnlineShare(ctx,key,peer,id,tok);if e!=nil{s.update("error","تعذر إنشاء مفاتيح مشاركة الملفات");return}}
    var workshop *onlineWorkshop
    if r.WorkSupported{workshop,e=newWorkshop(ctx,key,peer,id,tok);if e!=nil{s.update("error","تعذر إنشاء مفاتيح مساحة الصيانة");return}}
    s.mu.Lock();if s.closed||ctx.Err()!=nil{s.mu.Unlock();return};s.expires=r.ExpiresAt;s.status="paired";s.share=sharing;s.workshop=workshop;s.note="جلسة دعم عبر الإنترنت • انتظار الشاشة";s.mu.Unlock()
   }
   r,e=relayCall(ctx,"/read",tok,map[string]any{"id":id,"after":seq},8*time.Second)
   if e!=nil{s.update("error","انتهت المشاركة أو انقطع الاتصال");return}
   s.mu.Lock();workshop:=s.workshop;s.mu.Unlock();if workshop!=nil{workshop.observe(r.WorkEpoch,r.WorkAck)}
   if r.Data==""{continue}
   if r.Seq<=seq{s.update("error","رُفضت صورة مكررة");return}
   b,e:=openScreen(a,id,r.Seq,r.Data);if e!=nil{s.update("error","فشل التحقق من تشفير الصورة");return}
   seq=r.Seq;if !s.setFrame(ctx,seq,b){return}
  }
 }
}
func onlineAdmin(w http.ResponseWriter,r *http.Request)bool{
 if !strings.HasPrefix(r.URL.Path,"/online/"){return false}
 if strings.HasPrefix(r.URL.Path,"/online/workshop/"){workspaceAdmin(w,r);return true}
 if strings.HasPrefix(r.URL.Path,"/online/share/"){onlineShareAdmin(w,r);return true}
 switch{
 case r.Method=="POST"&&r.URL.Path=="/online/start":
  onlineMu.Lock();old:=currentOnline;if old!=nil{old.stopLocal()}
  ctx,cancel:=context.WithCancel(context.Background())
  s:=&onlineScreen{cancel:cancel,approve:make(chan string,1),status:"connecting",note:"جارٍ تشغيل خدمة الإنترنت؛ قد يستغرق ذلك دقيقة"}
  currentOnline=s;onlineMu.Unlock();go s.run(ctx);sendJSON(w,200,map[string]bool{"ok":true})
 case r.Method=="POST"&&r.URL.Path=="/online/stop":
  if s:=onlineSnapshot();s!=nil{s.stopLocal()};sendJSON(w,200,map[string]bool{"ok":true})
 case r.Method=="POST"&&r.URL.Path=="/online/approve":
  s:=onlineSnapshot();m,ok:=jsonBody(w,r);if !ok{return true}
  if s==nil{problem(w,409,"no session");return true}
  label,_:=m["verification"].(string)
  s.mu.Lock();valid:=s.status=="pending"&&same(label,s.verification);s.mu.Unlock()
  if !valid||m["consent"]!=true{problem(w,403,"verify first");return true}
  select{case s.approve<-label:default:};sendJSON(w,200,map[string]bool{"ok":true})
 case r.Method=="GET"&&r.URL.Path=="/online/status":
  s:=onlineSnapshot();if s==nil{sendJSON(w,200,map[string]any{"status":"idle","note":"الربط عبر الإنترنت غير نشط"});return true}
  s.mu.Lock();defer s.mu.Unlock();workReady,workAck:=s.workshop.ready();sendJSON(w,200,map[string]any{"workshop":workReady&&s.status=="paired","workshopAck":workAck,"status":s.status,"note":s.note,"code":s.code,"verification":s.verification,"expires":s.expires,"seq":s.seq,"share":s.share!=nil&&s.status=="paired"})
 case r.Method=="GET"&&r.URL.Path=="/online/frame":
  s:=onlineSnapshot();if s==nil{problem(w,404,"no frame");return true}
  s.mu.Lock();var b []byte;if !s.closed&&s.status=="paired"{b=s.frame};s.mu.Unlock();if len(b)==0{problem(w,404,"no frame");return true};headers(w);w.Header().Set("Content-Type","image/jpeg");_,_=w.Write(b)
 default:problem(w,404,"not found")
 }
 return true
}

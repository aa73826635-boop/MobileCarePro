package main

import (
 "crypto/pbkdf2"
 "crypto/sha256"
 "crypto/subtle"
 "encoding/hex"
 "encoding/json"
 "errors"
 "net/http"
 "os"
 "path/filepath"
 "strings"
 "sync"
 "time"
)

type staffAccount struct {
 Name string `json:"name"`
 Role string `json:"role"`
 Salt string `json:"salt"`
 Hash string `json:"hash"`
}
type staffSession struct{Account staffAccount; Until time.Time}
type staffStore struct{mu sync.Mutex; path string; sessions map[string]staffSession; next time.Time}
var accountsOnce sync.Once
var accounts *staffStore
var accountsErr error
func getAccounts()(*staffStore,error){
 accountsOnce.Do(func(){s,e:=getShop();accountsErr=e;if e==nil{accounts=&staffStore{path:filepath.Join(filepath.Dir(s.path),"staff.json"),sessions:map[string]staffSession{}}}})
 return accounts,accountsErr
}
func(s *staffStore)load()([]staffAccount,error){
 b,e:=os.ReadFile(s.path);if errors.Is(e,os.ErrNotExist){return []staffAccount{},nil};if e!=nil{return nil,e}
 var a []staffAccount;if len(b)>128*1024||json.Unmarshal(b,&a)!=nil||len(a)==0||len(a)>100{return nil,errors.New("ملف الحسابات غير صالح؛ لم يتم تغييره")}
 if a[0].Role!="owner"{return nil,errors.New("حساب المالك غير صالح")}
 for i,x:=range a{
  if !validText(x.Name,100,true)||len(x.Salt)!=32||len(x.Hash)!=64||(i>0&&x.Role!="technician"){return nil,errors.New("حساب غير صالح")}
 }
 return a,nil
}
func staffHash(pass,salt string)(string,error){
 b,e:=hex.DecodeString(salt);if e!=nil||len(b)!=16{return "",errors.New("invalid salt")}
 k,e:=pbkdf2.Key(sha256.New,pass,b,600000,32);if e!=nil{return "",e}
 return hex.EncodeToString(k),nil
}
func(s *staffStore)save(a []staffAccount)error{
 b,e:=json.MarshalIndent(a,"","  ");if e!=nil{return e}
 dir:=filepath.Dir(s.path);if e=os.MkdirAll(dir,0700);e!=nil{return e}
 f,e:=os.CreateTemp(dir,".staff-");if e!=nil{return e};defer os.Remove(f.Name())
 if _,e=f.Write(b);e!=nil{f.Close();return e};if e=f.Sync();e!=nil{f.Close();return e};if e=f.Close();e!=nil{return e};return os.Rename(f.Name(),s.path)
}
func(s *staffStore)create(name,pass,role string,actor string)error{
 name=strings.TrimSpace(name)
 if !validText(name,100,true)||!validText(pass,128,true)||len([]rune(pass))<12{return errors.New("الاسم مطلوب وكلمة المرور 12 حرفًا على الأقل")}
 s.mu.Lock();defer s.mu.Unlock()
 a,e:=s.load();if e!=nil{return e}
 if len(a)==0{if role!="owner"{return errors.New("أنشئ المالك أولًا")}}else{if role!="technician"||s.roleLocked(actor).Role!="owner"{return errors.New("يتطلب حساب المالك")}}
 for _,x:=range a{if strings.EqualFold(x.Name,name){return errors.New("الاسم مستخدم")}}
 if len(a)>=100{return errors.New("عدد الحسابات الأقصى")}
 x:=staffAccount{Name:name,Role:role,Salt:secret(16)}
 x.Hash,e=staffHash(pass,x.Salt);if e!=nil{return e}
 return s.save(append(a,x))
}
func(s *staffStore)roleLocked(key string) staffAccount{
 x,ok:=s.sessions[key];if !ok||!time.Now().Before(x.Until){delete(s.sessions,key);return staffAccount{}}
 return x.Account
}
func(s *staffStore)login(name,pass string)(string,staffAccount,error){
 s.mu.Lock();defer s.mu.Unlock()
 if !validText(name,100,true)||!validText(pass,128,true)||time.Now().Before(s.next){return "",staffAccount{},errors.New("انتظر قبل إعادة المحاولة")}
 s.next=time.Now().Add(2*time.Second)
 a,e:=s.load();if e!=nil{return "",staffAccount{},e}
 var match staffAccount
 for _,x:=range a{if strings.EqualFold(x.Name,strings.TrimSpace(name)){match=x;break}}
 salt:=match.Salt;if salt==""{salt=strings.Repeat("0",32)}
 h,e:=staffHash(pass,salt)
 if e!=nil||subtle.ConstantTimeCompare([]byte(h),[]byte(match.Hash))!=1{return "",staffAccount{},errors.New("اسم المستخدم أو كلمة المرور غير صحيح")}
 for k,x:=range s.sessions{if !time.Now().Before(x.Until)||x.Account.Name==match.Name{delete(s.sessions,k)}}
 if len(s.sessions)>=100{return "",staffAccount{},errors.New("عدد الجلسات الأقصى")}
 k:=secret(32);s.sessions[k]=staffSession{match,time.Now().Add(8*time.Hour)};return k,match,nil
}
func(s *staffStore)access(key string)(bool,staffAccount,error){
 s.mu.Lock();defer s.mu.Unlock();a,e:=s.load();if e!=nil{return false,staffAccount{},e}
 if len(a)==0{return false,staffAccount{Role:"owner"},nil}
 return true,s.roleLocked(key),nil
}
func staffAdmin(w http.ResponseWriter,r *http.Request)bool{
 if !strings.HasPrefix(r.URL.Path,"/ultimate/staff/"){return false}
 s,e:=getAccounts();if e!=nil{problem(w,500,"تعذر فتح الحسابات");return true}
 key:=r.Header.Get("X-MC-Staff")
 switch {
 case r.Method=="GET"&&r.URL.Path=="/ultimate/staff/status":
  enabled,a,e:=s.access(key);if e!=nil{problem(w,500,e.Error());return true};sendJSON(w,200,map[string]any{"enabled":enabled,"name":a.Name,"role":a.Role})
 case r.Method=="POST"&&r.URL.Path=="/ultimate/staff/setup":
  var x struct{Name string `json:"name"`;Password string `json:"password"`};if !decodeSmall(w,r,&x){return true}
  if e=s.create(x.Name,x.Password,"owner","");e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,map[string]bool{"ok":true})
 case r.Method=="POST"&&r.URL.Path=="/ultimate/staff/login":
  var x struct{Name string `json:"name"`;Password string `json:"password"`};if !decodeSmall(w,r,&x){return true}
  k,a,e:=s.login(x.Name,x.Password);if e!=nil{problem(w,403,e.Error());return true};sendJSON(w,200,map[string]string{"token":k,"name":a.Name,"role":a.Role})
 case r.Method=="POST"&&r.URL.Path=="/ultimate/staff/add":
  var x struct{Name string `json:"name"`;Password string `json:"password"`};if !decodeSmall(w,r,&x){return true}
  if e=s.create(x.Name,x.Password,"technician",key);e!=nil{problem(w,403,e.Error());return true};sendJSON(w,200,map[string]bool{"ok":true})
 case r.Method=="POST"&&r.URL.Path=="/ultimate/staff/logout":
  s.mu.Lock();delete(s.sessions,key);s.mu.Unlock();sendJSON(w,200,map[string]bool{"ok":true})
 default:problem(w,404,"not found")
 }
 return true
}
// Technician views are limited to orders assigned to their exact account name.
// No financial, inventory, modification or export privileges are granted.
func technicianOrders(d shopData,name string)shopData{
 out:=shopData{Orders:[]repairOrder{},Stock:[]stockItem{},Technicians:[]string{}}
 for _,x:=range d.Orders{if strings.EqualFold(x.Tech,name){x.Phone="";x.Quote=0;x.Paid=0;x.Cost=0;out.Orders=append(out.Orders,x)}}
 return out
}

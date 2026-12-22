package main

import (
 "bytes"
 "crypto/aes"
 "crypto/cipher"
 "crypto/pbkdf2"
 "crypto/rand"
 "crypto/sha256"
 "encoding/base64"
 "encoding/hex"
 "encoding/json"
 "errors"
 "io"
 "net/http"
 "os"
 "path/filepath"
 "strings"
 "time"
)
const backupMagic = "MCBAK01"
const backupPlainLimit=16*1024*1024
const backupBodyLimit=24*1024*1024
var backupSlots=make(chan struct{},1)
func backupPass(p string)bool{return validText(p,128,true)&&len([]rune(p))>=12}
func backupCipher(p string,salt []byte)(cipher.AEAD,error){
 if !backupPass(p)||len(salt)!=16{return nil,errors.New("كلمة المرور 12 حرفًا على الأقل")}
 key,e:=pbkdf2.Key(sha256.New,p,salt,600000,32);if e!=nil{return nil,e}
 defer clear(key)
 b,e:=aes.NewCipher(key);if e!=nil{return nil,e};return cipher.NewGCM(b)
}
func backupID(id,prefix string)bool{
 if !strings.HasPrefix(id,prefix)||len(id)!=len(prefix)+12{return false};_,e:=hex.DecodeString(id[len(prefix):]);return e==nil
}
func validateBackupData(d shopData)error{
 if len(d.Orders)>maxShopRecords||len(d.Stock)>maxShopRecords||len(d.Technicians)>100{return errors.New("عدد السجلات يتجاوز الحد المسموح")}
 ids,sku,names:=map[string]bool{},map[string]bool{},map[string]bool{}
 for _,o:=range d.Orders{
  if !validateOrder(o)||!backupID(o.ID,"MC-")||ids[strings.ToLower(o.ID)]{return errors.New("طلب غير صالح أو مكرر")}
  c,e:=time.Parse(time.RFC3339Nano,o.Created);if e!=nil{return errors.New("تاريخ إنشاء غير صالح")};u,e:=time.Parse(time.RFC3339Nano,o.Updated);if e!=nil||u.Before(c){return errors.New("تاريخ تعديل غير صالح")}
  ids[strings.ToLower(o.ID)]=true
 }
 for _,x:=range d.Stock{
  k:=strings.ToLower(strings.TrimSpace(x.SKU));id:=strings.ToLower(x.ID)
  if !validateStock(x)||!backupID(x.ID,"ST-")||ids[id]||sku[k]{return errors.New("صنف غير صالح أو مكرر")}
  ids[id]=true;sku[k]=true
 }
 for _,n:=range d.Technicians{k:=strings.ToLower(strings.TrimSpace(n));if !validText(n,100,true)||names[k]{return errors.New("اسم فني غير صالح أو مكرر")};names[k]=true}
 return nil
}
func sealBackup(d shopData,p string)(string,error){
 if !backupPass(p){return "",errors.New("كلمة المرور 12 حرفًا على الأقل")}
 if e:=validateBackupData(d);e!=nil{return "",e}
 plain,e:=json.Marshal(d);if e!=nil||len(plain)>backupPlainLimit{return "",errors.New("حجم البيانات يتجاوز الحد")}
 salt:=make([]byte,16);if _,e=rand.Read(salt);e!=nil{return "",e}
 a,e:=backupCipher(p,salt);if e!=nil{return "",e}
 nonce:=make([]byte,a.NonceSize());if _,e=rand.Read(nonce);e!=nil{return "",e}
 header:=append(append([]byte(backupMagic),salt...),nonce...)
 enc:=a.Seal(nil,nonce,plain,header)
 return base64.StdEncoding.EncodeToString(append(header,enc...)),nil
}
func openBackup(encoded,p string)(shopData,error){
 d:=shopData{}
 if !backupPass(p)||len(encoded)>base64.StdEncoding.EncodedLen(backupPlainLimit+64){return d,errors.New("نسخة أو كلمة مرور غير صالحة")}
 raw,e:=base64.StdEncoding.Strict().DecodeString(encoded)
 if e!=nil||len(raw)<len(backupMagic)+16+12+16||!bytes.HasPrefix(raw,[]byte(backupMagic)){return d,errors.New("صيغة النسخة غير صالحة")}
 salt:=raw[len(backupMagic):len(backupMagic)+16];a,e:=backupCipher(p,salt);if e!=nil{return d,e}
 end:=len(backupMagic)+16+a.NonceSize();nonce:=raw[len(backupMagic)+16:end]
 plain,e:=a.Open(nil,nonce,raw[end:],raw[:end]);if e!=nil||len(plain)>backupPlainLimit{return d,errors.New("كلمة المرور غير صحيحة أو النسخة تالفة")}
 dec:=json.NewDecoder(bytes.NewReader(plain));dec.DisallowUnknownFields()
 if e=dec.Decode(&d);e!=nil{return d,errors.New("بيانات نسخة غير صالحة")};var extra any;if dec.Decode(&extra)!=io.EOF{return d,errors.New("بيانات زائدة")}
 if e=validateBackupData(d);e!=nil{return d,e}
 return d,nil
}
func stateFingerprint(d shopData)string{b,_:=json.Marshal(d);h:=sha256.Sum256(b);return hex.EncodeToString(h[:])}
func textFingerprint(x string)string{h:=sha256.Sum256([]byte(x));return hex.EncodeToString(h[:])}
func writeRecovery(path string,enc string)(string,error){
 dir:=filepath.Join(filepath.Dir(path),"backups")
 if e:=os.MkdirAll(dir,0700);e!=nil{return "",e}
 f,e:=os.CreateTemp(dir,"before-restore-*.mcbak");if e!=nil{return "",e}
 ok:=false;defer func(){f.Close();if !ok{os.Remove(f.Name())}}()
 if _,e=f.WriteString(enc);e!=nil{return "",e};if e=f.Sync();e!=nil{return "",e};if e=f.Close();e!=nil{return "",e};ok=true
 return filepath.Base(f.Name()),nil
}
func backupSummary(d shopData)map[string]int{return map[string]int{"orders":len(d.Orders),"stock":len(d.Stock),"technicians":len(d.Technicians)}}
func(s *shopStore)restoreBackup(d shopData,p,current string)(string,string,error){
 if e:=validateBackupData(d);e!=nil{return "","",e}
 s.mu.Lock();defer s.mu.Unlock()
 old,e:=s.load();if e!=nil{return "","",e}
 if !same(stateFingerprint(old),current){return "","",errors.New("تغيّرت البيانات بعد المعاينة؛ افحص النسخة مجددًا")}
 recovery,e:=sealBackup(old,p);if e!=nil{return "","",e}
 name,e:=writeRecovery(s.path,recovery);if e!=nil{return "","",errors.New("تعذر حفظ النسخة الآمنة قبل الاستعادة؛ لم تُغيّر البيانات")}
 if e=s.save(d);e!=nil{return "","",errors.New("تعذرت الاستعادة؛ النسخة السابقة محفوظة")}
 return name,recovery,nil
}
// Only called after the local administrator and owner gates in ultimateAdmin.
func backupAdmin(s *shopStore,w http.ResponseWriter,r *http.Request)bool{
 if !strings.HasPrefix(r.URL.Path,"/ultimate/backup/"){return false}
 if r.Method!="POST"{problem(w,405,"method");return true}
 select{case backupSlots<-struct{}{}:defer func(){<-backupSlots}();default:problem(w,429,"توجد عملية نسخ جارية");return true}
 _=http.NewResponseController(w).SetWriteDeadline(time.Now().Add(90*time.Second))
 switch r.URL.Path{
 case "/ultimate/backup/export":
  var x struct{Password string `json:"password"`};if !decodeSmall(w,r,&x){return true}
  s.mu.Lock();d,e:=s.load();s.mu.Unlock();if e!=nil{problem(w,400,"تعذر قراءة البيانات");return true}
  b,e:=sealBackup(d,x.Password);if e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,map[string]string{"backup":b})
 case "/ultimate/backup/preview","/ultimate/backup/restore":
  var x struct{Password string `json:"password"`;Backup string `json:"backup"`;Current string `json:"current"`;Digest string `json:"digest"`;Confirm bool `json:"confirm"`}
  b,ok:=body(w,r,backupBodyLimit);if !ok{return true};dec:=json.NewDecoder(bytes.NewReader(b));dec.DisallowUnknownFields();if dec.Decode(&x)!=nil{problem(w,400,"نسخة غير صالحة");return true};var extra any;if dec.Decode(&extra)!=io.EOF{problem(w,400,"نسخة غير صالحة");return true}
  d,e:=openBackup(x.Backup,x.Password);if e!=nil{problem(w,400,e.Error());return true}
  digest:=textFingerprint(x.Backup)
  if r.URL.Path=="/ultimate/backup/preview"{
   s.mu.Lock();old,e:=s.load();s.mu.Unlock();if e!=nil{problem(w,400,"تعذر قراءة البيانات الحالية");return true}
   sendJSON(w,200,map[string]any{"incoming":backupSummary(d),"existing":backupSummary(old),"current":stateFingerprint(old),"digest":digest});return true
  }
  if !x.Confirm||!same(digest,x.Digest){problem(w,400,"معاينة وموافقة مطلوبة");return true}
  name,recovery,e:=s.restoreBackup(d,x.Password,x.Current);if e!=nil{problem(w,409,e.Error());return true}
  sendJSON(w,200,map[string]any{"recoveryName":name,"recovery":recovery,"restored":backupSummary(d)})
 default:problem(w,404,"not found")
 }
 return true
}

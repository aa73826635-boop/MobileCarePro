package main

import (
 "bytes"
 "encoding/json"
 "errors"
 "io"
 "net/http"
 "regexp"
 "strings"
 "time"
)

const ollamaAddress = "http://127.0.0.1:11434"
var aiSlots = make(chan struct{},1)
var localModelName = regexp.MustCompile(`^[a-zA-Z0-9][a-zA-Z0-9_./:-]{0,199}$`)
type localAI struct { base string; client *http.Client }
func newLocalAI() localAI {
 return localAI{ollamaAddress,&http.Client{Transport:&http.Transport{Proxy:nil}, Timeout:90*time.Second,CheckRedirect:func(*http.Request,[]*http.Request)error{return http.ErrUseLastResponse}}}
}
func (a localAI) request(method,path string, obj any, result any) error {
 var b []byte
 if obj!=nil { var e error; b,e=json.Marshal(obj);if e!=nil{return e} }
 req,e:=http.NewRequest(method,a.base+path,bytes.NewReader(b));if e!=nil{return e}
 req.Header.Set("Content-Type","application/json")
 res,e:=a.client.Do(req);if e!=nil{return errors.New("Ollama المحلي غير متاح. شغّله أولًا")}
 defer res.Body.Close()
 if res.StatusCode!=http.StatusOK{return errors.New("تعذرت استجابة النموذج المحلي")}
 raw,e:=io.ReadAll(io.LimitReader(res.Body,1024*1024+1));if e!=nil||len(raw)>1024*1024{return errors.New("استجابة النموذج غير صالحة")}
 if json.Unmarshal(raw,result)!=nil{return errors.New("استجابة النموذج غير صالحة")}
 return nil
}
func (a localAI) models()([]string,error){
 var r struct{Models []struct{Name string `json:"name"`; RemoteModel string `json:"remote_model"`; RemoteHost string `json:"remote_host"`} `json:"models"`}
 if e:=a.request("GET","/api/tags",nil,&r);e!=nil{return nil,e}
 models:=[]string{}
 for _,m:=range r.Models{
  if localModelName.MatchString(m.Name)&&!strings.Contains(strings.ToLower(m.Name),"cloud")&&m.RemoteModel==""&&m.RemoteHost==""&&len(models)<100{models=append(models,m.Name)}
 }
 return models,nil
}
func (a localAI) ask(model,prompt string)(string,error){
 if !validText(prompt,2000,true)||!localModelName.MatchString(model){return "",errors.New("نموذج أو سؤال غير صالح")}
 models,e:=a.models();if e!=nil{return "",e};found:=false
 for _,m:=range models{if m==model{found=true;break}}
 if !found{return "",errors.New("اختر نموذجًا محليًا مثبتًا من القائمة")}
 payload:=map[string]any{"model":model,"stream":false,"messages":[]map[string]string{
  {"role":"system","content":"أنت مساعد تشخيص لصيانة الأجهزة المملوكة أو المفوضة. أجب بالعربية، اطلب الموديل إن لزم، واقترح خطوات آمنة للقراءة أولًا. لا تقترح تجاوز القفل أو FRP أو حماية الحسابات، ولا تنفيذ أوامر أو تنزيل ملفات غير موثوقة أو مسح بيانات دون نسخة احتياطية وموافقة. نبّه إلى عدم اليقين. لن ينفذ البرنامج أي أمر من جوابك."},
  {"role":"user","content":prompt},
 },"options":map[string]any{"num_predict":500}}
 var r struct{Message struct{Content string `json:"content"`} `json:"message"`}
 if e=a.request("POST","/api/chat",payload,&r);e!=nil{return "",e}
 if strings.TrimSpace(r.Message.Content)==""{return "",errors.New("لم يرجع النموذج إجابة")}
 return r.Message.Content,nil
}
func aiAdmin(w http.ResponseWriter,r *http.Request)bool{
 if !strings.HasPrefix(r.URL.Path,"/ultimate/ai/"){return false}
 a:=newLocalAI()
 switch {
 case r.Method=="GET"&&r.URL.Path=="/ultimate/ai/models":
  _ = http.NewResponseController(w).SetWriteDeadline(time.Now().Add(100*time.Second))
  m,e:=a.models();if e!=nil{problem(w,503,e.Error());return true}
  sendJSON(w,200,map[string]any{"models":m})
 case r.Method=="POST"&&r.URL.Path=="/ultimate/ai/ask":
  _ = http.NewResponseController(w).SetWriteDeadline(time.Now().Add(190*time.Second))
  var x struct{Model string `json:"model"`; Prompt string `json:"prompt"`}
  if !decodeSmall(w,r,&x){return true}
  select{case aiSlots<-struct{}{}:defer func(){<-aiSlots}();default:problem(w,429,"هناك تحليل جارٍ");return true}
  s,e:=a.ask(x.Model,x.Prompt);if e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,map[string]string{"answer":s})
 default:problem(w,404,"not found")
 }
 return true
}

package main

import (
 "bytes"
 "context"
 "encoding/json"
 _ "embed"
 "errors"
 "fmt"
 "io"
 "net/http"
 "os"
 "os/exec"
 "path/filepath"
 "runtime"
 "strings"
 "sync"
 "time"
 "unicode/utf8"
)

//go:embed ultimate.html
var ultimatePage string

const maxShopRecords=2000
type repairOrder struct{
 ID string `json:"id"`
 Customer string `json:"customer"`
 Phone string `json:"phone"`
 Device string `json:"device"`
 Problem string `json:"problem"`
 Tech string `json:"tech"`
 Status string `json:"status"`
 Notes string `json:"notes"`
 Quote int64 `json:"quote"`
 Paid int64 `json:"paid"`
 Cost int64 `json:"cost"`
 Warranty string `json:"warranty"`
 Due string `json:"due,omitempty"`
 Before map[string]string `json:"before,omitempty"`
 After map[string]string `json:"after,omitempty"`
 Created string `json:"created"`
 Updated string `json:"updated"`
}
type stockItem struct{
 ID string `json:"id"`
 SKU string `json:"sku"`
 Name string `json:"name"`
 Qty int64 `json:"qty"`
 Cost int64 `json:"cost"`
 Price int64 `json:"price"`
}
type shopData struct{
 Orders []repairOrder `json:"orders"`
 Stock []stockItem `json:"stock"`
 Technicians []string `json:"technicians"`
}
type shopStore struct{mu sync.Mutex; path string}
var shopOnce sync.Once
var shop *shopStore
var shopInitErr error
func getShop()(*shopStore,error){
 shopOnce.Do(func(){var dir string;dir,shopInitErr=os.UserConfigDir();if shopInitErr==nil{shop=&shopStore{path:filepath.Join(dir,"SharmaniTech","MobileCarePro","shop.json")}}})
 return shop,shopInitErr
}
func (s *shopStore) load()(shopData,error){
 d:=shopData{Orders:[]repairOrder{},Stock:[]stockItem{},Technicians:[]string{}}
 f,e:=os.Open(s.path)
 if errors.Is(e,os.ErrNotExist){return d,nil};if e!=nil{return d,e};defer f.Close()
 b,e:=io.ReadAll(io.LimitReader(f,16*1024*1024+1));if e!=nil||len(b)>16*1024*1024{return d,errors.New("data too large")}
 e=json.Unmarshal(b,&d);if e!=nil{return d,e}
 if len(d.Orders)>maxShopRecords||len(d.Stock)>maxShopRecords||len(d.Technicians)>100{return d,errors.New("data limit")}
 if d.Orders==nil{d.Orders=[]repairOrder{}};if d.Stock==nil{d.Stock=[]stockItem{}};if d.Technicians==nil{d.Technicians=[]string{}}
 return d,nil
}
func (s *shopStore) save(d shopData)error{
 b,e:=json.MarshalIndent(d,"","  ");if e!=nil{return e}
 if len(b)>16*1024*1024{return errors.New("data limit")}
 dir:=filepath.Dir(s.path);if e=os.MkdirAll(dir,0700);e!=nil{return e}
 f,e:=os.CreateTemp(dir,".shop-");if e!=nil{return e};tmp:=f.Name();defer os.Remove(tmp)
 if _,e=f.Write(b);e!=nil{f.Close();return e};if e=f.Sync();e!=nil{f.Close();return e};if e=f.Close();e!=nil{return e}
 return os.Rename(tmp,s.path)
}
func validText(x string,n int,required bool)bool{return utf8.ValidString(x)&&utf8.RuneCountInString(x)<=n&&(!required||strings.TrimSpace(x)!="")}
func money(x int64)bool{return x>=0&&x<=100000000}
func validateOrder(x repairOrder)bool{
 if !validText(x.Customer,100,true)||!validText(x.Phone,40,false)||!validText(x.Device,100,true)||!validText(x.Problem,1000,true)||!validText(x.Notes,2000,false)||!validText(x.Tech,100,false)||!money(x.Quote)||!money(x.Paid)||!money(x.Cost)||x.Paid>x.Quote{return false}
 switch x.Status{case "received","diagnosing","waiting","repairing","ready","delivered","cancelled":default:return false}
 for _,d:=range []string{x.Warranty,x.Due}{if d!=""{if _,e:=time.Parse("2006-01-02",d);e!=nil{return false}}}
 if !validChecklist(x.Before)||!validChecklist(x.After){return false}
 return true
}
var checkKeys=map[string]bool{"display":true,"touch":true,"charging":true,"audio":true,"camera":true,"network":true,"buttons":true}
func validChecklist(m map[string]string)bool{
 if len(m)>len(checkKeys){return false}
 for k,v:=range m{if !checkKeys[k]{return false};switch v{case "ok","fault","na","pending":default:return false}}
 return true
}
func validateStock(x stockItem)bool{return validText(x.SKU,50,true)&&validText(x.Name,100,true)&&x.Qty>=0&&x.Qty<=100000&&money(x.Cost)&&money(x.Price)}
func (s *shopStore) upsertOrder(x repairOrder)(repairOrder,error){
 if !validateOrder(x){return x,errors.New("invalid order")}
 s.mu.Lock();defer s.mu.Unlock()
 d,e:=s.load();if e!=nil{return x,e};now:=time.Now().Format(time.RFC3339Nano)
 requestedRevision:=x.Updated; x.Updated=now
 if x.ID==""{
  if len(d.Orders)>=maxShopRecords{return x,errors.New("record limit")}
  x.ID="MC-"+strings.ToUpper(secret(6));x.Created=now;d.Orders=append(d.Orders,x)
 }else{
  found:=false;for i,v:=range d.Orders{if v.ID==x.ID{if requestedRevision!=""&&requestedRevision!=v.Updated{return x,errors.New("تغيّر الطلب منذ فتحه؛ أعد تحميله قبل الحفظ")};x.Created=v.Created;d.Orders[i]=x;found=true;break}}
  if !found{return x,errors.New("order not found")}
 }
 return x,s.save(d)
}
func (s *shopStore) upsertStock(x stockItem)(stockItem,error){
 if !validateStock(x){return x,errors.New("invalid stock")}
 s.mu.Lock();defer s.mu.Unlock()
 d,e:=s.load();if e!=nil{return x,e}
 for _,v:=range d.Stock{if strings.EqualFold(v.SKU,x.SKU)&&v.ID!=x.ID{return x,errors.New("duplicate SKU")}}
 if x.ID==""{
  if len(d.Stock)>=maxShopRecords{return x,errors.New("record limit")}
  x.ID="ST-"+secret(6);d.Stock=append(d.Stock,x)
 }else{
  found:=false;for i,v:=range d.Stock{if v.ID==x.ID{d.Stock[i]=x;found=true;break}};if !found{return x,errors.New("stock not found")}
 }
 return x,s.save(d)
}
func (s *shopStore)addTechnician(name string)error{
 name=strings.TrimSpace(name);if !validText(name,100,true){return errors.New("invalid name")}
 s.mu.Lock();defer s.mu.Unlock();d,e:=s.load();if e!=nil{return e}
 for _,v:=range d.Technicians{if strings.EqualFold(v,name){return nil}}
 if len(d.Technicians)>=100{return errors.New("technician limit")}
 d.Technicians=append(d.Technicians,name);return s.save(d)
}
func decodeSmall(w http.ResponseWriter,r *http.Request,target any)bool{
 b,ok:=body(w,r,32*1024);if !ok{return false}
 dec:=json.NewDecoder(bytes.NewReader(b));dec.DisallowUnknownFields()
 if dec.Decode(target)!=nil{problem(w,400,"invalid fields");return false}
 var extra any;if dec.Decode(&extra)!=io.EOF{problem(w,400,"invalid JSON");return false};return true
}
var diagSlots=make(chan struct{},1)
func powershellDiagnostic(kind string)(string,error){
 if runtime.GOOS!="windows"{return "",errors.New("Windows only")}
 scripts:=map[string]string{
  "system":`$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; $os=Get-CimInstance Win32_OperatingSystem; $c=Get-CimInstance Win32_ComputerSystem; $p=Get-CimInstance Win32_Processor | Select-Object -First 1; [PSCustomObject]@{Windows=$os.Caption;Build=$os.BuildNumber;MemoryGB=[Math]::Round($c.TotalPhysicalMemory/1GB,2);FreeMemoryGB=[Math]::Round($os.FreePhysicalMemory/1MB,2);CPU=$p.Name;CPULoad=$p.LoadPercentage;Manufacturer=$c.Manufacturer;Model=$c.Model}|ConvertTo-Json`,
  "disks":`$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-CimInstance Win32_LogicalDisk -Filter "DriveType=3"|ForEach-Object{[PSCustomObject]@{Drive=$_.DeviceID;TotalGB=[Math]::Round($_.Size/1GB,2);FreeGB=[Math]::Round($_.FreeSpace/1GB,2)}}|ConvertTo-Json -Depth 3`,
  "usb":`$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-PnpDevice -PresentOnly|Where-Object {$_.Class -in @('USB','WPD','AndroidUsbDeviceClass','Ports','Image') -or $_.FriendlyName -match 'Apple|iPhone|Android|Qualcomm|MediaTek|Samsung|Unisoc|Spreadtrum'}|Select-Object -First 100 Status,Class,FriendlyName|ConvertTo-Json -Depth 3`,
  "drivers":`$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-CimInstance Win32_PnPEntity | Where-Object {$_.ConfigManagerErrorCode -ne 0 -and $_.Present -ne $false} | Select-Object -First 100 Name,PNPClass,Manufacturer,ConfigManagerErrorCode,Status | ConvertTo-Json -Depth 3`,
  "iphone":`$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-PnpDevice -PresentOnly | Where-Object {$_.FriendlyName -match 'Apple|iPhone|iPad|iPod'} | Select-Object -First 30 Status,Class,FriendlyName | ConvertTo-Json -Depth 3`,
  "battery":`$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-CimInstance Win32_Battery|Select-Object Name,EstimatedChargeRemaining,BatteryStatus|ConvertTo-Json`,
  "network":`$ErrorActionPreference='Stop'; [Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-NetAdapter|Select-Object -First 20 Name,Status,LinkSpeed|ConvertTo-Json`,
 }
 script,ok:=scripts[kind];if !ok{return "",errors.New("unknown diagnostic")}
 select{case diagSlots<-struct{}{}:defer func(){<-diagSlots}();default:return "",errors.New("diagnostic busy")}
 ctx,cancel:=context.WithTimeout(context.Background(),20*time.Second);defer cancel()
 b,e:=exec.CommandContext(ctx,"powershell.exe","-NoProfile","-NonInteractive","-Command",script).CombinedOutput()
 if len(b)>128*1024{b=b[:128*1024]};if e!=nil{return "",fmt.Errorf("diagnostic unavailable: %w",e)};return string(b),nil
}
func launchTool(kind string)error{
 if runtime.GOOS!="windows"{return errors.New("Windows only")}
 // Absolute fixed commands only. No user-supplied command, arguments or paths.
 switch kind{
 case "storage":return exec.Command("explorer.exe","ms-settings:storagesense").Start()
 case "optionaldrivers":return exec.Command("explorer.exe","ms-settings:windowsupdate-optionalupdates").Start()
 case "update":return exec.Command("explorer.exe","ms-settings:windowsupdate").Start()
 case "network":return exec.Command("explorer.exe","ms-settings:network-status").Start()
 case "apps":return exec.Command("explorer.exe","ms-settings:appsfeatures").Start()
 case "devices":return exec.Command("mmc.exe","devmgmt.msc").Start()
 case "task":return exec.Command("taskmgr.exe").Start()
 case "restore":return exec.Command("SystemPropertiesProtection.exe").Start()
 case "cleanup":return exec.Command("cleanmgr.exe").Start()
 default:return errors.New("unknown tool")
 }
}
func ultimateAdmin(w http.ResponseWriter,r *http.Request)bool{
 if !strings.HasPrefix(r.URL.Path,"/ultimate/"){return false}
 if aiAdmin(w,r)||staffAdmin(w,r){return true}
 if r.URL.Path=="/ultimate/releases"&&r.Method=="GET"{
  client:=&http.Client{Timeout:8*time.Second,CheckRedirect:func(*http.Request,[]*http.Request)error{return http.ErrUseLastResponse}}
  req,e:=http.NewRequest("GET","https://api.github.com/repos/aa73826635-boop/MobileCarePro/releases?per_page=10",nil)
  if e!=nil{problem(w,500,"request failed");return true};req.Header.Set("User-Agent","MobileCarePro-Ultimate-0.13");req.Header.Set("Accept","application/vnd.github+json")
  res,e:=client.Do(req);if e!=nil{problem(w,502,"release check unavailable");return true};defer res.Body.Close()
  if res.StatusCode!=200{problem(w,502,"release check unavailable");return true}
  var releases []struct{Tag string `json:"tag_name"`;Published string `json:"published_at"`;Draft bool `json:"draft"`;Pre bool `json:"prerelease"`}
  if json.NewDecoder(io.LimitReader(res.Body,2*1024*1024)).Decode(&releases)!=nil{problem(w,502,"unexpected response");return true}
  for _,x:=range releases{if !x.Draft{sendJSON(w,200,map[string]any{"tag":x.Tag,"published":x.Published,"prerelease":x.Pre});return true}}
  sendJSON(w,200,map[string]string{"tag":"لا توجد إصدارات منشورة"});return true
 }
 if r.Method=="POST"&&r.URL.Path=="/ultimate/diagnose"{
  var x struct{Kind string `json:"kind"`};if !decodeSmall(w,r,&x){return true}
  b,e:=powershellDiagnostic(x.Kind);if e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,map[string]string{"output":b});return true
 }
 if r.Method=="POST"&&r.URL.Path=="/ultimate/tool"{
  var x struct{Kind string `json:"kind"`};if !decodeSmall(w,r,&x){return true};if e:=launchTool(x.Kind);e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,map[string]bool{"ok":true});return true
 }
 if r.URL.Path=="/ultimate/fastboot"&&r.Method=="GET"{
  name:="fastboot";if runtime.GOOS=="windows"{name+=".exe"};p,e:=exec.LookPath(name)
  if e!=nil{if exe,er:=os.Executable();er==nil{for _,d:=range []string{filepath.Dir(exe),filepath.Join(filepath.Dir(exe),"platform-tools")}{q:=filepath.Join(d,name);if st,er:=os.Stat(q);er==nil&&!st.IsDir(){p=q;break}}}}
  if p==""{sendJSON(w,200,map[string]any{"available":false,"output":""});return true}
  ctx,cancel:=context.WithTimeout(context.Background(),10*time.Second);defer cancel();b,e:=exec.CommandContext(ctx,p,"devices").CombinedOutput();if len(b)>32*1024{b=b[:32*1024]};if e!=nil{problem(w,502,"Fastboot scan failed");return true};sendJSON(w,200,map[string]any{"available":true,"output":string(b)});return true
 }
 s,e:=getShop();if e!=nil{problem(w,500,"local data folder unavailable");return true}
 a,e:=getAccounts();if e!=nil{problem(w,500,"staff unavailable");return true}
 _,staff,e:=a.access(r.Header.Get("X-MC-Staff"));if e!=nil{problem(w,500,e.Error());return true}
 if staff.Role==""{problem(w,401,"سجّل الدخول إلى حساب المحل");return true}
 if staff.Role!="owner" && !(r.Method=="GET"&&r.URL.Path=="/ultimate/shop"){problem(w,403,"يتطلب حساب المالك");return true}
 if backupAdmin(s,w,r){return true}
 switch{
 case r.Method=="GET"&&r.URL.Path=="/ultimate/shop":
  s.mu.Lock();d,e:=s.load();s.mu.Unlock();if e!=nil{problem(w,500,"cannot read shop data; original preserved");return true};if staff.Role=="technician"{d=technicianOrders(d,staff.Name)};sendJSON(w,200,d)
 case r.Method=="POST"&&r.URL.Path=="/ultimate/order":
  var x repairOrder;if !decodeSmall(w,r,&x){return true};v,e:=s.upsertOrder(x);if e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,v)
 case r.Method=="POST"&&r.URL.Path=="/ultimate/stock":
  var x stockItem;if !decodeSmall(w,r,&x){return true};v,e:=s.upsertStock(x);if e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,v)
 case r.Method=="POST"&&r.URL.Path=="/ultimate/technician":
  var x struct{Name string `json:"name"`};if !decodeSmall(w,r,&x){return true};if e:=s.addTechnician(x.Name);e!=nil{problem(w,400,e.Error());return true};sendJSON(w,200,map[string]bool{"ok":true})
 default:problem(w,404,"not found")
 }
 return true
}

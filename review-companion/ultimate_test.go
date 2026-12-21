package main
import("path/filepath";"testing";"net/http/httptest";"strings";"os";"encoding/json")
func TestShopRoundTripAndValidation(t *testing.T){
 s:=&shopStore{path:filepath.Join(t.TempDir(),"shop.json")}
 o,e:=s.upsertOrder(repairOrder{Customer:"Test",Device:"Phone",Problem:"Repair",Status:"received",Quote:10000,Paid:5000,Cost:2000})
 if e!=nil||o.ID==""{t.Fatal("create",e)}
 o.Status="delivered";o.Paid=10000
 if _,e=s.upsertOrder(o);e!=nil{t.Fatal(e)}
 if _,e=s.upsertOrder(repairOrder{Customer:"Test",Device:"Phone",Problem:"Repair",Status:"received",Quote:5,Paid:6});e==nil{t.Fatal("invalid amount")}
 if _,e=s.upsertStock(stockItem{SKU:"PART-1",Name:"Part",Qty:3,Cost:1000,Price:2000});e!=nil{t.Fatal(e)}
 if _,e=s.upsertStock(stockItem{SKU:"part-1",Name:"Another",Qty:1});e==nil{t.Fatal("duplicate SKU")}
 if e=s.addTechnician("Tech");e!=nil{t.Fatal(e)}
 if e=s.addTechnician("tech");e!=nil{t.Fatal(e)}
 d,e:=s.load();if e!=nil||len(d.Orders)!=1||d.Orders[0].Status!="delivered"||len(d.Stock)!=1||len(d.Technicians)!=1{t.Fatal("persist",e,d)}
 b,e:=os.ReadFile(s.path);if e!=nil||!json.Valid(b){t.Fatal("invalid data")}
}
func TestUltimateAccessIsLocalAdmin(t *testing.T){
 s:=makeState("127.0.0.1:8765",strings.Repeat("0",64))
 for _,p:=range []string{"/ultimate","/ultimate/shop","/ultimate/diagnose","/ultimate/tool"}{
  r:=httptest.NewRequest("GET","http://localhost:9000"+p,nil);w:=httptest.NewRecorder()
  adminHandler(s,"localhost:9000").ServeHTTP(w,r);if w.Code!=403{t.Fatalf("%s expected 403 got %d",p,w.Code)}
 }
 r:=httptest.NewRequest("GET","http://localhost:9000/ultimate?key="+s.admin,nil);w:=httptest.NewRecorder();adminHandler(s,"localhost:9000").ServeHTTP(w,r)
 if w.Code!=200||!strings.Contains(w.Body.String(),"MobileCare Pro Ultimate"){t.Fatal("page unavailable")}
}

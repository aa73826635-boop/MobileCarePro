package main
import("testing";"path/filepath";"os";"strings";"time")
func TestStaffPermissions(t *testing.T){
 s:=&staffStore{path:filepath.Join(t.TempDir(),"staff.json"),sessions:map[string]staffSession{}}
 if enabled,a,e:=s.access("");e!=nil||enabled||a.Role!="owner"{t.Fatal("legacy mode")}
 if e:=s.create("Owner","long-password-123","owner","");e!=nil{t.Fatal(e)}
 if _,a,e:=s.access("");e!=nil||a.Role!=""{t.Fatal("not locked")}
 if e:=s.create("Other","long-password-123","owner","");e==nil{t.Fatal("duplicate owner")}
 k,a,e:=s.login("Owner","long-password-123");if e!=nil||a.Role!="owner"{t.Fatal("login",e)}
 if e=s.create("Tech","long-password-456","technician","");e==nil{t.Fatal("unauthorized")}
 if e=s.create("Tech","long-password-456","technician",k);e!=nil{t.Fatal(e)}
 s.next=time.Time{}
 _,a,e=s.login("Tech","long-password-456");if e!=nil||a.Role!="technician"{t.Fatal(e)}
 b,e:=os.ReadFile(s.path);if e!=nil||strings.Contains(string(b),"long-password"){t.Fatal("plaintext password")}
 d:=technicianOrders(shopData{Orders:[]repairOrder{{Tech:"Tech",Phone:"private",Quote:123,Problem:"test"},{Tech:"Other"}}},"Tech");if len(d.Orders)!=1||d.Orders[0].Phone!=""||d.Orders[0].Quote!=0{t.Fatal("privacy")}
}

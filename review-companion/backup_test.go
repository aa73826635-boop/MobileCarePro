package main
import("testing";"strings";"path/filepath";"os")
func TestEncryptedBackupAndRecovery(t *testing.T){
 s:=&shopStore{path:filepath.Join(t.TempDir(),"shop.json")}
 x,e:=s.upsertOrder(repairOrder{Customer:"Local Test",Device:"Phone",Problem:"Charging",Status:"received",Due:"2027-01-01",Before:map[string]string{"charging":"fault"}});if e!=nil{t.Fatal(e)}
 d,e:=s.load();if e!=nil{t.Fatal(e)}
 p:="test-passphrase-123"
 b,e:=sealBackup(d,p);if e!=nil{t.Fatal(e)}
 b2,e:=sealBackup(d,p);if e!=nil||b==b2||strings.Contains(b,"Local Test"){t.Fatal("randomized encryption")}
 got,e:=openBackup(b,p);if e!=nil||got.Orders[0].Before["charging"]!="fault"{t.Fatal("round trip",e)}
 if _,e=openBackup(b,"wrong-password-123");e==nil{t.Fatal("wrong password accepted")}
 tampered:=[]byte(b);i:=len(tampered)/2;if tampered[i]=='A'{tampered[i]='B'}else{tampered[i]='A'};if _,e=openBackup(string(tampered),p);e==nil{t.Fatal("tampered backup accepted")}
 x.Notes="newer data";if _,e=s.upsertOrder(x);e!=nil{t.Fatal(e)}
 if _,_,e=s.restoreBackup(got,p,stateFingerprint(d));e==nil{t.Fatal("stale preview accepted")}
 newer,e:=s.load();if e!=nil{t.Fatal(e)}
 name,enc,e:=s.restoreBackup(got,p,stateFingerprint(newer));if e!=nil{t.Fatal(e)}
 recovery,e:=os.ReadFile(filepath.Join(filepath.Dir(s.path),"backups",name));if e!=nil||string(recovery)!=enc{t.Fatal("missing recovery")}
 r,e:=openBackup(enc,p);if e!=nil||r.Orders[0].Notes!="newer data"{t.Fatal("recovery invalid")}
 final,e:=s.load();if e!=nil||final.Orders[0].Notes!=""{t.Fatal("restore failed")}
 broken:=got;broken.Orders=append(broken.Orders,broken.Orders[0]);if _,e=sealBackup(broken,p);e==nil{t.Fatal("duplicate order accepted")}
}
func TestChecklistAndStaleUpdate(t *testing.T){
 s:=&shopStore{path:filepath.Join(t.TempDir(),"shop.json")}
 x,e:=s.upsertOrder(repairOrder{Customer:"Test",Device:"Phone",Problem:"Test",Status:"received",Due:"2027-02-01",Before:map[string]string{"display":"ok"}});if e!=nil{t.Fatal(e)}
 old:=x;x.Notes="updated";if _,e=s.upsertOrder(x);e!=nil{t.Fatal(e)}
 old.Notes="stale";if _,e=s.upsertOrder(old);e==nil{t.Fatal("stale update accepted")}
 if validChecklist(map[string]string{"arbitrary":"ok"})||validChecklist(map[string]string{"display":"invalid"}){t.Fatal("invalid checklist")}
}

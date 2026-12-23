package main
import("testing";"context";"crypto/ecdh";"crypto/rand";"time";"encoding/json";"strings")
func TestWorkshopStateScope(t *testing.T){
 for _,s:=range []workshopState{{"shell","x",0},{"notes","x",8},{"notes",strings.Repeat("x",601),0},{"notes","bad\x00",0}}{if s.valid(){t.Fatal("invalid state accepted")}}
 if !(workshopState{"notes","ملاحظة\n",7}).valid(){t.Fatal("valid note rejected")}
}
func TestWorkshopIndependentKeyAndLease(t *testing.T){
 k,_:=ecdh.P256().GenerateKey(rand.Reader);p,_:=ecdh.P256().GenerateKey(rand.Reader);pub,_:=onlinePublic(p)
 ctx,cancel:=context.WithCancel(context.Background());defer cancel()
 w,e:=newWorkshop(ctx,k,pub,"room","token");if e!=nil{t.Fatal(e)}
 if ok,_:=w.ready();ok{t.Fatal("unapproved lease")}
 epoch:=strings.Repeat("a",32);w.observe(epoch,0);if ok,_:=w.ready();!ok{t.Fatal("approved lease missing")}
 b,_:=json.Marshal(workshopState{"notes","test",3})
 sealed:=w.key.Seal(nil,shareNonce(1),b,workshopAAD("room",epoch,1))
 if _,e=w.key.Open(nil,shareNonce(1),sealed,workshopAAD("room",strings.Repeat("b",32),1));e==nil{t.Fatal("cross-lease replay accepted")}
 w.seen=time.Now().Add(-5*time.Second);if ok,_:=w.ready();ok{t.Fatal("expired lease")}
 w.observe(epoch,0);cancel();if ok,_:=w.ready();ok{t.Fatal("closed session")}
}

package main

import (
 "context"
 "encoding/json"
 "net/http"
 "net/http/httptest"
 "testing"
)

func TestStopRevokesLocalStateAndRejectsLateUpdates(t *testing.T) {
 ctx,cancel:=context.WithCancel(context.Background());defer cancel()
 s:=&onlineScreen{cancel:cancel,status:"paired",code:"1234567",verification:"test",expires:123,seq:1,frame:[]byte("private"),share:&onlineShare{},workshop:&onlineWorkshop{}}
 s.stopLocal()
 if ctx.Err()==nil { t.Fatal("stop did not cancel relay") }
 s.update("approved","late")
 if s.setFrame(context.Background(),2,[]byte("late")) {t.Fatal("late frame accepted")}
 if !s.closed||s.status!="ended"||s.code!=""||s.verification!=""||s.seq!=0||s.expires!=0||s.frame!=nil||s.share!=nil||s.workshop!=nil {t.Fatalf("session not revoked: status=%s",s.status)}
}

func TestRelayErrorRevokesBeforeCleanupAndFrameEndpoint(t *testing.T){
 ctx,cancel:=context.WithCancel(context.Background());defer cancel()
 s:=&onlineScreen{cancel:cancel,status:"paired",seq:1,frame:[]byte("private")}
 s.update("error","relay lost")
 if ctx.Err()==nil{t.Fatal("relay error left session operations enabled")}
 s.finishLocal("ended","cleanup")
 onlineMu.Lock();old:=currentOnline;currentOnline=s;onlineMu.Unlock()
 defer func(){onlineMu.Lock();currentOnline=old;onlineMu.Unlock()}()
 w:=httptest.NewRecorder()
 if !onlineAdmin(w,httptest.NewRequest(http.MethodGet,"/online/frame",nil))||w.Code!=404 {t.Fatalf("frame not denied: %d",w.Code)}
 w=httptest.NewRecorder()
 onlineAdmin(w,httptest.NewRequest(http.MethodGet,"/online/status",nil))
 var got struct{ Status,Code,Verification string;Seq uint64;Share,Workshop bool }
 if err:=json.Unmarshal(w.Body.Bytes(),&got);err!=nil{t.Fatal(err)}
 if got.Status!="error"||got.Code!=""||got.Verification!=""||got.Seq!=0||got.Share||got.Workshop{t.Fatal("stale status after error")}
}

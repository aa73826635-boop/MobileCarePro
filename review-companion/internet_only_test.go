package main
import("testing";"net/http/httptest")
func TestInternetOnlyRoutes(t *testing.T){
 s:=makeState("","");h:=internetOnlyAdmin(s,"127.0.0.1:1234")
 for _,p:=range []string{"/new","/status","/frame","/control/action","/files/list","/pc/start","/pair"}{
  r:=httptest.NewRequest("GET","http://127.0.0.1:1234"+p,nil);r.Header.Set("X-MC-Admin",s.admin);w:=httptest.NewRecorder();h.ServeHTTP(w,r);if w.Code!=404{t.Errorf("legacy %s returned %d",p,w.Code)}
 }
 r:=httptest.NewRequest("GET","http://127.0.0.1:1234/online/status",nil);r.Header.Set("X-MC-Admin",s.admin);w:=httptest.NewRecorder();h.ServeHTTP(w,r);if w.Code!=200{t.Fatal(w.Code)}
}
func TestInstallFailureAdvice(t *testing.T){if installFailureAdvice("INSTALL_FAILED_UPDATE_INCOMPATIBLE")==installFailureAdvice("INSTALL_FAILED_VERSION_DOWNGRADE"){t.Fatal("must distinguish version and certificate")}}

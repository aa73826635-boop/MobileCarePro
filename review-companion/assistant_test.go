package main
import("testing";"net/http";"net/http/httptest";"encoding/json";"strings")
func TestLocalAIUsesOnlyInstalledModels(t *testing.T){
 calls:=0
 s:=httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter,r *http.Request){
  switch r.URL.Path {
  case "/api/tags":w.Write([]byte(`{"models":[{"name":"local:latest"},{"name":"remote:cloud"},{"name":"other","remote_host":"https://example.org"}]}`))
  case "/api/chat":calls++;var x map[string]any;if json.NewDecoder(r.Body).Decode(&x)!=nil||x["model"]!="local:latest"||x["stream"]!=false{t.Error("payload")};w.Write([]byte(`{"message":{"content":"فحص آمن"}}`))
  default:t.Error("unexpected path");w.WriteHeader(404)
  }
 }))
 defer s.Close()
 a:=localAI{s.URL,s.Client()}
 m,e:=a.models();if e!=nil||len(m)!=1||m[0]!="local:latest"{t.Fatal(m,e)}
 if _,e=a.ask("remote:cloud","Test");e==nil{t.Fatal("accepted remote")}
 if _,e=a.ask("local:latest",strings.Repeat("a",2001));e==nil{t.Fatal("accepted too long")}
 ans,e:=a.ask("local:latest","فحص البطارية");if e!=nil||ans!="فحص آمن"||calls!=1{t.Fatal(ans,e,calls)}
}

"""Проверка API через nginx. Запускать на учебном стенде с тестовыми данными."""
import json, time, urllib.request, urllib.error
if 'call' not in globals():
    local = False
    def call(service, method, path, expected, body=None, cache=None):
        time.sleep(0.23)
        req = urllib.request.Request("http://127.0.0.1:8080/api"+path,
            data=json.dumps(body).encode() if body else None,
            headers={"Content-Type":"application/json"},method=method)
        try:
            r = urllib.request.urlopen(req,timeout=15)
        except urllib.error.HTTPError as error:
            r = error
        data = r.read().decode()
        hit = r.headers.get("X-Cache")
        print(method,path,r.status,hit or "",data)
        assert r.status == expected and (not cache or hit == cache), path
        return json.loads(data) if data else None

d = dict(fullName="Иван Петров", phone="000-11-22")
driver = call("drivers","POST","/drivers",201,d)["id"]
dp = "/drivers/"+str(driver)
assert call("drivers","GET",dp,200)["fullName"] == d["fullName"]
assert any(row["id"]==driver for row in call("drivers","GET","/drivers",200))
assert call("drivers","PUT",dp,200,dict(d,phone="000-33-44"))["phone"] == "000-33-44"
call("drivers","POST","/drivers",400,dict(d,fullName=" "))
a = dict(driverId=driver, carNumber="А123ВС05",program="Комплекс",price=900,finished=False)
call("washes","POST","/washes",400,dict(a,driverId=999999999))
call("washes","POST","/washes",400,dict(a,price=-1))
wash = call("washes","POST","/washes",201,a)["id"]
wp = "/washes/"+str(wash)
assert call("washes","GET",wp,200)["finished"] is False
assert any("мойка #"+str(wash)+" " in m for m in call("notify","GET","/notifications",200))
lst = call("washes","GET","/washes",200,cache="MISS")
assert lst == call("washes","GET","/washes",200,cache="HIT")
assert call("washes","PUT",wp,200,dict(a,finished=True))["finished"] is True
assert any(r["id"]==wash and r["finished"] for r in call("washes","GET","/washes",200,cache="MISS"))
call("washes","DELETE",wp,204)
call("washes","GET",wp,404)
assert all(r["id"]!=wash for r in call("washes","GET","/washes",200,cache="MISS"))
if local:
    print("Остановка notify")
    stop("notify")
    another = call("washes","POST","/washes",201,a)["id"]
    call("washes","GET","/washes/"+str(another),200)
    call("washes","DELETE","/washes/"+str(another),204)
call("drivers","DELETE",dp,204)
call("drivers","GET",dp,404)
if local:
    print("Остановка drivers")
    stop("drivers")
    call("washes","POST","/washes",503,a)
print("Все проверки сценария пройдены.")

import http.client
import json
import tempfile
import threading
import unittest
from pathlib import Path
from unittest.mock import patch
import moto

class Fake:
    serial="localhost:5555"
    def __init__(self): self.values={"auto_time":"0","auto_time_zone":"0"}
    def setting(self,ns,k,*args): return self.values.get(k,"unknown")
    def prop(self,k): return "test-fingerprint" if k=="ro.build.fingerprint" else "unknown"
    def read(self,*args):
        if args[:3]==("settings","put","global"):
            self.values[args[3]]=args[4]; return "observed",""
        if args==("ss","-nt"):
            return "observed","ESTAB 0 0 127.0.0.1:1234 192.0.2.1:443\n"
        if args[:2]==("settings","list"):
            return "observed","setting_name=private-value\n"
        return "unavailable",""

class Tests(unittest.TestCase):
    def test_endpoint(self):
        self.assertEqual(moto.endpoint("[2001:db8::1]:443"),{"address":"2001:db8::1","port":443})
        self.assertIsNone(moto.endpoint("example.org:443"))
    def test_network(self):
        result=moto.network(Fake())
        self.assertEqual(result["established_tcp"][0]["peer"]["address"],"192.0.2.1")
        self.assertNotIn("private-value",str(result))
    def test_repair(self):
        reader=Fake()
        self.assertEqual(moto.preview(reader,"automatic-time")["before"],"0")
        with tempfile.TemporaryDirectory() as tmp,patch.object(moto,"STATE",Path(tmp)):
            with self.assertRaises(ValueError): moto.repair(reader,"automatic-time","1")
            result=moto.repair(reader,"automatic-time","0")
            self.assertTrue(result["verified"])
            self.assertEqual(reader.values["auto_time"],"1")
            self.assertTrue(moto.rollback(reader,result["journal"])["verified"])
            self.assertEqual(reader.values["auto_time"],"0")
    def test_unknown_repair(self):
        with self.assertRaises(ValueError): moto.preview(Fake(),"disable-admin")
    def test_http(self):
        server=moto.http.server.HTTPServer(("127.0.0.1",0),moto.Handler)
        server.token="test-token"; server.reader=Fake(); server.pending=None
        port=server.server_port
        t=threading.Thread(target=server.serve_forever,daemon=True); t.start()
        def request(key,data):
            conn=http.client.HTTPConnection("127.0.0.1",port,timeout=3)
            conn.request("POST","/v1/task",json.dumps(data),{"Authorization":"Bearer "+key,"Content-Type":"application/json"})
            resp=conn.getresponse()
            code=resp.status; body=json.loads(resp.read()); conn.close()
            return code,body
        try:
            with patch.object(moto,"PORT",port),patch.object(moto,"model_answer",return_value="Local answer"):
                self.assertEqual(request("wrong",{"action":"chat"})[0],403)
                self.assertEqual(request("test-token",{"action":"shell"})[0],400)
                self.assertEqual(request("test-token",{"action":"chat","text":"hello"})[1]["answer"],"Local answer")
                self.assertEqual(request("test-token",{"action":"repair-apply","text":"automatic-time"})[0],400)
        finally:
            server.shutdown();server.server_close();t.join()
if __name__=="__main__": unittest.main()

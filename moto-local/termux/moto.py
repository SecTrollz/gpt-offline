#!/usr/bin/env python3
"""Local Motorola companion harness. Fixed device tools; local model chat."""
import argparse
import datetime
import hashlib
import hmac
import http.server
import ipaddress
import json
import os
from pathlib import Path
import re
import secrets
import sys
import time
from urllib.parse import urlsplit
import device_base as base

APP = Path.home() / ".local/share/gpt-offline"
STATE = Path.home() / ".local/state/gpt-moto"
PORT = 18654
HASHES = {
    "agent.py": "b8a5eedf8d06cb08b8d187b5af579a683a3c11fa7e74b3434822cb02de85d749",
    "bench.py": "d1ee543d26ce53d7988caeadc714366b4d024afbd952c986f8020e719d958990",
    "cases.py": "f75cfa989682bae464828fa47fd573fa75e19e3d7e99ad99ff3f4a5f47f607a3",
    "device.py": "2679b0c33d0a4f99608b3e1ef741e126399a7dd03cde23ee8f6e92b9b43c2bf3",
    "project.py": "2a6d514969cc614dab9c717ed6a8f151c7d12cefa4e26d6f2088a89ac4b96bcd",
    "runtime.py": "20ca4a9c70a441c0c5c7404a301d6237a46339dd10f7c8258825bd1286fccd53",
    "session.py": "7511283e9ea9188d703066db0c9c4a3f33ae7e7c6471f6a322727d428c263b61",
}
REPAIRS = {"automatic-time": "auto_time", "automatic-time-zone": "auto_time_zone"}

def stamp():
    return datetime.datetime.now().astimezone().isoformat()

def digest(data):
    return hashlib.sha256(data).hexdigest()

def save(kind, value):
    if STATE.is_symlink():
        raise ValueError("Unsafe state directory.")
    STATE.mkdir(mode=0o700, parents=True, exist_ok=True)
    if STATE.stat().st_mode & 0o077:
        raise ValueError("State directory must be private.")
    data = json.dumps(value, indent=2, ensure_ascii=True).encode()
    name = f"{kind}-{time.time_ns()}-{secrets.token_hex(4)}"
    for suffix, content in ((".json", data), (".sha256", (digest(data) + "\n").encode())):
        path = STATE / (name + suffix)
        with path.open("xb") as f:
            os.fchmod(f.fileno(), 0o600)
            f.write(content)
    return name

def endpoint(value):
    # Retain only numeric address and port; no reverse lookup or active probing.
    host, sep, port = value.rpartition(":")
    if not sep or not port.isdigit() or not 0 <= int(port) <= 65535:
        return None
    host = host.strip("[]").split("%", 1)[0]
    try:
        return {"address": str(ipaddress.ip_address(host)), "port": int(port)}
    except ValueError:
        return None

def network(reader):
    settings = {}
    for key in ("private_dns_specifier","private_dns_mode","global_http_proxy_host",
                "global_http_proxy_port","global_proxy_pac_url","always_on_vpn_app"):
        ns = "secure" if key == "always_on_vpn_app" else "global"
        if ns == "secure":
            # Do not infer user's VPN from a different user or profile.
            if reader.serial:
                st, u = reader.read("am","get-current-user")
                user = int(u) if st == "observed" and u.isdigit() else None
            else:
                user = os.getuid() // 100000
            raw = reader.setting(ns,key,user) if user is not None else "unknown"
        else:
            raw = reader.setting(ns,key)
        if key == "global_proxy_pac_url" and raw not in ("unknown","null"):
            try:
                parsed = urlsplit(raw)
                raw = f"{parsed.scheme}://{parsed.hostname}" if parsed.hostname else "configured; origin unknown"
            except ValueError:
                raw = "configured; origin unknown"
        if key in ("private_dns_specifier","global_http_proxy_host","always_on_vpn_app") and not re.fullmatch(r"[A-Za-z0-9._:\[\]-]{1,255}",raw):
            raw = "configured; value omitted"
        settings[key] = raw
    # Inventory names only; unrelated setting values may contain personal information.
    namespaces = {}
    for ns in ("global","secure","system"):
        status, raw = reader.read("settings","list",ns)
        if status != "observed":
            namespaces[ns] = "unknown"
            continue
        keys = sorted({line.split("=",1)[0] for line in raw.splitlines()
                       if "=" in line and re.fullmatch(r"[A-Za-z0-9_.-]{1,128}",line.split("=",1)[0])})
        namespaces[ns] = keys[:1000]
    status, raw = reader.read("ss","-nt")
    connections = []
    if status == "observed":
        for line in raw.splitlines():
            parts = line.split()
            if len(parts) >= 5 and parts[0] == "ESTAB":
                local, peer = endpoint(parts[3]), endpoint(parts[4])
                if local and peer:
                    connections.append({"local":local,"peer":peer,"ownership":"not established"})
            if len(connections) >= 100:
                break
    # Snapshot of visible local transport metadata only.
    return {"settings":settings,"setting_names":namespaces,
            "tcp_visibility":status,"established_tcp":connections}

def audit(reader, issue):
    result = base.collect(reader)
    result["network"] = network(reader)
    result["findings"] = base.findings(result)
    result["findings"].append("Endpoint observations alone do not establish compromise or ownership.")
    result["findings"].append("No underlying setting values outside the selected allowlist are exported.")
    result["guidance"] = {key:base.GUIDES[key] for key in base.categories(issue)}
    return result

def model_answer(prompt, report=None):
    # Reuse the exact previously verified local inference components; no AI actions exposed.
    for name, expected in HASHES.items():
        path = APP / name
        if path.is_symlink() or not path.is_file() or digest(path.read_bytes()) != expected:
            raise ValueError("Original GPT component missing or changed: " + name)
    import subprocess
    helper = Path(__file__).with_name("model_chat.py")
    data = json.dumps({"prompt":prompt,"report":report},ensure_ascii=True)
    run = subprocess.run([sys.executable,"-I","-B",str(helper)],input=data,text=True,capture_output=True,timeout=440,check=False)
    if run.returncode:
        raise RuntimeError("Local model did not complete: " + base.limited(run.stderr))
    result = json.loads(run.stdout)
    return str(result["answer"])[:10000]

def preview(reader, op):
    if op not in REPAIRS:
        raise ValueError("Unsupported repair.")
    key = REPAIRS[op]
    before = reader.setting("global",key)
    if before not in ("0","1"):
        raise ValueError("Setting state unknown; no write allowed.")
    if not reader.serial:
        raise ValueError("Use the Date & time settings page, or start with an explicitly authorized local ADB connection.")
    return {"operation":op,"setting":key,"before":before,"after":"1",
            "meaning":"Enable automatic Android time detection; verify actual clock separately."}

def repair(reader, op, expected):
    p = preview(reader,op)
    if p["before"] != expected:
        raise ValueError("Setting changed since preview. Review it again.")
    fingerprint = reader.prop("ro.build.fingerprint")
    if fingerprint == "unknown":
        raise ValueError("Device identity unavailable.")
    rec = dict(p,time=stamp(),fingerprint=fingerprint,transport=reader.serial)
    journal = save("repair-before",rec)
    if p["before"] == p["after"]:
        return dict(p,verified=True,changed=False,journal=journal)
    status, _ = reader.read("settings","put","global",p["setting"],"1")
    actual = reader.setting("global",p["setting"])
    verified = status == "observed" and actual == "1"
    save("repair-result",{"journal":journal,"observed":actual,"verified":verified,"time":stamp()})
    return dict(p,verified=verified,changed=actual!=p["before"],observed=actual,journal=journal)

def rollback(reader, journal):
    if not re.fullmatch(r"repair-before-[0-9]+-[0-9a-f]{8}",journal):
        raise ValueError("Invalid repair journal ID.")
    path = STATE / (journal+".json")
    data = path.read_bytes()
    if digest(data) != (STATE / (journal+".sha256")).read_text().strip():
        raise ValueError("Journal integrity failure.")
    old = json.loads(data)
    op = old["operation"]
    p = preview(reader,op)
    if old["transport"] != reader.serial or old["fingerprint"] != reader.prop("ro.build.fingerprint"):
        raise ValueError("Device or transport changed; rollback refused.")
    if old["before"] not in ("0","1") or p["before"] != "1" or old["setting"] != REPAIRS[op]:
        raise ValueError("Current setting no longer matches repair; rollback refused.")
    status,_=reader.read("settings","put","global",REPAIRS[op],old["before"])
    actual=reader.setting("global",REPAIRS[op])
    return {"verified":status=="observed" and actual==old["before"],"observed":actual}

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self,*args):
        pass
    def reply(self, code, value):
        body = json.dumps(value,ensure_ascii=True).encode()
        self.send_response(code)
        self.send_header("Content-Type","application/json")
        self.send_header("Content-Length",str(len(body)))
        self.send_header("Cache-Control","no-store")
        self.send_header("X-Content-Type-Options","nosniff")
        self.end_headers()
        self.wfile.write(body)
    def do_GET(self):
        self.reply(404,{"error":"Use the authenticated companion app."})
    def do_POST(self):
        self.connection.settimeout(10)
        if self.headers.get("Host") != f"127.0.0.1:{PORT}" or not hmac.compare_digest(
                self.headers.get("Authorization",""),"Bearer "+self.server.token):
            self.reply(403,{"error":"Authentication failed."}); return
        if self.path != "/v1/task" or self.headers.get("Content-Type","").split(";")[0] != "application/json":
            self.reply(404,{"error":"Unknown route."}); return
        try:
            n=int(self.headers.get("Content-Length","0"))
            if not 2 <= n <= 8192:
                raise ValueError("Request size invalid.")
            req=json.loads(self.rfile.read(n))
            if not isinstance(req,dict):
                raise ValueError("Invalid request.")
            action=req.get("action")
            text=req.get("text","")
            if not isinstance(text,str) or len(text)>4000:
                raise ValueError("Text too long.")
            reader=self.server.reader
            if action=="chat":
                answer=model_answer(text)
                result={"answer":answer}
            elif action=="diagnose":
                report=audit(reader,text)
                report["snapshot"]=save("audit",report)
                result={"answer":"\n".join(report["findings"])+"\n\n"+json.dumps(report,indent=2)}
            elif action=="repair-preview":
                p=preview(reader,text)
                nonce=secrets.token_hex(16)
                self.server.pending=(nonce,text,p["before"],time.monotonic()+120)
                result={"answer":json.dumps(p,indent=2),"confirmation":nonce}
            elif action=="repair-apply":
                pending=self.server.pending
                self.server.pending=None
                if not pending or pending[1]!=text or pending[3]<time.monotonic() or req.get("confirmation")!=pending[0]:
                    raise ValueError("Preview missing or expired.")
                result={"answer":json.dumps(repair(reader,text,pending[2]),indent=2)}
            else:
                raise ValueError("Unsupported task.")
            self.reply(200,result)
        except (OSError,ValueError,RuntimeError,TypeError) as exc:
            self.reply(400,{"error":base.limited(str(exc))})
        except Exception:
            self.reply(500,{"error":"Task failed. Check local terminal."})

def serve(reader):
    # Single-request server. No remote bind, discovery, arbitrary code or persistent token.
    with http.server.HTTPServer(("127.0.0.1",PORT),Handler) as server:
        server.token=secrets.token_hex(32)
        server.reader=reader
        server.pending=None
        print(f"Local companion ready on 127.0.0.1:{PORT}",flush=True)
        print("Paste this session token into the companion app:",flush=True)
        print(server.token,flush=True)
        server.serve_forever()

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--adb-local",help="Existing authorized localhost:PORT connection only.")
    sub=p.add_subparsers(dest="command",required=True)
    d=sub.add_parser("diagnose"); d.add_argument("issue",nargs="*"); d.add_argument("--ai",action="store_true")
    c=sub.add_parser("chat"); c.add_argument("prompt",nargs="+")
    sub.add_parser("serve")
    a=sub.add_parser("repair"); a.add_argument("operation",choices=REPAIRS); a.add_argument("--apply",action="store_true")
    r=sub.add_parser("rollback"); r.add_argument("journal")
    o=sub.add_parser("open"); o.add_argument("page",choices=base.PAGES)
    args=p.parse_args()
    if args.command=="chat":
        print(model_answer(" ".join(args.prompt))); return
    if args.command=="open":
        return base.main(["open",args.page])
    if not args.adb_local and not Path("/system/bin/getprop").is_file():
        raise ValueError("Run in Termux on your Android device.")
    reader=base.Reader(args.adb_local)
    if args.command=="serve": serve(reader)
    elif args.command=="diagnose":
        issue=" ".join(args.issue)
        report=audit(reader,issue); report["snapshot"]=save("audit",report)
        print(json.dumps(report,indent=2))
        if args.ai: print("\nLOCAL MODEL ADVISORY (not verified):\n"+model_answer(issue,report))
    elif args.command=="repair":
        plan=preview(reader,args.operation); print(json.dumps(plan,indent=2))
        if args.apply:
            if input("Type APPLY to confirm this exact change: ")=="APPLY":
                print(json.dumps(repair(reader,args.operation,plan["before"]),indent=2))
    elif args.command=="rollback":
        if input("Type ROLLBACK to restore the recorded time preference: ")=="ROLLBACK":
            print(json.dumps(rollback(reader,args.journal),indent=2))
if __name__=="__main__":
    os.umask(0o077)
    try: main()
    except (ValueError,OSError,RuntimeError) as e:
        print("gpt-moto:",e,file=sys.stderr)
        sys.exit(1)
    except KeyboardInterrupt:
        print("\nStopped.")

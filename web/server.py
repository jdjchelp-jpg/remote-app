from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import base64, json, ipaddress, socket, urllib.request

SAMSUNG_KEYS={"up":"KEY_UP","down":"KEY_DOWN","left":"KEY_LEFT","right":"KEY_RIGHT","select":"KEY_ENTER","back":"KEY_RETURN","home":"KEY_HOME","menu":"KEY_MENU","info":"KEY_INFO","volume_up":"KEY_VOLUP","volume_down":"KEY_VOLDOWN","channel_up":"KEY_CHUP","channel_down":"KEY_CHDOWN","power":"KEY_POWER","mute":"KEY_MUTE","play":"KEY_PLAY","previous":"KEY_REWIND","next":"KEY_FF"}
def le_string(value):
    raw=value.encode("ascii"); return len(raw).to_bytes(2,"little")+raw
def samsung_packet(payload):
    app=b"iphone.iapp.samsung"; return b"\0"+len(app).to_bytes(2,"little")+app+len(payload).to_bytes(2,"little")+payload
def samsung_command(ip,key):
    auth=samsung_packet(b"\x64\x00"+le_string(base64.b64encode(b"192.168.1.50").decode())+le_string(base64.b64encode(b"02:00:00:00:00:00").decode())+le_string(base64.b64encode(b"BeamRemote Web").decode()))
    command=samsung_packet(b"\0\0\0"+le_string(base64.b64encode(key.encode()).decode()))
    with socket.create_connection((ip,55000),2) as s:s.sendall(auth+command)
def roku_command(ip,key):
    urllib.request.urlopen(urllib.request.Request(f"http://{ip}:8060/keypress/{key}",method="POST"),timeout=2).close()
def validate_target(ip):
    address=ipaddress.ip_address(ip)
    if not address.is_private: raise ValueError("Only private LAN IP addresses are allowed")
class Handler(SimpleHTTPRequestHandler):
    def do_POST(self):
        if self.path!="/api/command":self.send_error(404);return
        try:
            data=json.loads(self.rfile.read(int(self.headers.get("Content-Length","0"))));ip=data["ip"];validate_target(ip);command=data["command"]
            if data.get("type")=="ROKU":roku_command(ip,{"select":"Select","volume_up":"VolumeUp","volume_down":"VolumeDown"}.get(command,command))
            else:
                key=SAMSUNG_KEYS.get(command)
                if not key:raise ValueError("Unsupported Samsung command")
                samsung_command(ip,key)
            self.send_response(200);self.send_header("Content-Type","application/json");self.end_headers();self.wfile.write(b'{"ok":true}')
        except Exception as exc:
            self.send_response(502);self.send_header("Content-Type","application/json");self.end_headers();self.wfile.write(json.dumps({"ok":False,"error":str(exc)}).encode())
if __name__=="__main__":ThreadingHTTPServer(("127.0.0.1",8000),Handler).serve_forever()

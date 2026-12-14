#!/usr/bin/env python3
"""MARBLE RACE AI - leitor Termux via ADB sem fio.
Captura autorizada pelo usuário, classifica uma grade 15x14 e envia snapshots ao RTDB.
"""
import argparse, hashlib, json, os, subprocess, sys, time
from datetime import datetime, timezone
from pathlib import Path

try:
    import requests
    from PIL import Image
except ImportError:
    print("Dependências ausentes. Execute: pip install -r requirements.txt")
    raise

ROOT = Path(__file__).resolve().parent
CONFIG_FILE = ROOT / "config.json"
API_KEY = "AIzaSyDE6bIefh1XLSuxJaq6wO-QNY9ZrW6by8A"
DB = "https://marble-race-ai-default-rtdb.firebaseio.com"
AUTH = "https://identitytoolkit.googleapis.com/v1/accounts:signUp"
COLORS = {
    "Vermelha": (235, 65, 78),
    "Azul": (65, 145, 245),
    "Verde": (65, 205, 125),
    "Amarela": (245, 205, 65),
    "Branca": (235, 235, 235),
    "Cinza": (105, 110, 115),
}

def now():
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")

def adb(*args, binary=True):
    p = subprocess.run(["adb", *args], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if p.returncode:
        raise RuntimeError(p.stderr.decode(errors="replace").strip() or "Falha no ADB")
    return p.stdout if binary else p.stdout.decode(errors="replace").strip()

def load_config():
    if not CONFIG_FILE.exists():
        return None
    return json.loads(CONFIG_FILE.read_text())

def configure():
    print("\nCALIBRAÇÃO DA GRADE 15 x 14")
    print("Deixe a tela do histórico com as 210 bolinhas aberta e conecte o ADB antes.")
    print("Informe a área retangular que contém SOMENTE a grade. Valores em porcentagem (0 a 100).")
    vals = {}
    for key, label, default in [
        ("left","Borda esquerda",5),("top","Borda superior",20),
        ("width","Largura da grade",90),("height","Altura da grade",60)]:
        raw=input(f"{label} [{default}%]: ").strip()
        vals[key]=float(raw) if raw else float(default)
    if vals["left"]<0 or vals["top"]<0 or vals["width"]<=0 or vals["height"]<=0 or vals["left"]+vals["width"]>100 or vals["top"]+vals["height"]>100:
        raise ValueError("Área inválida. A soma da posição com largura/altura não pode passar de 100%.")
    cfg={"left":vals["left"]/100,"top":vals["top"]/100,"width":vals["width"]/100,"height":vals["height"]/100,"rows":14,"columns":15,"interval":2.0}
    CONFIG_FILE.write_text(json.dumps(cfg,indent=2))
    print(f"Calibração salva em {CONFIG_FILE}")
    print("Se a grade aparecer deslocada, execute novamente: python reader.py configure")

def firebase_token():
    r=requests.post(AUTH,params={"key":API_KEY},json={"returnSecureToken":True},timeout=20)
    r.raise_for_status()
    return r.json()["idToken"]

def post_event(token, event):
    r=requests.post(DB+"/marbleRaceAI/events.json",params={"auth":token},json=event,timeout=20)
    r.raise_for_status()
    return r.json().get("name")

def sample_grid(image, cfg):
    w,h=image.size
    x0=int(w*cfg["left"]); y0=int(h*cfg["top"])
    gw=int(w*cfg["width"]); gh=int(h*cfg["height"])
    if gw<=0 or gh<=0: raise ValueError("Área de grade inválida.")
    cells=[]
    for row in range(14):
        for col in range(15):
            # Amostra no centro de cada célula, evitando bordas e separadores.
            x=x0+int((col+0.5)*gw/15)
            y=y0+int((row+0.5)*gh/14)
            px=image.convert("RGB").getpixel((min(w-1,x),min(h-1,y)))
            name=min(COLORS,key=lambda n:sum((px[i]-COLORS[n][i])**2 for i in range(3)))
            dist=sum((px[i]-COLORS[name][i])**2 for i in range(3))**0.5
            cells.append({"row":row,"column":col,"color":name,"rgb":list(px),"confidence":round(max(0,1-dist/260),3)})
    return cells

def run():
    cfg=load_config()
    if not cfg:
        print("Calibração não encontrada. Primeiro execute: python reader.py configure")
        return 2
    print("Verificando dispositivo ADB...")
    devices=adb("devices",binary=False)
    if not any(line.strip().endswith("device") and not line.startswith("List") for line in devices.splitlines()):
        print("Nenhum dispositivo autorizado. Ative Depuração sem fio, faça adb pair e adb connect.")
        return 2
    token=firebase_token()
    device=os.environ.get("MARBLE_DEVICE_NAME") or "Termux Android"
    print("Conectado. Termux fará a leitura e enviará mudanças ao Firebase.")
    print("Para parar: Ctrl+C. Mantenha a Depuração sem fio ativa.")
    last_hash=None; last_heartbeat=0
    try:
        while True:
            started=time.time()
            try:
                raw=adb("exec-out","screencap","-p")
                from io import BytesIO
                image=Image.open(BytesIO(raw)).convert("RGB")
                cells=sample_grid(image,cfg)
                signature=hashlib.sha256(json.dumps([c["color"] for c in cells]).encode()).hexdigest()
                if signature!=last_hash:
                    counts={name:sum(1 for c in cells if c["color"]==name) for name in COLORS}
                    event={"type":"grid-snapshot","source":"termux","device":device,"capturedAt":now(),"rows":14,"columns":15,"cellCount":210,"cells":[{k:v for k,v in c.items() if k!="rgb"} for c in cells],"counts":counts,"signature":signature}
                    post_event(token,event)
                    last_hash=signature
                    print(f"[{datetime.now().strftime('%H:%M:%S')}] Grade enviada: 210 posições | "+", ".join(f"{k}: {v}" for k,v in counts.items()))
                if time.time()-last_heartbeat>=10:
                    post_event(token,{"type":"termux-status","source":"termux","device":device,"status":"online","reading":True,"capturedAt":now(),"message":"Termux conectado e lendo a tela via ADB."})
                    last_heartbeat=time.time()
            except Exception as exc:
                print(f"Falha na captura/envio: {exc}")
                if time.time()-last_heartbeat>=10:
                    try:
                        post_event(token,{"type":"termux-status","source":"termux","device":device,"status":"error","reading":False,"capturedAt":now(),"message":str(exc)[:180]})
                        last_heartbeat=time.time()
                    except Exception: pass
            time.sleep(max(0.2,float(cfg.get("interval",2))-(time.time()-started)))
    except KeyboardInterrupt:
        try: post_event(token,{"type":"termux-status","source":"termux","device":device,"status":"offline","reading":False,"capturedAt":now(),"message":"Leitor encerrado pelo usuário."})
        except Exception: pass
        print("\nLeitor encerrado.")
    return 0

def main():
    parser=argparse.ArgumentParser(description="Leitor local MARBLE RACE AI via ADB sem fio")
    parser.add_argument("command",choices=["configure","start","check"],nargs="?",default="start")
    args=parser.parse_args()
    if args.command=="configure": configure(); return
    if args.command=="check":
        print(adb("devices",binary=False)); return
    raise SystemExit(run())

if __name__=="__main__": main()

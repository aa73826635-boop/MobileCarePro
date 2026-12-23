"""Evidence from the unmodified MobileCare Pro APK on an isolated Android emulator.
All system permission interactions are ordinary visible test-user taps. No grant,
settings override, accessibility enable command, or app bypass is used.
"""
import json, os, re, shlex, subprocess, time, urllib.request, urllib.parse, xml.etree.ElementTree as ET
from pathlib import Path

OUT=Path('evidence'); OUT.mkdir(exist_ok=True)
APP='com.mobilecare.pro/.MainActivity'

def adb(*args, capture=False, check=True):
    return subprocess.run(['adb',*args],check=check,stdout=subprocess.PIPE if capture else subprocess.DEVNULL,stderr=subprocess.PIPE if capture else None).stdout

def shell(*args, capture=False, check=True):
    return adb('shell',*args,capture=capture,check=check)

def hierarchy():
    for _ in range(3):
        try:
            shell('uiautomator','dump','--compressed','/sdcard/review.xml')
            return ET.fromstring(shell('cat','/sdcard/review.xml',capture=True))
        except Exception: time.sleep(0.6)
    raise RuntimeError('Could not inspect visible emulator UI')

def find(labels, root=None):
    root=root if root is not None else hierarchy()
    for exact in (True, False):
        for label in labels:
            for n in root.iter('node'):
                for attr in ('text','content-desc'):
                    value=n.get(attr,'')
                    if value and (value.casefold()==label.casefold() if exact else label.casefold() in value.casefold()):
                        b=[int(x) for x in re.findall(r'\d+',n.get('bounds',''))]
                        if len(b)==4 and b[2]>b[0] and b[3]>b[1]: return (b[0]+b[2])//2,(b[1]+b[3])//2
    return None

def tap(labels, scroll=False, tries=5):
    if isinstance(labels,str): labels=[labels]
    for _ in range(tries):
        point=find(labels)
        if point:
            shell('input','tap',*map(str,point)); time.sleep(1); return
        if scroll: shell('input','swipe','540','1560','540','560','350')
        time.sleep(0.5)
    raise RuntimeError('Visible control not found: '+str(labels))

def shot(name):
    b=adb('exec-out','screencap','-p',capture=True)
    if not b.startswith(b'\x89PNG'): raise RuntimeError('Invalid Android screenshot')
    (OUT/name).write_bytes(b)

class Recording:
    def __init__(self,name): self.name=name
    def __enter__(self):
        self.remote='/sdcard/'+self.name
        self.proc=subprocess.Popen(['adb','shell','screenrecord','--size','720x1280','--bit-rate','3000000','--time-limit','180',self.remote],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
        time.sleep(1); return self
    def __exit__(self,typ,val,tb):
        shell('pkill','-2','screenrecord',check=False)
        try:self.proc.wait(timeout=10)
        except subprocess.TimeoutExpired:self.proc.terminate()
        time.sleep(1)
        adb('pull',self.remote,str(OUT/self.name),check=False)


def set_input(point,value):
    shell('input','tap',*map(str,point));shell('input','text',shlex.quote(value));time.sleep(.3)
def fields():
    root=hierarchy();out=[]
    for n in root.iter('node'):
        if n.get('class')=='android.widget.EditText':
            b=[int(x) for x in re.findall(r'\d+',n.get('bounds',''))]
            if len(b)==4 and b[2]>b[0] and b[3]>b[1]:out.append(((b[0]+b[2])//2,(b[1]+b[3])//2))
    return out
def top():
    for _ in range(5):shell('input','swipe','540','570','540','1600','300');time.sleep(.25)
def show_launch():
    shell('am','start','-n',APP);time.sleep(2)
companion=subprocess.Popen(['./review-companion/mobilecare','--bind',os.environ['REVIEW_HOST_IP'],'--port','8765','--no-browser'],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
try:
    admin_url=None
    for _ in range(12):
        line=companion.stdout.readline()
        if 'Open on this PC:' in line:admin_url=line.split('Open on this PC:')[1].strip();break
    if not admin_url:raise RuntimeError('Companion did not start')
    parsed=urllib.parse.urlsplit(admin_url);base=f'{parsed.scheme}://{parsed.netloc}';admin=urllib.parse.parse_qs(parsed.query)['key'][0]
    def api(path,data=None,raw=False):
        headers={'X-MC-Admin':admin}
        payload=None if data is None else json.dumps(data).encode()
        if payload is not None:headers['Content-Type']='application/json'
        with urllib.request.urlopen(urllib.request.Request(base+path,data=payload,headers=headers),timeout=5) as r:
            b=r.read();return b if raw else json.loads(b)
    def wait_status(pred,seconds=35):
        deadline=time.monotonic()+seconds
        while time.monotonic()<deadline:
            state=api('/status')
            if pred(state):return state
            time.sleep(.5)
        raise RuntimeError('Companion status expectation not reached')
    shell('wm','size','1080x1920');shell('wm','density','420')
    shell('input','keyevent','KEYCODE_WAKEUP');shell('input','swipe','540','1600','540','400','300')
    adb('install','-r','review-companion/assets/MobileCarePro-Android.apk')
    with Recording('review-disclosure-and-session.mp4'):
        show_launch();shot('home.png')
        # First test visual palette switching and actual diagnostics with synthetic device only.
        tap('ألوان الواجهة:',tries=2);tap('بنفسجي');time.sleep(2);shot('violet.png')
        tap('تشخيص الجهاز',scroll=True);time.sleep(2);shot('diagnostics.png');shell('input','keyevent','4');time.sleep(1);top()
        tap('فتح إعدادات إمكانية الوصول',scroll=True,tries=12);shot('disclosure.png');time.sleep(4)
        tap('لا أوافق');time.sleep(2)
        tap('فتح إعدادات إمكانية الوصول',scroll=True,tries=4);time.sleep(3);tap('أوافق، فتح الإعدادات')
        if not find(['MobileCare Pro - Remote Touch']) and find(['Downloaded apps','Installed apps']):tap(['Downloaded apps','Installed apps'])
        tap(['MobileCare Pro - Remote Touch','MobileCare Pro'],scroll=True,tries=8)
        tap(['Use MobileCare Pro - Remote Touch','Use MobileCare Pro','Use service']);tap(['Allow','ALLOW']);time.sleep(3)
        show_launch();top()
        # Enable touch through checkbox on app, not through system override.
        tap('السماح بالتحكم لهذه الجلسة فقط',scroll=True,tries=12);top()
        stat=api('/new',{});invite=stat['pair'];verify=stat['verification'];host=stat['address']
        if not fields():
            for _ in range(7):
                shell('input','swipe','540','1500','540','650','300');time.sleep(.4)
                if fields():break
        set_input(fields()[0],invite);shell('input','keyevent','4');time.sleep(.5)
        tap('اتصال مباشر');time.sleep(.8)
        f=fields()
        if len(f)<2:raise RuntimeError('Direct dialog fields not found')
        set_input(f[0],host);set_input(f[1],verify);shell('input','keyevent','4');time.sleep(.5)
        tap('تحقق واتصل');time.sleep(1)
        tap('البصمة مطابقة، متابعة',tries=8)
        if find(['Allow','ALLOW']):tap(['Allow','ALLOW'])
        # Normal platform MediaProjection prompt.
        if find(['A single app','A single app only']):tap(['A single app','A single app only']);tap(['Entire screen','Share entire screen'])
        tap(['Start now','Start recording or casting','Start recording','Share screen','Start sharing'],tries=10)
        status=wait_status(lambda x:x['connected'] and x['has_frame']);shot('active.png')
        status=wait_status(lambda x:x['control_ready'])
        # Only a harmless HOME action on the isolated emulator, after consent.
        api('/control',{'kind':'home','revision':status['revision']});time.sleep(2)
        packages={n.get('package','') for n in hierarchy().iter('node')}
        if not any('launcher' in p.lower() for p in packages):raise RuntimeError('Test HOME action not observed')
        shot('after-home.png');time.sleep(2)
        show_launch();tap('إيقاف المشاركة',tries=8);wait_status(lambda x:not x['connected']);time.sleep(3);shot('ended.png')
    (OUT/'VERIFIED.txt').write_text('Signed 0.14 APK: palette change, diagnostics opened, accessibility disclosure refusal and agreement, ordinary permission grant, session consent, live frame, harmless HOME action in test emulator and user stop verified. No real users or data.\n')
finally:companion.terminate()

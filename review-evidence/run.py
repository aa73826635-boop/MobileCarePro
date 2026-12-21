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
            shell('input','tap',*map(str,point)); time.sleep(0.7); return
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

# Actual companion implementation, not a mocked server. Credentials are disposable
# local test-only invitations, never account data; no key is written to artifacts.
companion=subprocess.Popen(['./review-companion/mobilecare','--bind',os.environ['REVIEW_HOST_IP'],'--port','8765','--no-browser'],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
admin_url=None
try:
    for _ in range(9):
        line=companion.stdout.readline()
        if 'Open on this PC:' in line:
            admin_url=line.split('Open on this PC:')[1].strip(); break
    if not admin_url: raise RuntimeError('Companion did not start')
    parsed=urllib.parse.urlsplit(admin_url)
    base=f'{parsed.scheme}://{parsed.netloc}'
    admin=urllib.parse.parse_qs(parsed.query)['key'][0]
    def api(path, data=None, raw=False):
        headers={'X-MC-Admin':admin}
        payload=None if data is None else json.dumps(data).encode()
        if payload is not None: headers['Content-Type']='application/json'
        with urllib.request.urlopen(urllib.request.Request(base+path,data=payload,headers=headers),timeout=5) as r:
            b=r.read(); return b if raw else json.loads(b)
    def wait_status(predicate, seconds=35):
        deadline=time.monotonic()+seconds
        while time.monotonic()<deadline:
            status=api('/status')
            if predicate(status): return status
            time.sleep(.5)
        raise RuntimeError('Companion status expectation not reached')
    shell('wm','size','1080x1920'); shell('wm','density','420')
    shell('input','keyevent','KEYCODE_WAKEUP'); shell('input','swipe','540','1600','540','400','300')
    adb('install','-r','android/app/build/outputs/apk/debug/app-debug.apk')
    shell('am','start','-n',APP); time.sleep(3)
    shot('01-app-home.png')
    with Recording('accessibility-disclosure.mp4'):
        tap('فتح إعدادات إمكانية الوصول',scroll=True)
        shot('02-accessibility-disclosure.png'); time.sleep(2)
        tap('لا أوافق'); time.sleep(2)
        tap('فتح إعدادات إمكانية الوصول',scroll=True)
        time.sleep(2); tap('أوافق، فتح الإعدادات')
        # Android's actual settings, using the same visible steps as a user.
        if not find(['MobileCare Pro - Remote Touch']) and find(['Downloaded apps','Installed apps']): tap(['Downloaded apps','Installed apps'])
        tap(['MobileCare Pro - Remote Touch','MobileCare Pro'],scroll=True)
        tap(['Use MobileCare Pro - Remote Touch','Use MobileCare Pro','Use service'])
        tap(['Allow','ALLOW'])
        time.sleep(3)
    shell('input','keyevent','KEYCODE_BACK')
    shell('input','keyevent','KEYCODE_BACK')
    shell('am','start','-W','-n',APP); time.sleep(2)
    # Find the real invitation field; avoid an unconditional swipe that may
    # bring up system UI or scroll a visible input out of view.
    field=None
    for i in range(6):
        root=hierarchy()
        field=next((n for n in root.iter('node') if n.get('class')=='android.widget.EditText' and n.get('package')=='com.mobilecare.pro'),None)
        if field is not None: break
        if not any(n.get('package')=='com.mobilecare.pro' for n in root.iter('node')):
            shell('input','keyevent','KEYCODE_BACK')
            shell('am','start','-W','-n',APP)
        else:
            shell('input','swipe','540','500','540','1500','300')
        time.sleep(1)
    if field is None:
        shot('diagnostic-before-invitation.png')
        (OUT/'diagnostic-ui.xml').write_bytes(ET.tostring(root))
        raise RuntimeError('Invitation input not visible')
    # Update the invitation immediately before a session, since it expires.
    invite=api('/new',{})['pair']
    if not re.fullmatch(r'[0-9]{7}',invite):raise RuntimeError('Not a seven-digit invitation')
    b=[int(x) for x in re.findall(r'\d+',field.get('bounds',''))]
    with Recording('session-and-stop.mp4'):
        shell('input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2))
        shell('input','text',shlex.quote(invite)); shell('input','keyevent','4'); time.sleep(1)
        tap('أسمح بالتحكم باللمس لهذا الاتصال فقط',scroll=True)
        root=hierarchy()
        c=next((n for n in root.iter('node') if 'أسمح بالتحكم باللمس' in n.get('text','')),None)
        if c is None or c.get('checked')!='true':
            if c is None: raise RuntimeError('Control checkbox not visible')
            b=[int(x) for x in re.findall(r'\d+',c.get('bounds',''))]
            shell('input','tap',str(b[0]+36),str((b[1]+b[3])//2)); time.sleep(.5)
            root=hierarchy(); c=next((n for n in root.iter('node') if 'أسمح بالتحكم باللمس' in n.get('text','')),None)
            if c is None or c.get('checked')!='true': raise RuntimeError('Consent checkbox not checked')
        tap('موافقة وبدء مشاركة الشاشة',scroll=True,tries=8)
        # Seven-digit invite; automatic discovery first, and the documented
        # manual local-address discovery fallback if emulator NAT blocks UDP broadcast.
        time.sleep(4)
        if find(['لم يتم العثور على الكمبيوتر']):
            tap('بحث بعنوان الكمبيوتر')
            root=hierarchy(); field=next(n for n in root.iter('node') if n.get('class')=='android.widget.EditText')
            b=[int(x) for x in re.findall(r'\d+',field.get('bounds',''))]
            shell('input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2))
            shell('input','text',os.environ['REVIEW_HOST_IP']); shell('input','keyevent','4');tap('بحث');time.sleep(4)
        # Do not blindly approve a discovered candidate: verify the exact
        # short fingerprint displayed by the real companion first.
        label=api('/status')['verification']
        if not find([label]):raise RuntimeError('Computer verification label missing or mismatched')
        shot('03-computer-verification.png');time.sleep(2)
        tap('البصمة مطابقة، متابعة'); time.sleep(1)
        # Notification dialog (first run), then platform MediaProjection consent.
        if find(['Allow','ALLOW']): tap(['Allow','ALLOW'])
        # On current Android versions this is a separate OS confirmation.
        if find(['A single app']):
            tap('A single app'); tap(['Entire screen','Entire display'])
        tap(['Start','Start now','Start sharing','Share screen'],tries=8)
        status=wait_status(lambda s:s['connected'] and s['has_frame'])
        shot('04-active-session.png'); (OUT/'desktop-received-frame.jpg').write_bytes(api('/frame',raw=True))
        status=wait_status(lambda s:s['control_ready'])
        api('/control',{'kind':'home','revision':status['revision']})
        time.sleep(2)
        # A real remote operator action must change the visible Android window.
        root=hierarchy(); packages={n.get('package','') for n in root.iter('node')}
        if not any('launcher' in p.lower() for p in packages): raise RuntimeError('Remote Home action did not reach the launcher')
        (OUT/'desktop-frame-after-remote-home.jpg').write_bytes(api('/frame',raw=True)); time.sleep(2)
        # Test-user operates the system UI, not the remote service.
        shell('cmd','statusbar','expand-notifications'); time.sleep(2)
        shot('05-visible-session-notification.png'); time.sleep(2)
        tap('إيقاف',tries=5)
        wait_status(lambda s:not s['connected']); time.sleep(2)
    shell('am','start','-n',APP); time.sleep(2); shot('06-session-ended.png')
    (OUT/'VERIFIED.txt').write_text('Actual APK launched on Android emulator; disclosure refusal and acceptance, normal system accessibility consent, MediaProjection consent, receipt of a genuine live screen frame, remote Home action and notification Stop verified. No production user data.\n')
finally:
    companion.terminate()

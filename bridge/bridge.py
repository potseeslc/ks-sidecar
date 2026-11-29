"""Local, text-only Kiosk companion adapter. Never logs conversation content."""
import asyncio, json, logging, math, os, socket, time
from pathlib import Path
from aiohttp import web, ClientSession, ClientTimeout, WSMsgType
from zeroconf import ServiceInfo
from zeroconf.asyncio import AsyncZeroconf

STATE=Path(os.environ.get('COMPANION_STATE',str(Path.home()/'.config/kiosk-esp32-companion')))
BIND=os.environ.get('COMPANION_BIND','127.0.0.1')
DOT=os.environ.get('COMPANION_DOT','127.0.0.1')
PORT=int(os.environ.get('COMPANION_PORT','8791'))
IDENT=os.environ.get('COMPANION_ID','esp32-companion-example')
NAME=os.environ.get('COMPANION_NAME','ESP32 Conversation Screen')
HA=os.environ.get('HA_URL','http://homeassistant.local:8123')
SERVICE=os.environ.get('PANEL_SERVICE','example_panel_companion_view')
LEVEL_SERVICE=SERVICE.removesuffix('_view')+'_level'
TOKEN=Path(os.environ.get('HA_TOKEN_FILE',str(Path.home()/'.config/homeassistant/token')))
HIDDEN={'phase':'hidden','speaker':'','color':'','command':'','answer':''}

def valid_level(value):
    if isinstance(value,bool) or not isinstance(value,(int,float)) or not math.isfinite(value):return None
    return round(max(0.,min(1.,float(value))),3)

def simplify(view):
    def text(key,limit):
        value=view.get(key,'')
        return value[:limit] if isinstance(value,str) else ''
    phase=text('phase',32)
    if phase=='hidden': return HIDDEN.copy()
    return dict(phase=phase,speaker=text('speaker',80),color=text('speakerColor',7),command=text('command',1200),answer=text('answer',6000))

class Bridge:
    def __init__(self):
        STATE.mkdir(parents=True,exist_ok=True,mode=0o700)
        self.saved=STATE/'pairing.json'
        self.pair=json.loads(self.saved.read_text()) if self.saved.exists() else None
        self.latest=HIDDEN.copy();self.changed=asyncio.Event();self.connected=False
        self.last_send=0.;self.last_error='';self.last_sent=HIDDEN.copy()
        self.level=0.;self.level_at=0.;self.level_peak=0.;self.level_ticks=0;self.level_sends=0;self.level_error=''
    async def identity(self,req):
        return web.json_response({'id':IDENT,'name':NAME,'companion':True,'version':'bridge-1'})
    async def invite(self,req):
        if req.remote!=DOT: raise web.HTTPForbidden()
        d=await req.json();source=d.get('from',{})
        if not isinstance(source,dict) or len(d.get('nonce',''))<32: raise web.HTTPBadRequest()
        port=source.get('port',2324)
        if port!=2324 or source.get('tls',False): raise web.HTTPBadRequest(text='Unexpected endpoint')
        async with self.http.get(f'http://{DOT}:2324/api/fleet/identity') as r:
            actual=await r.json()
        if actual.get('id')!=source.get('id'): raise web.HTTPForbidden()
        self.pair={'nonce':d['nonce'],'id':source['id']}
        fd=os.open(self.saved,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600)
        with os.fdopen(fd,'w') as f:json.dump(self.pair,f)
        logging.info('Accepted invitation from configured kiosk')
        return web.json_response({'ok':True,'data':{'status':'accepted'}})
    async def poll(self,req):
        if req.remote!=DOT: raise web.HTTPForbidden()
        accepted=self.pair and req.match_info['nonce']==self.pair['nonce']
        return web.json_response({'ok':True,'data':{'status':'accepted' if accepted else 'unknown'}})
    async def leave(self,req):
        if req.remote!=DOT: raise web.HTTPForbidden()
        d=await req.json()
        if self.pair and d.get('nonce')==self.pair['nonce']:
            self.pair=None;self.saved.unlink(missing_ok=True);self.latest=HIDDEN.copy();self.changed.set()
        return web.json_response({'ok':True})
    async def health(self,req):
        return web.json_response({'paired':bool(self.pair),'connected':self.connected,'panel_service':SERVICE,'last_panel_update':self.last_send,'last_error':self.last_error,'level_ticks':self.level_ticks,'level_sends':self.level_sends,'level_error':self.level_error})
    async def listen(self):
        while True:
            if not self.pair: await asyncio.sleep(2);continue
            pair=dict(self.pair)
            try:
                async with self.http.ws_connect(f'http://{DOT}:2324/api/companion/stream',params={'id':IDENT,'nonce':pair['nonce']},heartbeat=20,max_msg_size=2*1024*1024) as ws:
                    self.connected=True;logging.info('Companion stream connected')
                    async for msg in ws:
                        if self.pair!=pair:break
                        if msg.type==WSMsgType.TEXT:
                            d=json.loads(msg.data)
                            if d.get('t')=='view' and isinstance(d.get('view'),dict):
                                if d['view'].get('phase')!=self.latest.get('phase'):
                                    self.level=0.;self.level_peak=0.;self.level_at=0.
                                self.latest=simplify(d['view']);self.changed.set()
                            elif d.get('t')=='tick':
                                level=valid_level(d.get('level'))
                                if level is not None:
                                    self.level=level;self.level_peak=max(self.level_peak,level);self.level_at=time.monotonic();self.level_ticks+=1
                        elif msg.type in (WSMsgType.ERROR,WSMsgType.CLOSED):break
            except (Exception,) as e:
                logging.warning('Companion reconnect: %s',type(e).__name__)
            finally:
                self.connected=False;self.latest=HIDDEN.copy();self.changed.set()
            await asyncio.sleep(3)
    async def deliver(self):
        while True:
            try:await asyncio.wait_for(self.changed.wait(),timeout=25)
            except asyncio.TimeoutError:pass
            self.changed.clear()
            await asyncio.sleep(.15) # coalesce streamed response updates
            data=dict(self.latest)
            if data==HIDDEN and self.last_sent==HIDDEN:continue
            try:
                token=TOKEN.read_text().strip()
                async with self.http.post(f'{HA}/api/services/esphome/{SERVICE}',json=data,headers={'Authorization':'Bearer '+token}) as r:
                    if r.status>=300:raise RuntimeError(f'HTTP {r.status}')
                    await r.read()
                self.last_sent=data;self.last_send=time.time();self.last_error=''
            except Exception as e:
                self.last_error=str(e) if isinstance(e,RuntimeError) else type(e).__name__
                logging.warning('Panel delivery failed: %s',self.last_error)
                await asyncio.sleep(2);self.changed.set()
    async def deliver_levels(self):
        # Coalesce to at most eight small calls/sec; never queue old audio levels.
        # Panel interpolates at 25 fps. Only numeric envelope, never PCM/audio.
        sent=None;sent_at=0.
        while True:
            await asyncio.sleep(.125)
            if not self.connected or self.latest['phase']=='hidden':
                sent=None;self.level_peak=0.;continue
            now=time.monotonic()
            level=max(self.level,self.level_peak) if now-self.level_at<.75 else 0.
            self.level_peak=0.
            if level==sent and now-sent_at<.5:continue
            try:
                async with self.http.post(f'{HA}/api/services/esphome/{LEVEL_SERVICE}',json={'level':level},headers={'Authorization':'Bearer '+TOKEN.read_text().strip()},timeout=ClientTimeout(total=2)) as r:
                    if r.status>=300:raise RuntimeError(f'HTTP {r.status}')
                    await r.read()
                sent=level;sent_at=time.monotonic();self.level_sends+=1;self.level_error=''
            except Exception as e:
                self.level_error=str(e) if isinstance(e,RuntimeError) else type(e).__name__
                await asyncio.sleep(1)
    async def run(self):
        async with ClientSession(timeout=ClientTimeout(total=12)) as self.http:
            app=web.Application(client_max_size=16384)
            app.add_routes([web.get('/api/companion/identity',self.identity),web.get('/api/fleet/identity',self.identity),web.post('/api/companion/invite',self.invite),web.get('/api/companion/invite/{nonce}',self.poll),web.post('/api/companion/leave',self.leave),web.get('/health',self.health)])
            runner=web.AppRunner(app,access_log=None);await runner.setup();await web.TCPSite(runner,BIND,PORT).start()
            zc=AsyncZeroconf(interfaces=[BIND])
            info=ServiceInfo('_kiosk-satellite._tcp.local.',f'ks-{IDENT}._kiosk-satellite._tcp.local.',addresses=[socket.inet_aton(BIND)],port=PORT,properties={'id':IDENT,'name':NAME,'version':'bridge-1','port':str(PORT)},server='esp32-companion-bridge.local.')
            await zc.async_register_service(info)
            try:await asyncio.gather(self.listen(),self.deliver(),self.deliver_levels())
            finally:await zc.async_unregister_service(info);await zc.async_close();await runner.cleanup()
if __name__=='__main__':
    logging.basicConfig(level=logging.INFO,format='%(asctime)s %(message)s')
    async def main():
        await Bridge().run()
    asyncio.run(main())

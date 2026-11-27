"""Exercise the packaged SPA and API together in a disposable H2 database."""
import argparse
import datetime as dt
import json
import os
import re
import subprocess
import tempfile
import time
import urllib.request
import uuid
from contextlib import contextmanager
from decimal import Decimal
from pathlib import Path

from playwright.sync_api import sync_playwright, expect

ROOT = Path(__file__).resolve().parents[1]


@contextmanager
def isolated_venue(jar, folder):
    # Make the next hourly slot bookable and within the normal 60-minute check-in window.
    offset = (8 - dt.datetime.now(dt.timezone.utc).hour + 12) % 24 - 12
    zone = 'UTC' if not offset else f'Etc/GMT{-offset:+d}'
    log_path = folder / 'server.log'
    env = dict(os.environ, APP_JWT_SECRET=uuid.uuid4().hex + uuid.uuid4().hex)
    args = ['java', '-Dfile.encoding=UTF-8', '-Duser.timezone=' + zone, '-jar', str(jar),
            '--server.address=127.0.0.1', '--server.port=0', '--app.seed-demo=true', '--spring.profiles.active=h2',
            '--spring.datasource.url=jdbc:h2:mem:ui;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1']
    with log_path.open('wb') as log:
        proc = subprocess.Popen(args, cwd=folder, env=env, stdout=log, stderr=subprocess.STDOUT)
        try:
            end = time.monotonic()+70
            while time.monotonic()<end and proc.poll() is None:
                text = log_path.read_text('utf-8', errors='replace')
                port = re.search(r'Tomcat started on port (\d+)', text)
                if port:
                    base = 'http://127.0.0.1:'+port[1]
                    try: ready = len(api(base, '/public/courts')) >= 7
                    except (OSError, ValueError, KeyError): ready = False
                    if ready:
                        yield base, zone, dt.timezone(dt.timedelta(hours=offset))
                        return
                time.sleep(.25)
            raise RuntimeError('Sandbox venue did not start: '+log_path.read_text('utf-8', errors='replace')[-1400:])
        finally:
            proc.terminate()
            try: proc.wait(timeout=10)
            except subprocess.TimeoutExpired: proc.kill(); proc.wait()


def api(base, path, data=None, token=None, money=False):
    headers={'Content-Type':'application/json'}
    if token: headers['Authorization']='Bearer '+token
    if money: headers.update({'Idempotency-Key':str(uuid.uuid4()), 'X-Request-Time':str(int(time.time()))})
    req=urllib.request.Request(base+'/api'+path, data=None if data is None else json.dumps(data).encode(),headers=headers)
    with urllib.request.urlopen(req, timeout=10) as res: obj=json.load(res)
    assert obj['code']==200, (path,obj['code'],obj['msg'])
    return obj['data']


def exercise(base,zone,tz,shots,work):
    def account(name): return api(base, '/auth/login', {'username':name,'password':'admin123' if name=='admin' else '123456'})['token']
    admin=account('admin'); player='gate_test'; day=dt.datetime.now(tz).date(); tomorrow=str(day+dt.timedelta(days=1))
    name='验收练习馆'; court=api(base,'/admin/courts',{'name':name,'courtType':'INDOOR','price':'21.75','peakPrice':'32.25','openHour':0,'closeHour':24,'status':'OPEN'},admin)['id']
    errors=[]; visited=[]; completed=[]
    with sync_playwright() as pw:
        browser=pw.chromium.launch(headless=True,args=['--enable-unsafe-swiftshader','--use-angle=swiftshader'])
        def new_page(width=1366,height=840):
            ctx=browser.new_context(viewport={'width':width,'height':height},timezone_id=zone,reduced_motion='reduce',locale='zh-CN')
            pg=ctx.new_page(); pg.set_default_timeout(12000)
            pg.on('pageerror',lambda e:errors.append('JS: '+str(e)))
            pg.on('response',lambda r:errors.append(f'HTTP {r.status}: '+r.url.split('?')[0]) if r.status>=500 else None)
            return pg
        g=new_page(); op=new_page(); member=new_page()
        def goto(pg,url,marker):
            pg.goto(base+url,wait_until='networkidle'); pg.locator(marker).first.wait_for(state='visible');visited.append(url)
            assert 'STUB' not in pg.locator('body').inner_text()
        def btn(pg,name): return pg.get_by_role('button',name=name,exact=True)
        def snap(pg,name):
            if shots:
                shots.mkdir(parents=True,exist_ok=True)
                pg.screenshot(path=shots/(name+'.png'), animations='disabled')
        goto(g,'/','.hero-title');g.locator('.court-card').first.wait_for();expect(g.locator('.court3d')).to_be_visible();snap(g,'home')
        goto(g,'/courts','a[href="/courts/1"]');g.locator('a[href="/courts/1"]').first.click();g.locator('h1').filter(has_text='主馆').wait_for()
        goto(g,'/book','.slot.s-free');snap(g,'calendar')
        goto(g,'/notices','h1');expect(g.get_by_role('heading',name='场馆公告')).to_be_visible()
        goto(g,'/admin/dashboard','form');assert '/login' in g.url
        # Register through the public form. Re-enter as a guest to exercise the redirect.
        goto(member,'/register','form');reg=member.locator('form input')
        for idx,value in [(0,player),(1,'验收球员'),(3,'123456'),(4,'123456')]:reg.nth(idx).fill(value)
        btn(member,'注册并登录').click();member.wait_for_url('**/book',timeout=10000)
        token=account(player)
        visit=f'/book?date={tomorrow}&court={court}&start=10&end=11'
        goto(g,visit,'.dock');btn(g,'去确认').click();btn(g,'去登录').click();g.get_by_placeholder('请输入用户名').fill(player);g.get_by_placeholder('请输入密码').fill('123456');btn(g,'登录').click();g.locator('.dock').wait_for();expect(g.locator('.pick-time')).to_contain_text('10:00')
        btn(g,'去确认').click();btn(g,'去充值').click();g.locator('#player-amount').fill('200.00');btn(g,'确认充值').click();g.locator('.dock').wait_for();expect(g.locator('.pick-time')).to_contain_text('10:00')
        btn(g,'去确认').click();g.get_by_role('button',name=re.compile('^确认支付')).click();g.get_by_role('heading',name='约好了').wait_for();btn(g,'查看预约').click();g.locator('.pass-page canvas.qr').wait_for()
        order_id=g.url.rstrip('/').split('/')[-1];book=api(base,'/bookings/'+order_id,token=token)
        assert Decimal(str(api(base,'/user/me',token=token)['user']['balance'])) == Decimal('200')-Decimal(str(book['amount']))
        btn(g,'取消预约').click();btn(g,'确认取消预约').click();expect(g.locator('.match-sheet')).to_contain_text('场次已取消');assert Decimal(str(api(base,'/user/me',token=token)['user']['balance']))==200
        completed.append('register -> guest slot -> login -> top up -> original slot -> pay -> ticket -> refund')
        goto(op,'/login','form');btn(op,'管理员 admin').click();op.wait_for_url('**/admin/dashboard');op.locator('canvas').first.wait_for()
        for slug in ['schedule','bookings','checkin','courts','users','reviews','notices']:
            goto(op,'/admin/'+slug,'main.content h2')
        btn(op,'新建公告').click();op.get_by_placeholder('例如：周末主馆开放时间调整').fill('周末训练开放');op.locator('[role=dialog] textarea').fill('练习馆开放预订');btn(op,'发布公告').click();op.get_by_role('heading',name='周末训练开放').wait_for()
        goto(g,'/notices','h1');expect(g.get_by_text('周末训练开放',exact=True).first).to_be_visible()
        goto(op,'/screen','main.arena');op.locator('canvas').first.wait_for();btn(op,'近 7 天').click();expect(btn(op,'近 7 天')).to_have_attribute('aria-pressed','true');btn(op,'按星期').click();op.get_by_role('heading',name='预约需求热力图').wait_for();btn(op,'按场地').click();op.get_by_role('heading',name='场地利用率热力图').wait_for();op.wait_for_timeout(700);snap(op,'arena')
        completed.append('admin publication -> public notice; dashboard and screen period selection')
        # Decode the real display QR as an image; no bypass of check-in rules or camera permissions.
        hour=dt.datetime.now(tz).hour+1
        def reserve(who): return api(base,'/bookings',{'courtId':court,'date':str(day),'startHour':hour,'endHour':hour+1},who,True)
        today=reserve(token);goto(op,'/kiosk/'+str(court),'.qr-frame canvas');file=work/'gate.png';op.locator('.qr-frame canvas').screenshot(path=file)
        goto(g,'/my/scan','input[type=file], .scan-page');g.locator('input[type=file]').set_input_files(file);g.locator('.checked').wait_for();assert api(base,'/bookings/'+str(today['id']),token=token)['status']=='CHECKED_IN'
        goto(g,'/my/bookings/'+str(today['id']),'.match-sheet');btn(g,'评价场地').click();g.locator('.el-rate__item').nth(4).click();g.locator('[role=dialog] textarea').fill('地板抓地力很好');btn(g,'提交评价').click();g.get_by_text('已评价',exact=True).wait_for();reviews=api(base,f'/public/courts/{court}/reviews');assert reviews['records'][0]['content']=='地板抓地力很好'
        completed.append('rotating wall QR -> file decode -> player check-in -> rating -> public review')
        # At the desk, two distinct same-hour bookings can be verified in succession without reloading.
        goto(op,'/admin/checkin','.front-desk'); desk=op.get_by_placeholder('BKAB12CD')
        for i in range(2):
            court2=api(base,'/admin/courts',{'name':'核销测试'+str(i),'courtType':'OUTDOOR','price':'4.25','peakPrice':'4.25','openHour':0,'closeHour':24,'status':'OPEN'},admin)['id']
            who=api(base,'/auth/register',{'username':'deskuser'+str(i),'nickname':'球员'+str(i),'password':'123456'})['token']
            api(base,'/user/recharge',{'amount':'10.00'},who,True)
            ticket=api(base,'/bookings',{'courtId':court2,'date':str(day),'startHour':hour,'endHour':hour+1},who,True)
            desk.fill(ticket['checkinCode']);btn(op,'手动核销').click();expect(op.locator('.success-card h2')).to_contain_text('球员'+str(i)+' 已签到')
        completed.append('two successive front-desk admissions without page reload')
        goto(g,'/my/bookings','.ticket-row');goto(g,'/my','.account');goto(g,'/screen','.hero-title');assert '/screen' not in g.url
        g.set_viewport_size({'width':390,'height':844});goto(g,'/book','.slot.s-free');assert g.evaluate('document.documentElement.scrollWidth <= innerWidth+1');goto(g,'/my/bookings','.ticket-row');assert g.evaluate('document.documentElement.scrollWidth <= innerWidth+1')
        assert not errors, errors
        print(json.dumps({'routes':len(set(visited)), 'journeys':completed,'browserErrors':errors},ensure_ascii=True,indent=2))
        browser.close()


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar',type=Path,default=ROOT/'backend/target/hoops-arena.jar')
    parser.add_argument('--screenshots',type=Path)
    args=parser.parse_args()
    if not args.jar.is_file(): parser.error('Build the executable jar first.')
    with tempfile.TemporaryDirectory(prefix='hoops-acceptance-') as tmp:
        folder=Path(tmp)
        with isolated_venue(args.jar.resolve(),folder) as (base,zone,tz):
            exercise(base,zone,tz,args.screenshots,folder)


if __name__=='__main__': main()

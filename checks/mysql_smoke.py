"""Start a private MySQL server and a HOOPS jar; never connect to an existing service."""
import argparse
import json
import os
import re
import secrets
import socket
import subprocess
import tempfile
import time
import urllib.request
import uuid
from datetime import date, timedelta
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]


def main():
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--mysql-bin',type=Path,required=True)
    cli.add_argument('--jar',type=Path,default=ROOT/'backend/target/hoops-arena.jar')
    args=cli.parse_args(); exe='.exe' if os.name=='nt' else ''
    server=args.mysql_bin/('mysqld'+exe); client=args.mysql_bin/('mysql'+exe); ctl=args.mysql_bin/('mysqladmin'+exe)
    if not all(f.is_file() for f in (args.jar,server,client,ctl)):cli.error('Provide the mysql bin folder and a built HOOPS jar.')
    with tempfile.TemporaryDirectory(prefix='hoops-mysql-') as tmp:
        root=Path(tmp);data=root/'data';data.mkdir();pw=secrets.token_hex(24)
        with socket.socket() as sock: sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
        flags=[str(server),'--no-defaults','--basedir='+str(args.mysql_bin.parent),'--datadir='+str(data)]
        subprocess.run(flags+['--initialize-insecure'],cwd=tmp,check=True,capture_output=True,timeout=100)
        bootstrap=root/'start.sql';bootstrap.write_text("ALTER USER 'root'@'localhost' IDENTIFIED BY '"+pw+"';\nCREATE DATABASE court_booking CHARACTER SET utf8mb4;\n",encoding='ascii')
        env=dict(os.environ,MYSQL_PWD=pw);host=['--no-defaults','--protocol=TCP','-h127.0.0.1','-P'+str(port),'-uroot']
        app=None; owned=False
        with (root/'sql.log').open('wb') as sqllog, (root/'app.log').open('wb') as applog:
            db=subprocess.Popen(flags+['--bind-address=127.0.0.1','--port='+str(port),'--character-set-server=utf8mb4','--init-file='+str(bootstrap),'--console'],cwd=tmp,stdout=sqllog,stderr=subprocess.STDOUT)
            try:
                for _ in range(100):
                    if db.poll() is not None:raise RuntimeError('Private MySQL failed to start: '+(root/'sql.log').read_text(errors='replace')[-900:])
                    ready=subprocess.run([str(client),*host,'-BN','-e','SELECT @@datadir'],env=env,capture_output=True)
                    if ready.returncode==0 and Path(ready.stdout.decode().strip()).resolve()==data.resolve():
                        owned=True;break
                    time.sleep(.25)
                else:raise RuntimeError('Sandbox MySQL readiness check failed')
                app=subprocess.Popen(['java','-Dfile.encoding=UTF-8','-jar',str(args.jar.resolve()),'--server.port=0','--server.address=127.0.0.1','--spring.profiles.active=mysql','--app.seed-demo=true'],cwd=tmp,
                    env=dict(os.environ,DB_HOST='127.0.0.1',DB_PORT=str(port),DB_USER='root',DB_PASSWORD=pw,APP_JWT_SECRET=secrets.token_hex(36)),stdout=applog,stderr=subprocess.STDOUT)
                def api(path,body=None,token=None,key=None):
                    headers={'Content-Type':'application/json','X-Request-Time':str(int(time.time())),'Idempotency-Key':str(key or uuid.uuid4())}
                    if token:headers['Authorization']='Bearer '+token
                    req=urllib.request.Request(base+'/api'+path,data=None if body is None else json.dumps(body).encode(),headers=headers)
                    with urllib.request.urlopen(req,timeout=12) as r:o=json.load(r)
                    assert o['code']==200,(path,o['msg']);return o['data']
                for _ in range(250):
                    text=(root/'app.log').read_text('utf-8',errors='replace')
                    if app.poll() is not None:raise RuntimeError(text[-3000:])
                    match=re.search(r'Tomcat started on port (\d+)',text)
                    if match:
                        base='http://127.0.0.1:'+match[1]
                        if api('/public/courts'):break
                    time.sleep(.25)
                else:raise RuntimeError('Seeded MySQL service did not start')
                t=api('/auth/register',{'username':'mysqlcheck','password':'123456','nickname':'球员'})['token'];key=uuid.uuid4()
                assert api('/user/recharge',{'amount':'500.00'},t,key)==api('/user/recharge',{'amount':'500.00'},t,key)==500
                d=str(date.today()+timedelta(days=3));grid=api('/public/schedule?date='+d)
                court,h=next((r['court']['id'],s['hour']) for r in grid['rows'] for s in r['cells'] if s['state']=='FREE')
                b=api('/bookings',{'date':d,'courtId':court,'startHour':h,'endHour':h+1},t)
                assert api('/bookings/'+str(b['id'])+'/cancel',{},t)['refundAmount']==b['amount']
                assert api('/user/me',token=t)['user']['balance']==500
                assert api('/user/wallet-logs',token=t)['total']==3
                print('PASS: MySQL private schema, Unicode, registration, idempotent recharge, reserve, refund and ledger.')
            finally:
                if app and app.poll() is None:app.terminate();app.wait(timeout=12)
                if db.poll() is None and owned:
                    subprocess.run([str(ctl),*host,'shutdown'],env=env,capture_output=True,timeout=15)
                    try:db.wait(timeout=15)
                    except subprocess.TimeoutExpired:db.terminate();db.wait(timeout=10)
                elif db.poll() is None:db.terminate();db.wait(timeout=10)


if __name__=='__main__':main()

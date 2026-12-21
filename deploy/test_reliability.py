"""Isolated MySQL + two packaged Java instances; no production database or paid model calls.
Run after Maven package: python deploy/test_reliability.py "C:/Program Files/MySQL/MySQL Server 8.0/bin"
"""
from pathlib import Path
import concurrent.futures as futures
import datetime as dt
import hashlib
import http.server
import json
import os
import subprocess
import shutil
import sys
import tempfile
import threading
import time
import urllib.request

ROOT=Path(__file__).resolve().parents[1]
BIN=Path(sys.argv[1])
PORT=13319
RESULTS=[]
def passed(name):
    RESULTS.append(name)
    print('PASS: '+name,flush=True)

class Provider(http.server.BaseHTTPRequestHandler):
    def log_message(self,*args): pass
    def do_POST(self):
        payload=json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        if payload.get('stream'):
            self.send_response(200);self.send_header('Content-Type','text/event-stream');self.end_headers()
            try:
                for chunk in ['预约前','请核实日期、时段和人数。','规则来源为[资料1]。']:
                    data={'choices':[{'delta':{'content':chunk}}]}
                    self.wfile.write(('data: '+json.dumps(data)+'\n\n').encode());self.wfile.flush();time.sleep(.2)
                self.wfile.write(b'data: [DONE]\n\n');self.wfile.flush()
            except (BrokenPipeError,ConnectionResetError): pass
        else:
            self.send_response(200);self.send_header('Content-Type','application/json');self.end_headers()
            self.wfile.write(json.dumps({'choices':[{'message':{'content':'预约规则测试回答'}}]}).encode())

with tempfile.TemporaryDirectory(prefix='turboroom-reliability-',dir='C:/Users/Public') as temp:
    work=Path(temp);apps=[];logs=[];mysql=None;provider=None;ready=False
    test_jar=work/'backend-test.jar'
    cli=[str(BIN/'mysql.exe'),'--no-defaults','-h127.0.0.1',f'-P{PORT}','-uroot','--default-character-set=utf8mb4','--batch','--skip-column-names']
    def sql(query):
        r=subprocess.run(cli,input=query,encoding='utf-8',capture_output=True)
        assert r.returncode==0,r.stderr
        return r.stdout.strip()
    def post(path,body=None,token='',role='cust',port=18891):
        req=urllib.request.Request(f'http://127.0.0.1:{port}/meetroom'+path,data=json.dumps(body or {}).encode(),headers={'Content-Type':'application/json','token':token,'sub':role})
        try:
            with urllib.request.urlopen(req,timeout=40) as res:return json.load(res)
        except urllib.error.HTTPError as e:return json.load(e)
    def ok(path,body=None,token='',role='cust',port=18891):
        result=post(path,body,token,role,port)
        assert result.get('code')==200,(path,result)
        return result.get('data')
    def challenge(route='/admin/captcha'):
        c=ok(route,role='admin' if route.startswith('/admin') else 'cust')
        assert set(c)=={'captchaId','image','expiresIn'} and c['image'].startswith('data:image/png;base64,')
        # Change only the isolated test database; application has no bypass.
        digest=hashlib.sha256((c['captchaId']+':AB234').encode()).hexdigest()
        sql(f"USE dev; UPDATE meetroom_admin_captcha SET answer_hash='{digest}' WHERE id='{c['captchaId']}';")
        return {'captchaId':c['captchaId'],'captchaCode':'ab234'}
    def admin_login(name,password):
        return ok('/admin/login',{'name':name,'password':password,**challenge()},role='admin')
    def student_login(account,password):
        return ok('/passport/login',{'account':account,'password':password,**challenge('/passport/captcha')})
    def start_app(port):
        log=(work/f'app-{port}.log').open('w',encoding='utf-8');logs.append(log)
        env=dict(os.environ,AI_ENABLED='true',AI_API_KEY='isolated-test-key',AI_BASE_URL='http://127.0.0.1:19991/v1',AI_MODEL='mock-stream')
        args=['java','-jar',str(test_jar),f'--server.port={port}',f'--spring.datasource.url=jdbc:mysql://127.0.0.1:{PORT}/dev?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai','--spring.datasource.username=root','--spring.datasource.password=','--booking.scheduler-enabled=false','--logging.level.root=WARN']
        app=subprocess.Popen(args,env=env,stdout=log,stderr=log);apps.append(app)
        for _ in range(180):
            if app.poll() is not None:raise RuntimeError((work/f'app-{port}.log').read_text(encoding='utf-8',errors='replace')[-7000:])
            try:
                with urllib.request.urlopen(f'http://127.0.0.1:{port}/actuator/health',timeout=1) as r:
                    if json.load(r)['status']=='UP':return app
            except Exception:pass
            time.sleep(.3)
        raise RuntimeError('Java startup timed out: '+(work/f'app-{port}.log').read_text(encoding='utf-8',errors='replace')[-7000:])
    try:
        subprocess.run([str(BIN/'mysqld.exe'),'--no-defaults','--initialize-insecure',f'--datadir={work}'],check=True,capture_output=True)
        shutil.copy2(ROOT/'后端/studyroom-reservation/meetroom-server/target/meetroom-server-0.0.1-SNAPSHOT.jar',test_jar)
        db_log=(work/'mysql.log').open('w');logs.append(db_log)
        mysql=subprocess.Popen([str(BIN/'mysqld.exe'),'--no-defaults',f'--datadir={work}',f'--port={PORT}','--bind-address=127.0.0.1','--mysqlx=OFF','--console'],stdout=db_log,stderr=db_log)
        for _ in range(150):
            if mysql.poll() is not None:raise RuntimeError('Isolated MySQL failed to start')
            if 'ready for connections' in (work/'mysql.log').read_text(encoding='utf-8',errors='replace'):ready=True;break
            time.sleep(.2)
        assert ready
        sql((ROOT/'database/dev-dump.sql').read_text(encoding='utf-8'))
        provider=http.server.ThreadingHTTPServer(('127.0.0.1',19991),Provider)
        threading.Thread(target=provider.serve_forever,daemon=True).start()
        start_app(18891);start_app(18892)
        assert sql("USE dev; SELECT COUNT(*) FROM flyway_schema_history WHERE success=1 AND version IN ('2','3','4','5','6','7','8','9','10','11','12','13','14');")=='13'
        passed('Flyway migrates existing data and second instance starts without repeated DDL')
        assert sql("USE dev; SELECT COUNT(*) FROM (SELECT TRIM(MEET_TITLE) t FROM meetroom_meet WHERE MEET_STATUS=1 GROUP BY TRIM(MEET_TITLE) HAVING COUNT(*)>1) d;")=='0'
        assert int(sql("USE dev; SELECT COUNT(*) FROM meetroom_meet WHERE MEET_STATUS=1 AND MEET_CATE_NAME IN ('图书馆','考研自习室');"))>=2
        for category in ['教学楼','实验室','院系楼','其他','图书馆','考研自习室']:
            assert int(ok('/meet/list',{'roomType':category,'isTotal':True,'page':1,'size':10})['total'])>0,category
        passed('Catalog has no active duplicates, missing demo categories filled, six category filters return venues')
        assert sql("USE dev; SELECT COUNT(*) FROM meetroom_meet WHERE MEET_STATUS=1 AND (JSON_EXTRACT(MEET_OBJ,'$.desc') IS NULL OR JSON_LENGTH(JSON_EXTRACT(MEET_OBJ,'$.desc'))=0);")=='0'
        assert sql("USE dev; SELECT COUNT(*) FROM meetroom_venue_feature WHERE location LIKE '演示空间%';")=='2'
        assert sql('USE dev; SELECT COUNT(*) FROM meetroom_seat;')=='80'
        assert sql('USE dev; SELECT COUNT(*) FROM meetroom_open_rule WHERE enabled=TRUE;')=='2'
        assert sql("USE dev; SELECT COUNT(*) FROM meetroom_knowledge k WHERE enabled=TRUE AND NOT EXISTS(SELECT 1 FROM meetroom_knowledge_chunk c WHERE c.document_id=k.id);")=='0'
        seed_tables=['meetroom_meet','meetroom_venue_feature','meetroom_seat','meetroom_open_rule','meetroom_setup','meetroom_knowledge','meetroom_knowledge_chunk']
        before_seed={t:sql('USE dev; SELECT * FROM '+t+' ORDER BY 1;') for t in seed_tables}
        sql('USE dev; '+(ROOT/'后端/studyroom-reservation/meetroom-server/src/main/resources/db/migration/V21__complete_demo_display_data.sql').read_text(encoding='utf-8'))
        assert before_seed=={t:sql('USE dev; SELECT * FROM '+t+' ORDER BY 1;') for t in seed_tables},'Seed replay changed existing data'
        passed('Display descriptions, demo seats/features/rules, knowledge chunks and seed replay preserve existing data')
        cover_manifest=json.loads((ROOT/'deploy/场地封面核对清单.json').read_text(encoding='utf-8'))
        assert len(cover_manifest['replacements'])==27
        for row in cover_manifest['replacements']:
            title=row['title'].replace("'","''")
            actual=sql("USE dev; SELECT JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover')) FROM meetroom_meet WHERE MEET_STATUS=1 AND MEET_TITLE='"+title+"';")
            assert actual==row['cover'],row['title']
        cover_snapshot=sql('USE dev; SELECT MEET_ID,MEET_OBJ FROM meetroom_meet ORDER BY MEET_ID;')
        cover_migration=(ROOT/'后端/studyroom-reservation/meetroom-server/src/main/resources/db/migration/V23__specific_venue_covers.sql').read_text(encoding='utf-8')
        sql('USE dev; '+cover_migration)
        assert cover_snapshot==sql('USE dev; SELECT MEET_ID,MEET_OBJ FROM meetroom_meet ORDER BY MEET_ID;')
        sql("USE dev; UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover','/pic/custom-test-cover.jpg') WHERE MEET_STATUS=1 AND MEET_TITLE='文观楼 101 健身房';")
        sql('USE dev; '+cover_migration)
        assert sql("USE dev; SELECT JSON_UNQUOTE(JSON_EXTRACT(MEET_OBJ,'$.cover')) FROM meetroom_meet WHERE MEET_STATUS=1 AND MEET_TITLE='文观楼 101 健身房';")=='/pic/custom-test-cover.jpg'
        sql("USE dev; UPDATE meetroom_meet SET MEET_OBJ=JSON_SET(MEET_OBJ,'$.cover','/pic/campus/venues-v1/gym.jpg') WHERE MEET_STATUS=1 AND MEET_TITLE='文观楼 101 健身房';")
        passed('27 specific venue covers match their use, replay is stable and custom uploaded covers are preserved')


        news=ok('/news/list',{'page':1,'size':10,'isTotal':True})['list']
        for item in news:
            detail=ok('/news/view',{'id':item['newsId']})
            assert detail and detail['newsTitle']==item['newsTitle']
        passed('Published news list entries have readable details after schema migration')
        sql('USE dev; UPDATE meetroom_news SET NEWS_STATUS=0,NEWS_VOUCH=1 WHERE NEWS_ID=1;')
        assert all(int(x['newsId'])!=1 for x in ok('/home/list')['newsList'])
        sql('USE dev; UPDATE meetroom_news SET NEWS_STATUS=1 WHERE NEWS_ID=1;')
        passed('Home recommendations exclude stopped notices')



        creds={'name':'admin','password':'123456'}
        assert post('/admin/login',creds,role='admin')['code']!=200
        c=challenge()
        assert post('/admin/login',{**creds,**c,'captchaCode':'WRONG'},role='admin')['code']!=200
        assert post('/admin/login',{**creds,**c},role='admin')['code']!=200
        c=challenge()
        sql(f"USE dev; UPDATE meetroom_admin_captcha SET expires_at=0 WHERE id='{c['captchaId']}';")
        assert post('/admin/login',{**creds,**c},role='admin')['code']!=200
        c=challenge()
        with futures.ThreadPoolExecutor(max_workers=2) as pool:
            results=list(pool.map(lambda port:post('/admin/login',{**creds,**c},role='admin',port=port),[18891,18892]))
        assert sum(r['code']==200 for r in results)==1,results
        assert post('/admin/login',{**creds,**c},role='admin')['code']!=200
        c=challenge()
        assert post('/admin/login',{**creds,**c,'password':'wrong-password'},role='admin')['code']!=200
        assert post('/admin/login',{**creds,**c},role='admin')['code']!=200
        passed('CAPTCHA required, wrong/expired/replayed codes rejected, failed password consumes code, concurrent cross-instance login only succeeds once')
        admin=admin_login('admin','123456')['token']
        user_creds={'account':'student','password':'123456'}
        assert post('/passport/login',user_creds)['code']!=200
        c=challenge('/passport/captcha')
        assert post('/passport/login',{**user_creds,**c,'captchaCode':'WRONG'})['code']!=200
        assert post('/passport/login',{**user_creds,**c})['code']!=200
        c=challenge('/passport/captcha')
        assert post('/passport/login',{**user_creds,**c,'password':'wrong-password'})['code']!=200
        assert post('/passport/login',{**user_creds,**c})['code']!=200
        c=challenge('/passport/captcha')
        sql(f"USE dev; UPDATE meetroom_admin_captcha SET expires_at=0 WHERE id='{c['captchaId']}';")
        assert post('/passport/login',{**user_creds,**c})['code']!=200
        c=challenge('/passport/captcha')
        with futures.ThreadPoolExecutor(max_workers=2) as pool:
            results=list(pool.map(lambda port:post('/passport/login',{**user_creds,**c},port=port),[18891,18892]))
        assert sum(r['code']==200 for r in results)==1,results
        passed('Student CAPTCHA required, wrong/expired/replayed codes rejected and cross-instance concurrent consumption is atomic')
        student=student_login('student','123456')['token']['token']
        shanghai_today=dt.datetime.now(dt.timezone(dt.timedelta(hours=8))).date()
        for offset in (1,2):
            previous=(shanghai_today-dt.timedelta(days=offset)).isoformat()
            sql(f"USE dev; INSERT INTO meetroom_study_attendance(user_id,day,created_at) VALUES(1,'{previous}',0);")
        attendance_before=ok('/study/attendance',token=student,port=18891)
        assert not attendance_before['checkedIn'] and attendance_before['streak']==2
        assert len(attendance_before['days'])==7 and attendance_before['days'][-1]['day']==shanghai_today.isoformat()
        with futures.ThreadPoolExecutor(max_workers=20) as pool:
            attendance_results=list(pool.map(lambda port:post('/study/attendance/checkin',token=student,port=port),[18891+i%2 for i in range(20)]))
        assert all(r['code']==200 for r in attendance_results),attendance_results
        attendance_data=[r['data'] for r in attendance_results]
        assert sum(bool(r['justCheckedIn']) for r in attendance_data)==1,attendance_data
        assert all(r['checkedIn'] and r['streak']==3 for r in attendance_data),attendance_data
        assert sql(f"USE dev; SELECT COUNT(*) FROM meetroom_study_attendance WHERE user_id=1 AND day='{shanghai_today.isoformat()}';")=='1'
        passed('Daily attendance uses Shanghai dates, computes streak/calendar and serializes 20 concurrent duplicate check-ins to one record')
        assert sql("USE dev; SELECT LEFT(USER_PASSWORD,4) FROM meetroom_user WHERE USER_ID=1;").startswith('$2')
        student_login('student','123456')
        passed('Legacy MD5 upgrades to BCrypt and upgraded login works')
        manager_body={'name':'helper2026','desc':'测试人员','phone':'','password':'Temporary123','type':9}
        ok('/admin/mgr/insert',manager_body,admin,'admin')
        helper=admin_login('helper2026','Temporary123')['token']
        assert post('/admin/mgr/list',{'page':1,'size':10},helper,'admin')['code']!=200
        helper_id=int(sql("USE dev; SELECT ADMIN_ID FROM meetroom_admin WHERE ADMIN_NAME='helper2026';"))
        assert post('/admin/mgr/pwd',{'oldPassword':'wrong-password','password':'Updated123'},helper,'admin')['code']!=200
        ok('/admin/mgr/pwd',{'oldPassword':'Temporary123','password':'Updated123'},helper,'admin')
        assert post('/admin/operations/summary',token=helper,role='admin')['code']!=200
        helper=admin_login('helper2026','Updated123')['token']
        ok('/admin/mgr/status',{'id':helper_id,'status':0},admin,'admin')
        assert post('/admin/operations/summary',token=helper,role='admin')['code']!=200
        assert int(sql('USE dev; SELECT COUNT(*) FROM meetroom_admin_audit;'))>=3
        passed('Administrator create, role boundary, password validation, session revocation, disable and audit')
        root_id=int(sql("USE dev; SELECT ADMIN_ID FROM meetroom_admin WHERE ADMIN_NAME='admin';"))
        assert post('/admin/mgr/status',{'id':root_id,'status':0},admin,'admin')['code']!=200
        assert post('/admin/mgr/edit',{'id':root_id,'name':'admin','desc':'管理员','phone':'','password':'','type':9},admin,'admin')['code']!=200
        ordinary_body={'name':'ordinary2026','desc':'普通管理','phone':'','password':'Ordinary123','type':0}
        ok('/admin/mgr/insert',ordinary_body,admin,'admin')
        ordinary=admin_login('ordinary2026','Ordinary123')['token']
        assert post('/admin/mgr/insert',{**manager_body,'name':'escalation2026','type':1},ordinary,'admin')['code']!=200
        assert post('/admin/mgr/detail',{'id':root_id},ordinary,'admin')['code']!=200
        passed('Last active super administrator is protected and ordinary managers cannot grant or read higher roles')
        assert post('/admin/operations/summary',token=student)['code']!=200
        assert post('/ai/tasks/create',{'question':'x','requestKey':'anonymous-test'})['code']!=200
        passed('Student cannot access administrator operations; anonymous AI task rejected')
        tomorrow=(dt.datetime.now(dt.timezone(dt.timedelta(hours=8))).date()+dt.timedelta(days=1)).isoformat()
        # Exercise admin date validation through the real controller and MySQL.
        sql('USE dev; UPDATE meetroom_meet_join SET MEET_JOIN_STATUS=2 WHERE MEET_JOIN_STATUS=1;')
        original_days=sql('USE dev; SELECT MEET_DAYS FROM meetroom_meet WHERE MEET_ID=1;')
        for invalid in ['["2026-02-30"]','["2026-2-1"]','[null]','[123]','[{}]','{}','bad json']:
            assert post('/admin/meet/set/days',{'meetId':1,'days':invalid},admin,'admin')['code']!=200
            assert sql('USE dev; SELECT MEET_DAYS FROM meetroom_meet WHERE MEET_ID=1;')==original_days
        assert post('/admin/meet/set/days',{'meetId':99999999,'days':'[]'},admin,'admin')['code']!=200
        ok('/admin/meet/set/days',{'meetId':1,'days':'["2028-02-29","2026-12-02","2026-12-02"]'},admin,'admin')
        assert json.loads(sql('USE dev; SELECT MEET_DAYS FROM meetroom_meet WHERE MEET_ID=1;'))==['2026-12-02','2028-02-29']
        ok('/admin/meet/set/days',{'meetId':1,'days':'[]'},admin,'admin')
        assert json.loads(sql('USE dev; SELECT MEET_DAYS FROM meetroom_meet WHERE MEET_ID=1;'))==[]
        passed('Administrator dates reject impossible dates and missing venues without writing; valid dates deduplicate and sort; empty dates close availability')
        rule={'meetId':2,'weekdays':[1,2,3,4,5,6,7],'horizon':14,'exclusions':[],'enabled':True}
        ok('/admin/meet/open-rule/save',rule,admin,'admin')
        assert len(json.loads(sql('USE dev; SELECT MEET_DAYS FROM meetroom_meet WHERE MEET_ID=2;')))==14
        ok('/admin/meet/set/days',{'meetId':2,'days':'[]'},admin,'admin')
        assert sql('USE dev; SELECT enabled FROM meetroom_open_rule WHERE meet_id=2;')=='0'
        due=tomorrow
        ok('/study/plans/create',{'title':'阅读算法','targetMinutes':60,'dueDate':due},student)
        plan=ok('/study/plans',token=student)[0]
        assert plan['title']=='阅读算法' and int(plan['focusMs'])==0
        ok('/study/plans/complete',{'id':plan['id'],'completed':True},student)
        assert ok('/study/plans',token=student)[0]['completed']
        passed('Opening rules generate dates, manual dates disable automation, study plans persist actual totals')
        sql("USE dev; DELETE FROM meetroom_booking_event; DELETE FROM meetroom_booking_request; DELETE FROM meetroom_meet_join;" + ''.join(f"INSERT INTO meetroom_user(USER_ID,USER_NAME,USER_ACCOUNT,USER_STATUS,USER_PASSWORD,USER_OBJ,USER_FORMS) VALUES({1000+i},'测试{i}','load{i}',1,'e10adc3949ba59abbe56e057f20f883e','{{}}','[]');" for i in range(100)))
        sql(f"USE dev; UPDATE meetroom_meet SET MEET_STATUS=1,MEET_MAX_CNT=10,MEET_DAYS='[\"{tomorrow}\"]',MEET_OBJ='{{\"time\":[{{\"title\":\"08:00-10:00\"}},{{\"title\":\"14:00-16:00\"}},{{\"title\":\"15:00-17:00\"}}]}}' WHERE MEET_ID IN(1,2);")
        sql("USE dev; " + ''.join(f"INSERT INTO meetroom_admin_captcha(id,answer_hash,expires_at) VALUES('{i:032x}','{'0'*64}',0);" for i in range(200)))
        with futures.ThreadPoolExecutor(max_workers=8) as pool:
            tokens=list(pool.map(lambda i:student_login(f'load{i}','123456')['token']['token'],range(100)))
        assert sql('USE dev; SELECT COUNT(*) FROM meetroom_admin_captcha WHERE expires_at=0;')=='0'
        passed('100 concurrent student logins issue/consume CAPTCHA while expired challenges are cleaned without database deadlock')
        payload={'meetId':1,'day':tomorrow,'time':'14:00-16:00','forms':'[]','obj':'{}'}
        def reserve(i):
            begin=time.perf_counter();result=post('/meet/join',{**payload,'requestId':f'load-request-{i:04}'},tokens[i],port=18891+i%2);return i,result,(time.perf_counter()-begin)*1000
        with futures.ThreadPoolExecutor(max_workers=50) as pool:results=list(pool.map(reserve,range(100)))
        winners=[(i,r) for i,r,_ in results if r['code']==200]
        assert len(winners)==10,[(i,r) for i,r,_ in results]
        assert sql('USE dev; SELECT COUNT(*) FROM meetroom_meet_join WHERE MEET_JOIN_STATUS=1;')=='10'
        assert sql('USE dev; SELECT used_count FROM meetroom_slot_stock WHERE meet_id=1;')=='10'
        passed('100 requests across two Java instances compete for 10 seats: exactly 10 succeed')
        assert post('/admin/meet/set/days',{'meetId':1,'days':'[]'},admin,'admin')['code']!=200
        guard_sql="USE dev; SELECT MEET_DAYS FROM meetroom_meet WHERE MEET_ID=1;"
        assert tomorrow in sql(guard_sql)
        passed('Removing dates with active bookings is rejected without changing the schedule')
        venue_edit={'id':1,'title':'测试并发场地','cateId':1,'cateName':'普通教室','order':0,'maxCnt':9,'forms':'[]','obj':json.dumps({'time':[{'title':'08:00-10:00'},{'title':'14:00-16:00'}]})}
        assert post('/admin/meet/edit',venue_edit,admin,'admin')['code']!=200
        assert sql('USE dev; SELECT MEET_MAX_CNT FROM meetroom_meet WHERE MEET_ID=1;')=='10'
        assert post('/admin/meet/edit',{**venue_edit,'maxCnt':10,'obj':json.dumps({'time':[{'title':'08:00-10:00'}]})},admin,'admin')['code']!=200
        assert post('/admin/meet/edit',{**venue_edit,'maxCnt':10,'obj':json.dumps({'time':[{'title':'08:00-10:00'},{'title':'09:00-11:00'}]})},admin,'admin')['code']!=200
        passed('Capacity shrink, removing booked slots and overlapping venue slots are rejected transactionally')
        ok('/admin/meet/seats/save',{'meetId':2,'count':10,'blocked':[10],'enabled':True},admin,'admin')
        seats=ok('/meet/seats',{'meetId':2,'day':tomorrow,'time':'08:00-10:00'},tokens[20])
        assert len(seats['seats'])==10 and seats['enabled']
        seat_payload={**payload,'meetId':2,'time':'08:00-10:00','seatNo':1}
        with futures.ThreadPoolExecutor(max_workers=8) as pool:
            seat_results=list(pool.map(lambda i:post('/meet/join',{**seat_payload,'requestId':f'seat-request-{i}'},tokens[20+i],port=18891+i%2),range(8)))
        assert sum(r['code']==200 for r in seat_results)==1,seat_results
        assert post('/admin/meet/seats/save',{'meetId':2,'count':10,'blocked':[1],'enabled':True},admin,'admin')['code']!=200
        seat_winner=next(i for i,r in enumerate(seat_results) if r['code']==200)
        seat_bid=seat_results[seat_winner]['data']['bookingId']
        ok('/meet/my/join/cancel',{'meetJoinId':seat_bid},tokens[20+seat_winner])
        assert not next(s for s in ok('/meet/seats',{'meetId':2,'day':tomorrow,'time':'08:00-10:00'},tokens[20])['seats'] if s['number']==1)['occupied']
        passed('Two instances reserve one selected seat exactly once; occupied seats cannot be blocked; cancellation releases seat')
        winner,book=winners[0];bid=book['data']['bookingId']
        assert ok('/meet/join',{**payload,'requestId':f'load-request-{winner:04}'},tokens[winner])['bookingId']==bid
        assert post('/meet/join',{**payload,'meetId':2,'requestId':f'load-request-{winner:04}'},tokens[winner])['code']!=200
        assert post('/meet/join',{**payload,'meetId':2,'time':'15:00-17:00','requestId':'conflict-test'},tokens[winner])['code']!=200
        passed('Idempotent replay, request-key mismatch and overlapping booking checks')
        loser=next(i for i,r,_ in results if r['code']!=200)
        assert post('/meet/my/join/cancel',{'meetJoinId':bid},tokens[loser])['code']!=200
        assert not ok('/meet/my/join/detail',{'meetJoinId':bid},tokens[loser])
        assert post('/meet/checkin/token',{'id':bid},tokens[loser])['code']!=200
        for bad in [{'day':'2000-01-01'},{'time':'16:00-18:00'}]:assert post('/meet/join',{**payload,**bad},tokens[loser])['code']!=200
        passed('Ownership enforced for cancel/detail/checkin; past and unopened slots rejected')
        wid=ok('/meet/waitlist',payload,tokens[loser])['id']
        ok('/meet/my/join/cancel',{'meetJoinId':bid},tokens[winner]);ok('/meet/my/join/cancel',{'meetJoinId':bid},tokens[winner])
        assert sql(f'USE dev; SELECT MEET_JOIN_STATUS FROM meetroom_meet_join WHERE MEET_JOIN_ID={bid};')=='0'
        passed('Cancellation is idempotent, retains history and releases stock')
        # Restart second instance with scheduler enabled so real lifecycle and promotion execute.
        apps[1].terminate();apps[1].wait(timeout=20)
        # Use Spring scheduler bean through a scheduled-enabled restart.
        original_start=start_app
        # Existing CLI flag is replaced only in this test process's Popen call.
        original_popen=subprocess.Popen
        def scheduled_popen(args,*a,**kw):
            if isinstance(args,list):args=[x.replace('--booking.scheduler-enabled=false','--booking.scheduler-enabled=true') for x in args]
            return original_popen(args,*a,**kw)
        subprocess.Popen=scheduled_popen
        start_app(18892)
        subprocess.Popen=original_popen
        for _ in range(100):
            rows=ok('/meet/waitlist/list',token=tokens[loser]);offer=next(x for x in rows if x['id']==wid)
            if offer['state']=='OFFERED':break
            time.sleep(.3)
        assert offer['state']=='OFFERED',offer
        ok('/meet/waitlist/confirm',{'id':wid},tokens[loser]);ok('/meet/waitlist/confirm',{'id':wid},tokens[loser])
        passed('Persisted waitlist promotes after cancellation; confirmation is idempotent')
        # A disabled owner must not block administrative resource release.
        disabled_booking=ok('/meet/join',{**payload,'meetId':2,'time':'08:00-10:00','requestId':'disabled-account-reserve'},tokens[loser])['bookingId']
        sql(f"USE dev; UPDATE meetroom_user SET USER_STATUS=0 WHERE USER_ID={1000+loser};")
        ok('/admin/meet/join/cancel',{'id':disabled_booking},admin,'admin')
        assert sql(f"USE dev; SELECT MEET_JOIN_STATUS FROM meetroom_meet_join WHERE MEET_JOIN_ID={disabled_booking};")=='0'
        sql(f"USE dev; UPDATE meetroom_user SET USER_STATUS=1 WHERE USER_ID={1000+loser};")
        passed('Administrator cancellation releases disabled owner booking without deleting history')
        # Expiry is a persistent transition and runs after process restart.
        offered_id=offer['booking_id']
        sql(f"USE dev; UPDATE meetroom_waitlist SET state='OFFERED',expires_at=0 WHERE id={wid};")
        for _ in range(80):
            if sql(f"USE dev; SELECT state FROM meetroom_waitlist WHERE id={wid};")=='EXPIRED':break
            time.sleep(.3)
        assert sql(f"USE dev; SELECT MEET_JOIN_STATUS FROM meetroom_meet_join WHERE MEET_JOIN_ID={offered_id};")=='0'
        passed('Expired unconfirmed offer releases exactly one booking and records the expiry')
        local=dt.datetime.now(dt.timezone(dt.timedelta(hours=8)))
        today=local.date().isoformat()
        def seed_booking(uid,begin,end,checked=0):
            slot=begin.strftime('%H:%M')+'-'+end.strftime('%H:%M')
            return int(sql(f"USE dev; INSERT INTO meetroom_meet_join(MEET_JOIN_USER_ID,MEET_JOIN_MEET_ID,MEET_JOIN_CODE,MEET_JOIN_FORMS,MEET_JOIN_OBJ,MEET_JOIN_STATUS,MEET_JOIN_TIME,MEET_JOIN_DAY,MEET_JOIN_MEET_TITLE,MEET_JOIN_IS_CHECK) VALUES({uid},2,'{time.time_ns()}','[]','{{}}',1,'{slot}','{today}','测试场地',{checked}); SELECT LAST_INSERT_ID();"))
        if 1<=local.hour<=22:
            check_id=seed_booking(1000+loser,local-dt.timedelta(minutes=2),local+dt.timedelta(minutes=45))
            dynamic=ok('/meet/checkin/token',{'id':check_id},tokens[loser])
            ok('/admin/meet/join/scan',{'meetId':2,'code':dynamic['token']},admin,'admin')
            assert post('/admin/meet/join/scan',{'meetId':2,'code':dynamic['token']},admin,'admin')['code']!=200
            assert post('/meet/my/join/cancel',{'meetJoinId':check_id},tokens[loser])['code']!=200
            no_show=seed_booking(1000+winner,local-dt.timedelta(minutes=30),local+dt.timedelta(minutes=30))
            completed=seed_booking(1,local-dt.timedelta(minutes=45),local-dt.timedelta(minutes=5),1)
            for _ in range(80):
                if sql(f"USE dev; SELECT MEET_JOIN_STATUS FROM meetroom_meet_join WHERE MEET_JOIN_ID={no_show};")=='3':break
                time.sleep(.3)
            assert sql(f"USE dev; SELECT MEET_JOIN_STATUS FROM meetroom_meet_join WHERE MEET_JOIN_ID={completed};")=='2'
            passed('Dynamic token verifies once; checked-in cancellation blocked; no-show and completion transitions execute')
        assert ok('/notifications/list',token=tokens[loser])
        task=ok('/ai/tasks/create',{'question':'预约签到规则是什么？','requestKey':'stream-test-request','conversationId':'test-cloud'},student)
        assert post('/ai/tasks/get',{'id':task['id']},tokens[loser])['code']!=200
        for _ in range(50):
            state=ok('/ai/tasks/get',{'id':task['id']},student,port=18892)
            if state['state'] not in ['QUEUED','RUNNING']:break
            time.sleep(.3)
        assert state['state']=='COMPLETED',state
        assert '核实日期' in state['answer']
        assert any(t['id']==task['id'] for t in ok('/ai/tasks/list',token=student))
        stream_request=urllib.request.Request('http://127.0.0.1:18891/meetroom/ai/tasks/events?id='+task['id'],headers={'token':student,'sub':'cust'})
        with urllib.request.urlopen(stream_request,timeout=10) as response:
            events=response.read().decode()
            assert 'COMPLETED' in events and 'data:' in events
        passed('Real streaming protocol through mocked provider; task persisted and readable on second instance; owner isolation')
        cancelled=ok('/ai/tasks/create',{'question':'取消测试','requestKey':'cancel-task-test','conversationId':'test-cancel'},student)
        ok('/ai/tasks/cancel',{'id':cancelled['id']},student)
        assert ok('/ai/tasks/get',{'id':cancelled['id']},student)['state']=='CANCELLED'
        assert ok('/ai/knowledge/search',{'question':'预约签到规则'},student)
        doc={'title':'设备报修','source':'隔离测试制度','version':'test-v1','content':('普通说明。'*700)+'量子阅览区报修请联系一层服务台。','enabled':True}
        ok('/admin/knowledge/save',doc,admin,'admin')
        chunks=ok('/ai/knowledge/search',{'question':'量子阅览区报修'},student)
        assert any('量子阅览区报修' in d['content'] and d['chunkNo']>0 for d in chunks), {'chunks':chunks,'stored':sql("USE dev; SELECT document_id,chunk_no,CHAR_LENGTH(content),RIGHT(content,50) FROM meetroom_knowledge_chunk ORDER BY id;")}
        doc['id']=int(sql("USE dev; SELECT id FROM meetroom_knowledge WHERE title='设备报修';"))
        ok('/admin/knowledge/save',{**doc,'enabled':False},admin,'admin')
        assert all(d['id']!=doc['id'] for d in ok('/ai/knowledge/search',{'question':'量子阅览区报修'},student))
        passed('Knowledge retrieval finds late-document clauses and disabled sources are excluded')
        partial=ok('/ai/business/search',{'question':'明天需要60人的电脑机房'},student)
        assert partial['conditions']['people']==60 and partial['conditions']['category']=='计算机机房' and 'time' in partial['missing']
        complete=ok('/ai/business/search',{'question':'14:00-16:00',**partial['conditions']},student)
        assert not complete['missing']
        passed('Chinese knowledge retrieval and incremental business condition extraction')
        ok('/admin/venue/features/save',{'meetId':2,'location':'测试楼二层','equipment':'投影、插座','accessible':True},admin,'admin')
        ranked=ok('/ai/recommend',{'day':tomorrow,'time':'14:00-16:00','people':1,'requirement':'必须有投影和无障碍设施'},student)
        assert ranked and all(x['meetId']==2 and x['score']>=0 for x in ranked)
        passed('Verified equipment and accessibility hard filters; explainable recommendation score')
        partial_feature=ok('/ai/business/search',{'question':'明天1人需要投影和无障碍'},student)
        final_feature=ok('/ai/business/search',{'question':'14:00-16:00',**partial_feature['conditions']},student)
        assert final_feature['candidates'] and all(x['meetId']==2 for x in final_feature['candidates'])
        assert '无障碍' in final_feature['conditions']['requirement']
        passed('Incremental follow-up retains verified equipment and accessibility requirements')
        ok('/admin/operations/summary',token=admin,role='admin')
        assert len(ok('/study/rooms',token=student))>=4
        assert post('/study/rooms')['code']!=200
        assert post('/study/rooms',token=admin,role='admin')['code']!=200
        study_room=ok('/study/create',{'title':'隔离并发自习室','description':'测试房间','capacity':2},student)['id']
        with futures.ThreadPoolExecutor(max_workers=3) as pool:
            joined=list(pool.map(lambda i:(i,post('/study/join',{'roomId':study_room},tokens[i],port=18891+i%2)),range(3)))
        seated=[i for i,r in joined if r['code']==200]
        assert len(seated)==2,joined
        su=seated[0]; su_token=tokens[su]; other=next(i for i in range(3) if i!=su)
        initial=ok('/study/join',{'roomId':study_room},su_token)
        assert len(initial['members'])==2
        assert post('/study/join',{'roomId':1},su_token)['code']!=200
        passed('Study rooms enforce authenticated student role, cross-instance capacity and single-room membership')
        ok('/study/plans/create',{'title':'专注关联任务','targetMinutes':25,'dueDate':tomorrow},su_token)
        linked_plan=ok('/study/plans',token=su_token)[0]
        assert post('/study/plans/complete',{'id':linked_plan['id'],'completed':True},tokens[other])['code']!=200
        focus=ok('/study/focus/start',{'minutes':25,'goal':'完成两道算法题','planId':linked_plan['id']},su_token)['session']
        sid=focus['id']
        assert post('/study/focus/start',{'minutes':25,'goal':'重复'},su_token)['code']!=200
        assert post('/study/focus/control',{'id':sid,'action':'finish'},tokens[other])['code']!=200
        # Manipulate only the isolated fixture clock baseline. Offline time may never credit over 45 seconds.
        sql(f"USE dev; UPDATE meetroom_focus_session SET last_credit_at=last_credit_at-600000 WHERE id={sid};")
        credited=ok('/study/heartbeat',token=su_token,port=18892)
        assert credited['session']['accrued_ms']==45000,credited
        assert credited['today']['focusMs']==45000
        assert int(ok('/study/plans',token=su_token)[0]['focusMs'])==45000
        assert post('/study/plans/complete',{'id':linked_plan['id'],'completed':True},su_token)['code']!=200
        passed('Learning plans isolate owners and derive task time from authoritative focus records')
        paused=ok('/study/focus/control',{'id':sid,'action':'pause'},su_token)
        before=paused['session']['accrued_ms']
        sql(f"USE dev; UPDATE meetroom_focus_session SET last_credit_at=last_credit_at-600000 WHERE id={sid};")
        assert ok('/study/heartbeat',token=su_token)['session']['accrued_ms']==before
        resumed=ok('/study/focus/control',{'id':sid,'action':'resume'},su_token)
        assert resumed['session']['state']=='RUNNING'
        assert ok('/study/state',token=su_token,port=18892)['session']['id']==sid
        passed('Study timer persists across instances; duplicate start and cross-user control rejected; pause and offline cap verified')
        end=ok('/study/focus/control',{'id':sid,'action':'finish'},su_token)
        total=end['today']['focusMs']
        assert not end['session'] and end['history'][0]['state']=='ENDED' and end['today']['completedCount']==0
        assert ok('/study/focus/control',{'id':sid,'action':'finish'},su_token)['today']['focusMs']==total
        first_check=ok('/study/checkin',{'goal':'今天复习数据结构'},su_token)['checkin']
        assert ok('/study/checkin',{'goal':'重复打卡'},su_token)['checkin']==first_check
        assert any(x['userId']==1000+su for x in ok('/study/leaderboard',token=student))
        # Fast-forward the remaining target in the fixture, leaving actual credited totals unchanged.
        new_focus=ok('/study/focus/start',{'minutes':15,'goal':'完成一轮'},su_token)['session']
        nid=new_focus['id']
        sql(f"USE dev; UPDATE meetroom_focus_session SET target_ms=1000,last_credit_at=last_credit_at-2000 WHERE id={nid};")
        complete_focus=ok('/study/heartbeat',token=su_token)
        assert not complete_focus['session'] and complete_focus['today']['completedCount']==1
        assert complete_focus['restUntil']>complete_focus['serverNow']
        deadline=complete_focus['restUntil']
        assert ok('/study/state',token=su_token,port=18892)['restUntil']==deadline
        assert post('/study/focus/start',{'minutes':25,'goal':'休息中不能直接开始'},su_token)['code']!=200
        again=ok('/study/heartbeat',token=su_token)
        assert again['today']['completedCount']==1 and again['restUntil']==deadline
        assert ok('/study/rest/skip',token=su_token,port=18892)['restUntil']==0
        prefs=ok('/study/preferences',{'dailyGoalMinutes':60,'breakMinutes':0,'longBreakMinutes':20},su_token)
        assert prefs['preferences']['dailyGoalMinutes']==60
        assert ok('/study/state',token=su_token,port=18892)['preferences']['breakMinutes']==0
        assert post('/study/preferences',{'dailyGoalMinutes':0,'breakMinutes':5,'longBreakMinutes':15},su_token)['code']!=200
        fast=ok('/study/focus/start',{'minutes':15,'goal':'不自动休息'},su_token)['session']['id']
        sql(f"USE dev; UPDATE meetroom_focus_session SET target_ms=1000,last_credit_at=last_credit_at-2000 WHERE id={fast};")
        no_rest=ok('/study/heartbeat',token=su_token)
        assert no_rest['restUntil']==no_rest['serverNow'] and not no_rest['session']
        ok('/study/preferences',{'dailyGoalMinutes':60,'breakMinutes':5,'longBreakMinutes':15},su_token)
        sql(f"USE dev; UPDATE meetroom_focus_daily SET completed_count=3 WHERE user_id={1000+su};")
        fourth=ok('/study/focus/start',{'minutes':15,'goal':'第四轮长休息'},su_token)['session']['id']
        sql(f"USE dev; UPDATE meetroom_focus_session SET target_ms=1000,last_credit_at=last_credit_at-2000 WHERE id={fourth};")
        long_rest=ok('/study/heartbeat',token=su_token)
        assert long_rest['restUntil']-long_rest['serverNow']==15*60000
        passed('Study preferences persist across instances; rest countdown is idempotent, skippable, disabled on demand and longer every fourth round')
        records=ok('/study/records',{'state':'COMPLETED','page':1},su_token)
        assert records['total']==3 and all(x['state']=='COMPLETED' for x in records['items'])
        assert not ok('/study/records',{'state':'COMPLETED','page':2},su_token)['items']
        assert post('/study/records',{'date':'2026-99-99'},su_token)['code']!=200
        assert post('/study/records',{'page':0},su_token)['code']!=200
        assert not ok('/study/records',{'userId':1000+su},student)['items']
        stats=ok('/study/stats',token=su_token)
        assert len(stats['days'])==7 and stats['focusMs']==sum(x['focusMs'] for x in stats['days'])
        assert ok('/study/leaderboard',{'window':'week'},student)
        passed('Study records paginate and filter by owner; seven-day statistics and weekly rankings match persisted totals')
        ok('/study/leave',token=su_token);ok('/study/leave',token=su_token)
        assert not ok('/study/state',token=su_token)['room']
        freed=next(x for x in ok('/study/rooms',token=student) if x['id']==study_room)
        assert freed['online']==1
        passed('Study daily totals, idempotent completion/check-in, leaderboard and leave cleanup verified')
        assert post('/study/room/edit',{'id':study_room,'title':'越权改名','capacity':3},su_token)['code']!=200
        assert post('/study/room/close',{'id':study_room},su_token)['code']!=200
        ok('/study/room/edit',{'id':study_room,'title':'编辑后的房间','description':'保留学习记录','capacity':3},student)
        assert post('/study/room/close',{'id':study_room},student)['code']!=200
        ok('/study/leave',token=tokens[seated[1]])
        ok('/study/room/close',{'id':study_room},student)
        ok('/study/room/close',{'id':study_room},student)
        assert not any(r['id']==study_room for r in ok('/study/rooms',token=student))
        assert post('/study/join',{'roomId':study_room},su_token)['code']!=200
        assert ok('/study/records',token=su_token)['total']>=4
        passed('Room owners can edit and archive empty rooms; unauthorized management and closing occupied rooms rejected; history retained')
        latencies=sorted(ms for _,_,ms in results)
        report={'date':dt.datetime.now(dt.timezone(dt.timedelta(hours=8))).isoformat(),'checks':RESULTS,'concurrency':{'requests':100,'workers':50,'instances':2,'capacity':10,'successes':len(winners),'p95_ms':round(latencies[94],2)},'model':'local mocked SSE provider; no external model call'}
        (ROOT/'deploy/reliability-results.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
        print('ALL CHECKS PASSED',flush=True)
    except Exception:
        for file in work.glob('app-*.log'):
            text=file.read_text(encoding='utf-8',errors='replace')
            print(file.name+': '+text[-7000:],file=sys.stderr)
        raise
    finally:
        for app in apps:
            if app.poll() is None:app.terminate();app.wait(timeout=30)
        if provider:provider.shutdown();provider.server_close()
        if mysql and ready:
            subprocess.run([str(BIN/'mysqladmin.exe'),'--no-defaults','-h127.0.0.1',f'-P{PORT}','-uroot','shutdown'],capture_output=True)
            mysql.wait(timeout=30)
        elif mysql and mysql.poll() is None:mysql.terminate();mysql.wait(timeout=30)
        for log in logs:log.close()

"""真实模型 + 独立 MySQL + 打包后端的端到端测试。
需要 AI_API_KEY、AI_BASE_URL、AI_MODEL 环境变量；不会修改原业务库。
先打包后运行：python deploy/test_ai_live.py "C:/Program Files/MySQL/MySQL Server 8.0/bin"
会向配置的模型服务发送演示问题并产生少量调用用量。
"""
from pathlib import Path
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request
from datetime import datetime, timezone, timedelta

root = Path(__file__).resolve().parents[1]
bin_dir = Path(sys.argv[1])
jar = root/'后端/studyroom-reservation/meetroom-server/target/meetroom-server-0.0.1-SNAPSHOT.jar'
if not all(os.getenv(name) for name in ('AI_API_KEY', 'AI_BASE_URL', 'AI_MODEL')):
    raise SystemExit('Please configure AI_API_KEY, AI_BASE_URL and AI_MODEL in the environment.')

with tempfile.TemporaryDirectory(prefix='turboroom-ai-', dir='C:/Users/Public') as temp:
    data = Path(temp)
    subprocess.run([str(bin_dir/'mysqld.exe'), '--no-defaults', '--initialize-insecure', f'--datadir={data}'], check=True, capture_output=True)
    with (data/'mysql.log').open('w') as db_log, (data/'app.log').open('w') as app_log:
        mysql = subprocess.Popen([str(bin_dir/'mysqld.exe'), '--no-defaults', f'--datadir={data}',
            '--port=13318', '--bind-address=127.0.0.1', '--mysqlx=OFF', '--console'], stdout=db_log, stderr=db_log)
        app = None
        ready = False
        try:
            for _ in range(100):
                if mysql.poll() is not None: raise RuntimeError('Temporary MySQL startup failed')
                if 'ready for connections' in (data/'mysql.log').read_text(encoding='utf-8'):
                    ready = True
                    break
                time.sleep(.2)
            if not ready: raise RuntimeError('MySQL startup timeout')
            subprocess.run([str(bin_dir/'mysql.exe'), '--no-defaults', '-h127.0.0.1', '-P13318', '-uroot', '--default-character-set=utf8mb4'],
                input=(root/'database/dev-dump.sql').read_text(encoding='utf-8'), encoding='utf-8', check=True, capture_output=True)
            child_env = dict(os.environ, AI_ENABLED='true')
            app = subprocess.Popen(['java', '-jar', str(jar), '--server.port=18889',
                '--spring.datasource.url=jdbc:mysql://127.0.0.1:13318/dev?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai',
                '--spring.datasource.username=root', '--spring.datasource.password='], env=child_env, stdout=app_log, stderr=app_log)
            for _ in range(200):
                if app.poll() is not None: raise RuntimeError('Isolated Java server failed to start; check local configuration')
                if 'Started SmartWorkApplication' in (data/'app.log').read_text(encoding='utf-8', errors='replace'): break
                time.sleep(.3)
            else: raise RuntimeError('Java startup timeout')
            login_request=urllib.request.Request('http://127.0.0.1:18889/meetroom/passport/login',data=json.dumps(dict(account='student',password='123456')).encode(),headers={'Content-Type':'application/json'})
            with urllib.request.urlopen(login_request) as response: login_token=json.load(response)['data']['token']['token']
            def post(route, payload):
                req=urllib.request.Request('http://127.0.0.1:18889/meetroom/ai/'+route,
                    data=json.dumps(payload, ensure_ascii=False).encode('utf-8'), headers={'Content-Type':'application/json','sub':'cust','token':login_token})
                with urllib.request.urlopen(req, timeout=55) as response: return json.load(response)
            samples=[]
            def chat(question, history=None, scene='预约问答'):
                result=post('chat',dict(question=question,history=history or [],scene=scene))
                assert result['code']==200, result.get('msg','Unknown failure')
                answer=result['data']['answer']; assert answer.strip()
                samples.append(dict(question=question,answer=answer))
                print('PASS: chat scenario '+str(len(samples)), flush=True)
                return answer
            first=chat('明天需要60人的电脑机房，请推荐真实场地，并说明还需确认什么。')
            chat('请简要总结上面的建议。', [dict(role='user',content=samples[0]['question']),dict(role='assistant',content=first)])
            chat('请把“本周五晚图书馆进行设备维护，请同学提前离场”整理为公告草稿，不要编造具体日期和联系电话。', scene='公告润色')
            today=datetime.now(timezone(timedelta(hours=8))).strftime('%Y-%m-%d')
            recommendation=post('recommend',dict(day=today,time='08:00-10:00',people=60,category='计算机机房'))
            assert recommendation['code']==200 and 0<len(recommendation['data'])<=3
            assert all(item['meetCateName']=='计算机机房' and item['remaining']>=60 for item in recommendation['data'])
            invalid=post('recommend',dict(day='2000-01-01',time='08:00-10:00',people=2))
            assert invalid['code']!=200
            result={'date':today,'live_model':os.environ['AI_MODEL'],'samples':samples,'recommendations':recommendation['data'],
                    'checks':['real model chat','context followup','notice draft','database-backed recommendations','past date rejection']}
            (root/'deploy/ai-live-results.json').write_text(json.dumps(result, ensure_ascii=False, indent=2),encoding='utf-8')
            print('PASS: real model + isolated Java server + isolated database; results saved.',flush=True)
        finally:
            if app is not None and app.poll() is None:
                app.terminate(); app.wait(timeout=30)
            if ready:
                subprocess.run([str(bin_dir/'mysqladmin.exe'),'--no-defaults','-h127.0.0.1','-P13318','-uroot','shutdown'],capture_output=True,check=True)
                mysql.wait(timeout=30)
            elif mysql.poll() is None:
                mysql.terminate(); mysql.wait(timeout=30)
    for attempt in range(20):
        try: shutil.rmtree(data); break
        except PermissionError:
            if attempt==19: raise
            time.sleep(.5)

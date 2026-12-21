"""Read-only demo preflight: python deploy/demo_preflight.py [backend URL]. No login or paid AI requests."""
import datetime as dt
import json
import sys
import urllib.request
from pathlib import Path

base = (sys.argv[1] if len(sys.argv)>1 else 'http://127.0.0.1:8888').rstrip('/')
results=[]
def post(path,body):
    req=urllib.request.Request(base+'/meetroom'+path,data=json.dumps(body).encode(),headers={'Content-Type':'application/json','sub':'cust'})
    with urllib.request.urlopen(req,timeout=8) as res:r=json.load(res)
    if r.get('code')!=200:raise RuntimeError(r.get('msg','API failure'))
    return r.get('data')
def record(name,fn):
    try: results.append({'check':name,'ok':True,'result':fn()})
    except Exception as e: results.append({'check':name,'ok':False,'error':str(e)})
def health():
    with urllib.request.urlopen(base+'/actuator/health',timeout=8) as res:r=json.load(res)
    assert r.get('status')=='UP',r
    return 'UP'
def venues():
    data=post('/meet/list',{'page':1,'size':100,'isTotal':True});items=data['list']
    assert len({i['meetTitle'].strip() for i in items})==len(items),'duplicate venue names'
    now=dt.datetime.now(dt.timezone(dt.timedelta(hours=8)));today=now.date().isoformat();clock=now.strftime('%H:%M')
    count=0
    for item in items:
        days=item.get('meetDays',[]);days=json.loads(days) if isinstance(days,str) else days
        # List API omits time details; future days are the reliable readiness check.
        if any(isinstance(day,str) and day>today for day in days):count+=1
    assert count>0,'No venues with future dates. Configure opening dates/rules in the admin panel.'
    return {'total':data['total'],'venuesWithFutureDatesInFirstPage':count,'checkedAtShanghai':now.isoformat()}
def news():
    data=post('/news/list',{'page':1,'size':10,'isTotal':True})
    assert data['list'],'No published announcements'
    return data['total']
record('backend',health)
record('venue_catalog_and_future_dates',venues)
record('announcements',news)
for key in ['SETUP_CONTENT_ABOUT','SETUP_YS']:
    def setting(key=key):
        value=post('/setup/get',{'key':key})
        assert value,'Content setting is empty'
        return 'configured'
    record(key,setting)
for category in ['图书馆','教学楼','实验室','院系楼','考研自习室','其他']:
    def category_check(category=category):
        value=post('/meet/list',{'page':1,'size':1,'isTotal':True,'roomType':category})
        assert value['total']>0,'Empty category'
        return value['total']
    record(category,category_check)
print(json.dumps({'backend':base,'checks':results,'note':'No paid AI calls, camera checks, or database writes. Check external AI and hardware separately.'},ensure_ascii=False,indent=2))
sys.exit(0 if all(r['ok'] for r in results) else 1)

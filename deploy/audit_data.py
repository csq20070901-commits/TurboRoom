"""Read-only local data completeness audit. Never prints credentials or personal rows."""
from pathlib import Path
import datetime as dt
import json
import os
import re
import subprocess
import urllib.request

ROOT = Path(__file__).resolve().parents[1]

def connection():
    config = (ROOT/'后端/studyroom-reservation/meetroom-server/src/main/resources/application-dev.yml').read_text(encoding='utf-8')
    match = re.search(r'jdbc:mysql://([^/:?]+)(?::(\d+))?/([^?\s]+)', config)
    env = os.environ.copy()
    env['MYSQL_PWD'] = re.search(r'^\s*password:\s*[\'"]?([^\r\n\'"]+)', config, re.M).group(1).strip()
    username = re.search(r'^\s*username:\s*(\S+)', config, re.M).group(1)
    cli = ['C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe','--no-defaults',
           '-h'+match[1], '-P'+(match[2] or '3306'), '-u'+username,
           '--default-character-set=utf8mb4','--batch','--raw','--skip-column-names',match[3]]
    return cli, env

def query(sql):
    cli, env = connection()
    result = subprocess.run(cli, input=sql, env=env, encoding='utf-8', capture_output=True)
    if result.returncode: raise RuntimeError('Database query failed; check local connection configuration.')
    return [json.loads(line) for line in result.stdout.splitlines() if line.strip()]

def audit(backend='http://127.0.0.1:8888'):
    backend=backend.rstrip('/')
    tables = query("SELECT JSON_OBJECT('table',TABLE_NAME) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE();")
    counts = {t['table']:query('SELECT JSON_OBJECT(\'n\',COUNT(*)) FROM `'+t['table']+'`;')[0]['n'] for t in tables}
    venues = query("SELECT JSON_OBJECT('id',MEET_ID,'title',MEET_TITLE,'category',MEET_CATE_NAME,'capacity',MEET_MAX_CNT,'days',MEET_DAYS,'obj',MEET_OBJ,'seatMode',seat_mode) FROM meetroom_meet WHERE MEET_STATUS=1;")
    rules = query('SELECT JSON_OBJECT(\'id\',meet_id,\'enabled\',enabled) FROM meetroom_open_rule;')
    rule_ids = {r['id'] for r in rules if r['enabled']}
    feature_ids = {x['id'] for x in query("SELECT JSON_OBJECT('id',meet_id) FROM meetroom_venue_feature;")}
    seats = {r['id']:r['n'] for r in query("SELECT JSON_OBJECT('id',meet_id,'n',COUNT(*)) FROM meetroom_seat WHERE enabled=TRUE GROUP BY meet_id;")}
    today = dt.datetime.now(dt.timezone(dt.timedelta(hours=8))).date().isoformat()
    issues = {k:[] for k in ['missing_cover','missing_description','missing_times','no_future_dates','invalid_capacity','enabled_seats_missing','features_unconfigured','rolling_rule_unconfigured']}
    last_dates = {}
    image_paths=set()
    def decode(v): return json.loads(v) if isinstance(v,str) else v
    for v in venues:
        obj=decode(v['obj']) or {}; days=decode(v['days']) or []
        if obj.get('cover'): image_paths.add(obj['cover'])
        ref={'id':v['id'],'title':v['title']}
        if not obj.get('cover'): issues['missing_cover'].append(ref)
        if not obj.get('desc'): issues['missing_description'].append(ref)
        if not obj.get('time'): issues['missing_times'].append(ref)
        if not any(d>today for d in days): issues['no_future_dates'].append(ref)
        if not v['capacity'] or v['capacity']<1: issues['invalid_capacity'].append(ref)
        if v['seatMode'] and not seats.get(v['id']): issues['enabled_seats_missing'].append(ref)
        if v['id'] not in feature_ids: issues['features_unconfigured'].append(ref)
        if v['id'] not in rule_ids: issues['rolling_rule_unconfigured'].append(ref)
        last_dates[str(v['id'])]=max(days) if days else None
    orphans={}
    for name,table,col,parent,key in [
        ('booking_venue','meetroom_meet_join','MEET_JOIN_MEET_ID','meetroom_meet','MEET_ID'),
        ('booking_user','meetroom_meet_join','MEET_JOIN_USER_ID','meetroom_user','USER_ID'),
        ('feature_venue','meetroom_venue_feature','meet_id','meetroom_meet','MEET_ID'),
        ('seat_venue','meetroom_seat','meet_id','meetroom_meet','MEET_ID'),
        ('rule_venue','meetroom_open_rule','meet_id','meetroom_meet','MEET_ID'),
        ('knowledge_document','meetroom_knowledge_chunk','document_id','meetroom_knowledge','id'),
        ('plan_user','meetroom_study_plan','user_id','meetroom_user','USER_ID'),
        ('focus_user','meetroom_focus_session','user_id','meetroom_user','USER_ID'),
        ('focus_room','meetroom_focus_session','room_id','meetroom_study_room','id'),
        ('member_room','meetroom_study_member','room_id','meetroom_study_room','id'),
        ('notification_user','meetroom_notification','user_id','meetroom_user','USER_ID'),
        ('waitlist_user','meetroom_waitlist','user_id','meetroom_user','USER_ID'),
        ('waitlist_venue','meetroom_waitlist','meet_id','meetroom_meet','MEET_ID')]:
        orphans[name]=query(f"SELECT JSON_OBJECT('n',COUNT(*)) FROM {table} t LEFT JOIN {parent} p ON t.{col}=p.{key} WHERE p.{key} IS NULL;")[0]['n']
    images=[]
    for path in sorted(image_paths):
        url=(backend+path) if path.startswith('/') else path
        # Check only the configured local backend; do not send requests to external hosts.
        if not url.startswith((backend+'/', 'http://localhost:8888/' if backend=='http://127.0.0.1:8888' else backend+'/')):
            images.append({'path':path,'status':'external_not_checked'});continue
        try:
            with urllib.request.urlopen(url,timeout=5) as response:
                head=response.read(16);content_type=response.headers.get('Content-Type','')
                images.append({'path':path,'ok':response.status==200 and content_type.startswith('image/') and bool(head)})
        except Exception: images.append({'path':path,'ok':False})
    settings=query("SELECT JSON_OBJECT('key',SETUP_KEY,'chars',CHAR_LENGTH(SETUP_VALUE)) FROM meetroom_setup;")
    knowledge=query("SELECT JSON_OBJECT('id',k.id,'title',k.title,'chars',CHAR_LENGTH(k.content),'chunks',(SELECT COUNT(*) FROM meetroom_knowledge_chunk c WHERE c.document_id=k.id)) FROM meetroom_knowledge k WHERE enabled=TRUE;")
    news=query("SELECT JSON_OBJECT('id',NEWS_ID,'title',NEWS_TITLE,'bodyChars',CHAR_LENGTH(COALESCE(NEWS_CONTENT,'')),'richChars',CHAR_LENGTH(COALESCE(JSON_EXTRACT(NEWS_OBJ,'$.content'),''))) FROM meetroom_news WHERE NEWS_STATUS=1;")
    report={'checked_at_shanghai':dt.datetime.now(dt.timezone(dt.timedelta(hours=8))).isoformat(),
            'table_counts':counts,'active_venues':len(venues),'issues':issues,
            'issue_counts':{k:len(v) for k,v in issues.items()},'last_open_dates':last_dates,
            'orphan_counts':orphans,'images':images,'settings':settings,'knowledge':knowledge,'published_news':news,
            'note':'Features and rolling rules are optional. Empty booking, waitlist, notification and personal learning tables do not by themselves indicate missing seed data.'}
    return report

if __name__=='__main__':
    import sys
    report=audit(sys.argv[1] if len(sys.argv)>1 else 'http://127.0.0.1:8888')
    out=ROOT/'deploy/功能数据完整性核对.json'
    out.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({'report':str(out),'counts':report['issue_counts'],'tables':report['table_counts']},ensure_ascii=True,indent=2))

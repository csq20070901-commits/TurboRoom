"""使用隔离的临时 MySQL 8 实例验证 SQL；不会连接已有 MySQL 服务。
运行：python deploy/test_database.py "C:/Program Files/MySQL/MySQL Server 8.0/bin"
"""
from pathlib import Path
import subprocess
import sys
import tempfile
import time

root = Path(__file__).resolve().parents[1]
bin_dir = Path(sys.argv[1])
# Windows mysqld 对含中文的临时目录处理不一致，使用 ASCII 公共目录。
with tempfile.TemporaryDirectory(prefix='turboroom-sql-', dir='C:/Users/Public') as directory:
    data = Path(directory)
    subprocess.run([str(bin_dir/'mysqld.exe'), '--no-defaults', '--initialize-insecure',
                    f'--datadir={data}'], check=True, capture_output=True)
    with (data/'server.log').open('w') as log:
        server = subprocess.Popen([str(bin_dir/'mysqld.exe'), '--no-defaults',
            f'--datadir={data}', '--port=13316', '--bind-address=127.0.0.1',
            '--mysqlx=OFF', '--console'], stdout=log, stderr=log)
        cli = [str(bin_dir/'mysql.exe'), '--no-defaults', '-h127.0.0.1', '-P13316',
               '-uroot', '--default-character-set=utf8mb4', '--batch']
        ready = False
        def run(sql, success=True):
            result = subprocess.run(cli, input=sql, encoding='utf-8', capture_output=True)
            assert (result.returncode == 0) == success, result.stderr
            return result.stdout
        try:
            for _ in range(100):
                # 仅在本进程启动的服务器仍存活时连接，避免端口冲突时访问其他实例。
                if server.poll() is not None:
                    raise RuntimeError((data/'server.log').read_text(encoding='utf-8'))
                if (data/'server.log').read_text(encoding='utf-8').find('ready for connections') >= 0:
                    ready = True
                    break
                time.sleep(.2)
            else:
                raise RuntimeError('Temporary MySQL did not start')
            run((root/'database/dev-dump.sql').read_text(encoding='utf-8'))
            print(run((root/'database/verify.sql').read_text(encoding='utf-8')))
            before = run('USE dev; SELECT MEET_ID,MEET_TITLE FROM meetroom_meet ORDER BY MEET_ID;')
            run('USE dev; ALTER TABLE meetroom_meet MODIFY MEET_CATE_ID BIGINT NOT NULL DEFAULT 0 AFTER MEET_ID;')
            repair = (root/'数据库脚本/meetroom.sql').read_text(encoding='utf-8')
            run("SET SESSION sql_mode='STRICT_TRANS_TABLES,NO_ENGINE_SUBSTITUTION';\n"+repair)
            assert before == run('USE dev; SELECT MEET_ID,MEET_TITLE FROM meetroom_meet ORDER BY MEET_ID;')
            # 先修改一条记录；过程中让后续更新失败，验证之前成功的修改也回滚。
            run('USE dev; UPDATE meetroom_meet SET MEET_MAX_CNT=41 WHERE MEET_TITLE=\'文观楼 201\';')
            snapshot = run('USE dev; SELECT * FROM meetroom_meet ORDER BY MEET_ID;')
            run("USE dev;\nDELIMITER $$\nCREATE TRIGGER reject_test_update BEFORE UPDATE ON meetroom_meet FOR EACH ROW BEGIN IF NEW.MEET_CATE_ID=8 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected failure'; END IF; END$$\nDELIMITER ;\n")
            run(repair, success=False)
            assert snapshot == run('USE dev; SELECT * FROM meetroom_meet ORDER BY MEET_ID;')
            run('USE dev; DROP TRIGGER reject_test_update;')
            print('PASS: clean import, repeat import preserves IDs, reordered columns, strict mode, rollback.')
        finally:
            # ready 仅来自本进程日志，确保不会关闭其他 MySQL 实例。
            if ready:
                subprocess.run([str(bin_dir/'mysqladmin.exe'), '--no-defaults',
                    '-h127.0.0.1', '-P13316', '-uroot', 'shutdown'], check=True,
                    capture_output=True)
                server.wait(timeout=30)
            elif server.poll() is None:
                server.terminate()
            server.wait(timeout=30)
    # Windows 可能稍后才释放 MySQL 数据文件句柄。
    import shutil
    for attempt in range(20):
        try:
            shutil.rmtree(data)
            break
        except PermissionError:
            if attempt == 19:
                raise
            time.sleep(.5)

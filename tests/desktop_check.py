"""Run installed release archives on disposable, native desktop runners."""
import ctypes
import hashlib
import http.client
import json
from pathlib import Path
import platform
import re
import subprocess
import tarfile
import tempfile
import time
import zipfile

ROOT = Path(__file__).resolve().parents[1] / 'downloads'
HASHES = {n: h for h, n in (s.split() for s in (ROOT/'SHA256SUMS').read_text().splitlines())}
WIN = platform.system() == 'Windows'

def check_api(port, token):
    def request(route, status, data=None, auth=False):
        conn = http.client.HTTPConnection('127.0.0.1', port, timeout=6)
        headers = {'Origin': 'http://127.0.0.1:' + str(port)}
        if auth:
            headers['X-DailyFreeVPN'] = token
        try:
            conn.request('GET' if data is None else 'POST', route, data, headers)
            res = conn.getresponse()
            assert res.status == status, (route, res.status)
            return res.read()
        finally:
            conn.close()
    assert b'DailyFreeVPN' in request('/', 200)
    assert request('/logo.png', 200).startswith(b'\x89PNG')
    assert request('/Chinese.woff2', 200)[:4] == b'wOF2'
    assert len(request('/Myanmar.ttf', 200)) > 1000
    request('/status', 403, '')
    if token:
        state = json.loads(request('/status', 200, '', True))
        assert state['platform'] == 'darwin' and state['status'] == 'idle'
        request('/inspect', 400, 'invalid profile', True)
        request('/quit', 200, '', True)
    print('Loopback UI, embedded resources and controller checks passed')

def run(name):
    archive = ROOT / name
    assert hashlib.sha256(archive.read_bytes()).hexdigest() == HASHES[name]
    print('Verified', name, flush=True)
    with tempfile.TemporaryDirectory(prefix='Daily Free ') as td:
        if WIN:
            with zipfile.ZipFile(archive) as z:
                assert z.testzip() is None
                z.extractall(td)
        else:
            with tarfile.open(archive) as z:
                z.extractall(td, filter='data')
        exe = Path(td) / 'DailyFreeVPN' / ('DailyFreeVPN.exe' if WIN else 'DailyFreeVPN')
        assert exe.is_file()
        if WIN:
            assert ctypes.windll.shell32.IsUserAnAdmin(), 'Use an elevated test runner'
            assert (exe.parent/'wintun.dll').is_file()
        app = subprocess.Popen([str(exe)], cwd=exe.parent, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        try:
            if WIN:
                cmd = ('(Get-NetTCPConnection -State Listen -LocalAddress 127.0.0.1 '
                       f'-OwningProcess {app.pid} -ErrorAction SilentlyContinue).LocalPort')
                for _ in range(10):
                    time.sleep(1)
                    assert app.poll() is None, 'Controller exited'
                    port = subprocess.run(['powershell.exe','-NoProfile','-Command',cmd],
                                          capture_output=True,text=True,timeout=15).stdout.strip()
                    if port.isdigit():
                        break
                check_api(int(port), None)
            else:
                line = next((s for s in app.stdout if s.startswith(b'http://127.0.0.1:')), b'')
                addr = re.fullmatch(rb'http://127\.0\.0\.1:(\d+)/#([0-9a-f]{64})', line.strip())
                assert addr, 'Controller did not start'
                check_api(int(addr[1]), addr[2].decode())
                assert app.wait(timeout=6) == 0
        finally:
            if app.poll() is None:
                app.terminate()
            app.wait(timeout=10)
            app.stdout.close()
            app.stderr.close()

if __name__ == '__main__':
    print(platform.system(), platform.release(), platform.machine())
    arm = platform.machine().lower() in ('arm64','aarch64')
    if WIN:
        for arch in (['ARM64'] if arm else ['x64', 'x86']):
            run('DailyFreeVPN-Windows-' + arch + '.zip')
    elif platform.system() == 'Darwin':
        run('DailyFreeVPN-macOS-' + ('ARM64' if arm else 'x64') + '.tar.gz')
    else:
        raise SystemExit('Run on Windows or macOS')

"""Launch the packaged app without JAVA_HOME or Java on PATH; fail on early exit."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import time

root = Path(sys.argv[1]).resolve()
if sys.platform == 'darwin':
    executable = root / 'Tetris.app/Contents/MacOS/Tetris'
    runtime = root / 'Tetris.app/Contents/runtime'
elif sys.platform == 'win32':
    executable = root / 'Tetris/Tetris.exe'
    runtime = root / 'Tetris/runtime'
else:
    executable = root / 'Tetris/bin/Tetris'
    runtime = root / 'Tetris/lib/runtime'
assert runtime.is_dir(), f'Missing bundled runtime: {runtime}'
env = os.environ.copy()
env.pop('JAVA_HOME', None)
env['PATH'] = os.path.join(env.get('SystemRoot', 'C:\\Windows'), 'System32') if os.name == 'nt' else '/usr/bin:/bin'
windows = sys.platform == 'win32'
work_dir = tempfile.TemporaryDirectory(prefix='tetris-launch-')
try:
    with tempfile.TemporaryFile() as log:
        process = subprocess.Popen([str(executable)], cwd=work_dir.name, env=env, stdout=log, stderr=log)
        try:
            time.sleep(8)
            if process.poll() is not None:
                log.seek(0)
                raise RuntimeError(f'App exited with {process.returncode}: {log.read().decode(errors="replace")}')
        finally:
            if process.poll() is None:
                if windows:
                    # Stop descendants before the launcher so none retain the working directory.
                    taskkill = Path(env['PATH']) / 'taskkill.exe'
                    subprocess.run([str(taskkill), '/PID', str(process.pid), '/T', '/F'],
                                   env=env, check=False, timeout=10)
                else:
                    process.terminate()
                try:
                    process.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()
finally:
    for attempt in range(20):
        try:
            work_dir.cleanup()
            break
        except PermissionError:
            # Windows may release directory handles shortly after process exit.
            if not windows or attempt == 19:
                raise
            time.sleep(0.25)
print(f'PASS: packaged process remained running with bundled runtime and cleaned up: {executable}')

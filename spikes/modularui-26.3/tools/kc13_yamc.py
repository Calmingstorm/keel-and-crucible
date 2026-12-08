#!/usr/bin/env python3
"""Local-only YAMC MCP for an owned K13 run. No native config or token output."""
import argparse
import base64
import http.client
import json
import os
from pathlib import Path
import subprocess
import time


class Yamc:
    def __init__(self, run):
        if not (run / 'ready').is_file():
            raise RuntimeError('K13 client not ready')
        port = int((run / 'yamc-port').read_text())
        pid = int((run / 'client-pid').read_text())
        rows = subprocess.check_output(['ss', '-H', '-ltnp', f'sport = :{port}'], text=True).splitlines()
        allowed = {f'127.0.0.1:{port}', f'[::ffff:127.0.0.1]:{port}', f'::ffff:127.0.0.1:{port}'}
        if (not 25600 <= port <= 65535 or len(rows) != 1 or rows[0].split()[3] not in allowed
                or f'pid={pid},' not in rows[0] or Path(f'/proc/{pid}/cwd').resolve() != run):
            raise RuntimeError('YAMC socket ownership no longer matches the private K13 run')
        self.conn = http.client.HTTPConnection('127.0.0.1', port, timeout=60)
        self.headers = {'Authorization': 'Bearer ' + (run / 'config/yamcmcp-token.txt').read_text().strip(),
                        'Content-Type': 'application/json', 'Accept': 'application/json, text/event-stream'}
        self.seq = 0
        self.rpc('initialize', {'protocolVersion': '2025-06-18', 'capabilities': {},
                                'clientInfo': {'name': 'kc13-local', 'version': '1'}})

    def rpc(self, method, params=None):
        self.seq += 1
        request = dict(jsonrpc='2.0', id=self.seq, method=method, params=params or {})
        self.conn.request('POST', '/mcp', json.dumps(request), self.headers)
        response = self.conn.getresponse()
        session = response.getheader('Mcp-Session-Id')
        body = response.read(20*1024*1024 + 1)
        if response.status != 200 or len(body) > 20*1024*1024:
            raise RuntimeError(f'YAMC HTTP status {response.status} or oversized response')
        if session:
            self.headers['Mcp-Session-Id'] = session
        data = json.loads(body)
        if 'error' in data:
            raise RuntimeError(f'{method}: {data["error"]}')
        return data['result']

    def call(self, name, **kwargs):
        result = self.rpc('tools/call', dict(name=name, arguments=kwargs))
        if result.get('isError'):
            raise RuntimeError(f'{name}: {result.get("content")}')
        return result['content']

    def screen(self):
        return json.loads(next(x['text'] for x in self.call('screen_widgets') if x['type'] == 'text'))

    def screenshot(self, path):
        image = next(x for x in self.call('screenshot', max_width=1920) if x['type'] == 'image')
        data = base64.b64decode(image['data'], validate=True)
        if image['mimeType'] != 'image/png' or data[:8] != b'\x89PNG\r\n\x1a\n':
            raise RuntimeError('Expected YAMC PNG')
        with path.open('xb') as f:
            f.write(data)
        print(path)


def open_panel(yamc, command):
    yamc.call('run_command', command=command)
    for _ in range(30):
        try:
            screen = yamc.screen()
            if screen['screen'].startswith('brachy.modularui.screen.'):
                return screen
        except RuntimeError:
            pass
        time.sleep(0.25)
    raise RuntimeError('Expected ModularUI screen did not open')


def xenv(run):
    display = (run / 'client-display').read_text().strip()
    auth = run / 'Xauthority'
    if not display.startswith(':') or not display[1:].isdigit() or not 150 <= int(display[1:]) <= 250 or not auth.is_file():
        raise RuntimeError('Private Xvfb not proven')
    return {'PATH': '/usr/bin:/bin', 'DISPLAY': display, 'XAUTHORITY': str(auth), 'HOME': str(run / 'home')}


def point(screen, x, y):
    return [str(round(x * 1920 / screen['width'])), str(round(y * 1080 / screen['height']))]


def real_input(run, screen, x, y, button, repeat=1):
    subprocess.run(['/usr/bin/xdotool', 'mousemove', *point(screen, x, y), 'sleep', '0.15',
                    'click', '--repeat', str(repeat), '--delay', '120', str(button)],
                   env=xenv(run), check=True, timeout=10)


def real_drag(run, screen, points):
    # YAMC cannot hold buttons and doesn't post NeoForge mouse events. Fallback is private Xvfb only.
    env = xenv(run)
    command = ['/usr/bin/xdotool']
    for i, (x, y) in enumerate(points):
        command += ['mousemove', *point(screen, x, y), 'sleep', '0.35']
        if not i:
            command += ['mousedown', '1', 'sleep', '0.15']
    try:
        subprocess.run(command + ['mouseup', '1'], env=env, check=True, timeout=10)
    finally:
        subprocess.run(['/usr/bin/xdotool', 'mouseup', '1'], env=env, timeout=3, check=False)


def sync_panel(yamc, run):
    evidence = run / f'sync-{time.time_ns()}'
    evidence.mkdir()
    server_log = run.parent / 'server.log'
    start = server_log.stat().st_size if server_log.is_file() else 0
    yamc.call('run_command', command='/gamemode survival')
    time.sleep(0.35)
    yamc.call('run_command', command='/give KC13Devon minecraft:bucket 1')
    time.sleep(0.5)
    screen = open_panel(yamc, '/kc13sync')
    (evidence / 'screen.json').write_text(json.dumps(screen, indent=2) + '\n')
    x0, y0 = (screen['width'] - 176)//2, (screen['height'] - 160)//2

    def pos(x, y):
        return dict(x=x0+x, y=y0+y)

    def input_(tool, x, y, **kwargs):
        # Custom slot/button callbacks are NeoForge input events. YAMC's direct
        # Screen.mouseClicked can return handled=true while skipping the callback.
        if tool == 'mouse_click':
            result = yamc.call('mouse_move', **pos(x, y))
        else:
            result = yamc.call(tool, **pos(x, y), **kwargs)
        sent = [json.loads(item['text']) for item in result if item['type'] == 'text']
        fallback = tool == 'mouse_click' or (tool == 'mouse_scroll' and not any(
            item.get('handled') for item in sent))
        if fallback:
            if tool == 'mouse_click':
                real_input(run, screen, x0+x, y0+y, 1)
            else:
                real_input(run, screen, x0+x, y0+y, 5, 3)
        with (evidence / 'input.jsonl').open('a') as f:
            f.write(json.dumps(dict(tool=tool, x=x, y=y, result=result, x11_fallback=fallback)) + '\n')
        time.sleep(0.25)

    def shot(name, x, y):
        input_('mouse_move', x, y)
        time.sleep(0.5)
        yamc.screenshot(evidence / f'{name}.png')

    shot('01-item-hover', 17, 33)
    shot('02-fluid-hover-initial', 84, 42)
    input_('mouse_click', 17, 33, button='left')
    # Vanilla only starts quick-craft on a slot (or outside the GUI), and
    # only motion after pressing adds slots. Wiggle inside the first cell.
    real_drag(run, screen, [(x0+x, y0+y) for x, y in [(34, 33), (36, 33), (35, 32), (52, 33), (54, 33), (53, 32)]])
    shot('03-left-drag', 35, 33)
    input_('mouse_click', 135, 33, button='left')
    shot('04-tank-after-fill', 84, 42)
    input_('mouse_click', 16, 147, button='left')
    input_('mouse_click', 84, 42, button='left')
    shot('05-tank-after-bucket', 84, 42)
    input_('mouse_scroll', 35, 61, amount=-5)
    shot('06-scrolled', 35, 61)
    if server_log.is_file():
        with server_log.open('rb') as f:
            f.seek(start)
            lines = [line for line in f.read().decode(errors='replace').splitlines()
                     if any(key in line for key in ('K13 slot', 'K13 tank', 'K13 action', 'K13 stale'))]
        (evidence / 'authoritative.log').write_text('\n'.join(lines) + '\n')


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('run', type=Path)
    p.add_argument('action', choices=['list', 'call', 'panel', 'sync', 'quit'])
    p.add_argument('tool', nargs='?')
    p.add_argument('args', nargs='?', default='{}')
    a = p.parse_args()
    os.umask(0o077)
    run = a.run.resolve(strict=True)
    yamc = Yamc(run)
    if a.action == 'list':
        print(json.dumps(yamc.rpc('tools/list'), indent=2))
    elif a.action == 'call':
        if a.tool == 'screenshot':
            yamc.screenshot(run / f'capture-{time.time_ns()}.png')
        else:
            print(json.dumps(yamc.call(a.tool, **json.loads(a.args)), indent=2))
    elif a.action == 'panel':
        screen = open_panel(yamc, '/kc13panel')
        label = f'panel-{time.time_ns()}'
        (run / f'{label}-screen.json').write_text(json.dumps(screen, indent=2) + '\n')
        x = (screen['width'] - 176)//2 + 80
        y = (screen['height'] - 94)//2 + 35
        yamc.call('mouse_move', x=x, y=y)
        yamc.screenshot(run / f'{label}-before.png')
        scroll = yamc.call('mouse_scroll', x=x, y=y, amount=-5)
        print(json.dumps(scroll, indent=2))
        (run / f'{label}-scroll.json').write_text(json.dumps(scroll, indent=2) + '\n')
        if not any(json.loads(item['text']).get('handled') for item in scroll if item['type'] == 'text'):
            real_input(run, screen, x, y, 5, 3)
        time.sleep(0.5)
        if yamc.screen()['screen'] != screen['screen']:
            raise RuntimeError('K13 screen changed while scrolling; not valid after evidence')
        yamc.screenshot(run / f'{label}-scrolled.png')
    elif a.action == 'sync':
        sync_panel(yamc, run)
    else:
        try:
            yamc.call('save_and_quit', timeout_seconds=45)
        except RuntimeError as err:
            if 'No world is open' not in str(err):
                raise
        screen = yamc.screen()
        if screen['screen'].endswith('.JoinMultiplayerScreen'):
            yamc.call('close_screen')
            screen = yamc.screen()
        if not screen['screen'].endswith('.TitleScreen'):
            raise RuntimeError(f'Not at title screen: {screen["screen"]}')
        buttons = [w for w in screen['widgets'] if w.get('label') == 'Quit Game' and w.get('visible', True)]
        if len(buttons) != 1:
            raise RuntimeError('Could not identify title Quit Game button')
        try:
            yamc.call('widget_click', index=buttons[0]['index'])
        except (OSError, http.client.HTTPException):
            # The client may exit before responding to its final click. Supervisor checks actual exit.
            pass


if __name__ == '__main__':
    try:
        main()
    except (RuntimeError, OSError, http.client.HTTPException, ValueError, KeyError, StopIteration, subprocess.SubprocessError) as err:
        raise SystemExit(f'YAMC: {err}') from None

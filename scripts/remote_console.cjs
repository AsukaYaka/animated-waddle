// SPDX-License-Identifier: AGPL-3.0-only
// npm install --prefix /tmp/animated-tests --ignore-scripts jsdom@26
// NODE_PATH=/tmp/animated-tests/node_modules node --test scripts/test_*.cjs
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const { JSDOM } = require('jsdom');

const page = readFileSync(join(__dirname,
    '../app/shared/ui-tv/src/androidMain/kotlin/ui/remote/RemoteControlPage.kt'), 'utf8');
function script(name) {
    return page.split('private val ' + name + ' = """')[1].split('"""')[0];
}
const body = page.split('<body>')[1].split('<script>')[0].replace(/^.*""".*$/gm, '');
function openConsole(t, ...scripts) {
    const dom = new JSDOM(body + '<div id="src-seg"></div><form id="search-form"><input id="q"><div id="sugg"></div></form>',
        { runScripts: 'outside-only', url: 'https://console.example/', pretendToBeVisual: true });
    const win = dom.window;
    t.after(() => win.close());
    const find = selector => win.document.querySelector(selector);
    const requests = [], timers = new Map(), errors = [];
    win.addEventListener('error', event => errors.push(event.error));
    t.after(() => assert.deepEqual(errors, []));
    Object.assign(win, {
        INITIAL_TAB: 'search', translateStatic: () => {}, T: (text, ...args) => text.replace(/\{(\d+)\}/g, (_, i) => args[i]),
        fetch: (url, opts = {}) => new Promise((resolve, reject) => {
            requests.push({ url, body: opts.body && Object.fromEntries(opts.body), reject,
                respond: data => resolve({ ok: true, json: async () => data }) });
        }),
        setInterval: () => {},
        setTimeout: (fn, ms) => { const id = Symbol(); timers.set(id, { fn, ms }); return id; },
        clearTimeout: id => timers.delete(id),
    });
    for (const name of ['SCRIPT', ...scripts]) win.eval(script(name));
    const calls = url => requests.filter(r => r.url === url);
    return { win, find, calls, timers };
}

// jsdom has no layout. Simulate a 300px row with a 60px action on each available side.
function swipe(row, moves, end = 'pointerup', release = moves.at(-1)) {
    const sw = row.closest('.sw');
    Object.defineProperty(sw, 'offsetWidth', { configurable: true, value: 300 });
    for (const el of sw.querySelectorAll('.sw-acts, .sw-btn')) {
        Object.defineProperty(el, 'offsetWidth', { configurable: true, value: 60 });
    }
    function send(type, dx) {
        const event = new row.ownerDocument.defaultView.Event(type, { bubbles: true });
        row.dispatchEvent(Object.assign(event, { pointerId: 1, clientX: 200 + dx, clientY: 20, pointerType: 'touch' }));
    }
    send('pointerdown', 0);
    for (const dx of moves) send('pointermove', dx);
    send(end, release);
}

module.exports = { openConsole, swipe };

// SPDX-License-Identifier: AGPL-3.0-only
const assert = require('node:assert/strict');
const { test } = require('node:test');
const { setImmediate: settle } = require('node:timers/promises');
const { openConsole, swipe } = require('./remote_console.cjs');

async function cacheList(t, state = 'paused') {
    const ui = openConsole(t, 'CACHE_LIST_SCRIPT');
    ui.win.confirm = () => true;
    const data = { ok: true, count: 1, used: '10 MB', groups: [{
        id: 31, title: 'A', episodes: 1, items: [{ label: 'EP 2', cid: '~42', ep: 2, st: state, text: state }],
    }] };
    ui.win.showTab('cache');
    async function respond() {
        ui.calls('api/caches').at(-1).respond(data);
        await settle();
    }
    await respond();
    return { ...ui, respond };
}

test('identical cache list returns after each outage and unchanged healthy polls preserve rows', async t => {
    const { win, find, calls, respond } = await cacheList(t);
    const errors = [];
    win.console.error = e => errors.push(e.message);
    for (let round = 0; round < 2; round++) {
        const row = find('.cl-ep');
        win.loadCaches();
        await respond();
        assert.equal(find('.cl-ep'), row);
        for (let i = 0; i < 2; i++) {
            win.loadCaches();
            calls('api/caches').at(-1).reject(new Error('offline'));
            await settle();
            if (i === 0) assert.equal(find('.cl-ep'), row);
        }
        assert.match(find('#cl-list').textContent, /正在重试/);
        win.loadCaches();
        await respond();
        assert.equal(find('.cl-ep')?.dataset.play, '~42');
    }
    assert.deepEqual(errors, Array(4).fill('offline'));
});

for (const action of ['pause', 'resume']) {
    test('a refused ' + action + ' can be retried without a change in progress', async t => {
        const { find, calls, respond } = await cacheList(t, action === 'pause' ? 'run' : 'paused');
        const button = find('[data-cact="' + action + '"]');
        const path = 'api/caches/' + action;
        button.click();
        button.click();
        assert.equal(calls(path).length, 1);
        calls(path)[0].respond({ ok: false, message: 'BT offline' });
        await settle();
        await respond();
        assert.equal(button.disabled, false);
        button.click();
        assert.equal(calls(path).length, 2);
    });
}

for (const [action, row, selector, fields] of [
    ['delete', '.cl-ep', '[data-cact="delete"]', { id: '~42' }],
    ['delete-subject', '.cl-top', '[data-cdelall]', { subject: '31', ids: '~42' }],
]) {
    test('a failed ' + action + ' restores a fully swiped row and permits retry', async t => {
        const { find, calls, respond } = await cacheList(t);
        const path = 'api/caches/' + action;
        swipe(find(row), [-220]);
        assert.equal(find(selector).disabled, true);
        assert.deepEqual(calls(path)[0].body, fields);
        calls(path)[0].respond({ ok: false, message: 'Read failed' });
        await settle();
        await respond();
        assert.equal(find(selector).disabled, false);
        assert.equal(find('.sw.swiped'), null);
        assert.equal(find(row).style.transform, '');
        swipe(find(row), [-220]);
        assert.deepEqual(calls(path)[1].body, fields);
    });
}

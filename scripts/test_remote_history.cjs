// SPDX-License-Identifier: AGPL-3.0-only
const assert = require('node:assert/strict');
const { test } = require('node:test');
const { setImmediate: settle } = require('node:timers/promises');
const { openConsole, swipe } = require('./remote_console.cjs');

async function history(t) {
    const ui = openConsole(t, 'HISTORY_SCRIPT');
    const items = [{ id: 31, title: 'A' }, { id: 42, title: 'B' }];
    ui.win.loadHistory();
    ui.calls('api/history?lite=1')[0].respond({ ok: true, items });
    await settle();
    ui.find('[data-hist]').click();
    ui.calls('api/history')[0].respond({ ok: true, items });
    await settle();
    return { ...ui, row: ui.find('.hist-item'), items };
}

test('cancelled full swipe never deletes history or opens the cache panel', async t => {
    const { win, row, calls } = await history(t);
    const actions = [];
    win.document.addEventListener('click', e => actions.push(e.target));
    for (const x of [-170, 170, -55]) {
        swipe(row, [x], 'pointercancel');
        assert.deepEqual(calls('api/history/delete'), []);
        assert.deepEqual(actions, []);
        assert.equal(row.style.transform, '');
        assert.equal(row.parentNode.matches('.sw-drag, .swiped, .full'), false);
        assert.equal(win.swBusy(row.parentNode), false);
    }
});

test('quickly reversing a full swipe triggers only the action on the final side', async t => {
    const { win, row, calls } = await history(t);
    const cache = [];
    win.document.addEventListener('click', e => {
        if (e.target.hasAttribute('data-cache')) cache.push(e.target.dataset.cache);
    });
    swipe(row, [-170, 170]);
    assert.equal(calls('api/history/delete').length, 0);
    assert.deepEqual(cache, ['31']);
});

test('releasing back at the start after the last move cannot delete a history entry', async t => {
    const { row, calls } = await history(t);
    swipe(row, [-170], 'pointerup', 0);
    assert.equal(calls('api/history/delete').length, 0);
    assert.equal(row.style.transform, '');
});

test('an intentional full left swipe deletes exactly the selected history entry', async t => {
    const { row, calls } = await history(t);
    swipe(row, [-170]);
    assert.deepEqual(calls('api/history/delete').map(r => r.body), [{ ids: '31' }]);
    assert.equal(row.closest('.sw').classList.contains('swiped'), true);
});

test('a short left swipe only exposes the delete button', async t => {
    const { row, calls } = await history(t);
    swipe(row, [-55]);
    assert.equal(calls('api/history/delete').length, 0);
    assert.equal(row.style.transform, 'translateX(-60px)');
});

test('old history responses cannot undo a confirmed deletion in the list or summary', async t => {
    const { win, find, calls, items } = await history(t);
    find('#hist-close').click();
    win.loadHistory();
    find('[data-hist]').click();
    swipe(find('.hist-item'), [-180]);
    calls('api/history/delete')[0].respond({ ok: true, deleted: [31] });
    await settle();
    assert.match(find('.hist-entry small').textContent, /1 部.*B/);
    calls('api/history')[1].respond({ ok: true, items });
    calls('api/history?lite=1')[1].respond({ ok: true, items });
    await settle();
    assert.match(find('.hist-entry small').textContent, /1 部.*B/);
    assert.equal(find('.sw:not(.gone) [data-sid="31"]'), null);
    find('#hist-close').click();
    find('[data-hist]').click();
    calls('api/history')[2].respond({ ok: true, items });
    await settle();
    assert.ok(find('[data-sid="31"]'), 'later playback can add the subject back');
});

test('a first history request that fails leaves a readable retry hint', async t => {
    const { win, calls, find } = openConsole(t, 'HISTORY_SCRIPT');
    win.loadHistory();
    calls('api/history?lite=1')[0].respond({ ok: true, items: [] });
    await settle();
    find('[data-hist]').click();
    calls('api/history')[0].respond({ ok: false });
    await settle();
    assert.match(find('#hist-body').textContent, /读取播放记录失败/);
    find('#hist-close').click();
    find('[data-hist]').click();
    calls('api/history')[1].respond({ ok: true, items: [] });
    await settle();
    assert.match(find('#hist-body').textContent, /还没有播放记录/);
});
